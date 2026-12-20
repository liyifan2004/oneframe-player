#!/usr/bin/env python3
"""一格 OneFrame 只读 UX 静态扫描与预算门禁（R1A-02 / R1A-06）。

扫描 app/src/main/java/com/liyifan/oneframe/ui 与字符串资源，统计可机械复跑的
UX 静态指标，并可对照 docs/backlog/audits/ux-static-budget.json 做棘轮预算校验。

用法：
  python3 scripts/ux-static-audit.py                     扫描并打印摘要
  python3 scripts/ux-static-audit.py --json              打印结构化 JSON
  python3 scripts/ux-static-audit.py --write-report      写入归档报告（Markdown + JSON）
  python3 scripts/ux-static-audit.py --check             按预算校验，失败退出码 1
  python3 scripts/ux-static-audit.py --check --write-report
  python3 scripts/ux-static-audit.py --budget path.json  指定预算文件
  python3 scripts/ux-static-audit.py --root path/to/repo 指定被扫描仓库根目录

约束：
  - 仅使用 Python 标准库；除 --write-report 外不写任何文件。
  - 不运行 Gradle、不编译、不访问网络。
  - 白名单逐条注明原因；新增命中默认受预算上限约束，只允许下降。
"""
from __future__ import annotations

import argparse
import html
import json
import pathlib
import re
import sys
from dataclasses import dataclass, field

ROOT = pathlib.Path(__file__).resolve().parent.parent
DEFAULT_BUDGET = ROOT / "docs/backlog/audits/ux-static-budget.json"

SEPARATOR_TOKENS = (" · ", "·", " | ", "｜", " • ", "•")
LONG_STRING_THRESHOLD = 120

# 逐条白名单：路径相对 ui/ 根；原因必须写明“为什么不是缺陷”。
# 自测 scripts/tests/test_ux_static_audit.py 断言每条路径仍存在且仍命中对应判据。
ALLOWLISTS: dict[str, dict[str, str]] = {
    "separator_literals": {
        "player/PlayerExternalSubtitle.kt": "兼容旧版持久化标签「中文 · 文件名」的分隔符解析，不拼装新界面文案",
        "player/PlayerTrackEffects.kt": "轨道标签内部拼接分隔符（语言名 + 文件名/轨道描述），显示文案由资源与轨道策略约束",
        "about/AboutScreen.kt": "开源许可列表项目符号「•」，非文案拼接分隔符",
    },
    "horizontal_scroll": {
        "components/BreadcrumbBar.kt": "面包屑路径超长时单行横向滚动并随焦点自动滚动，属于设计允许的边界例外",
        "player/PlayerBottomChrome.kt": "底栏工具行宽度不足时横向滚动且首屏保留锁定、音轨字幕、定时、音量、倍速五个必显入口，播放队列置于末尾滚动可达，每个按钮保持 48dp 热区不压缩",
    },
    "raw_snackbar_host": {
        "components/AppSnackbarHost.kt": "AppSnackbarHost 唯一允许直接调用 Material3 SnackbarHost/Snackbar 的主题化宿主实现",
    },
}


@dataclass(frozen=True)
class AuditPaths:
    """扫描上下文：所有路径由仓库根目录派生，白名单可注入，供自测在临时夹具目录复跑判据。"""

    root: pathlib.Path
    allowlists: dict[str, dict[str, str]] = field(
        default_factory=lambda: {kind: dict(entries) for kind, entries in ALLOWLISTS.items()}
    )

    @classmethod
    def from_root(
        cls,
        root: pathlib.Path,
        allowlists: dict[str, dict[str, str]] | None = None,
    ) -> "AuditPaths":
        resolved = pathlib.Path(root).resolve()
        resolved_allowlists = (
            {kind: dict(entries) for kind, entries in ALLOWLISTS.items()}
            if allowlists is None
            else {kind: dict(entries) for kind, entries in allowlists.items()}
        )
        return cls(root=resolved, allowlists=resolved_allowlists)

    @property
    def ui_root(self) -> pathlib.Path:
        return self.root / "app/src/main/java/com/liyifan/oneframe/ui"

    @property
    def res_root(self) -> pathlib.Path:
        return self.root / "app/src/main/res"

    @property
    def flow_doc(self) -> pathlib.Path:
        return self.root / "docs/flow-audit.md"

    @property
    def report_md(self) -> pathlib.Path:
        return self.root / "docs/backlog/audits/ux-static-audit-report.md"

    @property
    def report_json(self) -> pathlib.Path:
        return self.root / "docs/backlog/audits/ux-static-audit-report.json"


DEFAULT_PATHS = AuditPaths.from_root(ROOT)
UI_ROOT = DEFAULT_PATHS.ui_root
RES_ROOT = DEFAULT_PATHS.res_root
FLOW_DOC = DEFAULT_PATHS.flow_doc
REPORT_MD = DEFAULT_PATHS.report_md
REPORT_JSON = DEFAULT_PATHS.report_json

