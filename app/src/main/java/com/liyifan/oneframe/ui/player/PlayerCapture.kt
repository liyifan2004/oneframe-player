/*
[INPUT]: 依赖 android.content.ContentValues/Context、android.graphics.Bitmap、android.os（Build、Environment、Handler、Looper）、android.provider.MediaStore、android.view（PixelCopy、SurfaceView）、androidx.annotation.RequiresApi、androidx.media3（UnstableApi、PlayerView）、R.string.player_capture_* 资源、kotlinx.coroutines（CancellationException、CoroutineScope、CoroutineStart、Dispatchers、isActive、launch、withContext）、java.io（File、IOException、OutputStream）、domain（CaptureImageFormat、MediaCapturePolicy）与 util.AppLog、util.withAppLocale
[OUTPUT]: 导出 CaptureResult（Success(message, shareUri)/Failure）、PlayerCapture.captureFrame 与纯规则 shouldPublishCapturedMediaStoreEntry(updatedRows)
[POS]: ui/player 的视频截图抓帧与落盘器。PlayerScreen 在用户点击「保存当前画面」时调用；主线程经 PixelCopy 从 PlayerView 的 SurfaceView 抓取当前帧（Bitmap 分配捕获 OutOfMemoryError 并返回友好失败），IO 线程按需等比缩放并立即回收原图、直接把 PNG 压缩流写入 MediaStore（API 29+）或 Pictures/OneFrame（API 26–28），不再经 ByteArrayOutputStream 复制整份编码结果；MediaStore 写入后经 resolver.update 置 IS_PENDING=0 并校验更新行数（shouldPublishCapturedMediaStoreEntry），更新失败时记录 AppLog、删除占位条目并返回失败，成功结果携带 shareUri 供播放页全局提示一键分享；后台保存失败文案经 appContext.withAppLocale() 按当前应用语言读取；不全局持有 PlayerView。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.CaptureImageFormat
import com.liyifan.oneframe.domain.MediaCapturePolicy
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** MediaStore 占位条目发布为可见是否成功：仅当 resolver.update 置 IS_PENDING=0 影响至少一行。 */
internal fun shouldPublishCapturedMediaStoreEntry(updatedRows: Int): Boolean = updatedRows > 0

internal sealed interface CaptureResult {
    data class Success(
        val message: String,
        val shareUri: Uri? = null,
    ) : CaptureResult

    data class Failure(val message: String) : CaptureResult
}

@androidx.annotation.OptIn(UnstableApi::class)
internal object PlayerCapture {
    private const val TAG = "PlayerCapture"
    private const val PNG_QUALITY: Int = 100

