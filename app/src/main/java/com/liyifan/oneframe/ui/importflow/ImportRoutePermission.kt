/*
[INPUT]: 依赖 Compose runtime（remember、mutableStateOf、getValue/setValue、rememberUpdatedState、LaunchedEffect）、runtime.saveable.rememberSaveable、activity.compose.rememberLauncherForActivityResult、lifecycle.compose（LifecycleResumeEffect、collectAsStateWithLifecycle）、android.content.Intent/Uri、Settings、ActivityCompat、core.app.ActivityCompat 与 androidx.activity.result.contract；依赖 ui.findActivity、ui.player（launchAppInitiatedExternalActivity、markAppInitiatedExternalIntent）、util.AppLog、ui.notice（AppNotice、AppNoticeAction、AppNoticeController）、R.string 导入页权限资源；依赖同包 MediaPermissions、ImportViewModel、ImportPolicy 权限规则与 ImportModels 权限模型
[OUTPUT]: 导出 internal rememberImportRoutePermission（收集永久拒绝状态、注册权限启动器、挂载恢复态重判与授权后重载候选）；私有 AppInitiatedRequestMultiplePermissionsContract、Context.openAppSettings、readPermissionSnapshot、handleImportPermissionResult、shouldMarkImportPermissionPermanentlyDenied、rememberImportPermissionRequest、ImportPermissionLoadEffect、ImportPermissionResumeEffect
[POS]: ui/importflow 的导入页媒体权限协调层。ImportRoute 调用 rememberImportRoutePermission 取得授权态与请求动作；权限结果经 permissionRequestOutcome 分派 RESCAN/NO_CHANGE/DENIED/PERMANENTLY_DENIED 并投递全局提示（无变化带「去设置」动作）；媒体权限弹窗经 AppInitiatedRequestMultiplePermissionsContract 与 launchAppInitiatedExternalActivity 默认抑制守卫，系统设置页经 suppressPause = false 单向跳转。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.AppNoticeController
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.util.AppLog

private const val TAG = "ImportScreen"
private const val IMPORT_PERMISSION_NO_CHANGE_NOTICE_ID = "import-permission-no-change"

/** 媒体权限系统弹窗 Intent 叠加 NO_USER_ACTION，配合 launchAppInitiatedExternalActivity 避免误暂停后台播放。 */
private object AppInitiatedRequestMultiplePermissionsContract :
    ActivityResultContract<Array<String>, Map<String, Boolean>>() {
    private val delegate = ActivityResultContracts.RequestMultiplePermissions()

    override fun createIntent(context: Context, input: Array<String>): Intent = markAppInitiatedExternalIntent(delegate.createIntent(context, input))

    override fun parseResult(resultCode: Int, intent: Intent?): Map<String, Boolean> = delegate.parseResult(resultCode, intent)

    override fun getSynchronousResult(
        context: Context,
        input: Array<String>,
    ): ActivityResultContract.SynchronousResult<Map<String, Boolean>>? = delegate.getSynchronousResult(context, input)
}

internal fun Context.openAppSettings() {
    val intent = markAppInitiatedExternalIntent(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ),
    )
    val launched = launchAppInitiatedExternalActivity(suppressPause = false) { startActivity(intent) }
    if (!launched) AppLog.w(TAG, "打开应用设置页失败")
}

private fun readPermissionSnapshot(context: Context): PermissionSnapshot {
    val states = MediaPermissions.requiredPermissions().map { permission ->
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }
    return PermissionSnapshot(
        granted = MediaPermissions.hasPermission(context),
        limited = MediaPermissions.hasLimitedAccess(context),
        permissionStates = states,
    )
}

private fun shouldMarkImportPermissionPermanentlyDenied(context: Context): Boolean {
    val activity = context.findActivity() ?: return false
    return MediaPermissions.requiredPermissions().none { permission ->
        ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }
}

private fun handleImportPermissionResult(input: ImportPermissionResultInput) {
    val permanentlyDenied = !input.current.granted && shouldMarkImportPermissionPermanentlyDenied(input.context)
    when (permissionRequestOutcome(input.previous, input.current, permanentlyDenied)) {
        PermissionRequestOutcome.RESCAN -> {
            input.onDeniedOnceChange(false)
            input.viewModel.setPermanentlyDenied(false)
            // 部分授权（limitedAccess 仍为 true）时权限快照可能完全不变，统一强制重扫以纳入本次新授权的媒体。
            input.viewModel.loadCandidates(force = true)
        }
        PermissionRequestOutcome.NO_CHANGE -> {
            input.onDeniedOnceChange(false)
            input.viewModel.setPermanentlyDenied(false)
            input.noticeController.post(
                AppNotice.resource(
                    id = IMPORT_PERMISSION_NO_CHANGE_NOTICE_ID,
                    resId = R.string.import_permission_no_change_message,
                    action = AppNoticeAction(label = input.permissionSettingsAction) {
                        input.context.openAppSettings()
                    },
                ),
            )
        }
        PermissionRequestOutcome.DENIED -> input.onDeniedOnceChange(true)
        PermissionRequestOutcome.PERMANENTLY_DENIED -> {
            input.onDeniedOnceChange(true)
            input.viewModel.setPermanentlyDenied(true)
        }
    }
}