# @Preview 样张画廊（文件名以 Previews.kt 结尾）：示例文案不进入生产界面，不计入硬编码可见文案与分隔符。
def is_preview_gallery(relative: str) -> bool:
    return relative.endswith("Previews.kt")


# 预算中约束的计数指标（全部来自本脚本可复现扫描）。
CHECKED_METRICS = (
    "empty_state_calls",
    "empty_state_actions_without_primary_button",
    "raw_snackbar_host_calls",
    "raw_snackbar_component_calls",
    "hardcoded_separator_literals",
    "hardcoded_visible_copy_literals",
    "long_string_resources_over_120_chars",
    "sub_48dp_literal_sizes",
    "bare_icon_button_calls",
    "clickable_calls_without_role",
    "disallowed_horizontal_scroll",
    "lazy_row_usages",
    "live_region_declarations",
    "heading_declarations",
    "bare_dp_literals_outside_theme",
)

# 仅作说明、不受预算棘轮约束的计数指标；自测断言 scan_ui 输出的指标集合恰为两类并集。
INFO_METRICS = (
    "ui_kotlin_files",
    "ui_lines_of_code",
    "empty_state_forwarded_actions",
    "snackbar_host_uses",
    "show_snackbar_calls",
    "horizontal_scroll_usages",
    "allowlisted_separator_files",
    "allowlisted_horizontal_scroll_files",
    "allowlisted_raw_snackbar_files",
)


class Finding(dict):
    """可 JSON 序列化的单条命中：path:line + evidence。"""


def finding(relative: str, line: int, evidence: str) -> Finding:
    return Finding(path=relative, line=line, evidence=evidence.strip())


def strip_comments(source: str) -> str:
    """剥离注释（含嵌套块注释），保留字符串与换行位置。"""
    out: list[str] = []
    index = 0
    length = len(source)
    while index < length:
        char = source[index]
        if char == "/" and index + 1 < length and source[index + 1] == "/":
            while index < length and source[index] != "\n":
                out.append(" ")
                index += 1
            continue
        if char == "/" and index + 1 < length and source[index + 1] == "*":
            depth = 1
            out.append("  ")
            index += 2
            while index < length and depth > 0:
                if source[index] == "/" and index + 1 < length and source[index + 1] == "*":
                    depth += 1
                    out.append("  ")
                    index += 2
                elif source[index] == "*" and index + 1 < length and source[index + 1] == "/":
                    depth -= 1
                    out.append("  ")
                    index += 2
                else:
                    out.append("\n" if source[index] == "\n" else " ")
                    index += 1
            continue
        if char == '"' and source[index:index + 3] == '"""':
            out.append('"""')
            index += 3
            while index < length:
                if source[index:index + 3] == '"""':
                    out.append('"""')
                    index += 3
                    break
                out.append("\n" if source[index] == "\n" else source[index])
                index += 1
            continue
        if char in ('"', "'"):
            quote = char
            out.append(char)
            index += 1
            while index < length:
                current = source[index]
                if current == "\\" and index + 1 < length:
                    out.append(source[index:index + 2])
                    index += 2
                    continue
                out.append(current)
                index += 1
                if current == quote or current == "\n":
                    break
            continue
        out.append(char)
        index += 1
    return "".join(out)


def mask_non_code(source: str) -> str:
    """在 strip_comments 基础上把字符串与字符字面量内容替换为空格，保留换行与括号结构。"""
    stripped = strip_comments(source)
    out: list[str] = []
    index = 0
    length = len(stripped)
    while index < length:
        char = stripped[index]
        if stripped[index:index + 3] == '"""':
            out.append("   ")
            index += 3
            while index < length:
                if stripped[index:index + 3] == '"""':
                    out.append("   ")
                    index += 3
                    break
                out.append("\n" if stripped[index] == "\n" else " ")
                index += 1
            continue
        if char in ('"', "'"):
            quote = char
            out.append(" ")
            index += 1
            while index < length:
                current = stripped[index]
                if current == "\\" and index + 1 < length:
                    if stripped[index + 1] == "\n":
                        out.append(" \n")
                    else:
                        out.append("  ")
                    index += 2
                    continue
                if current == "\n":
                    out.append("\n")
                    index += 1
                    break
                out.append(" ")
                index += 1
                if current == quote:
                    break
            continue
        out.append(char)
        index += 1
    return "".join(out)


def string_literals(line: str) -> list[str]:
    """提取一行中的普通字符串字面量（跳过字符字面量与转义）。"""
    literals: list[str] = []
    index = 0
    length = len(line)
    while index < length:
        char = line[index]
        if char == "'":
            index += 1
            while index < length and line[index] != "'":
                index += 2 if line[index] == "\\" else 1
            index += 1
            continue
        if char == '"':
            index += 1
            buffer: list[str] = []
            while index < length and line[index] != '"':
                if line[index] == "\\" and index + 1 < length:
                    buffer.append(line[index:index + 2])
                    index += 2
                else:
                    buffer.append(line[index])
                    index += 1
            index += 1
            literals.append("".join(buffer))
            continue
        index += 1
    return literals


