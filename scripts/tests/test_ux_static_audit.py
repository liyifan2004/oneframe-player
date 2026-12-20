#!/usr/bin/env python3
"""scripts/ux-static-audit.py 自测与防脱节守卫（纯标准库 unittest）。

运行：
  python3 -m unittest discover -s scripts/tests -p 'test_*.py'

覆盖两类职责：
  1. 判据自测：在临时夹具仓库中逐条验证每个判据的正例（应报）与反例（不应报），
     以及白名单豁免、*Previews.kt 豁免、theme/ 排除、多 locale 最长字符串、
     --check 退出码 0/1、预算缺失/非法、flow 表三方不一致。
  2. 防脱节守卫：对真实仓库断言白名单路径仍存在且仍命中、判据依赖的组件签名仍在、
     预算棘轮指标集合与脚本产出指标集合完全一致、CI 与 preflight 已接入两条命令。
"""
from __future__ import annotations

import contextlib
import importlib.util
import io
import json
import pathlib
import re
import sys
import tempfile
import unittest

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
SCRIPT_PATH = REPO_ROOT / "scripts/ux-static-audit.py"
UI_ROOT_REL = pathlib.Path("app/src/main/java/com/liyifan/oneframe/ui")
RES_ROOT_REL = pathlib.Path("app/src/main/res")
BUDGET_REL = pathlib.Path("docs/backlog/audits/ux-static-budget.json")
FLOW_DOC_REL = pathlib.Path("docs/flow-audit.md")
SELFTEST_COMMAND = "python3 -m unittest discover -s scripts/tests -p 'test_*.py'"
RATCHET_COMMAND = "python3 scripts/ux-static-audit.py --check"


def load_audit_module():
    spec = importlib.util.spec_from_file_location("ux_static_audit", SCRIPT_PATH)
    if spec is None or spec.loader is None:
        raise RuntimeError(f"无法加载审计脚本：{SCRIPT_PATH}")
    module = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = module
    spec.loader.exec_module(module)
    return module


ux = load_audit_module()

DEFAULT_JOURNEYS = [
    {
        "id": "import_folder",
        "label": "首次导入文件夹",
        "clicks": 5,
        "fields": 0,
        "characters": 0,
        "screens": 5,
    },
    {
        "id": "search_play",
        "label": "搜索找片播放",
        "clicks": 2,
        "fields": 1,
        "characters": 4,
        "screens": 3,
    },
    {
        "id": "continue_watching",
        "label": "首页续播",
        "clicks": 1,
        "fields": 0,
        "characters": 0,
        "screens": 2,
    },
    {
        "id": "rename_title",
        "label": "修改单条媒体显示标题",
        "clicks": 4,
        "fields": 1,
        "characters": 8,
        "screens": 3,
    },
    {
        "id": "tag_media",
        "label": "为单条媒体打标签",
        "clicks": 5,
        "fields": 0,
        "characters": 0,
        "screens": 3,
    },
    {
        "id": "change_theme_or_font",
        "label": "设置改主题 / 字号",
        "clicks": 3,
        "fields": 0,
        "characters": 0,
        "screens": 3,
    },
]


def default_journeys() -> list[dict[str, object]]:
    return [dict(journey) for journey in DEFAULT_JOURNEYS]


def flow_doc_text(
    journeys: list[dict[str, object]] | None = None,
    actual_overrides: dict[int, dict[str, int]] | None = None,
) -> str:
    journeys = journeys if journeys is not None else default_journeys()
    overrides = actual_overrides or {}
    lines = [
        "# 核心用户旅程量化基线",
        "",
        "| 旅程 | 路径（当前实现） | 点击 | 字段 | 字符 | 页面 | 决策 | 等待 | KLM 估算 | 基线预算（点击 / 字段 / 字符 / 页面） |",
        "|---|---|---:|---:|---:|---:|---:|---:|---:|---|",
    ]
    for index, journey in enumerate(journeys):
        budget = {key: int(journey[key]) for key in ("clicks", "fields", "characters", "screens")}
        actual = dict(budget)
        actual.update(overrides.get(index, {}))
        lines.append(
            "| {order} {label} | 路径 | {clicks} | {fields} | {characters} | {screens} | 0 | 0 | 0s | "
            "≤{budget_clicks} / {budget_fields} / {budget_characters} / ≤{budget_screens} |".format(
                order=index + 1,
                label=journey["label"],
                clicks=actual["clicks"],
                fields=actual["fields"],
                characters=actual["characters"],
                screens=actual["screens"],
                budget_clicks=budget["clicks"],
                budget_fields=budget["fields"],
                budget_characters=budget["characters"],
                budget_screens=budget["screens"],
            )
        )
    return "\n".join(lines) + "\n"