    @androidx.annotation.OptIn(UnstableApi::class)
    fun captureFrame(
        context: Context,
        playerView: PlayerView?,
        title: String,
        scope: CoroutineScope,
        onResult: (CaptureResult) -> Unit,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post {
                captureFrame(context, playerView, title, scope, onResult)
            }
            return
        }
        val surfaceView = runCatching {
            playerView?.videoSurfaceView as? SurfaceView
        }.getOrNull()
        if (surfaceView == null) {
            onResult(CaptureResult.Failure(context.getString(R.string.player_capture_unavailable)))
            return
        }
        val width = surfaceView.width
        val height = surfaceView.height
        if (MediaCapturePolicy.fitDimensions(width, height) == null) {
            onResult(CaptureResult.Failure(context.getString(R.string.player_capture_unavailable)))
            return
        }
        val appContext = context.applicationContext ?: context
        val mainHandler = Handler(Looper.getMainLooper())
        scope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                try {
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                } catch (outOfMemory: OutOfMemoryError) {
                    AppLog.failure(TAG, "分配截图 Bitmap", outOfMemory, "size=${width}x$height")
                    null
                } catch (error: Throwable) {
                    AppLog.failure(TAG, "分配截图 Bitmap", error, "size=${width}x$height")
                    null
                }
            }
            if (bitmap == null) {
                onResult(CaptureResult.Failure(context.getString(R.string.player_capture_failed)))
                return@launch
            }
            if (!scope.isActive) {
                if (!bitmap.isRecycled) bitmap.recycle()
                return@launch
            }
            // PixelCopy 回调在主线程 Handler 上；Bitmap 分配已下沉到后台线程，压缩经 IO 协程执行。
            val request = runCatching {
                PixelCopy.request(
                    surfaceView,
                    bitmap,
                    { copyResult ->
                        if (copyResult != PixelCopy.SUCCESS) {
                            if (!bitmap.isRecycled) bitmap.recycle()
                            onResult(CaptureResult.Failure(context.getString(R.string.player_capture_failed)))
                        } else {
                            persistCapturedBitmap(
                                appContext = appContext,
                                bitmap = bitmap,
                                title = title,
                                scope = scope,
                                onResult = onResult,
                            )
                        }
                    },
                    mainHandler,
                )
            }
            if (request.isFailure) {
                if (!bitmap.isRecycled) bitmap.recycle()
                onResult(CaptureResult.Failure(context.getString(R.string.player_capture_failed)))
            }
        }
    }

    private fun persistCapturedBitmap(
        appContext: Context,
        bitmap: Bitmap,
        title: String,
        scope: CoroutineScope,
        onResult: (CaptureResult) -> Unit,
    ) {
        if (!scope.isActive) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val result = withContext(Dispatchers.IO) {
                    saveCapturedBitmap(appContext, bitmap, title)
                }
                onResult(result)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                AppLog.failure(TAG, "保存截图", error)
                onResult(
                    CaptureResult.Failure(
                        appContext.withAppLocale().getString(R.string.player_capture_failed),
                    ),
                )
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    private fun saveCapturedBitmap(
        context: Context,
        sourceBitmap: Bitmap,
        title: String,
    ): CaptureResult {
        val fit = MediaCapturePolicy.fitDimensions(sourceBitmap.width, sourceBitmap.height)
            ?: return CaptureResult.Failure(
                context.getString(R.string.player_capture_unavailable),
            )
        val scaledBitmap = if (fit.width == sourceBitmap.width && fit.height == sourceBitmap.height) {
            sourceBitmap
        } else {
            val scaled = try {
                Bitmap.createScaledBitmap(sourceBitmap, fit.width, fit.height, true)
            } catch (outOfMemory: OutOfMemoryError) {
                AppLog.failure(TAG, "缩放截图", outOfMemory, "target=${fit.width}x${fit.height}")
                return CaptureResult.Failure(context.getString(R.string.player_capture_failed))
            }
            if (scaled !== sourceBitmap && !sourceBitmap.isRecycled) {
                // 缩放完成后立即释放全尺寸原图，降低压缩阶段峰值内存。
                sourceBitmap.recycle()
            }
            scaled
        }
        return try {
            val format = CaptureImageFormat.PNG
            val fileName = MediaCapturePolicy.buildFileName(
                title = title,
                timestampMs = System.currentTimeMillis(),
                format = format,
            )
            val writer: (OutputStream) -> Boolean = { stream ->
                scaledBitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, stream)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveToMediaStore(context, fileName, format, writer)
            } else {
                saveToAppStorage(context, fileName, writer)
            }
        } catch (error: Throwable) {
            AppLog.failure(TAG, "压缩或写入截图", error)
            CaptureResult.Failure(context.getString(R.string.player_capture_failed))
        } finally {
            if (scaledBitmap !== sourceBitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(
        context: Context,
        fileName: String,
        format: CaptureImageFormat,
        writePng: (OutputStream) -> Boolean,
    ): CaptureResult {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, MediaCapturePolicy.RELATIVE_PATH)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return CaptureResult.Failure(context.getString(R.string.player_capture_failed))
        return try {
            val outputStream = resolver.openOutputStream(uri)
                ?: throw IOException("无法打开截图输出流")
            val compressed = outputStream.use { stream -> writePng(stream) }
            if (!compressed) {
                runCatching { resolver.delete(uri, null, null) }
                return CaptureResult.Failure(context.getString(R.string.player_capture_failed))
            }
            val completed = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            val updatedRows = resolver.update(uri, completed, null, null)
            if (!shouldPublishCapturedMediaStoreEntry(updatedRows)) {
                AppLog.w(TAG, "发布 MediaStore 截图失败 uri=$uri updatedRows=$updatedRows")
                val deletedRows = runCatching { resolver.delete(uri, null, null) }.getOrNull()
                if (deletedRows == null || deletedRows <= 0) {
                    AppLog.w(TAG, "清理未发布截图占位失败 uri=$uri deletedRows=$deletedRows")
                }
                return CaptureResult.Failure(context.getString(R.string.player_capture_failed))
            }
            CaptureResult.Success(
                message = context.getString(R.string.player_capture_saved),
                shareUri = uri,
            )
        } catch (error: Exception) {
            AppLog.failure(TAG, "保存截图", error)
            runCatching { resolver.delete(uri, null, null) }
            CaptureResult.Failure(context.getString(R.string.player_capture_failed))
        }
    }

    private fun saveToAppStorage(
        context: Context,
        fileName: String,
        writePng: (OutputStream) -> Boolean,
    ): CaptureResult {
        val picturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: return CaptureResult.Failure(context.getString(R.string.player_capture_failed))
        val targetDir = File(picturesDir, MediaCapturePolicy.DIRECTORY_NAME)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return CaptureResult.Failure(context.getString(R.string.player_capture_failed))
        }
        val targetFile = File(targetDir, fileName)
        return try {
            val compressed = targetFile.outputStream().use { stream -> writePng(stream) }
            if (compressed) {
                CaptureResult.Success(context.getString(R.string.player_capture_saved_app_storage))
            } else {
                runCatching { targetFile.delete() }
                CaptureResult.Failure(context.getString(R.string.player_capture_failed))
            }
        } catch (error: Exception) {
            AppLog.failure(TAG, "保存截图", error)
            runCatching { targetFile.delete() }
            CaptureResult.Failure(context.getString(R.string.player_capture_failed))
        }
    }
}