def balanced_block(masked: str, open_index: int) -> tuple[str, int]:
    """从括号起始位置取平衡调用块（含括号）；返回 (block, end_index)。"""
    depth = 0
    for index in range(open_index, len(masked)):
        char = masked[index]
        if char == "(":
            depth += 1
        elif char == ")":
            depth -= 1
            if depth == 0:
                return masked[open_index:index + 1], index + 1
    return masked[open_index:], len(masked)


def call_arguments(call_block: str) -> list[str]:
    """拆出单层调用括号内的顶层实参，忽略嵌套圆括号、花括号与方括号。"""
    inner = call_block.strip()
    if inner.startswith("("):
        inner = inner[1:]
    if inner.endswith(")"):
        inner = inner[:-1]
    arguments: list[str] = []
    depth = 0
    start = 0
    for index, char in enumerate(inner):
        if char in "([{":
            depth += 1
        elif char in ")]}":
            depth -= 1
        elif char == "," and depth == 0:
            arguments.append(inner[start:index].strip())
            start = index + 1
    tail = inner[start:].strip()
    if tail:
        arguments.append(tail)
    return arguments


def is_primary_app_button(call_block: str) -> bool:
    """判断 AppButton(...) 调用是否为 Primary 变体。

    AppButton 的 variant 默认值为 AppButtonVariant.Primary；显式传入非 Primary
    变体或按位置传入非 Primary 变体均判定为否。参数块来自 mask_non_code 输出，
    字符串与注释已被替换为空白。
    """
    positional_index = 0
    saw_named = False
    for argument in call_arguments(call_block):
        named = re.match(r"^([A-Za-z_]\w*)\s*=(?!=)", argument) if argument else None
        if named:
            saw_named = True
            if named.group(1) == "variant":
                value = argument.split("=", 1)[1].strip()
                return re.fullmatch(r"(?:[A-Za-z_]\w*\.)*AppButtonVariant\.Primary", value) is not None
            continue
        if not saw_named:
            # 字符串实参在 mask_non_code 后为空串，仍须占一个位置参数槽位。
            positional_index += 1
            if positional_index == 4:
                return re.fullmatch(r"(?:[A-Za-z_]\w*\.)*AppButtonVariant\.Primary", argument) is not None
    return True


def has_primary_action_button(block: str) -> bool:
    """空态 action 块内是否包含主操作按钮：旧 AppPrimaryButton 或 Primary 变体 AppButton。"""
    if re.search(r"\bAppPrimaryButton\s*\(", block):
        return True
    for match in re.finditer(r"\bAppButton\s*\(", block):
        call_block, _ = balanced_block(block, match.end() - 1)
        if is_primary_app_button(call_block):
            return True
    return False


def line_of(source: str, offset: int) -> int:
    return source.count("\n", 0, offset) + 1


def line_text(source: str, line_number: int) -> str:
    lines = source.splitlines()
    if 1 <= line_number <= len(lines):
        return lines[line_number - 1].strip()
    return ""


def is_allowed(kind: str, relative: str, paths: AuditPaths) -> bool:
    return relative in paths.allowlists.get(kind, {})


