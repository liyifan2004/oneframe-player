/*
[INPUT]: 依赖 JUnit 4、data.MediaItemEntity、domain.MediaType 与主源码 ui.player.playerTitleText/playerPathText/externalMediaDirectory 纯规则
[OUTPUT]: 导出 PlayerTitleTextPolicyTest（文件名去扩展名、相对路径完整原值、根目录文件不重复显示文件名、无扩展名保留原名与外部媒体回退 URI 所在目录，4 个用例）
[POS]: test/ui/player 的播放页标题与副标题纯规则测试，锁定 C2 标题区大字取不含扩展名文件名、小字取完整相对路径且不重复文件名。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerTitleTextPolicyTest {
    private fun mediaItem(
        fileName: String,
        relativePath: String,
        title: String = "旧标题",
        uri: String = "content://sample/1",
    ): MediaItemEntity = MediaItemEntity(
        id = 1L,
        folderId = 1L,
        uri = uri,
        title = title,
        fileName = fileName,
        mediaType = MediaType.VIDEO,
        durationMs = 60_000L,
        sizeBytes = 1_024L,
        relativePath = relativePath,
        parentPath = "",
        addedAt = 0L,
    )

    @Test
    fun titleStripsExtensionFromFileNameAndPathKeepsFullRelativePath() {
        val item = mediaItem(fileName = "c.mp4", relativePath = "B/c.mp4")
        assertEquals("c", playerTitleText(item))
        assertEquals("B/c.mp4", playerPathText(item))
    }

    @Test
    fun rootLevelFileHidesDuplicatePathLine() {
        val item = mediaItem(fileName = "c.mp4", relativePath = "c.mp4")
        assertEquals("c", playerTitleText(item))
        assertEquals("", playerPathText(item))
    }

    @Test
    fun fileNameWithoutExtensionFallsBackToTitleWhenBlank() {
        assertEquals("readme", playerTitleText(mediaItem(fileName = "readme", relativePath = "dir/readme")))
        assertEquals("c", playerTitleText(mediaItem(fileName = "", relativePath = "", title = "c.mp4")))
    }

    @Test
    fun externalMediaFallsBackToUriDirectory() {
        assertEquals(
            "file:///storage/emulated/0/Movies",
            playerPathText(
                mediaItem(
                    fileName = "clip.mp4",
                    relativePath = "",
                    uri = "file:///storage/emulated/0/Movies/clip.mp4",
                ),
            ),
        )
        assertEquals(
            "https://example.com/video",
            playerPathText(mediaItem(fileName = "", relativePath = "", uri = "https://example.com/video/a.mp4?token=1")),
        )
        assertEquals("", externalMediaDirectory("https://example.com"))
        assertEquals("", externalMediaDirectory(""))
    }
}