class Fixture:
    """临时仓库夹具：提供 UI 源码、字符串资源、flow 文档与预算文件的读写与执行入口。"""

    def __init__(self, root: pathlib.Path) -> None:
        self.root = root
        self.ui_root = root / UI_ROOT_REL
        self.res_root = root / RES_ROOT_REL
        self.ui_root.mkdir(parents=True, exist_ok=True)
        self.res_root.mkdir(parents=True, exist_ok=True)
        self.write_ui("Baseline.kt", "package demo\n")
        self.write_flow_doc(flow_doc_text())

    def write_ui(self, relative: str, content: str) -> None:
        path = self.ui_root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")

    def write_res(self, relative: str, content: str) -> None:
        path = self.res_root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")

    def write_flow_doc(self, content: str) -> None:
        path = self.root / FLOW_DOC_REL
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")

    def write_budget(self, budget: dict) -> None:
        path = self.root / BUDGET_REL
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(budget, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    def valid_budget(self, result: dict, journeys: list[dict[str, object]] | None = None) -> dict:
        metrics = result["metrics"]
        return {
            "schema": 1,
            "source": "scripts/ux-static-audit.py",
            "ratchet": {
                "metrics": {metric: {"max": metrics[metric]} for metric in ux.CHECKED_METRICS},
            },
            "flow_budgets": {
                "source": "docs/flow-audit.md",
                "journeys": journeys if journeys is not None else default_journeys(),
            },
        }

    def scan(self, allowlists: dict[str, dict[str, str]] | None = None) -> dict:
        paths = ux.AuditPaths.from_root(self.root, allowlists=allowlists)
        return ux.scan_ui(paths)

    def paths(self, allowlists: dict[str, dict[str, str]] | None = None) -> object:
        return ux.AuditPaths.from_root(self.root, allowlists=allowlists)

    def run_main(self, *args: str) -> tuple[int, str, str]:
        stdout = io.StringIO()
        stderr = io.StringIO()
        with contextlib.redirect_stdout(stdout), contextlib.redirect_stderr(stderr):
            exit_code = ux.main(["--root", str(self.root), *args])
        return exit_code, stdout.getvalue(), stderr.getvalue()


class AuditFixtureTestCase(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = pathlib.Path(temporary.name)
        self.fixture = Fixture(self.root)

    def assert_findings(self, result: dict, category: str, expected: int) -> None:
        self.assertEqual(result["metrics"][category], expected, msg=category)
        self.assertEqual(len(result["findings"][category]), expected, msg=f"{category} findings")


class MaskingTests(AuditFixtureTestCase):
    def test_comments_and_string_contents_are_not_scanned(self) -> None:
        self.fixture.write_ui(
            "Masked.kt",
            "\n".join(
                [
                    "package demo",
                    "/*",
                    "  nested /* Text(\"注释中文\") SnackbarHost(state) 16.dp */",
                    "  .clickable(onClick = {})",
                    "*/",
                    'val s = ".clickable(onClick = {})"',
                    'val t = "SnackbarHost(state)"',
                    "// Text(\"注释中文\")",
                    "fun Real() {",
                    '    Text("中文")',
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_visible_copy_literals", 1)
        self.assert_findings(result, "clickable_calls_without_role", 0)
        self.assert_findings(result, "raw_snackbar_host_calls", 0)
        self.assert_findings(result, "sub_48dp_literal_sizes", 0)
        self.assertEqual(result["metrics"]["bare_dp_literals_outside_theme"], 0)

    def test_missing_ui_sources_raises_system_exit(self) -> None:
        with tempfile.TemporaryDirectory() as empty_dir:
            paths = ux.AuditPaths.from_root(pathlib.Path(empty_dir))
            with self.assertRaises(SystemExit) as raised:
                ux.scan_ui(paths)
        self.assertIn("找不到 UI 源码目录", str(raised.exception))


class EmptyStateCriteriaTests(AuditFixtureTestCase):
    def test_secondary_variant_in_action_is_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    EmptyState(",
                    "        icon = icon,",
                    '        title = "t",',
                    '        description = "d",',
                    "        action = {",
                    '            AppButton(text = "x", onClick = {}, variant = AppButtonVariant.Secondary)',
                    "        },",
                    "    )",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["empty_state_calls"], 1)
        self.assert_findings(result, "empty_state_actions_without_primary_button", 1)

    def test_primary_variants_and_legacy_button_are_allowed(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    EmptyState(icon, \"t\", \"d\", action = {",
                    '        AppButton(text = "a", onClick = {})',
                    "    })",
                    "    EmptyState(icon, \"t\", \"d\", action = {",
                    '        AppButton(text = "b", onClick = {}, variant = AppButtonVariant.Primary)',
                    "    })",
                    "    EmptyState(icon, \"t\", \"d\", action = {",
                    "        AppPrimaryButton(onClick = {}) {}",
                    "    })",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["empty_state_calls"], 3)
        self.assert_findings(result, "empty_state_actions_without_primary_button", 0)

    def test_positional_variant_fourth_argument_is_evaluated(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    EmptyState(icon, \"t\", \"d\", action = {",
                    '        AppButton("ghost", {}, Modifier, AppButtonVariant.Ghost)',
                    "    })",
                    "    EmptyState(icon, \"t\", \"d\", action = {",
                    '        AppButton("primary", {}, Modifier, AppButtonVariant.Primary, AppButtonOptions())',
                    "    })",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["empty_state_calls"], 2)
        self.assert_findings(result, "empty_state_actions_without_primary_button", 1)

    def test_forwarded_action_is_counted_separately(self) -> None:
        self.fixture.write_ui(
            "Wrapper.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Wrapper(action: @Composable () -> Unit) {",
                    '    EmptyState(icon = icon, title = "t", description = "d", action = action)',
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["empty_state_calls"], 1)
        self.assertEqual(result["metrics"]["empty_state_forwarded_actions"], 1)
        self.assert_findings(result, "empty_state_actions_without_primary_button", 0)

    def test_empty_state_definition_is_skipped(self) -> None:
        self.fixture.write_ui(
            "EmptyState.kt",
            "\n".join(
                [
                    "package demo",
                    "@Composable",
                    "fun EmptyState(",
                    "    icon: ImageVector,",
                    "    action: (@Composable () -> Unit)? = null,",
                    ") {",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["empty_state_calls"], 0)
        self.assert_findings(result, "empty_state_actions_without_primary_button", 0)


class SnackbarCriteriaTests(AuditFixtureTestCase):
    def test_raw_snackbar_calls_outside_allowlist_are_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    SnackbarHost(hostState = state) { }",
                    "    Snackbar(data = data) { }",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "raw_snackbar_host_calls", 1)
        self.assert_findings(result, "raw_snackbar_component_calls", 1)

    def test_allowlisted_snackbar_host_is_exempt(self) -> None:
        self.fixture.write_ui(
            "components/AppSnackbarHost.kt",
            "\n".join(
                [
                    "package demo",
                    "fun AppSnackbarHost(hostState: SnackbarHostState) {",
                    "    SnackbarHost(hostState = hostState) { }",
                    "    Snackbar(data = data) { }",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "raw_snackbar_host_calls", 0)
        self.assert_findings(result, "raw_snackbar_component_calls", 0)
        self.assertEqual(result["metrics"]["allowlisted_raw_snackbar_files"], 1)

    def test_themed_hosts_and_show_snackbar_are_counted_not_raw(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    AppSnackbarHost(hostState = state)",
                    "    AppUndoSnackbarHost(hostState = state)",
                    '    scope.showSnackbar("hello")',
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["snackbar_host_uses"], 2)
        self.assertEqual(result["metrics"]["show_snackbar_calls"], 1)
        self.assert_findings(result, "raw_snackbar_host_calls", 0)
        self.assert_findings(result, "raw_snackbar_component_calls", 0)


class CopyAndSeparatorCriteriaTests(AuditFixtureTestCase):
    def test_separator_literal_outside_allowlist_is_reported(self) -> None:
        self.fixture.write_ui("Screen.kt", 'package demo\nval label = "视频 · 音频"\n')
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_separator_literals", 1)

    def test_separator_exemptions_and_negative_cases(self) -> None:
        self.fixture.write_ui("Screen.kt", 'package demo\nval label = "视频音频"\n// "a · b"\n')
        self.fixture.write_ui("player/PlayerExternalSubtitle.kt", 'package demo\nval label = "视频 · 音频"\n')
        self.fixture.write_ui("player/PlayerTrackEffects.kt", 'package demo\nval label = "中文 • 描述"\n')
        self.fixture.write_ui("about/AboutScreen.kt", 'package demo\nval bullet = "•"\n')
        self.fixture.write_ui("GalleryPreviews.kt", 'package demo\nval label = "a · b"\n')
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_separator_literals", 0)
        self.assertEqual(result["metrics"]["allowlisted_separator_files"], 3)

    def test_preview_gallery_skips_separator_and_visible_copy(self) -> None:
        self.fixture.write_ui(
            "GalleryPreviews.kt",
            'package demo\nalias = "a · b"\nval title = "中文示例"\nText("预览中文")\n',
        )
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_separator_literals", 0)
        self.assert_findings(result, "hardcoded_visible_copy_literals", 0)

    def test_text_and_named_argument_chinese_copy_are_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    '    Text("你好")',
                    '    Text(text = "世界")',
                    '    AppTextField(label = "名称")',
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_visible_copy_literals", 3)

    def test_app_button_positional_chinese_copy_is_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    '    AppButton("开始播放", onClick = {})',
                    '    AppButton(text = "暂停", onClick = {})',
                    '    AppButton("Play", onClick = {})',
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_visible_copy_literals", 2)

    def test_template_strings_and_plain_identifiers_are_not_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen(title: String) {",
                    '    Text("${title} 中文")',
                    '    Text("Hello")',
                    "    Text(title)",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_visible_copy_literals", 0)

    def test_separator_allowlist_does_not_exempt_visible_copy(self) -> None:
        self.fixture.write_ui(
            "player/PlayerExternalSubtitle.kt",
            'package demo\nval sep = "视频 · 音频"\nfun f() { Text(text = "中文") }\n',
        )
        result = self.fixture.scan()
        self.assert_findings(result, "hardcoded_separator_literals", 0)
        self.assert_findings(result, "hardcoded_visible_copy_literals", 1)


class LongResourceCriteriaTests(AuditFixtureTestCase):
    def test_longest_locale_value_is_counted_once(self) -> None:
        long_text = "a" * 130
        over_limit = "b" * 121
        exact_limit = "c" * 120
        self.fixture.write_res(
            "values/strings.xml",
            "\n".join(
                [
                    "<resources>",
                    '<string name="short_key">短</string>',
                    f'<string name="over_120"><b>{over_limit}</b></string>',
                    f'<string name="exact_120">{exact_limit}</string>',
                    f'<string name="encoded_entities">{"&amp;" * 40}</string>',
                    "</resources>",
                ]
            ),
        )
        self.fixture.write_res(
            "values-zh-rCN/strings.xml",
            f'<resources><string name="short_key">{long_text}</string></resources>\n',
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["long_string_resources_over_120_chars"], 2)
        entries = {entry["name"]: entry for entry in result["long_string_resources"]}
        self.assertEqual(sorted(entries), ["over_120", "short_key"])
        self.assertEqual(entries["short_key"]["length"], 130)
        self.assertEqual(entries["short_key"]["file"], "app/src/main/res/values-zh-rCN/strings.xml")
        self.assertEqual(entries["over_120"]["length"], 121)
        self.assertEqual(entries["over_120"]["file"], "app/src/main/res/values/strings.xml")

    def test_threshold_boundary_and_other_xml_are_not_counted(self) -> None:
        self.fixture.write_res(
            "values/strings.xml",
            f'<resources><string name="exact_120">{"c" * 120}</string></resources>\n',
        )
        self.fixture.write_res(
            "values/arrays.xml",
            f'<resources><string-array name="long_array"><item>{"d" * 200}</item></string-array></resources>\n',
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["long_string_resources_over_120_chars"], 0)


class TouchAndSemanticsCriteriaTests(AuditFixtureTestCase):
    def test_sub_48dp_literal_sizes_are_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    Box(Modifier.size(16.dp))",
                    "    Box(Modifier.heightIn(min = 24.dp))",
                    "    Box(Modifier.width(47.9.dp))",
                    "    Box(Modifier.size(48.dp))",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "sub_48dp_literal_sizes", 3)

    def test_theme_directory_exempt_from_size_and_bare_dp(self) -> None:
        self.fixture.write_ui(
            "theme/Tokens.kt",
            "package demo\nval small = 16.dp\nval box = Modifier.size(16.dp)\n",
        )
        self.fixture.write_ui("Screen.kt", "package demo\nval pad = 12.dp\n")
        result = self.fixture.scan()
        self.assert_findings(result, "sub_48dp_literal_sizes", 0)
        self.assertEqual(result["metrics"]["bare_dp_literals_outside_theme"], 1)

    def test_bare_icon_button_only_reports_material3_call(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    IconButton(onClick = {}) { }",
                    '    AppIconButton(icon = icon, hint = "x", onClick = {})',
                    '    AppFocusIconButton(icon = icon, hint = "x", onClick = {})',
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "bare_icon_button_calls", 1)

    def test_clickable_without_role_is_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    Modifier.clickable(onClick = {})",
                    "    Modifier.clickable(",
                    "        onClick = {},",
                    "    )",
                    "    Modifier.clickable(role = Role.Button, onClick = {})",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "clickable_calls_without_role", 2)

    def test_combined_clickable_and_selectable_without_role_are_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    Modifier.combinedClickable(onClick = {}, onLongClick = {})",
                    "    Modifier.selectable(selected = false, onClick = {})",
                    "    Modifier.combinedClickable(",
                    "        role = Role.Button,",
                    "        onClick = {},",
                    "        onLongClick = {},",
                    "    )",
                    "    Modifier.selectable(",
                    "        selected = false,",
                    "        role = Role.Tab,",
                    "        onClick = {},",
                    "    )",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assert_findings(result, "clickable_calls_without_role", 2)

    def test_live_region_heading_and_lazy_row(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "\n".join(
                [
                    "package demo",
                    "fun Screen() {",
                    "    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite; heading() })",
                    "    LazyRow(modifier = Modifier) { }",
                    "    LazyColumn(modifier = Modifier) { }",
                    "}",
                ]
            ),
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["live_region_declarations"], 1)
        self.assertEqual(result["metrics"]["heading_declarations"], 1)
        self.assertEqual(result["metrics"]["lazy_row_usages"], 1)


class HorizontalScrollCriteriaTests(AuditFixtureTestCase):
    def test_horizontal_scroll_outside_allowlist_is_reported(self) -> None:
        self.fixture.write_ui(
            "Screen.kt",
            "package demo\nfun f() { Row(Modifier.horizontalScroll(state)) { } }\n",
        )
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["horizontal_scroll_usages"], 1)
        self.assert_findings(result, "disallowed_horizontal_scroll", 1)

    def test_allowlisted_horizontal_scroll_is_exempt_and_vertical_ignored(self) -> None:
        self.fixture.write_ui(
            "components/BreadcrumbBar.kt",
            "package demo\nfun f() { Row(Modifier.horizontalScroll(state)) { } }\n",
        )
        self.fixture.write_ui(
            "player/PlayerBottomChrome.kt",
            "package demo\nfun f() { Row(Modifier.horizontalScroll(state)) { } }\n",
        )
        self.fixture.write_ui("Screen.kt", "package demo\nfun f() { Column(Modifier.verticalScroll(state)) { } }\n")
        result = self.fixture.scan()
        self.assertEqual(result["metrics"]["horizontal_scroll_usages"], 2)
        self.assert_findings(result, "disallowed_horizontal_scroll", 0)
        self.assertEqual(result["metrics"]["allowlisted_horizontal_scroll_files"], 2)

    def test_allowlists_are_injectable(self) -> None:
        self.fixture.write_ui(
            "custom/Thing.kt",
            "package demo\nfun f() { Row(Modifier.horizontalScroll(state)) { } }\n",
        )
        allowlists = {
            "separator_literals": {},
            "horizontal_scroll": {"custom/Thing.kt": "自测注入白名单"},
            "raw_snackbar_host": {},
        }
        result = self.fixture.scan(allowlists=allowlists)
        self.assert_findings(result, "disallowed_horizontal_scroll", 0)
        self.assertEqual(result["allowlists"]["horizontal_scroll"], {"custom/Thing.kt": "自测注入白名单"})


class BudgetAndCliTests(AuditFixtureTestCase):
    def test_check_exit_zero_with_valid_budget(self) -> None:
        result = self.fixture.scan()
        self.fixture.write_budget(self.fixture.valid_budget(result))
        exit_code, stdout, stderr = self.fixture.run_main("--check")
        self.assertEqual(exit_code, 0, msg=stdout + stderr)
        self.assertIn("通过", stdout)

    def test_check_exit_one_when_metric_exceeds_max(self) -> None:
        self.fixture.write_ui("Screen.kt", 'package demo\nval label = "a · b"\n')
        result = self.fixture.scan()
        budget = self.fixture.valid_budget(result)
        budget["ratchet"]["metrics"]["hardcoded_separator_literals"] = {"max": 0}
        self.fixture.write_budget(budget)
        exit_code, _, stderr = self.fixture.run_main("--check")
        self.assertEqual(exit_code, 1)
        self.assertIn("hardcoded_separator_literals 超过预算上限", stderr)

    def test_check_exit_one_when_metric_below_min(self) -> None:
        result = self.fixture.scan()
        budget = self.fixture.valid_budget(result)
        budget["ratchet"]["metrics"]["empty_state_calls"] = {"max": 0, "min": 1}
        self.fixture.write_budget(budget)
        exit_code, _, stderr = self.fixture.run_main("--check")
        self.assertEqual(exit_code, 1)
        self.assertIn("empty_state_calls 低于预算下限", stderr)

    def test_check_missing_budget_exits_one(self) -> None:
        exit_code, _, stderr = self.fixture.run_main("--check")
        self.assertEqual(exit_code, 1)
        self.assertIn("缺少预算文件", stderr)
        exit_code_without_check, stdout, _ = self.fixture.run_main()
        self.assertEqual(exit_code_without_check, 0)
        self.assertIn("UX 静态扫描", stdout)

    def test_check_malformed_or_non_object_budget_exits_one(self) -> None:
        budget_path = self.root / BUDGET_REL
        budget_path.parent.mkdir(parents=True, exist_ok=True)
        budget_path.write_text("{not json", encoding="utf-8")
        exit_code, _, stderr = self.fixture.run_main("--check")
        self.assertEqual(exit_code, 1)
        self.assertIn("不是合法 JSON", stderr)
        budget_path.write_text("[]", encoding="utf-8")
        exit_code, _, stderr = self.fixture.run_main("--check")
        self.assertEqual(exit_code, 1)
        self.assertIn("顶层必须是 JSON 对象", stderr)

    def test_budget_rule_validation_errors(self) -> None:
        result = self.fixture.scan()
        paths = self.fixture.paths()

        budget = self.fixture.valid_budget(result)
        budget["ratchet"]["metrics"]["mystery_metric"] = {"max": 0}
        errors = ux.validate_and_compare(result, budget, paths)
        self.assertIn("预算约束了未知指标 mystery_metric", errors)

        budget = self.fixture.valid_budget(result)
        del budget["ratchet"]["metrics"]["heading_declarations"]
        errors = ux.validate_and_compare(result, budget, paths)
        self.assertIn("预算未约束关键指标 heading_declarations", errors)

        budget = self.fixture.valid_budget(result)
        budget["schema"] = 2
        budget["source"] = "other.py"
        errors = ux.validate_and_compare(result, budget, paths)
        self.assertIn("预算文件 schema 必须为 1", errors)
        self.assertIn("预算文件 source 必须为 scripts/ux-static-audit.py", errors)

        budget = self.fixture.valid_budget(result)
        budget["ratchet"]["metrics"]["empty_state_calls"] = "oops"
        errors = ux.validate_and_compare(result, budget, paths)
        self.assertIn("指标 empty_state_calls 的预算规则必须是对象", errors)

        budget = self.fixture.valid_budget(result)
        del budget["flow_budgets"]
        errors = ux.validate_and_compare(result, budget, paths)
        self.assertIn("预算文件缺少 flow_budgets 对象", errors)

    def test_flow_doc_actual_mismatch_exits_one(self) -> None:
        self.fixture.write_flow_doc(flow_doc_text(actual_overrides={0: {"clicks": 4}}))
        result = self.fixture.scan()
        self.fixture.write_budget(self.fixture.valid_budget(result))
        errors = ux.validate_and_compare(result, self.fixture.valid_budget(result), self.fixture.paths())
        self.assertTrue(any("实际 clicks=4 与预算列 5 不一致" in error for error in errors), msg=errors)
        exit_code, _, stderr = self.fixture.run_main("--check")
        self.assertEqual(exit_code, 1)
        self.assertIn("docs/flow-audit.md", stderr)

    def test_flow_budget_config_mismatch(self) -> None:
        result = self.fixture.scan()
        journeys = default_journeys()
        journeys[0]["clicks"] = 4
        budget = self.fixture.valid_budget(result, journeys=journeys)
        errors = ux.validate_and_compare(result, budget, self.fixture.paths())
        self.assertTrue(
            any("flow 预算 import_folder.clicks=4 与 docs/flow-audit.md 预算 5 不一致" in error for error in errors),
            msg=errors,
        )

    def test_flow_doc_unknown_label_and_missing_budget_label(self) -> None:
        result = self.fixture.scan()
        journeys = default_journeys()
        journeys[0]["label"] = "未知旅程"
        self.fixture.write_flow_doc(flow_doc_text(journeys))
        errors = ux.validate_and_compare(result, self.fixture.valid_budget(result), self.fixture.paths())
        self.assertTrue(any("docs/flow-audit.md 旅程「未知旅程」不在预算配置中" in error for error in errors), msg=errors)

        self.fixture.write_flow_doc(flow_doc_text())
        budget_journeys = default_journeys()
        budget_journeys[0]["label"] = "不存在旅程"
        budget = self.fixture.valid_budget(result, journeys=budget_journeys)
        errors = ux.validate_and_compare(result, budget, self.fixture.paths())
        self.assertTrue(
            any("flow 预算 import_folder 的 label「不存在旅程」在 docs/flow-audit.md 中不存在" in error for error in errors),
            msg=errors,
        )

    def test_flow_doc_row_count_and_missing_doc(self) -> None:
        result = self.fixture.scan()
        self.fixture.write_flow_doc(flow_doc_text(default_journeys()[:5]))
        errors = ux.validate_and_compare(result, self.fixture.valid_budget(result), self.fixture.paths())
        self.assertTrue(
            any("docs/flow-audit.md 解析到 5 条旅程，预算文件有 6 条" in error for error in errors),
            msg=errors,
        )
        (self.root / FLOW_DOC_REL).unlink()
        errors = ux.validate_and_compare(result, self.fixture.valid_budget(result), self.fixture.paths())
        self.assertTrue(
            any("docs/flow-audit.md 解析到 0 条旅程，预算文件有 6 条" in error for error in errors),
            msg=errors,
        )

    def test_flow_budget_structure_validation(self) -> None:
        result = self.fixture.scan()
        budget = self.fixture.valid_budget(result)
        budget["flow_budgets"]["journeys"][0]["id"] = "duplicate_order"
        budget["flow_budgets"]["journeys"].append(dict(budget["flow_budgets"]["journeys"][0]))
        errors = ux.validate_and_compare(result, budget, self.fixture.paths())
        self.assertTrue(any("存在重复 id" in error for error in errors), msg=errors)

        budget = self.fixture.valid_budget(result)
        budget["flow_budgets"]["journeys"][0]["clicks"] = -1
        errors = ux.validate_and_compare(result, budget, self.fixture.paths())
        self.assertIn("flow 预算 import_folder.clicks 必须是非负整数", errors)

    def test_write_report_uses_injected_root(self) -> None:
        result = self.fixture.scan()
        self.fixture.write_budget(self.fixture.valid_budget(result))
        exit_code, stdout, stderr = self.fixture.run_main("--check", "--write-report")
        self.assertEqual(exit_code, 0, msg=stdout + stderr)
        report_md = self.root / "docs/backlog/audits/ux-static-audit-report.md"
        report_json = self.root / "docs/backlog/audits/ux-static-audit-report.json"
        self.assertTrue(report_md.is_file())
        self.assertTrue(report_json.is_file())
        markdown = report_md.read_text(encoding="utf-8")
        self.assertIn("源码根 `app/src/main/java/com/liyifan/oneframe/ui`", markdown)
        self.assertIn("首次导入文件夹", markdown)
        payload = json.loads(report_json.read_text(encoding="utf-8"))
        self.assertEqual(payload["metrics"]["ui_kotlin_files"], 1)
        self.assertTrue(payload["budget"]["passed"])


class RepositoryGuardTests(unittest.TestCase):
    """对真实仓库的防脱节守卫：组件、白名单、预算指标与 CI 接入不得静默失效。"""

    ALLOWLIST_CATEGORIES = {
        "separator_literals": ("hardcoded_separator_literals",),
        "horizontal_scroll": ("disallowed_horizontal_scroll",),
        "raw_snackbar_host": ("raw_snackbar_host_calls", "raw_snackbar_component_calls"),
    }

    @classmethod
    def setUpClass(cls) -> None:
        empty_allowlists = {kind: {} for kind in ux.ALLOWLISTS}
        cls.repo_paths = ux.AuditPaths.from_root(REPO_ROOT)
        cls.empty_allowlist_scan = ux.scan_ui(
            ux.AuditPaths.from_root(REPO_ROOT, allowlists=empty_allowlists)
        )

    def test_allowlist_paths_exist_with_reasons(self) -> None:
        missing = []
        for kind, entries in ux.ALLOWLISTS.items():
            for relative, reason in entries.items():
                if not (ux.UI_ROOT / relative).is_file():
                    missing.append(f"{kind}:{relative}")
                self.assertTrue(reason.strip(), msg=f"白名单 {kind}:{relative} 缺少原因")
        self.assertEqual(missing, [], msg=f"白名单指向不存在的文件，请同步更新 ALLOWLISTS：{missing}")

    def test_allowlist_entries_still_hit_their_criterion(self) -> None:
        for kind, entries in ux.ALLOWLISTS.items():
            self.assertIn(kind, self.ALLOWLIST_CATEGORIES, msg="新增白名单类别必须同步自测与门禁文档")
            categories = self.ALLOWLIST_CATEGORIES[kind]
            for relative in entries:
                hit = any(
                    any(entry["path"] == relative for entry in self.empty_allowlist_scan["findings"][category])
                    for category in categories
                )
                self.assertTrue(
                    hit,
                    msg=f"白名单 {kind}:{relative} 已不再命中对应判据；文件改名或判据已失效，请移除或修正白名单",
                )

    def test_component_signatures_still_present(self) -> None:
        main_java = REPO_ROOT / "app/src/main/java"
        sources = sorted(main_java.rglob("*.kt"))
        self.assertTrue(sources, msg="找不到 app/src/main/java 下的 Kotlin 源码")
        combined = "\n".join(path.read_text(encoding="utf-8") for path in sources)
        for needle in (
            "fun AppButton(",
            "fun EmptyState(",
            "fun AppSnackbarHost(",
            "fun AppFocusIconButton(",
            "fun AppUndoSnackbarHost(",
            "fun AppPrimaryButton(",
            "enum class AppButtonVariant",
            "AppButtonVariant.Primary",
        ):
            self.assertIn(needle, combined, msg=f"判据依赖的组件签名缺失：{needle}")

    def test_app_button_signature_contract_for_variant_position(self) -> None:
        app_button_source = None
        for path in sorted((REPO_ROOT / "app/src/main/java").rglob("*.kt")):
            text = path.read_text(encoding="utf-8")
            if "fun AppButton(" in text:
                app_button_source = text
                break
        self.assertIsNotNone(app_button_source, msg="找不到 fun AppButton(")
        match = re.search(r"fun AppButton\((.*?)\)\s*\{", app_button_source, re.S)
        self.assertIsNotNone(match, msg="无法解析 AppButton 参数列表")
        arguments = ux.call_arguments("(" + match.group(1) + ")")
        names = []
        for argument in arguments:
            parsed = re.match(r"\s*([A-Za-z_]\w*)\s*:", argument)
            self.assertIsNotNone(parsed, msg=f"无法解析 AppButton 参数：{argument}")
            names.append(parsed.group(1))
        self.assertEqual(
            names,
            ["text", "onClick", "modifier", "variant", "options"],
            msg="AppButton 参数顺序变化，需同步 is_primary_app_button 的位置参数索引与自测",
        )
        self.assertIn(
            "AppButtonVariant = AppButtonVariant.Primary",
            match.group(1),
            msg="AppButton variant 默认值变化，需同步 is_primary_app_button 与自测",
        )

    def test_empty_state_action_parameter_still_present(self) -> None:
        empty_state_source = None
        for path in sorted((REPO_ROOT / "app/src/main/java").rglob("*.kt")):
            text = path.read_text(encoding="utf-8")
            if "fun EmptyState(" in text:
                empty_state_source = text
                break
        self.assertIsNotNone(empty_state_source, msg="找不到 fun EmptyState(")
        match = re.search(r"fun EmptyState\((.*?)\)\s*\{", empty_state_source, re.S)
        self.assertIsNotNone(match, msg="无法解析 EmptyState 参数列表")
        names = [
            parsed.group(1)
            for argument in ux.call_arguments("(" + match.group(1) + ")")
            for parsed in [re.match(r"\s*([A-Za-z_]\w*)\s*:", argument)]
            if parsed
        ]
        self.assertIn("action", names, msg="EmptyState 缺少 action 参数，空态主按钮判据已脱节")

    def test_budget_metrics_match_script_metric_taxonomy(self) -> None:
        budget = json.loads((REPO_ROOT / BUDGET_REL).read_text(encoding="utf-8"))
        budget_metrics = set(budget["ratchet"]["metrics"])
        self.assertEqual(
            budget_metrics,
            set(ux.CHECKED_METRICS),
            msg=(
                "预算棘轮指标集合与 CHECKED_METRICS 不一致；"
                f"仅在预算：{sorted(budget_metrics - set(ux.CHECKED_METRICS))}；"
                f"仅在脚本：{sorted(set(ux.CHECKED_METRICS) - budget_metrics)}"
            ),
        )
        self.assertEqual(
            set(ux.CHECKED_METRICS) & set(ux.INFO_METRICS),
            set(),
            msg="CHECKED_METRICS 与 INFO_METRICS 不得重叠",
        )
        produced = set(self.empty_allowlist_scan["metrics"])
        expected = set(ux.CHECKED_METRICS) | set(ux.INFO_METRICS)
        self.assertEqual(
            produced,
            expected,
            msg=(
                "scan_ui 产出的指标未归类；"
                f"多出：{sorted(produced - expected)}；缺少：{sorted(expected - produced)}。"
                "新增受约束指标必须同时进入 CHECKED_METRICS、ux-static-budget.json 与本自测"
            ),
        )

    def test_ci_and_preflight_wire_selftest_and_ratchet(self) -> None:
        workflow = (REPO_ROOT / ".github/workflows/android-ci.yml").read_text(encoding="utf-8")
        self.assertIn(SELFTEST_COMMAND, workflow)
        self.assertIn(RATCHET_COMMAND, workflow)
        build_job = workflow.split("\n  instrumented:", 1)[0]
        ordered_markers = [
            "python3 scripts/design-adoption-audit.py --check",
            SELFTEST_COMMAND,
            RATCHET_COMMAND,
            "./gradlew :app:detekt :app:ktlintCheck",
        ]
        positions = []
        for marker in ordered_markers:
            self.assertIn(marker, build_job, msg=f"build job 缺少步骤：{marker}")
            positions.append(build_job.index(marker))
        self.assertEqual(
            positions,
            sorted(positions),
            msg="UX 静态审计自测与棘轮必须位于 design-adoption 之后、detekt/ktlint 之前",
        )
        preflight = (REPO_ROOT / "scripts/preflight.sh").read_text(encoding="utf-8")
        self.assertIn(SELFTEST_COMMAND, preflight)
        self.assertIn(RATCHET_COMMAND, preflight)

    def test_gate_document_covers_contract(self) -> None:
        gate_document = REPO_ROOT / "docs/backlog/audits/ux-static-audit-gate.md"
        self.assertTrue(gate_document.is_file(), msg="缺少门禁文档 docs/backlog/audits/ux-static-audit-gate.md")
        text = gate_document.read_text(encoding="utf-8")
        for metric in ux.CHECKED_METRICS:
            self.assertIn(metric, text, msg=f"门禁文档缺少受约束指标：{metric}")
        for kind, entries in ux.ALLOWLISTS.items():
            for relative in entries:
                self.assertIn(relative, text, msg=f"门禁文档缺少白名单条目：{kind}:{relative}")
        self.assertIn("scripts/tests/test_ux_static_audit.py", text)


if __name__ == "__main__":
    unittest.main()