def scan_ui(paths: AuditPaths | None = None) -> dict:
    paths = paths or DEFAULT_PATHS
    ui_root = paths.ui_root
    res_root = paths.res_root
    metrics = {
        "ui_kotlin_files": 0,
        "ui_lines_of_code": 0,
        "empty_state_calls": 0,
        "empty_state_actions_without_primary_button": 0,
        "empty_state_forwarded_actions": 0,
        "raw_snackbar_host_calls": 0,
        "raw_snackbar_component_calls": 0,
        "snackbar_host_uses": 0,
        "show_snackbar_calls": 0,
        "hardcoded_separator_literals": 0,
        "hardcoded_visible_copy_literals": 0,
        "long_string_resources_over_120_chars": 0,
        "sub_48dp_literal_sizes": 0,
        "bare_icon_button_calls": 0,
        "clickable_calls_without_role": 0,
        "horizontal_scroll_usages": 0,
        "disallowed_horizontal_scroll": 0,
        "lazy_row_usages": 0,
        "live_region_declarations": 0,
        "heading_declarations": 0,
        "bare_dp_literals_outside_theme": 0,
    }
    findings: dict[str, list[Finding]] = {
        "empty_state_actions_without_primary_button": [],
        "raw_snackbar_host_calls": [],
        "raw_snackbar_component_calls": [],
        "hardcoded_separator_literals": [],
        "hardcoded_visible_copy_literals": [],
        "sub_48dp_literal_sizes": [],
        "bare_icon_button_calls": [],
        "clickable_calls_without_role": [],
        "disallowed_horizontal_scroll": [],
    }

    sources = sorted(ui_root.rglob("*.kt")) if ui_root.exists() else []
    if not sources:
        raise SystemExit(f"找不到 UI 源码目录或目录为空：{ui_root}")

    raw_dp_re = re.compile(r"(?<![\w.])\d+(?:\.\d+)?\.dp\b")
    long_copy_re = re.compile(
        r"\b(?:Text|AppButton|AppPrimaryButton|AppSecondaryButton|AppTextButton)\s*\(\s*\"([^\"]*)\""
    )
    text_arg_re = re.compile(r"\b(?:text|title|label|description)\s*=\s*\"([^\"]*)\"")
    cjk_re = re.compile(r"[\u4e00-\u9fff]")

    for path in sources:
        relative = path.relative_to(ui_root).as_posix()
        source = path.read_text(encoding="utf-8")
        stripped = strip_comments(source)
        masked = mask_non_code(source)
        metrics["ui_kotlin_files"] += 1
        metrics["ui_lines_of_code"] += len(source.splitlines())

        # 1) EmptyState 数量与主按钮规则；转发 action 变量单独统计，不误报包装器。
        for match in re.finditer(r"\bEmptyState\s*\(", masked):
            prefix = masked[max(0, match.start() - 8):match.start()]
            if re.search(r"\bfun\s+$", prefix):
                continue
            metrics["empty_state_calls"] += 1
            block, _ = balanced_block(masked, match.end() - 1)
            action_match = re.search(r"\baction\s*=\s*(\S)", block)
            if not action_match:
                continue
            value_start = action_match.group(1)
            if value_start == "{":
                if not has_primary_action_button(block):
                    line_number = line_of(masked, match.start())
                    metrics["empty_state_actions_without_primary_button"] += 1
                    findings["empty_state_actions_without_primary_button"].append(
                        finding(relative, line_number, line_text(source, line_number))
                    )
            elif value_start == "a" and re.search(r"\baction\s*=\s*action\b", block):
                metrics["empty_state_forwarded_actions"] += 1

        # 2) Snackbar 统一宿主与裸调用。
        for match in re.finditer(r"(?<![\w])SnackbarHost\s*\(", masked):
            line_number = line_of(masked, match.start())
            if not is_allowed("raw_snackbar_host", relative, paths):
                metrics["raw_snackbar_host_calls"] += 1
                findings["raw_snackbar_host_calls"].append(
                    finding(relative, line_number, line_text(source, line_number))
                )
        for match in re.finditer(r"(?<![\w])Snackbar\s*\(", masked):
            line_number = line_of(masked, match.start())
            if not is_allowed("raw_snackbar_host", relative, paths):
                metrics["raw_snackbar_component_calls"] += 1
                findings["raw_snackbar_component_calls"].append(
                    finding(relative, line_number, line_text(source, line_number))
                )
        metrics["snackbar_host_uses"] += len(
            re.findall(r"\b(?:AppSnackbarHost|AppUndoSnackbarHost)\s*\(", masked)
        )
        metrics["show_snackbar_calls"] += len(re.findall(r"\bshowSnackbar\s*\(", masked))

        # 3) 硬编码分隔符与可见文案字面量（DesignSystemPreviews 为静态样张，不计可见文案）。
        for line_number, line in enumerate(stripped.splitlines(), 1):
            for literal in string_literals(line):
                if is_allowed("separator_literals", relative, paths) or is_preview_gallery(relative):
                    continue
                if any(token in literal for token in SEPARATOR_TOKENS):
                    metrics["hardcoded_separator_literals"] += 1
                    findings["hardcoded_separator_literals"].append(
                        finding(relative, line_number, line)
                    )
            if not is_preview_gallery(relative):
                for regex in (long_copy_re, text_arg_re):
                    for match in regex.finditer(line):
                        literal = match.group(1)
                        if "${" in literal:
                            continue
                        if cjk_re.search(literal):
                            metrics["hardcoded_visible_copy_literals"] += 1
                            findings["hardcoded_visible_copy_literals"].append(
                                finding(relative, line_number, line)
                            )
                            break

        # 4) 触控目标与可点击语义：裸 IconButton、小于 48dp 的字面尺寸、clickable 缺 role。
        for match in re.finditer(r"(?<![\w])IconButton\s*\(", masked):
            line_number = line_of(masked, match.start())
            metrics["bare_icon_button_calls"] += 1
            findings["bare_icon_button_calls"].append(
                finding(relative, line_number, line_text(source, line_number))
            )
        if not relative.startswith("theme/"):
            for match in re.finditer(
                r"(?:size|requiredSize|width|height|heightIn|widthIn|minWidth|minHeight)\s*\(\s*(?:min\s*=\s*)?(\d+(?:\.\d+)?)\.dp",
                masked,
            ):
                if float(match.group(1)) < 48.0:
                    line_number = line_of(masked, match.start())
                    metrics["sub_48dp_literal_sizes"] += 1
                    findings["sub_48dp_literal_sizes"].append(
                        finding(relative, line_number, line_text(source, line_number))
                    )
            metrics["bare_dp_literals_outside_theme"] += len(raw_dp_re.findall(masked))
        for match in re.finditer(r"\.(?:clickable|combinedClickable|selectable)\s*\(", masked):
            block, _ = balanced_block(masked, match.end() - 1)
            if not re.search(r"\brole\s*=", block):
                line_number = line_of(masked, match.start())
                metrics["clickable_calls_without_role"] += 1
                findings["clickable_calls_without_role"].append(
                    finding(relative, line_number, line_text(source, line_number))
                )

        # 5) 横向滚动、liveRegion 与 heading 语义。
        for match in re.finditer(r"\bhorizontalScroll\s*\(", masked):
            metrics["horizontal_scroll_usages"] += 1
            if not is_allowed("horizontal_scroll", relative, paths):
                line_number = line_of(masked, match.start())
                metrics["disallowed_horizontal_scroll"] += 1
                findings["disallowed_horizontal_scroll"].append(
                    finding(relative, line_number, line_text(source, line_number))
                )
        metrics["lazy_row_usages"] += len(re.findall(r"\bLazyRow\s*\(", masked))
        metrics["live_region_declarations"] += len(re.findall(r"\bliveRegion\s*=", masked))
        metrics["heading_declarations"] += len(re.findall(r"\bheading\s*\(\s*\)", masked))

    # 6) 字符串资源过长文案（同一 key 取各 locale 最长值，只计 values*/strings*.xml）。
    longest_by_key: dict[str, tuple[int, str, str]] = {}
    long_entries: list[dict[str, object]] = []
    strings_re = re.compile(r"<string\s+name=\"([^\"]+)\"[^>]*>(.*?)</string>", re.S)
    for path in sorted(res_root.glob("values*/strings*.xml")):
        text = path.read_text(encoding="utf-8")
        for match in strings_re.finditer(text):
            name = match.group(1)
            value = html.unescape(re.sub(r"<[^>]+>", "", match.group(2))).strip()
            previous = longest_by_key.get(name)
            if previous is None or len(value) > previous[0]:
                longest_by_key[name] = (len(value), name, path.relative_to(paths.root).as_posix())
    for length, name, file_name in sorted(longest_by_key.values(), key=lambda item: (-item[0], item[1])):
        if length > LONG_STRING_THRESHOLD:
            metrics["long_string_resources_over_120_chars"] += 1
            long_entries.append({"name": name, "length": length, "file": file_name})

    metrics["allowlisted_separator_files"] = len(paths.allowlists.get("separator_literals", {}))
    metrics["allowlisted_horizontal_scroll_files"] = len(paths.allowlists.get("horizontal_scroll", {}))
    metrics["allowlisted_raw_snackbar_files"] = len(paths.allowlists.get("raw_snackbar_host", {}))
    return {
        "schema": 1,
        "source": "scripts/ux-static-audit.py",
        "metrics": metrics,
        "findings": findings,
        "long_string_resources": long_entries,
        "allowlists": paths.allowlists,
    }


