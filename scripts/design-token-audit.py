#!/usr/bin/env python3
"""只读审计 ui/theme/DesignTokens.kt：输出三已解析模式 × 三强调色的 OKLCH 色阶与 WCAG 对比度矩阵（Markdown）。

语义配对唯一事实源为 app/src/test/resources/theme/contrast-pairs.txt；
色值从 DesignTokens.kt 的 ColorPrimitives 常量与 appDesignPalette 合成规则解析，禁止在本脚本内另存色值。
"""
import math
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
DESIGN_TOKENS_KT = ROOT / "app/src/main/java/com/liyifan/oneframe/ui/theme/DesignTokens.kt"
PAIRS_FILE = ROOT / "app/src/test/resources/theme/contrast-pairs.txt"
OUT = ROOT / "docs/design-assets/contrast-matrix.md"

MODES = ("LIGHT", "DARK", "BLACK")
ACCENTS = ("AMBER", "MOSS", "BERRY")
MODE_LABELS = {"LIGHT": "浅色", "DARK": "深色", "BLACK": "纯黑"}
ACCENT_LABELS = {"AMBER": "琥珀", "MOSS": "墨绿", "BERRY": "莓红"}

SOFT_LIGHT_ALPHA = 0.14
SOFT_DARK_ALPHA = 0.20
DANGER_SOFT_ALPHA = 0.12


def load_pairs() -> list[tuple[str, str]]:
    pairs: list[tuple[str, str]] = []
    for line_number, raw in enumerate(PAIRS_FILE.read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        tokens = line.split()
        if len(tokens) != 2:
            raise ValueError(f"{PAIRS_FILE}:{line_number} 配对格式应为「前景 token 背景 token」：{raw}")
        pairs.append((tokens[0], tokens[1]))
    if not pairs:
        raise ValueError(f"{PAIRS_FILE} 未定义任何对比度配对")
    return pairs


def parse_primitives(text: str) -> dict[str, str]:
    block = re.search(r"private object ColorPrimitives \{(.*?)\n\}", text, re.S)
    if not block:
        raise ValueError("DesignTokens.kt 缺少 ColorPrimitives 常量块")
    primitives: dict[str, str] = {}
    for name, argb in re.findall(r"const val (\w+): Long = 0x([0-9A-Fa-f]{8})", block.group(1)):
        primitives[name] = argb[2:].upper()
    if not primitives:
        raise ValueError("ColorPrimitives 未解析到任何颜色常量")
    return primitives


def parse_mode_tokens(text: str, primitives: dict[str, str]) -> dict[str, dict[str, str]]:
    modes: dict[str, dict[str, str]] = {}
    for mode_key, block in re.findall(
        r"AppThemeMode\.(\w+)(?:, AppThemeMode\.SYSTEM)? -> ModeTokens\((.*?)\n    \)",
        text,
        re.S,
    ):
        if mode_key == "SYSTEM":
            continue
        tokens: dict[str, str] = {}
        for field, primitive in re.findall(r"(\w+) = Color\(ColorPrimitives\.(\w+)\)", block):
            if primitive not in primitives:
                raise ValueError(f"ColorPrimitives 缺少常量 {primitive}")
            tokens[field] = primitives[primitive]
        modes[mode_key] = tokens
    for mode in MODES:
        if mode not in modes:
            raise ValueError(f"modeTokens 未解析到模式 {mode}")
    return modes


def blend(base: str, overlay: str, alpha: float) -> str:
    channels = []
    for index in (0, 2, 4):
        base_channel = int(base[index : index + 2], 16)
        overlay_channel = int(overlay[index : index + 2], 16)
        channels.append(round(base_channel * (1 - alpha) + overlay_channel * alpha))
    return "".join(f"{channel:02X}" for channel in channels)


def build_palettes(text: str) -> dict[tuple[str, str], dict[str, str]]:
    primitives = parse_primitives(text)
    modes = parse_mode_tokens(text, primitives)
    palettes: dict[tuple[str, str], dict[str, str]] = {}
    for mode in MODES:
        base = modes[mode]
        accent_suffix = "LIGHT" if mode == "LIGHT" else "DARK"
        soft_alpha = SOFT_LIGHT_ALPHA if mode == "LIGHT" else SOFT_DARK_ALPHA
        for accent in ACCENTS:
            accent_color = primitives[f"{accent}_{accent_suffix}_ACCENT"]
            on_accent_soft = primitives[f"{accent}_{accent_suffix}_ON_ACCENT_SOFT"]
            tokens = dict(base)
            tokens.update(
                {
                    "accent": accent_color,
                    "onAccent": primitives["PURE_WHITE"] if mode == "LIGHT" else primitives["WARM_INK"],
                    "accentSoft": blend(base["surface"], accent_color, soft_alpha),
                    "onAccentSoft": on_accent_soft,
                    "dangerSoft": blend(base["surface"], base["danger"], DANGER_SOFT_ALPHA),
                },
            )
            palettes[(mode, accent)] = tokens
    return palettes


def resolve_token(columns: dict[str, str], token: str) -> str:
    if token not in columns:
        raise KeyError(f"DesignTokens.kt 调色板缺少 token：{token}")
    return columns[token]


def srgb_to_linear(c: float) -> float:
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def luminance(h: str) -> float:
    r, g, b = (srgb_to_linear(int(h[i : i + 2], 16) / 255) for i in (0, 2, 4))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a: str, b: str) -> float:
    la, lb = luminance(a), luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)


def oklch(h: str) -> str:
    r, g, b = (srgb_to_linear(int(h[i : i + 2], 16) / 255) for i in (0, 2, 4))
    l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
    m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
    s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b
    l_, m_, s_ = (math.copysign(abs(x) ** (1 / 3), x) for x in (l, m, s))
    L = 0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_
    a = 1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_
    b_ = 0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_
    c = math.hypot(a, b_)
    hue = math.degrees(math.atan2(b_, a)) % 360
    return f"oklch({L:.3f} {c:.3f} {hue:.0f})"


def main() -> int:
    text = DESIGN_TOKENS_KT.read_text(encoding="utf-8")
    pairs = load_pairs()
    palettes = build_palettes(text)
    lines = [
        "# 模式 × 强调色对比度矩阵（只读生成）",
        "",
        "> 由 `python3 scripts/design-token-audit.py` 生成；色值来源 `ui/theme/DesignTokens.kt`；"
        "语义配对唯一事实源 `app/src/test/resources/theme/contrast-pairs.txt`（与 `PaletteContrastTest` 共用）。",
        "",
    ]
    failures = 0
    for mode in MODES:
        for accent in ACCENTS:
            columns = palettes[(mode, accent)]
            lines.append(f"\n## {mode} + {accent}（{MODE_LABELS[mode]} × {ACCENT_LABELS[accent]}）\n")
            lines.append("| 配对 | 对比度 | OKLCH（前景） |")
            lines.append("|---|---|---|")
            for fg, bg in pairs:
                foreground = resolve_token(columns, fg)
                background = resolve_token(columns, bg)
                ratio = contrast(foreground, background)
                if ratio < 4.5:
                    failures += 1
                lines.append(f"| {fg}/{bg} | {ratio:.2f}:1 | {oklch(foreground)} |")
    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"已生成 {OUT}，外观组合数: {len(palettes)}，低于 4.5:1 的配对: {failures}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
