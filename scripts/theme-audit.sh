#!/usr/bin/env bash
# 生成 9 套已解析外观（3 已解析模式 × 3 强调色）四屏 + 6 张字号共 42 张巡检截图到 build/theme-audit/；传入 --compare 时与 docs/design-assets/theme-screens 基线做像素差异对比。
# 依赖：已连接模拟器/设备；对比模式额外需要 ImageMagick 的 magick 或 compare 命令。
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
ADB="$ANDROID_HOME/platform-tools/adb"
OUT_DIR="build/theme-audit"
EXPECTED_BASELINE_COUNT=42
BASELINE_DIR="docs/design-assets/theme-screens"
REMOTE_DIR="/sdcard/Android/data/com.liyifan.oneframe/files/theme-audit"
COMPARE=0
if [ "${1:-}" = "--compare" ]; then
  COMPARE=1
fi
mkdir -p "$OUT_DIR"
find "$OUT_DIR" -maxdepth 1 -type f -name '*.jpg' -delete
./gradlew installDebug installDebugAndroidTest >/dev/null
"$ADB" shell am instrument -w -e class \
  com.liyifan.oneframe.ui.theme.ThemeAuditScreenshotTest \
  com.liyifan.oneframe.test/androidx.test.runner.AndroidJUnitRunner
"$ADB" pull "$REMOTE_DIR/." "$OUT_DIR/" >/dev/null
echo "已输出 9 套已解析外观四屏（mode_accent）与 6 张字号巡检截图到 $OUT_DIR/"

if [ "$COMPARE" = "1" ]; then
  if command -v magick >/dev/null 2>&1; then
    IMAGEMAGICK="magick"
  elif command -v compare >/dev/null 2>&1; then
    IMAGEMAGICK="compare"
  else
    echo "缺少 ImageMagick（magick/compare），无法执行像素对比。" >&2
    exit 1
  fi
  THRESHOLD="${THEME_AUDIT_RMSE_THRESHOLD:-0.03}"
  FAILED=0
  BASELINE_COUNT="$(find "$BASELINE_DIR" -type f -name '*.jpg' | wc -l | tr -d ' ')"
  GENERATED_COUNT="$(find "$OUT_DIR" -maxdepth 1 -type f -name '*.jpg' | wc -l | tr -d ' ')"
  if [ "$BASELINE_COUNT" -lt "$EXPECTED_BASELINE_COUNT" ]; then
    echo "基线截图数量异常：$BASELINE_DIR 仅 $BASELINE_COUNT 张，至少需要 $EXPECTED_BASELINE_COUNT 张（9 套已解析外观 × 4 屏 + 6 张字号）" >&2
    exit 1
  fi
  if [ "$GENERATED_COUNT" -eq 0 ]; then
    echo "未生成任何巡检截图：$OUT_DIR 为空，拒绝假阴性通过" >&2
    exit 1
  fi
  if [ "$GENERATED_COUNT" -ne "$BASELINE_COUNT" ]; then
    echo "生成截图数量与基线不一致：生成 $GENERATED_COUNT 张，基线 $BASELINE_COUNT 张" >&2
    FAILED=1
  fi
  while IFS= read -r baseline_file; do
    base_name="$(basename "$baseline_file")"
    if [ ! -f "$OUT_DIR/$base_name" ]; then
      echo "缺少生成截图：$base_name（基线 $baseline_file）" >&2
      FAILED=1
    fi
  done < <(find "$BASELINE_DIR" -type f -name '*.jpg' | sort)
  shopt -s nullglob
  for generated in "$OUT_DIR"/*.jpg; do
    base_name="$(basename "$generated")"
    case "$base_name" in
      font_*) baseline="$BASELINE_DIR/font/$base_name" ;;
      folder_*) baseline="$BASELINE_DIR/folder/$base_name" ;;
      home_*) baseline="$BASELINE_DIR/home/$base_name" ;;
      player_*) baseline="$BASELINE_DIR/player/$base_name" ;;
      *) baseline="$BASELINE_DIR/settings/$base_name" ;;
    esac
    if [ ! -f "$baseline" ]; then
      echo "缺少基线：$baseline" >&2
      FAILED=1
      continue
    fi
    set +e
    if [ "$IMAGEMAGICK" = "magick" ]; then
      metric="$("$IMAGEMAGICK" compare -metric RMSE "$generated" "$baseline" null: 2>&1)"
    else
      metric="$("$IMAGEMAGICK" -metric RMSE "$generated" "$baseline" null: 2>&1)"
    fi
    metric_status=$?
    set -e
    # ImageMagick compare 在图像有差异时返回 1，0 与 1 均代表成功产出数值；2 及以上为执行失败。
    if [ "$metric_status" -ne 0 ] && [ "$metric_status" -ne 1 ]; then
      echo "像素对比命令失败：$base_name（退出码 $metric_status）：$metric" >&2
      FAILED=1
      continue
    fi
    normalized="$(printf '%s' "$metric" | sed -n 's/.*(\([0-9][0-9.]*\)).*/\1/p')"
    if [ -z "$normalized" ] || ! [[ "$normalized" =~ ^[0-9]+(\.[0-9]+)?$ ]]; then
      echo "无法解析像素差异输出：$base_name：$metric" >&2
      FAILED=1
      continue
    fi
    over="$(python3 - "$normalized" "$THRESHOLD" <<'PY'
import sys
value = float(sys.argv[1])
threshold = float(sys.argv[2])
print("1" if value > threshold else "0")
PY
)"
    if [ "$over" = "1" ]; then
      echo "像素差异超阈值：$base_name RMSE=$normalized > $THRESHOLD（基线 $baseline）" >&2
      FAILED=1
    else
      echo "OK $base_name RMSE=$normalized"
    fi
  done
  if [ "$FAILED" != "0" ]; then
    echo "主题巡检像素对比失败，请检查差异并决定更新基线。" >&2
    exit 1
  fi
  echo "主题巡检像素对比通过（$GENERATED_COUNT 张，阈值 $THRESHOLD）。"
fi
