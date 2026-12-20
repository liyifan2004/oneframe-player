#!/usr/bin/env python3
"""设计系统采用度只读审计：统计非主题代码的硬编码颜色、dp 字面量、圆角与裸组件，并支持基线棘轮。

用法：
  python3 scripts/design-adoption-audit.py                     打印摘要
  python3 scripts/design-adoption-audit.py --json              打印 JSON
  python3 scripts/design-adoption-audit.py --write-baseline    写入 docs/design-assets/design-adoption-baseline.json
  python3 scripts/design-adoption-audit.py --check             对比基线，只允许指标不恶化
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
UI_ROOT = ROOT / "app/src/main/java/com/liyifan/oneframe/ui"
THEME_DIR = UI_ROOT / "theme"
RES_ROOT = ROOT / "app/src/main/res"
DEFAULT_BASELINE = ROOT / "docs/design-assets/design-adoption-baseline.json"

COUNT_METRICS = (
    "hardcoded_colors",
    "raw_dp_lines",
    "rounded_corner_shape",
    "inline_font_weight",
    "bare_alert_dialog",
    "bare_outlined_text_field",
    "bare_icon_button",
    "xml_literal_colors",
)

LEGACY_METRICS = (
    "legacy_app_colors_refs",
    "legacy_typography_refs",
    "legacy_motion_refs",
    "toast_make_text",
)

ALL_METRICS = COUNT_METRICS + LEGACY_METRICS

# W0 在 ui/components 新建的组件文件（含预览与多选操作条）；这些文件与 ui/notice/ 下所有文件全指标零容忍。
W0_NEW_COMPONENT_FILES = (
    "AppBottomSheet.kt",
    "AppButton.kt",
    "AppCard.kt",
    "AppCheckbox.kt",
    "AppConfirmSheet.kt",
    "AppDownloadProgress.kt",
    "AppHapticModifier.kt",
    "AppHintBubble.kt",
    "AppHudPill.kt",
    "AppIconButton.kt",
    "AppLinearProgress.kt",
    "AppRadio.kt",
    "AppSearchField.kt",
    "AppSlider.kt",
    "AppStatusBanner.kt",
    "AppSwitch.kt",
    "AppTextField.kt",
    "NewComponentsPreviews.kt",
    "SelectionActionBar.kt",
)

HARDCODED_COLOR_RE = re.compile(
    r"\bColor\.(?:White|Black|Red|Green|Blue|Gray|LightGray|DarkGray|Yellow|Cyan|Magenta|Transparent|Unspecified)\b"
    r"|\bColor\(\s*0x[0-9A-Fa-f]+",
)
DP_RE = re.compile(r"\b\d+(?:\.\d+)?\.dp\b")
# 只统计字面量半径的圆角；RoundedCornerShape(AppRadii.card) 这类引用 token 的写法是规范用法，不计数。
ROUNDED_RE = re.compile(r"\bRoundedCornerShape\([^)]*(?:\d+(?:\.\d+)?\.dp\b|\b\d+\s*[,)])")
FONT_WEIGHT_RE = re.compile(r"\bFontWeight\.")
ALERT_DIALOG_RE = re.compile(r"(?<!App)AlertDialog\(")
OUTLINED_FIELD_RE = re.compile(r"(?<!App)OutlinedTextField\(")
ICON_BUTTON_RE = re.compile(r"(?<!App)(?<!AppFocus)IconButton\(")
APP_COLORS_RE = re.compile(r"\bappColors\.")
LOCAL_APP_COLORS_RE = re.compile(r"\bLocalAppColors\b")
# 新色板入口 appDesignPalette 与旧别名 appColors 同为语义 token 引用，两者都计入 token 覆盖率分子。
DESIGN_PALETTE_RE = re.compile(r"\bappDesignPalette\b")
LEGACY_TYPOGRAPHY_RE = re.compile(r"\bAppTypography\.|\bMaterialTheme\.typography\b")
LEGACY_MOTION_RE = re.compile(r"\bMotionDuration\.|\bMotionEasing\.")
TOAST_MAKE_TEXT_RE = re.compile(r"\bToast\.makeText\(")
XML_COLOR_RE = re.compile(r"#[0-9A-Fa-f]{6}(?:[0-9A-Fa-f]{2})?\b")


def mask_kotlin(source: str) -> str:
    """单趟词法遮蔽块注释、行注释与字符串内容，避免注释/文案示例被计数。

    必须单趟从左到右扫描：若先按正则删注释再删字符串，字符串里的 // 或 /* 会被误当注释，
    遮蔽掉同行或跨行后续真实代码，导致漏报。
    """
    out: list[str] = []
    index = 0
    length = len(source)
    while index < length:
        if source.startswith("//", index):
            newline = source.find("\n", index)
            index = length if newline == -1 else newline
        elif source.startswith("/*", index):
            depth = 1
            cursor = index + 2
            while cursor < length and depth > 0:
                if source.startswith("/*", cursor):
                    depth += 1
                    cursor += 2
                elif source.startswith("*/", cursor):
                    depth -= 1
                    cursor += 2
                else:
                    if source[cursor] == "\n":
                        out.append("\n")
                    cursor += 1
            out.append(" ")
            index = cursor
        elif source.startswith('"""', index):
            end = source.find('"""', index + 3)
            end = length if end == -1 else end + 3
            out.append('""')
            out.extend("\n" for char in source[index:end] if char == "\n")
            index = end
        elif source[index] in ('"', "'"):
            quote = source[index]
            cursor = index + 1
            while cursor < length:
                char = source[cursor]
                if char == "\\":
                    cursor += 2
                    continue
                if char == quote:
                    cursor += 1
                    break
                if char == "\n":
                    break
                cursor += 1
            out.append('""' if quote == '"' else "''")
            index = cursor
        else:
            out.append(source[index])
            index += 1
    return "".join(out)


