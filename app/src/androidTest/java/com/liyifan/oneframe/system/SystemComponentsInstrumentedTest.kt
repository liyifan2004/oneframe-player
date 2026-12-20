/*
[INPUT]: 依赖 JUnit 4、AndroidJUnit4、ApplicationProvider、InstrumentationRegistry、PackageManager、AppWidgetManager、Intent/Uri/ComponentName、android.content.pm.ServiceInfo、PlaybackService、PlaybackMediaButtonReceiver、ScreenRecordingService、PlaybackTileService、ContinueWatchingWidgetProvider、ShortcutActions、MainActivity 与 androidx.test.uiautomator（UiDevice、By、Until）
[OUTPUT]: 导出 SystemComponentsInstrumentedTest（静态快捷方式/深链/分享意图可解析到 MainActivity、MediaSession 播放服务与录屏服务清单声明及前台服务类型、挂件接收器非导出且忽略无令牌切换广播、UiAutomator 先唤醒屏幕、解除锁屏并收起通知栏再启动 oneframe 目录深链使 MainActivity 进入前台，失败时附带焦点窗口与 logcat 尾部取证，4 个系统集成交互仪器测试）
[POS]: androidTest/system 的系统清单与组件集成测试。验证 Manifest intent-filter、服务导出与前台类型、挂件广播信任边界，以及经系统启动器打开深链宿主的端到端行为；深链用例显式建立设备可交互前提（唤醒、解除锁屏、收起通知栏、关闭其他应用的无响应对话框），失败信息带屏幕与前台包名、焦点窗口、顶层 Activity 与 logcat 尾部取证。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.system

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.liyifan.oneframe.MainActivity
import com.liyifan.oneframe.playback.PlaybackMediaButtonReceiver
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.recording.ScreenRecordingService
import com.liyifan.oneframe.ui.navigation.ShortcutActions
import com.liyifan.oneframe.widget.ContinueWatchingWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemComponentsInstrumentedTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val packageName: String get() = context.packageName
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun static_shortcuts_deep_links_and_share_intents_resolve_to_main_activity() {
        val packageManager = context.packageManager
        val mainActivityName = MainActivity::class.java.name

        listOf(
            ShortcutActions.SEARCH,
            ShortcutActions.IMPORT,
            ShortcutActions.CONTINUE_WATCHING,
        ).forEach { action ->
            val resolved = packageManager.resolveActivity(
                Intent(action).setPackage(packageName),
                PackageManager.MATCH_DEFAULT_ONLY,
            )
            assertEquals(
                "快捷方式动作 $action 应解析到 MainActivity",
                mainActivityName,
                resolved?.activityInfo?.name,
            )
        }

        listOf(
            "oneframe://player/1",
            "oneframe://folder/7?path=Movies%2FSeason",
            "oneframe://player/external",
        ).forEach { raw ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(raw))
                .addCategory(Intent.CATEGORY_DEFAULT)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(packageName)
            val resolved = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            assertEquals(
                "深链 $raw 应解析到 MainActivity",
                mainActivityName,
                resolved?.activityInfo?.name,
            )
        }

        val shareIntent = Intent(Intent.ACTION_SEND)
            .setType("audio/*")
            .setPackage(packageName)
        val shareResolved = packageManager.resolveActivity(
            shareIntent,
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        assertEquals(mainActivityName, shareResolved?.activityInfo?.name)
    }

    @Test
    fun media_session_and_recording_services_declare_expected_components_and_types() {
        val packageManager = context.packageManager

        val mediaSessionResolved = packageManager.resolveService(
            Intent("androidx.media3.session.MediaSessionService").setPackage(packageName),
            0,
        )
        assertEquals(PlaybackService::class.java.name, mediaSessionResolved?.serviceInfo?.name)
        val playbackServiceInfo = packageManager.getServiceInfo(
            ComponentName(context, PlaybackService::class.java),
            0,
        )
        assertTrue("PlaybackService 需导出以接受可信 MediaSession 控制", playbackServiceInfo.exported)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertTrue(
                "PlaybackService 需声明 mediaPlayback 前台服务类型",
                playbackServiceInfo.foregroundServiceType and
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK != 0,
            )
        }

        val recordingServiceInfo = packageManager.getServiceInfo(
            ComponentName(context, ScreenRecordingService::class.java),
            0,
        )
        assertFalse("ScreenRecordingService 不应导出", recordingServiceInfo.exported)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val expectedRecordingTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            assertEquals(
                "ScreenRecordingService 仅声明 mediaProjection 前台服务类型",
                expectedRecordingTypes,
                recordingServiceInfo.foregroundServiceType and expectedRecordingTypes,
            )
            assertEquals(
                "ScreenRecordingService 不再声明 microphone 前台服务类型",
                0,
                recordingServiceInfo.foregroundServiceType and
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        }

        val mediaButtonReceiverInfo = packageManager.getReceiverInfo(
            ComponentName(context, PlaybackMediaButtonReceiver::class.java),
            0,
        )
        assertFalse("媒体按键接收器不应导出", mediaButtonReceiverInfo.exported)

        val tileServiceInfo = packageManager.getServiceInfo(
            ComponentName(context, PlaybackTileService::class.java),
            0,
        )
        assertTrue("快速设置磁贴服务需导出", tileServiceInfo.exported)
        assertEquals(Manifest.permission.BIND_QUICK_SETTINGS_TILE, tileServiceInfo.permission)
    }

    @Test
    fun widget_receiver_is_not_exported_and_ignores_untrusted_toggle_broadcast() {
        val packageManager = context.packageManager
        val widgetReceiver = ComponentName(context, ContinueWatchingWidgetProvider::class.java)
        val widgetInfo = packageManager.getReceiverInfo(widgetReceiver, PackageManager.GET_META_DATA)
        assertFalse("挂件接收器不应导出", widgetInfo.exported)
        val metaData = widgetInfo.metaData
        assertNotNull("挂件需声明 AppWidgetProviderInfo 元数据", metaData)
        assertTrue(
            "挂件需声明 android.appwidget.provider 元数据",
            metaData?.containsKey("android.appwidget.provider") == true,
        )

        context.sendBroadcast(
            Intent(ContinueWatchingWidgetProvider.ACTION_TOGGLE_PLAYBACK)
                .setComponent(widgetReceiver),
        )
        instrumentation.waitForIdleSync()
        assertFalse("无令牌挂件广播不应启动播放服务", PlaybackService.isRunning())

        ContinueWatchingWidgetProvider.updateAll(context)
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(widgetReceiver)
        instrumentation.waitForIdleSync()
        assertFalse("刷新挂件不应启动播放服务", PlaybackService.isRunning())
    }

    @Test
    fun folder_deep_link_launches_main_activity_into_foreground() {
        val device = UiDevice.getInstance(instrumentation)
        ensureInteractiveDevice(device)
        val launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("oneframe://folder/999999"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        instrumentation.targetContext.startActivity(launchIntent)
        val inForeground = device.wait(Until.hasObject(By.pkg(packageName)), 15_000L)
        assertTrue(
            "深链应启动应用并进入前台（screenOn=${device.isScreenOn}，currentPackage=${device.currentPackageName}）" +
                if (inForeground) "" else "\n${deviceStateDump(device)}",
            inForeground,
        )
        assertEquals(packageName, device.currentPackageName)
        device.pressBack()
        device.waitForIdle()
    }

    /** 失败取证：当前焦点窗口、锁屏状态、顶层 Activity 与 logcat 尾部（崩溃、ANR、与本应用相关的窗口日志）。 */
    private fun deviceStateDump(device: UiDevice): String {
        fun lines(command: String): List<String> = device.executeShellCommand(command).lineSequence().toList()
        fun List<String>.matching(vararg keys: String): List<String> = filter { line -> keys.any { key -> line.contains(key) } }.map { line -> line.take(300) }
        return buildString {
            appendLine("== focused window ==")
            lines("dumpsys window")
                .matching("mCurrentFocus", "mFocusedApp", "mDreamingLockscreen", "mShowingLockscreen")
                .takeLast(6).forEach(::appendLine)
            appendLine("== top activity ==")
            lines("dumpsys activity activities")
                .matching("topResumedActivity", "mResumedActivity")
                .take(4).forEach(::appendLine)
            appendLine("== events (anr / crash / process) ==")
            lines("logcat -d -b events -t 400")
                .matching("am_anr", "am_crash", "am_proc_died")
                .takeLast(20).forEach(::appendLine)
            appendLine("== crash buffer (tail) ==")
            lines("logcat -d -b crash -t 40").takeLast(20).forEach(::appendLine)
            appendLine("== main (oneframe / ANR / FATAL) ==")
            lines("logcat -d -t 1500")
                .matching("oneframe", "ANR", "FATAL", "AndroidRuntime", "not responding")
                .takeLast(40).forEach(::appendLine)
        }
    }

    /** 唤醒屏幕、解除锁屏并收起通知栏：息屏或通知栏持有窗口焦点时，启动的 Activity 不会显示在前台。 */
    private fun ensureInteractiveDevice(device: UiDevice) {
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        device.executeShellCommand("cmd statusbar collapse")
        dismissSystemAnrDialogs(device)
        device.waitForIdle()
    }

    /**
     * 模拟器桌面过载无响应时，系统弹出的「Application Not Responding」对话框（android 包）会持有窗口焦点，
     * 被测 Activity 虽在前台却拿不到焦点。结束无响应的那个应用即可关闭对话框；被测应用自身无响应时不处理。
     */
    private fun dismissSystemAnrDialogs(device: UiDevice) {
        repeat(MAX_ANR_DIALOG_DISMISSALS) {
            val anrPackage = currentAnrDialogPackage(device) ?: return
            device.executeShellCommand("am force-stop $anrPackage")
            device.waitForIdle()
        }
    }

    private fun currentAnrDialogPackage(device: UiDevice): String? = device.executeShellCommand("dumpsys window").lineSequence()
        .mapNotNull { line -> ANR_DIALOG_WINDOW_REGEX.find(line)?.groupValues?.get(1) }
        .firstOrNull { it != packageName }

    private companion object {
        const val MAX_ANR_DIALOG_DISMISSALS = 3
        val ANR_DIALOG_WINDOW_REGEX = Regex("""mCurrentFocus=Window\{.*Application Not Responding: ([A-Za-z0-9_.]+)\}""")
    }
}
