/*
[INPUT]: 依赖 androidx.compose.ui.graphics（Color、SolidColor、StrokeCap、StrokeJoin）、androidx.compose.ui.graphics.vector（ImageVector、PathParser）与 androidx.compose.ui.unit.dp
[OUTPUT]: 导出 AppIcons（74 个 Lucide ISC 图标 ImageVector：导航、媒体控制、列表操作、状态与工具图标；含新增 Library、MicVocal、RotateCcw、Download、Hand、Palette、GripVertical，已删除 Delete 与 MicOff）
[POS]: ui/theme 的界面图标唯一来源。路径以 lucide-static v0.468.0 的 24×24 SVG 路径为基准（Library、MicVocal、RotateCcw、Download 于 2026-12-19、Hand 与 Palette 于 2026-12-20、GripVertical 于 2026-12-22 从 lucide-static@0.468.0 官方 SVG 取得；几何规约：24dp 视口、1.5dp 描边、Round 线帽与圆角连接；ArrowBack/ArrowForward 扩展至 18 单位光学占位、MoreVert 三个 4dp 实心圆点与其他顶栏图标保持 24dp 光学网格一致；描边宽度统一取自同文件顶层 internal 常量 APP_ICON_STROKE_WIDTH；Star 为实心变体），少量图标为按同一规约手写的等价路径；属性名按界面语义以 UpperCamelCase 命名，部分沿用既有 Material 风格语义名（如 ArrowBack、PlayArrow、MoreVert），已发布名称固定不变，新增图标不得单独换风格。res/drawable 下的系统表面图标（ic_notification_oneframe、ic_tile_*、ic_widget_*）共用同一 24dp/1.5dp 圆角描边几何并由各自表面着色；界面通过 AppIcons.X 引用并接受主题 tint 着色。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** 全部 Lucide 描边图标的唯一描边宽度（24dp 视口对应 1.5dp）。 */
internal const val APP_ICON_STROKE_WIDTH: Float = 1.5f

