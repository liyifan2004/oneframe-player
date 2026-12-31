/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.activity.ComponentActivity、androidx.compose.ui.test.junit4.createAndroidComposeRule、Compose foundation（background、Box、padding、width、rememberScrollState、verticalScroll）、runtime（CompositionLocalProvider）、ui（Modifier、platform.LocalDensity、semantics.SemanticsActions、semantics.SemanticsNode、semantics.getOrNull、text.TextLayoutResult、unit.dp）、Compose UI Test（hasClickAction、SemanticsNodeInteraction、onNodeWithContentDescription、onNodeWithTag、onNodeWithText、performTouchInput、down、up、center）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、MediaType）、data.MediaItemEntity、testing（DebugVariantComposeUiRule、KotlinSourceScanner、makeMediaItem）、ui.components.LocalThumbnailStore、ui.screenshots.NoThumbnailStore、ui.home（ContinueCardState、ContinueHeroCard、HERO_CARD_TAG、HERO_NEXT_ACTION_TAG、HERO_PRIMARY_ACTION_TAG、RecentRail）与 ui.theme.appDesignPalette
[OUTPUT]: 导出 Q5HomeRedesignTest（整卡点击播放与内部按钮独立触摸回归、Hero 整卡按压指示源码门禁、Hero 去装饰视觉源码门禁、最近播放标题与「查看全部」「清空」同基线与统一间距相对边界实测、最近播放入口紧凑与无实底源码门禁，5 个用例）
[POS]: test/ui/home 的 Q5 首页卡片与入口位置批次（G-15、G-16）Robolectric + Compose 行为与相对边界回归测试。锁定 Hero 整卡可点且内部按钮独立消费、按压指示覆盖整卡、最近播放两个入口与分组标题共用文字基线且内边距与间距统一。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.home

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.screenshots.NoThumbnailStore
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q5HomeRedesignTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }
    private val primaryItem: MediaItemEntity = makeMediaItem(
        id = 1L,
        folderId = 1L,
        title = "深潜第一集",
        fileName = "深潜第一集.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "第 1 季/深潜第一集.mp4",
        parentPath = "第 1 季",
        durationMs = 2_700_000L,
        positionMs = 754_000L,
        lastPlayedAt = 1_700_000_500_000L,
    )
    private val nextItem: MediaItemEntity = primaryItem.copy(
        id = 2L,
        title = "深潜第二集",
        fileName = "深潜第二集.mp4",
        relativePath = "第 1 季/深潜第二集.mp4",
        positionMs = 0L,
        lastPlayedAt = null,
    )
    private val card = ContinueCardState(
        primaryItem = primaryItem,
        nextItem = nextItem,
        isResume = true,
        lastPlayedItem = primaryItem,
    )

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private fun tap(node: SemanticsNodeInteraction) {
        node.performTouchInput { down(center) }
        composeRule.waitForIdle()
        node.performTouchInput { up() }
        composeRule.waitForIdle()
    }

    private fun textBaselinePx(node: SemanticsNode): Float {
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
        assertNotNull("文本节点缺少 GetTextLayoutResult：${node.config}", action)
        action!!.invoke(results)
        return node.boundsInRoot.top + results.first().firstBaseline
    }

    @Test
    fun hero_whole_card_and_inner_buttons_each_play_their_target_and_folder_action_stays_independent() {
        val played = mutableListOf<Long>()
        var folderOpens = 0
        var densityPx = 0f
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = lightAppearance) {
                    densityPx = LocalDensity.current.density
                    Box(
                        modifier = Modifier
                            .width(400.dp)
                            .verticalScroll(rememberScrollState())
                            .background(appDesignPalette.bg)
                            .padding(horizontal = 16.dp),
                    ) {
                        ContinueHeroCard(
                            card = card,
                            onPlayItem = { played += it },
                            onOpenDirectory = { folderOpens += 1 },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val density = densityPx
        assertTrue("渲染密度未捕获", density > 0f)
        val cardBounds = composeRule.onNodeWithTag(HERO_CARD_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals("整卡宽度应铺满内容盒 368dp", 368f * density, cardBounds.width, 1f)
        assertTrue("整卡高度不得低于 184dp 主卡最小高", cardBounds.height >= 184f * density - 1f)
        val primaryBounds = composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG).fetchSemanticsNode().boundsInRoot
        val nextBounds = composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG).fetchSemanticsNode().boundsInRoot
        assertTrue("主按钮位于整卡内", primaryBounds.left >= cardBounds.left && primaryBounds.right <= cardBounds.right)
        assertTrue("下一项按钮位于整卡内", nextBounds.left >= cardBounds.left && nextBounds.right <= cardBounds.right)

        tap(composeRule.onNodeWithTag(HERO_CARD_TAG))
        assertEquals("真实触摸整卡中心应播放主媒体", listOf(1L), played)
        played.clear()
        tap(composeRule.onNodeWithTag(HERO_PRIMARY_ACTION_TAG))
        assertEquals("真实触摸主按钮应只播放一次主媒体，不叠加整卡点击", listOf(1L), played)
        played.clear()
        tap(composeRule.onNodeWithTag(HERO_NEXT_ACTION_TAG))
        assertEquals("真实触摸下一项按钮应只播放一次下一项", listOf(2L), played)

        val folderLabel = composeRule.activity.getString(R.string.home_open_containing_folder_format, primaryItem.title)
        tap(composeRule.onNodeWithContentDescription(folderLabel))
        assertEquals("真实触摸打开所在文件夹按钮独立触发目录入口", 1, folderOpens)
        assertEquals("点击目录按钮不得触发播放", listOf(2L), played)
        val clickableNodes = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertEquals("整卡与三个独立操作共 4 个可点击语义节点", 4, clickableNodes.size)
    }

    @Test
    fun hero_full_card_press_indication_is_gated() {
        val hero = source("ui/home/HomeHeroCard.kt")
        val cardSlice = hero.substring(hero.indexOf("internal fun ContinueHeroCard("), hero.indexOf("@Composable\nprivate fun HeroPrimaryButton("))
        assertTrue("Hero 根节点使用整卡共享按压指示", cardSlice.contains("rememberAppFocusIndication("))
        assertTrue("按压指示圆角与整卡一致", cardSlice.contains("cornerRadius = AppRadii.card,"))
        assertTrue("按压覆盖层绘制在整卡 0..1 范围", cardSlice.contains("drawPressOverlay = true,"))
        assertTrue("整卡声明 Role.Button 语义", cardSlice.contains("role = Role.Button,"))
        assertTrue("整卡点击回调播放主媒体", cardSlice.contains("onClick = {") && cardSlice.contains("onPlayItem(primary.id)"))
        val rootClickPattern = Regex("""heroModifier\s*\.clip\(shape\)\s*\.testTag\(HERO_CARD_TAG\)[\s\S]{0,240}\.clickable\(""")
        assertTrue("整卡点击修饰符挂在带 HERO_CARD_TAG 的根 Box 上", rootClickPattern.containsMatchIn(cardSlice))
    }

    @Test
    fun hero_refined_visual_structure_removes_decoration() {
        val hero = source("ui/home/HomeHeroCard.kt")
        val cardSlice = hero.substring(hero.indexOf("internal fun ContinueHeroCard("), hero.indexOf("@Composable\nprivate fun HeroPrimaryButton("))
        assertTrue("主按钮保留主题 accent 实底", hero.contains("color = palette.accent"))
        assertTrue("主按钮保留 onAccent 文字", hero.contains("contentColor = palette.onAccent"))
        assertTrue("主按钮按压走共享 AppClickableSurface 覆盖层且不得整块变黑", !hero.contains("pressedColor") && !hero.contains("OverlayControlPressed") && hero.contains("AppClickableSurface("))
        assertTrue("次级按钮去掉 1dp 描边装饰", !hero.contains("BorderStroke") && !hero.contains("OverlayHairline"))
        assertTrue("次级按钮保持透明底", cardSlice.contains("color = AppTransparent"))
        assertTrue("次级按钮文字取次级遮罩文字色", cardSlice.contains("contentColor = MediaOverlayTokens.overlayText"))
        assertTrue("次级按钮按压走同一共享 AppClickableSurface 覆盖层", !cardSlice.contains("pressedColor") && cardSlice.contains("AppClickableSurface(") && cardSlice.contains("shape = secondaryButtonShape"))
        assertTrue("进度文案退为次级文字色", cardSlice.contains("text = watchedProgress") && cardSlice.contains("color = MediaOverlayTokens.overlayTextSoft"))
        assertTrue("标题保持主文字白色层级", cardSlice.contains("color = MediaOverlayTokens.OverlayTextPrimary"))
        assertTrue("Hero 内部没有新增衬底描边外框绘制", !hero.contains("drawRoundRect") && !hero.contains("Stroke(") && !hero.contains("border("))
    }

    @Test
    fun recent_header_actions_share_title_baseline_with_uniform_insets_and_trailing_edge() {
        var densityPx = 0f
        val thumbnailStore = NoThumbnailStore(ApplicationProvider.getApplicationContext())
        composeRule.setContent {
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                OneFrameTheme(appearance = lightAppearance) {
                    densityPx = LocalDensity.current.density
                    Box(
                        modifier = Modifier
                            .width(400.dp)
                            .background(appDesignPalette.bg)
                            .padding(horizontal = 16.dp),
                    ) {
                        RecentRail(
                            items = listOf(primaryItem, nextItem),
                            onPlayItem = {},
                            onHistoryClick = {},
                            onClearRequest = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue("渲染密度未捕获", densityPx > 0f)
        assertRecentHeaderGeometry(densityPx)
    }

    @Test
    fun recent_header_uses_baseline_aligned_compact_text_buttons_without_solid_fills() {
        val rails = source("ui/home/HomeRails.kt")
        assertTrue("最近播放标题经 baselineAlignedTrailing 与行尾操作共用基线", rails.contains("baselineAlignedTrailing = true"))
        assertTrue("入口经 Modifier.alignByBaseline() 参与基线对齐", rails.contains("Modifier.alignByBaseline()"))
        assertTrue("两个入口均使用 compact AppButton", rails.contains("AppButtonOptions(compact = true)"))
        assertTrue("查看全部保持 Ghost 可点按文字", rails.contains("variant = AppButtonVariant.Ghost"))
        assertTrue("清空保持 Neutral 中性文字按钮", rails.contains("variant = AppButtonVariant.Neutral"))
        val header = source("ui/components/SectionHeader.kt")
        assertTrue("SectionHeader 提供 baselineAlignedTrailing 开关", header.contains("baselineAlignedTrailing: Boolean = false"))
        assertTrue("trailing 槽以 RowScope 直接子项执行", header.contains("trailing: (@Composable RowScope.() -> Unit)? = null"))
        assertTrue("SectionHeader 以首行基线对齐标题与尾部操作", header.contains("verticalAlignment = Alignment.Top") && header.contains(".alignByBaseline()"))
        val button = source("ui/components/AppButtonLabelLayout.kt")
        assertTrue("AppButton 标签布局报告首尾基线", button.contains("FirstBaseline") && button.contains("LastBaseline") && button.contains("alignmentLines"))
        assertTrue("AppButton 提供 compact 选项与 12dp 横向内边距", source("ui/components/AppButton.kt").contains("val compact: Boolean = false") && source("ui/components/AppButton.kt").contains("Spacing.s12"))
    }

    private fun assertRecentHeaderGeometry(density: Float) {
        val titleNode = composeRule.onNodeWithText("最近播放", useUnmergedTree = true).fetchSemanticsNode()
        val viewAllLabel = composeRule.onNodeWithText("查看全部", useUnmergedTree = true).fetchSemanticsNode()
        val clearLabel = composeRule.onNodeWithText("清空", useUnmergedTree = true).fetchSemanticsNode()
        val viewAllButton = composeRule.onNodeWithText("查看全部").fetchSemanticsNode()
        val clearButton = composeRule.onNodeWithText("清空").fetchSemanticsNode()
        val titleBaseline = textBaselinePx(titleNode)
        val viewAllBaseline = textBaselinePx(viewAllLabel)
        val clearBaseline = textBaselinePx(clearLabel)
        assertTrue("「查看全部」与分组标题基线差 ≤1px", abs(titleBaseline - viewAllBaseline) <= 1f)
        assertTrue("「清空」与分组标题基线差 ≤1px", abs(titleBaseline - clearBaseline) <= 1f)
        assertTrue("两个入口文字基线差 ≤1px", abs(viewAllBaseline - clearBaseline) <= 1f)
        assertTrue("两个入口按钮盒相邻（间隙 ≤1px）", abs(viewAllButton.boundsInRoot.right - clearButton.boundsInRoot.left) <= 1f)
        assertTrue("「清空」按钮右缘对齐内容盒右缘 384dp", abs(clearButton.boundsInRoot.right - 384f * density) <= 1f)
        val inset = 12f * density
        assertTrue("「查看全部」左内边距 12dp", abs(viewAllLabel.boundsInRoot.left - viewAllButton.boundsInRoot.left - inset) <= 1f)
        assertTrue("「查看全部」右内边距 12dp", abs(viewAllButton.boundsInRoot.right - viewAllLabel.boundsInRoot.right - inset) <= 1f)
        assertTrue("「清空」左内边距 12dp", abs(clearLabel.boundsInRoot.left - clearButton.boundsInRoot.left - inset) <= 1f)
        assertTrue("「清空」右内边距 12dp", abs(clearButton.boundsInRoot.right - clearLabel.boundsInRoot.right - inset) <= 1f)
        assertTrue("两个入口文字可见间距 24dp", abs(clearLabel.boundsInRoot.left - viewAllLabel.boundsInRoot.right - 24f * density) <= 2f)
        assertTrue("两个入口按钮盒顶边与高度一致", abs(viewAllButton.boundsInRoot.top - clearButton.boundsInRoot.top) <= 1f && abs(viewAllButton.boundsInRoot.height - clearButton.boundsInRoot.height) <= 1f)
        assertEquals("两个入口按钮盒高度保持 48dp 触控基线", 48f * density, clearButton.boundsInRoot.height, 1f)
    }
}