def parse_flow_audit_budgets(paths: AuditPaths | None = None) -> list[dict[str, object]]:
    """解析 docs/flow-audit.md 核心旅程表，读取基线预算列（点击/字段/字符/页面）。"""
    paths = paths or DEFAULT_PATHS
    flow_doc = paths.flow_doc
    if not flow_doc.exists():
        return []
    journeys: list[dict[str, object]] = []
    for line in flow_doc.read_text(encoding="utf-8").splitlines():
        if not line.startswith("|"):
            continue
        cells = [cell.strip() for cell in line.strip().strip("|").split("|")]
        if len(cells) != 10:
            continue
        first = cells[0]
        match = re.match(r"^(\d+)\s+(.+)$", first)
        if not match:
            continue
        budget_match = re.match(
            r"^≤?(\d+)\s*/\s*≤?(\d+)\s*/\s*≤?(\d+)\s*/\s*≤?(\d+)$",
            cells[9],
        )
        if not budget_match:
            continue
        journeys.append(
            {
                "order": int(match.group(1)),
                "label": match.group(2).strip(),
                "clicks": int(cells[2]),
                "fields": int(cells[3]),
                "characters": int(cells[4]),
                "screens": int(cells[5]),
                "budget_clicks": int(budget_match.group(1)),
                "budget_fields": int(budget_match.group(2)),
                "budget_characters": int(budget_match.group(3)),
                "budget_screens": int(budget_match.group(4)),
            }
        )
    return journeys