object AppIcons {
    val Add: ImageVector by lazy { lucide("Add", listOf("M5 12h14", "M12 5v14"), filled = false) }
    val ArrowBack: ImageVector by lazy {
        lucide("ArrowBack", listOf("m12 21-9-9 9-9", "M21 12H3"), filled = false, autoMirror = true)
    }
    val ArrowForward: ImageVector by lazy {
        lucide("ArrowForward", listOf("M3 12h18", "m12 3 9 9-9 9"), filled = false, autoMirror = true)
    }
    val AspectRatio: ImageVector by lazy { lucide("AspectRatio", listOf("M8,2 H16 A2,2 0 0 1 18,4 V20 A2,2 0 0 1 16,22 H8 A2,2 0 0 1 6,20 V4 A2,2 0 0 1 8,2 Z", "M4,6 H20 A2,2 0 0 1 22,8 V16 A2,2 0 0 1 20,18 H4 A2,2 0 0 1 2,16 V8 A2,2 0 0 1 4,6 Z"), filled = false) }
    val Check: ImageVector by lazy { lucide("Check", listOf("M20 6 9 17l-5-5"), filled = false) }
    val CheckBox: ImageVector by lazy { lucide("CheckBox", listOf("M5,3 H19 A2,2 0 0 1 21,5 V19 A2,2 0 0 1 19,21 H5 A2,2 0 0 1 3,19 V5 A2,2 0 0 1 5,3 Z", "m9 12 2 2 4-4"), filled = false) }
    val CheckBoxOutlineBlank: ImageVector by lazy { lucide("CheckBoxOutlineBlank", listOf("M5,3 H19 A2,2 0 0 1 21,5 V19 A2,2 0 0 1 19,21 H5 A2,2 0 0 1 3,19 V5 A2,2 0 0 1 5,3 Z"), filled = false) }
    val ChevronRight: ImageVector by lazy { lucide("ChevronRight", listOf("m9 18 6-6-6-6"), filled = false) }
    val Close: ImageVector by lazy { lucide("Close", listOf("M18 6 6 18", "m6 6 12 12"), filled = false) }
    val DeleteOutline: ImageVector by lazy { lucide("DeleteOutline", listOf("M3 6h18", "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6", "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"), filled = false) }
    val Download: ImageVector by lazy { lucide("Download", listOf("M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10 L12 15 L17 10", "M12 3v12"), filled = false) }
    val Edit: ImageVector by lazy { lucide("Edit", listOf("M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z", "m15 5 4 4"), filled = false) }
    val ErrorOutline: ImageVector by lazy { lucide("ErrorOutline", listOf("M2,12 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0 Z", "M12,8 L12,12", "M12,16 L12.01,16"), filled = false) }
    val FastForward: ImageVector by lazy { lucide("FastForward", listOf("M13,19 L22,12 L13,5 L13,19 Z", "M2,19 L11,12 L2,5 L2,19 Z"), filled = false) }
    val FastRewind: ImageVector by lazy { lucide("FastRewind", listOf("M11,19 L2,12 L11,5 L11,19 Z", "M22,19 L13,12 L22,5 L22,19 Z"), filled = false) }
    val FileDownload: ImageVector by lazy { lucide("FileDownload", listOf("M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z", "M14 2v4a2 2 0 0 0 2 2h4", "M12 18v-6", "m9 15 3 3 3-3"), filled = false) }
    val FileUpload: ImageVector by lazy { lucide("FileUpload", listOf("M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z", "M14 2v4a2 2 0 0 0 2 2h4", "M12 12v6", "m15 15-3-3-3 3"), filled = false) }
    val FilterList: ImageVector by lazy { lucide("FilterList", listOf("M3 6h18", "M7 12h10", "M10 18h4"), filled = false) }
    val FolderOpen: ImageVector by lazy { lucide("FolderOpen", listOf("m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2"), filled = false) }
    val GridView: ImageVector by lazy { lucide("GridView", listOf("M4,3 H9 A1,1 0 0 1 10,4 V9 A1,1 0 0 1 9,10 H4 A1,1 0 0 1 3,9 V4 A1,1 0 0 1 4,3 Z", "M15,3 H20 A1,1 0 0 1 21,4 V9 A1,1 0 0 1 20,10 H15 A1,1 0 0 1 14,9 V4 A1,1 0 0 1 15,3 Z", "M15,14 H20 A1,1 0 0 1 21,15 V20 A1,1 0 0 1 20,21 H15 A1,1 0 0 1 14,20 V15 A1,1 0 0 1 15,14 Z", "M4,14 H9 A1,1 0 0 1 10,15 V20 A1,1 0 0 1 9,21 H4 A1,1 0 0 1 3,20 V15 A1,1 0 0 1 4,14 Z"), filled = false) }
    val GripVertical: ImageVector by lazy { lucide("GripVertical", listOf("M8,12 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0 Z", "M8,5 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0 Z", "M8,19 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0 Z", "M14,12 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0 Z", "M14,5 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0 Z", "M14,19 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0 Z"), filled = false) }
    val Hand: ImageVector by lazy {
        lucide(
            "Hand",
            listOf(
                "M18 11V6a2 2 0 0 0-2-2a2 2 0 0 0-2 2",
                "M14 10V4a2 2 0 0 0-2-2a2 2 0 0 0-2 2v2",
                "M10 10.5V6a2 2 0 0 0-2-2a2 2 0 0 0-2 2v8",
                "M18 8a2 2 0 1 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15",
            ),
            filled = false,
        )
    }
    val History: ImageVector by lazy { lucide("History", listOf("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5", "M12 7v5l4 2"), filled = false) }
    val IndeterminateCheckBox: ImageVector by lazy { lucide("IndeterminateCheckBox", listOf("M5,3 H19 A2,2 0 0 1 21,5 V19 A2,2 0 0 1 19,21 H5 A2,2 0 0 1 3,19 V5 A2,2 0 0 1 5,3 Z", "M8 12h8"), filled = false) }
    val Info: ImageVector by lazy { lucide("Info", listOf("M2,12 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0 Z", "M12 16v-4", "M12 8h.01"), filled = false) }
    val Library: ImageVector by lazy { lucide("Library", listOf("m16 6 4 14", "M12 6v14", "M8 8v12", "M4 4v16"), filled = false) }
    val Link: ImageVector by lazy { lucide("Link", listOf("M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71", "M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"), filled = false) }
    val Lock: ImageVector by lazy { lucide("Lock", listOf("M5,11 H19 A2,2 0 0 1 21,13 V20 A2,2 0 0 1 19,22 H5 A2,2 0 0 1 3,20 V13 A2,2 0 0 1 5,11 Z", "M7 11V7a5 5 0 0 1 10 0v4"), filled = false) }
    val LockOpen: ImageVector by lazy { lucide("LockOpen", listOf("M5,11 H19 A2,2 0 0 1 21,13 V20 A2,2 0 0 1 19,22 H5 A2,2 0 0 1 3,20 V13 A2,2 0 0 1 5,11 Z", "M7 11V7a5 5 0 0 1 9.9-1"), filled = false) }
    val Merge: ImageVector by lazy { lucide("Merge", listOf("m8 6 4-4 4 4", "M12 2v10.3a4 4 0 0 1-1.172 2.872L4 22", "m20 22-5-5"), filled = false) }
    val MicVocal: ImageVector by lazy { lucide("MicVocal", listOf("m11 7.601-5.994 8.19a1 1 0 0 0 .1 1.298l.817.818a1 1 0 0 0 1.314.087L15.09 12", "M16.5 21.174C15.5 20.5 14.372 20 13 20c-2.058 0-3.928 2.356-6 2-2.072-.356-2.775-3.369-1.5-4.5", "M21,7 a5,5 0 1,0 -10,0 a5,5 0 1,0 10,0 Z"), filled = false) }
    val MoreVert: ImageVector by lazy { lucide("MoreVert", listOf("M10,12 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 Z", "M10,5 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 Z", "M10,19 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 Z"), filled = true) }
    val Movie: ImageVector by lazy { lucide("Movie", listOf("M20.2 6 3 11l-.9-2.4c-.3-1.1.3-2.2 1.3-2.5l13.5-4c1.1-.3 2.2.3 2.5 1.3Z", "m6.2 5.3 3.1 3.9", "m12.4 3.4 3.1 4", "M3 11h18v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"), filled = false) }
    val MusicNote: ImageVector by lazy { lucide("MusicNote", listOf("M9 18V5l12-2v13", "M3,18 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z", "M15,16 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z"), filled = false) }
    val OpenInNew: ImageVector by lazy { lucide("OpenInNew", listOf("M15 3h6v6", "M10 14 21 3", "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"), filled = false) }
    val Palette: ImageVector by lazy {
        lucide(
            "Palette",
            listOf(
                "M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.926 0 1.648-.746 1.648-1.688 0-.437-.18-.835-.437-1.125-.29-.289-.438-.652-.438-1.125a1.64 1.64 0 0 1 1.668-1.668h1.996c3.051 0 5.555-2.503 5.555-5.554C21.965 6.012 17.461 2 12 2z",
                "M13,6.5 a0.5,0.5 0 1,0 1,0 a0.5,0.5 0 1,0 -1,0",
                "M17,10.5 a0.5,0.5 0 1,0 1,0 a0.5,0.5 0 1,0 -1,0",
                "M8,7.5 a0.5,0.5 0 1,0 1,0 a0.5,0.5 0 1,0 -1,0",
                "M6,12.5 a0.5,0.5 0 1,0 1,0 a0.5,0.5 0 1,0 -1,0",
            ),
            filled = false,
        )
    }
    val Pause: ImageVector by lazy { lucide("Pause", listOf("M15,4 H17 A1,1 0 0 1 18,5 V19 A1,1 0 0 1 17,20 H15 A1,1 0 0 1 14,19 V5 A1,1 0 0 1 15,4 Z", "M7,4 H9 A1,1 0 0 1 10,5 V19 A1,1 0 0 1 9,20 H7 A1,1 0 0 1 6,19 V5 A1,1 0 0 1 7,4 Z"), filled = false) }
    val PhotoCamera: ImageVector by lazy { lucide("PhotoCamera", listOf("M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z", "M9,13 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z"), filled = false) }
    val PictureInPictureAlt: ImageVector by lazy { lucide("PictureInPictureAlt", listOf("M21 9V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v10c0 1.1.9 2 2 2h4", "M14,13 H20 A2,2 0 0 1 22,15 V18 A2,2 0 0 1 20,20 H14 A2,2 0 0 1 12,18 V15 A2,2 0 0 1 14,13 Z"), filled = false) }
    val PlayArrow: ImageVector by lazy { lucide("PlayArrow", listOf("M6,3 L20,12 L6,21 L6,3 Z"), filled = false) }
    val PlaylistPlay: ImageVector by lazy { lucide("PlaylistPlay", listOf("M12 12H3", "M16 6H3", "M12 18H3", "m16 12 5 3-5 3v-6Z"), filled = false) }
    val QueueMusic: ImageVector by lazy { lucide("QueueMusic", listOf("M21 15V6", "M18.5 18a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z", "M12 12H3", "M16 6H3", "M12 18H3"), filled = false) }
    val Refresh: ImageVector by lazy { lucide("Refresh", listOf("M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8", "M21 3v5h-5", "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16", "M8 16H3v5"), filled = false) }
    val Remove: ImageVector by lazy { lucide("Remove", listOf("M5 12h14"), filled = false) }
    val Repeat: ImageVector by lazy { lucide("Repeat", listOf("m17 2 4 4-4 4", "M3 11v-1a4 4 0 0 1 4-4h14", "m7 22-4-4 4-4", "M21 13v1a4 4 0 0 1-4 4H3"), filled = false) }
    val Replay: ImageVector by lazy { lucide("Replay", listOf("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5"), filled = false) }
    val RotateCcw: ImageVector by lazy { lucide("RotateCcw", listOf("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5"), filled = false) }
    val Search: ImageVector by lazy { lucide("Search", listOf("M3,11 a8,8 0 1,0 16,0 a8,8 0 1,0 -16,0 Z", "m21 21-4.3-4.3"), filled = false) }
    val SearchOff: ImageVector by lazy { lucide("SearchOff", listOf("m13.5 8.5-5 5", "m8.5 8.5 5 5", "M3,11 a8,8 0 1,0 16,0 a8,8 0 1,0 -16,0 Z", "m21 21-4.3-4.3"), filled = false) }
    val Sell: ImageVector by lazy { lucide("Sell", listOf("M12.586 2.586A2 2 0 0 0 11.172 2H4a2 2 0 0 0-2 2v7.172a2 2 0 0 0 .586 1.414l8.704 8.704a2.426 2.426 0 0 0 3.42 0l6.58-6.58a2.426 2.426 0 0 0 0-3.42z", "M7,7.5 a0.5,0.5 0 1,0 1,0 a0.5,0.5 0 1,0 -1,0 Z"), filled = false) }
    val Settings: ImageVector by lazy { lucide("Settings", listOf("M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z", "M9,12 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z"), filled = false) }
    val Share: ImageVector by lazy { lucide("Share", listOf("M15,5 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z", "M3,12 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z", "M15,19 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z", "M8.59,13.51 L15.42,17.49", "M15.41,6.51 L8.59,10.49"), filled = false) }
    val Shuffle: ImageVector by lazy { lucide("Shuffle", listOf("m18 14 4 4-4 4", "m18 2 4 4-4 4", "M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22", "M2 6h1.972a4 4 0 0 1 3.6 2.2", "M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45"), filled = false) }
    val SkipNext: ImageVector by lazy { lucide("SkipNext", listOf("M5,4 L15,12 L5,20 L5,4 Z", "M19,5 L19,19"), filled = false) }
    val SkipPrevious: ImageVector by lazy { lucide("SkipPrevious", listOf("M19,20 L9,12 L19,4 L19,20 Z", "M5,19 L5,5"), filled = false) }
    val Sort: ImageVector by lazy { lucide("Sort", listOf("m21 16-4 4-4-4", "M17 20V4", "m3 8 4-4 4 4", "M7 4v16"), filled = false) }
    val Speed: ImageVector by lazy { lucide("Speed", listOf("m12 14 4-4", "M3.34 19a10 10 0 1 1 17.32 0"), filled = false) }
    val Star: ImageVector by lazy { lucide("Star", listOf("M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z"), filled = true) }
    val StarBorder: ImageVector by lazy { lucide("StarBorder", listOf("M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z"), filled = false) }
    val StopCircle: ImageVector by lazy { lucide("StopCircle", listOf("M2,12 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0 Z", "M10,9 H14 A1,1 0 0 1 15,10 V14 A1,1 0 0 1 14,15 H10 A1,1 0 0 1 9,14 V10 A1,1 0 0 1 10,9 Z"), filled = false) }
    val Subtitles: ImageVector by lazy { lucide("Subtitles", listOf("M5,5 H19 A2,2 0 0 1 21,7 V17 A2,2 0 0 1 19,19 H5 A2,2 0 0 1 3,17 V7 A2,2 0 0 1 5,5 Z", "M7 15h4M15 15h2M7 11h2M13 11h4"), filled = false) }
    val Timer: ImageVector by lazy { lucide("Timer", listOf("M10,2 L14,2", "M12,14 L15,11", "M4,14 a8,8 0 1,0 16,0 a8,8 0 1,0 -16,0 Z"), filled = false) }
    val Undo: ImageVector by lazy { lucide("Undo", listOf("M9 14 4 9l5-5", "M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5a5.5 5.5 0 0 1-5.5 5.5H11"), filled = false) }
    val Videocam: ImageVector by lazy { lucide("Videocam", listOf("m16 13 5.223 3.482a.5.5 0 0 0 .777-.416V7.87a.5.5 0 0 0-.752-.432L16 10.5", "M4,6 H14 A2,2 0 0 1 16,8 V16 A2,2 0 0 1 14,18 H4 A2,2 0 0 1 2,16 V8 A2,2 0 0 1 4,6 Z"), filled = false) }
    val VideocamOff: ImageVector by lazy { lucide("VideocamOff", listOf("M10.66 6H14a2 2 0 0 1 2 2v2.5l5.248-3.062A.5.5 0 0 1 22 7.87v8.196", "M16 16a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h2", "m2 2 20 20"), filled = false) }
    val ViewAgenda: ImageVector by lazy { lucide("ViewAgenda", listOf("M5,3 H19 A2,2 0 0 1 21,5 V19 A2,2 0 0 1 19,21 H5 A2,2 0 0 1 3,19 V5 A2,2 0 0 1 5,3 Z", "M21 9H3", "M21 15H3"), filled = false) }
    val VisibilityOff: ImageVector by lazy { lucide("VisibilityOff", listOf("M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49", "M14.084 14.158a3 3 0 0 1-4.242-4.242", "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143", "m2 2 20 20"), filled = false) }
    val VolumeUp: ImageVector by lazy { lucide("VolumeUp", listOf("M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z", "M16 9a5 5 0 0 1 0 6", "M19.364 18.364a9 9 0 0 0 0-12.728"), filled = false) }
    val VolumeX: ImageVector by lazy { lucide("VolumeX", listOf("M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z", "M22 9l-6 6", "M16 9l6 6"), filled = false) }
    val WarningAmber: ImageVector by lazy { lucide("WarningAmber", listOf("m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3", "M12 9v4", "M12 17h.01"), filled = false) }
    val WbSunny: ImageVector by lazy { lucide("WbSunny", listOf("M8,12 a4,4 0 1,0 8,0 a4,4 0 1,0 -8,0 Z", "M12 2v2", "M12 20v2", "m4.93 4.93 1.41 1.41", "m17.66 17.66 1.41 1.41", "M2 12h2", "M20 12h2", "m6.34 17.66-1.41 1.41", "m19.07 4.93-1.41 1.41"), filled = false) }
    val Fullscreen: ImageVector by lazy { lucide("Fullscreen", listOf("M8 3H5a2 2 0 0 0-2 2v3", "M21 8V5a2 2 0 0 0-2-2h-3", "M3 16v3a2 2 0 0 0 2 2h3", "M16 21h3a2 2 0 0 0 2-2v-3"), filled = false) }
    val ExitFullscreen: ImageVector by lazy { lucide("ExitFullscreen", listOf("M8 3v3a2 2 0 0 1-2 2H3", "M21 8h-3a2 2 0 0 1-2-2V3", "M3 16h3a2 2 0 0 1 2 2v3", "M16 21v-3a2 2 0 0 1 2-2h3"), filled = false) }

    val CheckCircle: ImageVector by lazy {
        lucide("CheckCircle", listOf("M22 12 A10 10 0 1 1 2 12 A10 10 0 1 1 22 12 Z", "M9 12 L11 14 L15 10"))
    }

    private fun lucide(
        name: String,
        paths: List<String>,
        filled: Boolean = false,
        autoMirror: Boolean = false,
    ): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror,
        )
        paths.forEach { pathData ->
            val nodes = PathParser().parsePathString(pathData).toNodes()
            if (filled) {
                builder.addPath(
                    pathData = nodes,
                    fill = SolidColor(Color.Black),
                )
            } else {
                builder.addPath(
                    pathData = nodes,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = APP_ICON_STROKE_WIDTH,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }
        return builder.build()
    }
}
