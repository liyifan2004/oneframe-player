/*
[INPUT]: 依赖 android.content.Context、android.os.Build、MediaMetadataRetriever、R.string/R.plurals 缓存错误资源、util.AppLog、util.withAppLocale、kotlinx.coroutines（含 CancellationException）与 domain.MediaType；依赖同包 ThumbnailDecodePolicy、ThumbnailCachePolicy、ThumbnailFramePolicy 与 FrameCache（FrameMemoryCache、FrameDiskCache、MediaFrameExtractor）
[OUTPUT]: 导出 ThumbnailStore（视频帧/音频内嵌封面提取、内存 LRU 与磁盘 JPEG 缓存、按 URI 清理缓存、缓存统计 cacheUsage 与全量清理 clearCache）及 ThumbnailCacheUsage、ThumbnailCacheClearResult 数据类
[POS]: data 层的媒体缩略图读取器，基于 FrameCache 共享内核。构造期不执行磁盘操作，thumbnails 目录在首次加载并写入缓存时于 IO 线程按需创建；UI 通过 LocalThumbnailStore 共享单例；类与 peek/load 开放供截图测试用无 IO 的桩替换；只读 ContentResolver URI，不改动原媒体文件；提取并发限制为 2；同 URI 加载互斥使用固定 64 段 Mutex 条带（按 uri.hashCode 映射，无按 URI 增长的内存表）；内存 LRU 由 FrameMemoryCache 承载 16MB 字节预算，磁盘文件名由 FrameDiskCache 以 SHA-1 生成，缩略图策略保留目标尺寸 480、JPEG 质量 82 与 128MB 上限；视频取帧经 ThumbnailFramePolicy.candidateTimesUs 按顺序尝试 1 秒处与按时长比例的候选时间点，采样 12×12 网格亮度经 ThumbnailFramePolicy.isBlankFrame 跳过黑场与纯色空帧，全部候选均为空帧时返回 null 由界面改用生成封面；磁盘缓存文件名在 URI 后追加 #v2 版本后缀；依赖 MediaFrameExtractor 统一 retriever 创建/释放、API 27+ getScaledFrameAtTime 抽帧（按 ThumbnailDecodePolicy.fallbackFrameBounds 逐档降半重试）、API 26 回退全尺寸抽帧后缩放、内嵌封面与磁盘 JPEG 采样解码及缩放；提取、解码、缩放 OOM 经共享内核记录 AppLog 后返回 null 占位不崩溃；媒体条目移除后经 remove 按 URI 驱逐内存与磁盘缓存；每次写入磁盘缓存后经 ThumbnailCachePolicy.filesToEvict 把 thumbnails 目录压回 128MB 上限（按最旧修改时间淘汰至 85%）；cacheUsage 统计 thumbnails 目录下 JPEG 缓存文件大小与数量（异常记录 AppLog 并返回 0），clearCache 清空内存 LRU 与磁盘 JPEG 文件但保留目录本身（失败明细经当前应用语言资源读取），并用清除代数保证清理期间在途提取完成后不写回旧缓存。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

data class ThumbnailCacheUsage(
    val bytes: Long,
    val fileCount: Int,
)

data class ThumbnailCacheClearResult(
    val clearedBytes: Long,
    val clearedFiles: Int,
    val errorMessage: String? = null,
) {
    val isSuccess: Boolean get() = errorMessage == null
}

open class ThumbnailStore(context: Context) {
    private val appContext: Context = context.applicationContext
    private val thumbnailDirectory: File by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        File(appContext.cacheDir, "thumbnails")
    }
    private val extractSemaphore = Semaphore(permits = 2)
    private val loadLocks = Array(LOAD_LOCK_STRIPES) { Mutex() }
    private val cacheMutationLock = Mutex()
    private val trimLock = Mutex()

    @Volatile
    private var cacheGeneration = 0L

    private val memoryCache = FrameMemoryCache<String>(
        maxSizeBytes = MEMORY_CACHE_BYTES,
        sizeOf = { _, value -> value.byteCount },
    )

    /** 同步读取内存缓存，用于首帧立即显示已加载过的缩略图。 */
    open fun peek(uri: String): Bitmap? = memoryCache.get(uri)

    open suspend fun load(uri: String, mediaType: MediaType): Bitmap? {
        memoryCache.get(uri)?.let { return it }
        return withContext(Dispatchers.IO) {
            memoryCache.get(uri)?.let { return@withContext it }
            val keyMutex = loadLockFor(uri)
            keyMutex.withLock {
                memoryCache.get(uri)?.let { return@withLock it }
                val generation = cacheMutationLock.withLock { cacheGeneration }
                val cacheFile = File(thumbnailDirectory, cacheFileName(uri + THUMBNAIL_CACHE_KEY_VERSION))
                val fromDisk = if (cacheFile.exists()) decodeDiskThumbnail(cacheFile, uri) else null
                if (fromDisk != null) {
                    cacheMutationLock.withLock {
                        if (cacheGeneration == generation) {
                            memoryCache.put(uri, fromDisk)
                        }
                    }
                    return@withLock fromDisk
                }
                extractSemaphore.withPermit {
                    val extracted = try {
                        extractBitmap(uri, mediaType)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: OutOfMemoryError) {
                        AppLog.w(TAG, "提取缩略图内存不足，已降级跳过 uri=$uri type=$mediaType", error)
                        null
                    } catch (error: Exception) {
                        AppLog.w(TAG, "提取缩略图失败 uri=$uri type=$mediaType", error)
                        null
                    }
                    if (extracted == null) return@withPermit null
                    cacheMutationLock.withLock {
                        if (cacheGeneration == generation) {
                            try {
                                thumbnailDirectory.mkdirs()
                                FrameDiskCache.writeJpeg(
                                    file = cacheFile,
                                    bitmap = extracted,
                                    quality = JPEG_QUALITY,
                                    atomic = false,
                                    onFailure = { error ->
                                        AppLog.w(TAG, "写入缩略图缓存失败 uri=$uri", error)
                                    },
                                )
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                AppLog.w(TAG, "写入缩略图缓存失败 uri=$uri", error)
                            }
                            memoryCache.put(uri, extracted)
                        }
                    }
                    trimDiskCacheIfNeeded()
                    extracted
                }
            }
        }
    }

    /** 按 URI 驱逐内存与磁盘缩略图缓存；不触碰原始媒体文件，空列表直接返回。 */
    suspend fun remove(uris: Collection<String>) {
        val uniqueUris = uris.filter { it.isNotBlank() }.distinct()
        if (uniqueUris.isEmpty()) return
        withContext(Dispatchers.IO) {
            for (uri in uniqueUris) {
                memoryCache.remove(uri)
                FrameDiskCache.deleteFile(
                    file = File(thumbnailDirectory, cacheFileName(uri)),
                    onError = { error -> AppLog.w(TAG, "删除缩略图磁盘缓存失败 uri=$uri", error) },
                )
            }
        }
    }

    /** 统计磁盘缩略图缓存大小与文件数；目录不存在或统计异常时返回 0。 */
    suspend fun cacheUsage(): ThumbnailCacheUsage = withContext(Dispatchers.IO) {
        try {
            val usage = FrameDiskCache.usage(
                root = thumbnailDirectory,
                recursive = false,
                accept = { file -> file.isFile && file.name.endsWith(CACHE_FILE_SUFFIX) },
                onError = { error -> AppLog.w(TAG, "统计缩略图缓存失败", error) },
            )
            ThumbnailCacheUsage(bytes = usage.bytes, fileCount = usage.fileCount)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "统计缩略图缓存失败", error)
            ThumbnailCacheUsage(bytes = 0L, fileCount = 0)
        }
    }

    /** 清空内存 LRU 与磁盘 JPEG 缓存文件，保留 thumbnails 目录本身，不触碰原始媒体文件与播放进度。 */
    suspend fun clearCache(): ThumbnailCacheClearResult = withContext(Dispatchers.IO) {
        try {
            cacheMutationLock.withLock {
                cacheGeneration++
                memoryCache.evictAll()
                val result = FrameDiskCache.clearFlat(
                    root = thumbnailDirectory,
                    accept = { file -> file.name.endsWith(CACHE_FILE_SUFFIX) },
                )
                when {
                    result.unreadableDirectory -> ThumbnailCacheClearResult(
                        0L,
                        0,
                        appContext.withAppLocale().getString(
                            R.string.settings_cache_error_unreadable_dir,
                        ),
                    )
                    result.failed -> ThumbnailCacheClearResult(
                        result.clearedBytes,
                        result.clearedFiles,
                        appContext.withAppLocale().resources.getQuantityString(
                            R.plurals.settings_cache_error_delete_partial_format,
                            result.failedFiles,
                            result.failedFiles,
                        ),
                    )
                    else -> ThumbnailCacheClearResult(result.clearedBytes, result.clearedFiles)
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.e(TAG, "清理缩略图缓存失败", error)
            ThumbnailCacheClearResult(
                0L,
                0,
                appContext.withAppLocale().getString(R.string.settings_cache_error_clear_failed),
            )
        }
    }

    private fun loadLockFor(uri: String): Mutex = loadLocks[(uri.hashCode() and Int.MAX_VALUE) % LOAD_LOCK_STRIPES]

    private suspend fun trimDiskCacheIfNeeded() {
        trimLock.withLock {
            try {
                cacheMutationLock.withLock {
                    FrameDiskCache.trimSelected(
                        root = thumbnailDirectory,
                        recursive = false,
                        accept = { file -> file.isFile && file.name.endsWith(CACHE_FILE_SUFFIX) },
                        pruneEmptyDirs = false,
                        onDeleteFailure = { file, error ->
                            if (error == null) {
                                AppLog.w(TAG, "删除淘汰缩略图缓存失败 name=${file.name}")
                            } else {
                                AppLog.w(TAG, "删除淘汰缩略图缓存异常 name=${file.name}", error)
                            }
                        },
                        onError = { error -> AppLog.w(TAG, "裁剪缩略图磁盘缓存失败", error) },
                        select = { files ->
                            val entries = files.map { file ->
                                ThumbnailCacheFile(
                                    name = file.name,
                                    sizeBytes = file.length(),
                                    lastModifiedMs = file.lastModified(),
                                )
                            }
                            val evictedNames = ThumbnailCachePolicy.filesToEvict(entries).toSet()
                            files.filter { file -> file.name in evictedNames }
                        },
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "裁剪缩略图磁盘缓存失败", error)
            }
        }
    }

    private fun extractBitmap(uri: String, mediaType: MediaType): Bitmap? = MediaFrameExtractor.extractWithRetriever(
        context = appContext,
        uri = Uri.parse(uri),
        onOutOfMemory = { error ->
            AppLog.w(TAG, "提取缩略图内存不足 uri=$uri type=$mediaType", error)
        },
        onError = { error ->
            AppLog.w(TAG, "提取缩略图失败 uri=$uri type=$mediaType", error)
        },
        onReleaseError = { error ->
            AppLog.w(TAG, "释放 MediaMetadataRetriever 失败 uri=$uri", error)
        },
    ) { retriever ->
        if (mediaType == MediaType.VIDEO) {
            extractVideoFrame(retriever, uri)
        } else {
            extractEmbeddedPicture(retriever, uri)
        }
    }

    private fun extractVideoFrame(retriever: MediaMetadataRetriever, uri: String): Bitmap? {
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        ThumbnailFramePolicy.candidateTimesUs(durationMs).forEach { timeUs ->
            val frame = extractVideoFrameAt(retriever, uri, timeUs) ?: return@forEach
            if (!ThumbnailFramePolicy.isBlankFrame(lumaSamples(frame))) return frame
        }
        // 全部候选帧都是黑场或纯色：放弃缩略图，由界面改用生成封面。
        return null
    }

    /** 在画面上取固定网格采样点的亮度，用于黑场判定。 */
    private fun lumaSamples(bitmap: Bitmap): IntArray {
        val steps = LUMA_SAMPLE_STEPS_PER_AXIS
        val samples = IntArray(steps * steps)
        var index = 0
        for (row in 0 until steps) {
            for (column in 0 until steps) {
                val x = (((column + LUMA_SAMPLE_CENTER_OFFSET) / steps) * bitmap.width).toInt()
                    .coerceIn(0, bitmap.width - 1)
                val y = (((row + LUMA_SAMPLE_CENTER_OFFSET) / steps) * bitmap.height).toInt()
                    .coerceIn(0, bitmap.height - 1)
                val pixel = bitmap.getPixel(x, y)
                samples[index++] = (
                    Color.red(pixel) * LUMA_WEIGHT_RED +
                        Color.green(pixel) * LUMA_WEIGHT_GREEN +
                        Color.blue(pixel) * LUMA_WEIGHT_BLUE
                    ) / LUMA_WEIGHT_DIVISOR
            }
        }
        return samples
    }

    private fun extractVideoFrameAt(retriever: MediaMetadataRetriever, uri: String, timeUs: Long): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return MediaFrameExtractor.extractScaledVideoFrame(
                retriever = retriever,
                timeUs = timeUs,
                option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                initialBounds = scaledFrameBounds(retriever),
                fallbackBounds = { target -> ThumbnailDecodePolicy.fallbackFrameBounds(target) },
                onOutOfMemory = { error, target ->
                    AppLog.w(TAG, "缩放抽帧内存不足，降低尺寸重试 uri=$uri width=${target.width}", error)
                },
                onError = { error -> AppLog.w(TAG, "提取缩略图失败 uri=$uri", error) },
            )
        }
        val raw = MediaFrameExtractor.extractFrame(
            retriever = retriever,
            timeUs = timeUs,
            option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            fallback = MediaFrameExtractor.FallbackKind.FIRST_FRAME,
            onOutOfMemory = { error -> AppLog.w(TAG, "提取缩略图内存不足 uri=$uri", error) },
            onError = { error -> AppLog.w(TAG, "提取缩略图失败 uri=$uri", error) },
        ) ?: return null
        return scaleToTarget(raw, uri)
    }

    private fun scaledFrameBounds(retriever: MediaMetadataRetriever): ThumbnailSize {
        val sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull() ?: 0
        val rotated = rotation == 90 || rotation == 270
        val displayWidth = if (rotated) sourceHeight else sourceWidth
        val displayHeight = if (rotated) sourceWidth else sourceHeight
        return ThumbnailDecodePolicy.frameBounds(displayWidth, displayHeight)
    }

    private fun extractEmbeddedPicture(retriever: MediaMetadataRetriever, uri: String): Bitmap? {
        val bytes = retriever.embeddedPicture ?: return null
        val decoded = MediaFrameExtractor.decodeEmbeddedPicture(
            bytes = bytes,
            sampleSizeForWidth = { width -> ThumbnailDecodePolicy.sampleSizeForWidth(width) },
            onOutOfMemory = { error -> AppLog.w(TAG, "解码内嵌封面内存不足 uri=$uri", error) },
            onError = { error -> AppLog.w(TAG, "解码内嵌封面失败 uri=$uri", error) },
        ) ?: return null
        return scaleToTarget(decoded, uri)
    }

    private fun scaleToTarget(bitmap: Bitmap, uri: String): Bitmap? {
        val target = ThumbnailDecodePolicy.scaledSize(bitmap.width, bitmap.height) ?: return bitmap
        return MediaFrameExtractor.scaleBitmap(
            bitmap = bitmap,
            targetWidth = target.width,
            targetHeight = target.height,
            onOutOfMemory = { error, failedBitmap ->
                AppLog.w(
                    TAG,
                    "缩放缩略图内存不足 uri=$uri width=${failedBitmap.width} height=${failedBitmap.height}",
                    error,
                )
            },
            recycleOnFailure = true,
        )
    }

    private fun decodeDiskThumbnail(file: File, uri: String): Bitmap? = MediaFrameExtractor.decodeSampledFile(
        file = file,
        sampleSizeForWidth = { width -> ThumbnailDecodePolicy.sampleSizeForWidth(width) },
        onOutOfMemory = { error -> AppLog.w(TAG, "解码磁盘缩略图内存不足 uri=$uri", error) },
        onError = { error -> AppLog.w(TAG, "解码磁盘缩略图失败 uri=$uri", error) },
    )

    private fun cacheFileName(uri: String): String = FrameDiskCache.sha1FileName(uri, CACHE_FILE_SUFFIX)

    private companion object {
        const val TAG = "ThumbnailStore"
        const val LOAD_LOCK_STRIPES = 64
        const val MEMORY_CACHE_BYTES = 16 * 1024 * 1024
        const val THUMBNAIL_CACHE_KEY_VERSION = "#v2"
        const val LUMA_SAMPLE_STEPS_PER_AXIS = 12
        const val LUMA_SAMPLE_CENTER_OFFSET = 0.5
        const val LUMA_WEIGHT_RED = 299
        const val LUMA_WEIGHT_GREEN = 587
        const val LUMA_WEIGHT_BLUE = 114
        const val LUMA_WEIGHT_DIVISOR = 1000
        const val CACHE_FILE_SUFFIX = ".jpg"
        const val JPEG_QUALITY = 82
    }
}