@Composable
private fun rememberImportPermissionRequest(
    context: Context,
    permissionLauncher: ActivityResultLauncher<Array<String>>,
    writeSnapshot: (String?) -> Unit,
): () -> Unit {
    val latestWriteSnapshot by rememberUpdatedState(writeSnapshot)
    return {
        latestWriteSnapshot(encodePermissionSnapshot(readPermissionSnapshot(context)))
        val launched = launchAppInitiatedExternalActivity {
            permissionLauncher.launch(MediaPermissions.requiredPermissions())
        }
        if (!launched) {
            latestWriteSnapshot(null)
            AppLog.w(TAG, "启动媒体权限请求失败")
        }
    }
}

@Composable
private fun ImportPermissionLoadEffect(
    hasPermission: Boolean,
    limitedAccess: Boolean,
    viewModel: ImportViewModel,
) {
    LaunchedEffect(importPermissionLevel(hasPermission, limitedAccess)) {
        if (hasPermission) {
            viewModel.loadCandidates()
        }
    }
}

@Composable
private fun ImportPermissionResumeEffect(
    live: ImportPermissionLiveState,
    setters: ImportPermissionSetters,
    viewModel: ImportViewModel,
    context: Context,
) {
    val currentLive by rememberUpdatedState(live)
    LifecycleResumeEffect(Unit) {
        val granted = MediaPermissions.hasPermission(context)
        val limited = MediaPermissions.hasLimitedAccess(context)
        val permissionChanged = granted != currentLive.hasPermission || limited != currentLive.limitedAccess
        setters.setGranted(granted, limited)
        if (granted) {
            setters.setDeniedOnce(false)
            if (currentLive.permanentlyDenied) {
                viewModel.setPermanentlyDenied(false)
            }
            if (permissionChanged) {
                viewModel.loadCandidates(force = true)
            }
        } else if (!currentLive.permanentlyDenied && currentLive.deniedOnce) {
            if (shouldMarkImportPermissionPermanentlyDenied(context)) {
                viewModel.setPermanentlyDenied(true)
            }
        }
        onPauseOrDispose { }
    }
}

@Composable
internal fun rememberImportRoutePermission(
    viewModel: ImportViewModel,
    context: Context,
    noticeController: AppNoticeController,
): ImportRoutePermission {
    var hasPermission by remember { mutableStateOf(MediaPermissions.hasPermission(context)) }
    var limitedAccess by remember { mutableStateOf(MediaPermissions.hasLimitedAccess(context)) }
    val permanentlyDenied by viewModel.permanentlyDenied.collectAsStateWithLifecycle()
    var deniedOnce by rememberSaveable { mutableStateOf(false) }
    var lastPermissionRequestSnapshotRaw by rememberSaveable { mutableStateOf<String?>(null) }
    val permissionSettingsAction = stringResource(R.string.import_go_to_settings)
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = AppInitiatedRequestMultiplePermissionsContract,
    ) {
        val current = readPermissionSnapshot(context)
        val previous = decodePermissionSnapshot(lastPermissionRequestSnapshotRaw)
        lastPermissionRequestSnapshotRaw = null
        hasPermission = current.granted
        limitedAccess = current.limited
        handleImportPermissionResult(
            ImportPermissionResultInput(
                previous = previous,
                current = current,
                context = context,
                viewModel = viewModel,
                noticeController = noticeController,
                permissionSettingsAction = permissionSettingsAction,
                onDeniedOnceChange = { deniedOnce = it },
            ),
        )
    }
    val setters = ImportPermissionSetters(
        setGranted = { granted, limited ->
            hasPermission = granted
            limitedAccess = limited
        },
        setDeniedOnce = { deniedOnce = it },
    )
    ImportPermissionResumeEffect(
        live = ImportPermissionLiveState(hasPermission, limitedAccess, deniedOnce, permanentlyDenied),
        setters = setters,
        viewModel = viewModel,
        context = context,
    )
    ImportPermissionLoadEffect(hasPermission, limitedAccess, viewModel)
    return ImportRoutePermission(
        hasPermission = hasPermission,
        limitedAccess = limitedAccess,
        permanentlyDenied = permanentlyDenied,
        deniedOnce = deniedOnce,
        requestMediaPermissions = rememberImportPermissionRequest(
            context = context,
            permissionLauncher = permissionLauncher,
            writeSnapshot = { lastPermissionRequestSnapshotRaw = it },
        ),
    )
}