def validate_and_compare(
    result: dict,
    budget: dict,
    paths: AuditPaths | None = None,
) -> list[str]:
    paths = paths or DEFAULT_PATHS
    errors: list[str] = []
    if budget.get("schema") != 1:
        errors.append("预算文件 schema 必须为 1")
    if budget.get("source") != "scripts/ux-static-audit.py":
        errors.append("预算文件 source 必须为 scripts/ux-static-audit.py")
    ratchet = budget.get("ratchet")
    if not isinstance(ratchet, dict) or not isinstance(ratchet.get("metrics"), dict):
        errors.append("预算文件缺少 ratchet.metrics")
    else:
        for metric, rule in sorted(ratchet["metrics"].items()):
            if metric not in result["metrics"]:
                errors.append(f"预算约束了未知指标 {metric}")
                continue
            if not isinstance(rule, dict):
                errors.append(f"指标 {metric} 的预算规则必须是对象")
                continue
            value = result["metrics"][metric]
            if "max" in rule and value > rule["max"]:
                errors.append(f"{metric} 超过预算上限：{value} > {rule['max']}")
            if "min" in rule and value < rule["min"]:
                errors.append(f"{metric} 低于预算下限：{value} < {rule['min']}")
        for metric in CHECKED_METRICS:
            if metric not in ratchet["metrics"]:
                errors.append(f"预算未约束关键指标 {metric}")

    flow_budgets = budget.get("flow_budgets")
    if not isinstance(flow_budgets, dict):
        errors.append("预算文件缺少 flow_budgets 对象")
        return errors
    if flow_budgets.get("source") != "docs/flow-audit.md":
        errors.append("flow_budgets.source 必须为 docs/flow-audit.md")
    journeys = flow_budgets.get("journeys")
    if not isinstance(journeys, list) or not journeys:
        errors.append("flow_budgets.journeys 必须是非空数组")
        return errors
    expected_ids = {
        "import_folder",
        "search_play",
        "continue_watching",
        "rename_title",
        "tag_media",
        "change_theme_or_font",
    }
    budget_by_id: dict[str, dict] = {}
    for journey in journeys:
        if not isinstance(journey, dict):
            errors.append("flow_budgets.journeys 条目必须是对象")
            continue
        journey_id = journey.get("id")
        if not isinstance(journey_id, str) or not journey_id:
            errors.append("flow_budgets.journeys 条目缺少 id")
            continue
        if journey_id in budget_by_id:
            errors.append(f"flow_budgets.journeys 存在重复 id：{journey_id}")
        budget_by_id[journey_id] = journey
        for key in ("label", "clicks", "fields", "characters", "screens"):
            if key not in journey:
                errors.append(f"flow 预算 {journey_id} 缺少字段 {key}")
        for key in ("clicks", "fields", "characters", "screens"):
            value = journey.get(key)
            if not isinstance(value, int) or isinstance(value, bool) or value < 0:
                errors.append(f"flow 预算 {journey_id}.{key} 必须是非负整数")
    missing_ids = sorted(expected_ids - set(budget_by_id))
    extra_ids = sorted(set(budget_by_id) - expected_ids)
    if missing_ids:
        errors.append(f"flow 预算缺少核心旅程：{', '.join(missing_ids)}")
    if extra_ids:
        errors.append(f"flow 预算包含未定义旅程：{', '.join(extra_ids)}")

    doc_journeys = parse_flow_audit_budgets(paths)
    if len(doc_journeys) != len(budget_by_id):
        errors.append(
            f"docs/flow-audit.md 解析到 {len(doc_journeys)} 条旅程，预算文件有 {len(budget_by_id)} 条"
        )
    label_to_id: dict[str, str] = {}
    for journey_id, journey in budget_by_id.items():
        label = journey.get("label")
        if isinstance(label, str):
            label_to_id[label] = journey_id
    seen_labels: set[str] = set()
    for doc_journey in doc_journeys:
        label = str(doc_journey["label"])
        seen_labels.add(label)
        journey_id = label_to_id.get(label)
        if journey_id is None:
            errors.append(f"docs/flow-audit.md 旅程「{label}」不在预算配置中")
            continue
        budget_journey = budget_by_id[journey_id]
        for key in ("clicks", "fields", "characters", "screens"):
            doc_value = doc_journey[key]
            budget_value = doc_journey[f"budget_{key}"]
            if doc_value != budget_value:
                errors.append(
                    f"docs/flow-audit.md 旅程「{label}」实际 {key}={doc_value} 与预算列 {budget_value} 不一致"
                )
            configured = budget_journey.get(key)
            if configured != budget_value:
                errors.append(
                    f"flow 预算 {journey_id}.{key}={configured} 与 docs/flow-audit.md 预算 {budget_value} 不一致"
                )
    for journey_id, journey in budget_by_id.items():
        label = journey.get("label")
        if isinstance(label, str) and label not in seen_labels:
            errors.append(f"flow 预算 {journey_id} 的 label「{label}」在 docs/flow-audit.md 中不存在")
    return errors


