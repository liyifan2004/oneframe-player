/*
[INPUT]: 依赖 android.content.Context、android.graphics.Bitmap、data.ThumbnailStore 与 domain.MediaType
[OUTPUT]: 导出 internal NoThumbnailStore（ThumbnailStore 的无 IO 桩：peek 与 load 立即返回 null）
[POS]: test/ui/screenshots 的截图确定性支撑。真实 ThumbnailStore 的 load 在 Dispatchers.IO 上执行，Compose 测试时钟等不到它，会让同一屏时而截到加载占位、时而截到生成封面；本桩让 golden 恒定截到生成封面
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.content.Context
import android.graphics.Bitmap
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.MediaType

/**
 * 截图用缩略图桩：peek 与 load 立即返回 null，不触碰磁盘与 IO 调度。
 * 真实 ThumbnailStore 的 load 在 Dispatchers.IO 上执行，Compose 测试时钟等不到它，
 * 会让同一屏时而截到加载占位、时而截到生成封面，golden 不确定。
 */
internal class NoThumbnailStore(context: Context) : ThumbnailStore(context) {
    override fun peek(uri: String): Bitmap? = null

    override suspend fun load(uri: String, mediaType: MediaType): Bitmap? = null
}
