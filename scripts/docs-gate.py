#!/usr/bin/env python3
"""GEB 文档同构门禁（只读）：校验 L3 文件头、L2 成员与父链、设计规范版本与主题基线数量。

用法：python3 scripts/docs-gate.py
失败时列出全部问题并以退出码 1 结束；通过时退出码 0。
"""
from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN_JAVA = ROOT / "app/src/main/java"
DESIGN_SYSTEM = ROOT / "docs/design-system.md"
THEME_SCREENS = ROOT / "docs/design-assets/theme-screens"
# 外观基线固定为 3 已解析模式 × 3 强调色 = 9 套外观（跟随系统只解析为浅色或深色，不单独出图）；每套 4 屏（设置/目录网格/首页/音频）+ 6 张字号巡检 = 42 张。
THEME_APPEARANCE_COMBINATIONS = 9
THEME_SCREENS_PER_APPEARANCE = 4
THEME_FONT_SCREENS = 6
EXPECTED_THEME_SCREENS = THEME_APPEARANCE_COMBINATIONS * THEME_SCREENS_PER_APPEARANCE + THEME_FONT_SCREENS

PROTOCOL_PHRASE = "变更时更新此头部，然后检查 CLAUDE.md"
L3_TAGS = ("[INPUT]:", "[OUTPUT]:", "[POS]:", "[PROTOCOL]:")


def read(path: pathlib.Path) -> str:
    return path.read_text(encoding="utf-8")


def check_l3(errors: list[str]) -> None:
    sources = sorted(MAIN_JAVA.rglob("*.kt"))
    if not sources:
        errors.append("未找到主源码 .kt 文件：app/src/main/java")
        return
    for source in sources:
        text = read(source)
        match = re.match(r"\s*/\*(.*?)\*/", text, re.S)
        if not match:
            errors.append(f"L3 缺失：{source.relative_to(ROOT)} 缺少文件头块注释")
            continue
        header = match.group(1)
        for tag in L3_TAGS:
            if tag not in header:
                errors.append(f"L3 缺失：{source.relative_to(ROOT)} 缺少 {tag}")
        if PROTOCOL_PHRASE not in header:
            errors.append(f"L3 缺失：{source.relative_to(ROOT)} 缺少固定 PROTOCOL 文案")


def parse_l2_members(text: str) -> list[str]:
    members: list[str] = []
    in_members = False
    for line in text.splitlines():
        if line.startswith("members:"):
            in_members = True
            continue
        if in_members:
            if line.startswith("protocol:"):
                break
            if line.startswith("  ") and ":" in line:
                members.append(line.strip().split(":", 1)[0].strip())
    return members


def check_l2(errors: list[str]) -> None:
    directories = {source.parent for source in MAIN_JAVA.rglob("*.kt")}
    for directory in sorted(directories):
        l2 = directory / "CLAUDE.md"
        rel_dir = directory.relative_to(ROOT)
        if not l2.exists():
            errors.append(f"L2 缺失：{rel_dir} 目录包含 .kt 但缺少 CLAUDE.md")
            continue
        text = read(l2)
        rel_l2 = l2.relative_to(ROOT)
        if "level: L2" not in text:
            errors.append(f"L2 无效：{rel_l2} 缺少 level: L2")
        parent_match = re.search(r"^parent:\s*(.+)$", text, re.M)
        if not parent_match:
            errors.append(f"L2 父链断裂：{rel_l2} 缺少 parent")
        else:
            parent_path = (directory / parent_match.group(1).strip()).resolve()
            if not parent_path.is_file():
                errors.append(f"L2 父链断裂：{rel_l2} 的 parent 指向不存在的 {parent_match.group(1).strip()}")
        protocol_match = re.search(r"^protocol:\s*(.+)$", text, re.M)
        if not protocol_match or PROTOCOL_PHRASE not in protocol_match.group(1):
            errors.append(f"L2 缺少固定 protocol 文案：{rel_l2}")

        listed = parse_l2_members(text)
        if len(listed) != len(set(listed)):
            duplicates = sorted({name for name in listed if listed.count(name) > 1})
            errors.append(f"L2 重复成员：{rel_l2} -> {', '.join(duplicates)}")
        listed_set = set(listed)
        expected = {
            entry.name
            for entry in directory.iterdir()
            if entry.is_file() and entry.name != "CLAUDE.md"
        } | {
            f"{entry.name}/CLAUDE.md"
            for entry in directory.iterdir()
            if entry.is_dir() and (entry / "CLAUDE.md").is_file()
        }
        for missing in sorted(expected - listed_set):
            errors.append(f"L2 缺少成员：{rel_l2} 未列出 {missing}")
        for ghost in sorted(listed_set - expected):
            errors.append(f"L2 幽灵条目：{rel_l2} 列出的 {ghost} 不存在")


def check_design_system(errors: list[str]) -> None:
    if not DESIGN_SYSTEM.exists():
        errors.append("设计规范缺失：docs/design-system.md")
        return
    text = read(DESIGN_SYSTEM)
    frontmatter = re.match(r"^---\n(.*?)\n---", text, re.S)
    version_match = re.search(r"^\s*version:\s*(\S+)\s*$", frontmatter.group(1), re.M) if frontmatter else None
    if not version_match:
        errors.append("设计规范 frontmatter 缺少 version")
    else:
        expected_version = version_match.group(1).strip()
        # 变更记录章节号不固定，按标题定位，避免改章节顺序就要改门禁。
        changelog = re.split(r"^## \d+\. 变更记录\s*$", text, maxsplit=1, flags=re.M)
        rows = re.findall(r"^\|\s*(\d+\.\d+)\s*\|", changelog[1], re.M) if len(changelog) == 2 else []
        if not rows:
            errors.append("设计规范缺少 §10 变更记录版本行")
        else:
            if rows[0] != expected_version:
                errors.append(
                    f"设计规范版本不一致：frontmatter={expected_version}，变更记录首行={rows[0]}",
                )
            normalized = [tuple(int(part) for part in row.split(".")) for row in rows]
            if any(a <= b for a, b in zip(normalized, normalized[1:])):
                errors.append(f"设计规范变更记录未按版本倒序排列：{' -> '.join(rows)}")

    screenshots = sorted(THEME_SCREENS.rglob("*.jpg")) if THEME_SCREENS.exists() else []
    if len(screenshots) != EXPECTED_THEME_SCREENS:
        errors.append(
            f"主题基线数量不一致：{THEME_APPEARANCE_COMBINATIONS} 套外观 × {THEME_SCREENS_PER_APPEARANCE} 屏"
            f" + {THEME_FONT_SCREENS} 张字号，期望 {EXPECTED_THEME_SCREENS} 张，"
            f"docs/design-assets/theme-screens 实际 {len(screenshots)} 张",
        )


def main() -> int:
    errors: list[str] = []
    check_l3(errors)
    check_l2(errors)
    check_design_system(errors)
    if errors:
        print(f"docs-gate 失败：共 {len(errors)} 项问题", file=sys.stderr)
        for error in errors:
            print(f"- {error}", file=sys.stderr)
        return 1
    print("docs-gate 通过：L3 文件头、L2 成员/父链、设计规范版本与主题基线数量一致。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