def render_markdown(result: dict, budget_status: dict | None, paths: AuditPaths | None = None) -> str:
    paths = paths or DEFAULT_PATHS
    metrics = result["metrics"]
    findings = result["findings"]
    try:
        ui_source = paths.ui_root.relative_to(paths.root).as_posix()
    except ValueError:
        ui_source = str(paths.ui_root)
    lines = [
        "# 一格 OneFrame · UX 静态扫描与预算报告",
        "",
        f"> 由 `scripts/ux-static-audit.py --write-report` 只读生成；源码根 `{ui_source}`。",
        "> 归档文件：`docs/backlog/audits/ux-static-audit-report.md` 与 `.json`。",
        "",
        "## 指标总览",
        "",
        "| 指标 | 当前值 | 说明 |",
        "|---|---:|---|",
        f"| `ui_kotlin_files` | {metrics['ui_kotlin_files']} | UI Kotlin 文件数 |",
        f"| `ui_lines_of_code` | {metrics['ui_lines_of_code']} | UI Kotlin 代码行数（含注释） |",
        f"| `empty_state_calls` | {metrics['empty_state_calls']} | `EmptyState(` 调用点数量 |",
        f"| `empty_state_actions_without_primary_button` | {metrics['empty_state_actions_without_primary_button']} | `action = {{ ... }}` 内未使用主操作按钮（`AppButton` 省略 variant 或 `AppButtonVariant.Primary`，或旧 `AppPrimaryButton`）的空态数 |",
        f"| `empty_state_forwarded_actions` | {metrics['empty_state_forwarded_actions']} | 包装器转发 `action = action` 的空态数 |",
        f"| `raw_snackbar_host_calls` | {metrics['raw_snackbar_host_calls']} | 统一宿主外直接使用 Material3 `SnackbarHost(` 次数 |",
        f"| `raw_snackbar_component_calls` | {metrics['raw_snackbar_component_calls']} | 统一宿主外直接使用 Material3 `Snackbar(` 次数 |",
        f"| `snackbar_host_uses` | {metrics['snackbar_host_uses']} | `AppSnackbarHost` / `AppUndoSnackbarHost` 调用次数 |",
        f"| `show_snackbar_calls` | {metrics['show_snackbar_calls']} | `showSnackbar(` 调用次数 |",
        f"| `hardcoded_separator_literals` | {metrics['hardcoded_separator_literals']} | 白名单外硬编码分隔符字面量（`·`、`|`、`•` 等） |",
        f"| `hardcoded_visible_copy_literals` | {metrics['hardcoded_visible_copy_literals']} | 生产界面 `Text` / 按钮组件位置参数中文文案与 `text/title/label/description` 中文字面量 |",
        f"| `long_string_resources_over_120_chars` | {metrics['long_string_resources_over_120_chars']} | 单资源 key 各 locale 最长值超过 {LONG_STRING_THRESHOLD} 字符的数量 |",
        f"| `sub_48dp_literal_sizes` | {metrics['sub_48dp_literal_sizes']} | 尺寸字面量小于 48dp（触控基线）数量 |",
        f"| `bare_icon_button_calls` | {metrics['bare_icon_button_calls']} | 裸 Material3 `IconButton(` 数量（应改用 `AppFocusIconButton`） |",
        f"| `clickable_calls_without_role` | {metrics['clickable_calls_without_role']} | `.clickable(` / `.combinedClickable(` / `.selectable(` 调用块缺少 `role =` 的数量 |",
        f"| `live_region_declarations` | {metrics['live_region_declarations']} | `liveRegion =` 语义声明数量 |",
        f"| `heading_declarations` | {metrics['heading_declarations']} | `heading()` 语义声明数量 |",
        f"| `horizontal_scroll_usages` | {metrics['horizontal_scroll_usages']} | `horizontalScroll(` 总次数 |",
        f"| `disallowed_horizontal_scroll` | {metrics['disallowed_horizontal_scroll']} | 白名单外横向滚动次数 |",
        f"| `lazy_row_usages` | {metrics['lazy_row_usages']} | `LazyRow(` 次数（首页轨道列表允许） |",
        f"| `bare_dp_literals_outside_theme` | {metrics['bare_dp_literals_outside_theme']} | `ui/theme` 外裸 dp 字面量（与 `DesignSystemGateTest` 互补） |",
        "",
        "## 预算校验",
        "",
    ]
    if budget_status is None:
        lines.append("未指定预算文件，本次仅扫描。")
    elif budget_status["passed"]:
        lines.append(
            f"通过：`{budget_status['budget']}` 全部静态指标阈值与 "
            f"{budget_status['journeys']} 条 flow 预算一致。"
        )
    else:
        lines.append(f"失败：`{budget_status['budget']}` 共 {len(budget_status['errors'])} 项：")
        lines.append("")
        for error in budget_status["errors"]:
            lines.append(f"- {error}")

    lines.extend(["", "## 违例明细（findings）", ""])
    any_finding = False
    for category, entries in findings.items():
        if not entries:
            continue
        any_finding = True
        lines.append(f"### `{category}`（{len(entries)}）")
        lines.append("")
        for entry in entries:
            lines.append(f"- `{entry['path']}:{entry['line']}`：`{entry['evidence']}`")
        lines.append("")
    if not any_finding:
        lines.append("全部受约束类别为 0 命中。")
        lines.append("")

    lines.extend(["## 白名单（每条注明原因）", ""])
    for kind, entries in result["allowlists"].items():
        if not entries:
            continue
        lines.append(f"### `{kind}`")
        lines.append("")
        for relative, reason in entries.items():
            lines.append(f"- `ui/{relative}`：{reason}")
        lines.append("")

    lines.extend(["## 核心旅程预算（与 docs/flow-audit.md 对齐）", ""])
    doc_journeys = parse_flow_audit_budgets(paths)
    if doc_journeys:
        lines.append("| 旅程 | 点击 | 字段 | 字符 | 页面 | 预算（点击 / 字段 / 字符 / 页面） |")
        lines.append("|---|---:|---:|---:|---:|---|")
        for journey in doc_journeys:
            lines.append(
                f"| {journey['order']} {journey['label']} | {journey['clicks']} | {journey['fields']} | "
                f"{journey['characters']} | {journey['screens']} | "
                f"≤{journey['budget_clicks']} / {journey['budget_fields']} / "
                f"{journey['budget_characters']} / ≤{journey['budget_screens']} |"
            )
    else:
        lines.append("未能解析 docs/flow-audit.md 旅程表。")
    lines.extend(["", "## 复跑方式", "", "```bash", "python3 scripts/ux-static-audit.py --check", "python3 scripts/ux-static-audit.py --write-report", "```", ""])
    return "\n".join(lines)