def count_source(text: str) -> dict[str, int]:
    masked = mask_kotlin(text)
    return {
        "hardcoded_colors": len(HARDCODED_COLOR_RE.findall(masked)),
        "raw_dp_lines": sum(1 for line in masked.splitlines() if DP_RE.search(line)),
        "rounded_corner_shape": len(ROUNDED_RE.findall(masked)),
        "inline_font_weight": len(FONT_WEIGHT_RE.findall(masked)),
        "bare_alert_dialog": len(ALERT_DIALOG_RE.findall(masked)),
        "bare_outlined_text_field": len(OUTLINED_FIELD_RE.findall(masked)),
        "bare_icon_button": len(ICON_BUTTON_RE.findall(masked)),
        "legacy_app_colors_refs": len(APP_COLORS_RE.findall(masked)) + len(LOCAL_APP_COLORS_RE.findall(masked)),
        "legacy_typography_refs": len(LEGACY_TYPOGRAPHY_RE.findall(masked)),
        "legacy_motion_refs": len(LEGACY_MOTION_RE.findall(masked)),
        "toast_make_text": len(TOAST_MAKE_TEXT_RE.findall(masked)),
    }


def is_w0_zero_tolerance_file(relative_path: str) -> bool:
    """W0 新建组件文件（ui/components 下显式名单）与 ui/notice/ 下所有文件。"""
    if relative_path.startswith("notice/"):
        return True
    if relative_path.startswith("components/") and relative_path.count("/") == 1:
        return relative_path.split("/", 1)[1] in W0_NEW_COMPONENT_FILES
    return False


def count_xml_colors() -> int:
    total = 0
    if not RES_ROOT.exists():
        return 0
    for path in sorted(RES_ROOT.rglob("*.xml")):
        relative = path.relative_to(RES_ROOT).as_posix()
        if not (
            relative.endswith("widget_colors.xml")
            or relative.startswith("drawable/")
            or relative.startswith("drawable-")
        ):
            continue
        total += len(XML_COLOR_RE.findall(path.read_text(encoding="utf-8")))
    return total


def collect() -> dict:
    totals = {metric: 0 for metric in ALL_METRICS}
    directories: dict[str, dict[str, int]] = {}
    app_colors_refs = 0
    zero_tolerance_violations: list[dict] = []
    if UI_ROOT.exists():
        for path in sorted(UI_ROOT.rglob("*.kt")):
            if THEME_DIR in path.parents:
                continue
            relative_path = path.relative_to(UI_ROOT).as_posix()
            relative = path.relative_to(UI_ROOT).parent.as_posix()
            text = path.read_text(encoding="utf-8")
            masked = mask_kotlin(text)
            counts = count_source(text)
            app_colors_refs += len(APP_COLORS_RE.findall(masked)) + len(DESIGN_PALETTE_RE.findall(masked))
            bucket = directories.setdefault(relative, {metric: 0 for metric in ALL_METRICS})
            for metric, value in counts.items():
                totals[metric] += value
                bucket[metric] += value
                if value > 0 and is_w0_zero_tolerance_file(relative_path):
                    zero_tolerance_violations.append(
                        {"file": relative_path, "metric": metric, "count": value}
                    )
    xml_colors = count_xml_colors()
    totals["xml_literal_colors"] = xml_colors
    directories.setdefault("res", {metric: 0 for metric in ALL_METRICS})["xml_literal_colors"] = xml_colors
    color_denominator = totals["hardcoded_colors"] + app_colors_refs
    token_coverage = 100.0 if color_denominator == 0 else round(app_colors_refs * 100.0 / color_denominator, 2)
    totals["app_colors_refs"] = app_colors_refs
    totals["token_coverage_percent"] = token_coverage
    return {
        "schema": 1,
        "source": "scripts/design-adoption-audit.py",
        "metrics": totals,
        "directories": {key: directories[key] for key in sorted(directories)},
        "zero_tolerance_violations": zero_tolerance_violations,
    }