def print_summary(result: dict, budget_status: dict | None) -> None:
    metrics = result["metrics"]
    print("UX 静态扫描（ui/）：")
    for metric in CHECKED_METRICS:
        print(f"  {metric}: {metrics[metric]}")
    print(f"  ui_kotlin_files: {metrics['ui_kotlin_files']} ({metrics['ui_lines_of_code']} 行)")
    if budget_status is not None:
        status = "通过" if budget_status["passed"] else "失败"
        print(f"预算校验（{budget_status['budget']}）：{status}")
        for error in budget_status["errors"]:
            print(f"- {error}", file=sys.stderr)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="一格 OneFrame 只读 UX 静态扫描与预算门禁")
    parser.add_argument("--json", action="store_true", help="打印结构化 JSON")
    parser.add_argument("--write-report", action="store_true", help="写入归档 Markdown 与 JSON 报告")
    parser.add_argument("--check", action="store_true", help="按预算文件校验指标与 flow 预算，失败退出码 1")
    parser.add_argument("--budget", type=pathlib.Path, default=None, help="预算 JSON 路径")
    parser.add_argument("--root", type=pathlib.Path, default=ROOT, help="被扫描仓库根目录（默认脚本所在仓库）")
    args = parser.parse_args(argv)

    paths = AuditPaths.from_root(args.root)
    budget_path = (
        args.budget
        if args.budget is not None
        else paths.root / "docs/backlog/audits/ux-static-budget.json"
    )
    result = scan_ui(paths)
    budget_status: dict | None = None
    exit_code = 0
    if args.check or budget_path.exists():
        if not budget_path.exists():
            if args.check:
                print(f"缺少预算文件：{budget_path}", file=sys.stderr)
                return 1
        else:
            try:
                budget = json.loads(budget_path.read_text(encoding="utf-8"))
            except json.JSONDecodeError as error:
                print(f"预算文件不是合法 JSON：{budget_path}：{error}", file=sys.stderr)
                return 1
            except OSError as error:
                print(f"无法读取预算文件：{budget_path}：{error}", file=sys.stderr)
                return 1
            if not isinstance(budget, dict):
                print(f"预算文件顶层必须是 JSON 对象：{budget_path}", file=sys.stderr)
                return 1
            errors = validate_and_compare(result, budget, paths)
            try:
                budget_label = budget_path.resolve().relative_to(paths.root).as_posix()
            except ValueError:
                budget_label = str(budget_path)
            budget_status = {
                "budget": budget_label,
                "passed": not errors,
                "errors": errors,
                "journeys": len(budget.get("flow_budgets", {}).get("journeys", []))
                if isinstance(budget.get("flow_budgets"), dict)
                else 0,
            }
            if errors and args.check:
                exit_code = 1
            result["budget"] = budget_status

    if args.write_report:
        paths.report_md.parent.mkdir(parents=True, exist_ok=True)
        paths.report_json.write_text(
            json.dumps(result, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )
        paths.report_md.write_text(render_markdown(result, budget_status, paths), encoding="utf-8")
        print(
            f"已写入归档报告：{paths.report_md.relative_to(paths.root)} 与 "
            f"{paths.report_json.relative_to(paths.root)}"
        )

    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    elif not args.write_report or args.check:
        print_summary(result, budget_status)

    if args.check and exit_code != 0:
        print(f"UX 预算门禁失败：共 {len(budget_status['errors']) if budget_status else 0} 项", file=sys.stderr)
    return exit_code


if __name__ == "__main__":
    raise SystemExit(main())