def print_summary(result: dict) -> None:
    metrics = result["metrics"]
    print("设计系统采用度审计（ui/theme 之外）：")
    for metric in ALL_METRICS:
        print(f"  {metric}: {metrics[metric]}")
    print(f"  语义 token 引用（appColors + appDesignPalette）: {metrics['app_colors_refs']}")
    print(f"  token 覆盖率: {metrics['token_coverage_percent']}%")
    print(f"  W0 新文件零容忍违规: {len(result.get('zero_tolerance_violations', []))}")


def compare(baseline: dict, current: dict) -> list[str]:
    errors: list[str] = []
    base_metrics = baseline.get("metrics", {})
    cur_metrics = current["metrics"]
    for metric in ALL_METRICS:
        before = base_metrics.get(metric)
        after = cur_metrics[metric]
        if before is None:
            errors.append(f"基线缺少指标 {metric}")
        elif after > before:
            errors.append(f"总量 {metric} 超过基线：{after} > {before}")
    before_cov = base_metrics.get("token_coverage_percent")
    after_cov = cur_metrics["token_coverage_percent"]
    if before_cov is None:
        errors.append("基线缺少指标 token_coverage_percent")
    elif after_cov < before_cov:
        errors.append(f"token_coverage_percent 低于基线：{after_cov}% < {before_cov}%")
    base_dirs = baseline.get("directories", {})
    for directory, cur_counts in current["directories"].items():
        base_counts = base_dirs.get(directory)
        if base_counts is None:
            nonzero = [
                f"{metric}={cur_counts.get(metric, 0)}"
                for metric in ALL_METRICS
                if cur_counts.get(metric, 0) > 0
            ]
            if nonzero:
                errors.append(f"新目录 {directory} 不在基线中且存在非零指标：{', '.join(nonzero)}")
            continue
        for metric in ALL_METRICS:
            before = base_counts.get(metric)
            after = cur_counts.get(metric, 0)
            if before is None:
                errors.append(f"基线在目录 {directory} 缺少指标 {metric}")
            elif after > before:
                errors.append(f"{directory}: {metric} 超过基线：{after} > {before}")
    for violation in current.get("zero_tolerance_violations", []):
        errors.append(
            f"W0 新文件零容忍失败：{violation['file']} 的 {violation['metric']} = "
            f"{violation['count']}（要求 0）"
        )
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="设计系统采用度只读审计")
    parser.add_argument("--json", action="store_true", help="输出 JSON")
    parser.add_argument("--write-baseline", action="store_true", help="写入默认基线文件")
    parser.add_argument("--baseline", type=pathlib.Path, default=DEFAULT_BASELINE, help="基线 JSON 路径")
    parser.add_argument("--check", action="store_true", help="对比基线并在恶化时失败")
    args = parser.parse_args()

    result = collect()
    if args.write_baseline:
        args.baseline.parent.mkdir(parents=True, exist_ok=True)
        payload = {key: value for key, value in result.items() if key != "zero_tolerance_violations"}
        args.baseline.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"已写入基线：{args.baseline.relative_to(ROOT)}")
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    elif not args.write_baseline or args.check:
        print_summary(result)
    if args.check:
        if not args.baseline.exists():
            print(f"缺少基线文件：{args.baseline}", file=sys.stderr)
            return 1
        baseline = json.loads(args.baseline.read_text(encoding="utf-8"))
        errors = compare(baseline, result)
        if errors:
            print(f"设计采用度门禁失败：共 {len(errors)} 项违规", file=sys.stderr)
            for error in errors:
                print(f"- {error}", file=sys.stderr)
            return 1
        print(f"设计采用度门禁通过：未超过基线 {args.baseline.relative_to(ROOT)}。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
