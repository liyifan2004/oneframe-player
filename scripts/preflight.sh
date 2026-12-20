#!/usr/bin/env bash
# 发布前统一门禁：文档同构、设计采用度基线、UX 静态审计、单元测试与 Lint；传 --with-device-tests 时追加仪器测试与主题巡检。
set -euo pipefail
cd "$(dirname "$0")/.."

WITH_DEVICE_TESTS=0
for arg in "$@"; do
  case "$arg" in
    --with-device-tests)
      WITH_DEVICE_TESTS=1
      ;;
    *)
      echo "未知参数：$arg" >&2
      echo "用法: scripts/preflight.sh [--with-device-tests]" >&2
      exit 1
      ;;
  esac
done

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"

echo "==> 文档同构门禁（scripts/docs-gate.py）"
python3 scripts/docs-gate.py

echo "==> 设计系统采用度基线（scripts/design-adoption-audit.py --check）"
python3 scripts/design-adoption-audit.py --check

echo "==> UX 静态审计自测（python3 -m unittest discover -s scripts/tests -p 'test_*.py'）"
python3 -m unittest discover -s scripts/tests -p 'test_*.py'

echo "==> UX 静态审计棘轮（scripts/ux-static-audit.py --check）"
python3 scripts/ux-static-audit.py --check

echo "==> 商店素材命名与尺寸（docs/design-assets/store）"
python3 - <<'PY'
import pathlib
import struct
import sys

store = pathlib.Path("docs/design-assets/store")
expected = {
    "icon-512.png": (512, 512),
    "feature-graphic-1024x500-warm.png": (1024, 500),
    "feature-graphic-1024x500-ink.png": (1024, 500),
    "phone-01-home-1080x2400.png": (1080, 2400),
    "phone-02-settings-1080x2400.png": (1080, 2400),
}
errors = []
for name, (width, height) in expected.items():
    path = store / name
    if not path.is_file():
        errors.append(f"缺少 {name}")
        continue
    header = path.read_bytes()[:24]
    if header[:8] != b"\x89PNG\r\n\x1a\n":
        errors.append(f"{name} 不是 PNG")
        continue
    actual = struct.unpack(">II", header[16:24])
    if actual != (width, height):
        errors.append(f"{name} 实际尺寸 {actual[0]}x{actual[1]}，期望 {width}x{height}")
extra = sorted(p.name for p in store.glob("*.png") if p.name not in expected)
errors.extend(f"未登记素材 {name}" for name in extra)
if errors:
    print("商店素材校验失败：", file=sys.stderr)
    for error in errors:
        print(f"- {error}", file=sys.stderr)
    raise SystemExit(1)
print(f"商店素材命名与尺寸一致：{len(expected)} 个文件")
PY

echo "==> 版本唯一来源校验（gradle/libs.versions.toml appVersionName）"
python3 - <<'PY'
import pathlib
import re
import sys

version_text = pathlib.Path("gradle/libs.versions.toml").read_text(encoding="utf-8")
build_text = pathlib.Path("app/build.gradle.kts").read_text(encoding="utf-8")
errors = []
names = re.findall(r'(?m)^appVersionName = "([^"]+)"$', version_text)
if len(names) != 1 or not re.fullmatch(r"\d+\.\d+\.\d+", names[0] if names else ""):
    errors.append('gradle/libs.versions.toml 必须且只能有一行格式为 x.y.z 的 appVersionName = "..."')
if "versionName = libs.versions.appVersionName.get()" not in build_text:
    errors.append("app/build.gradle.kts 必须通过 libs.versions.appVersionName.get() 读取 versionName")
if re.search(r'(?m)^\s*versionName = "', build_text):
    errors.append("app/build.gradle.kts 不得硬编码 versionName")
if errors:
    print("版本唯一来源校验失败：", file=sys.stderr)
    for error in errors:
        print(f"- {error}", file=sys.stderr)
    raise SystemExit(1)
print(f"版本唯一来源一致：versionName={names[0]}（gradle/libs.versions.toml）")
PY

echo "==> 单元测试与 Lint"
./gradlew testDebugUnitTest lintDebug --console=plain

mkdir -p build
if [ "$WITH_DEVICE_TESTS" = "1" ]; then
  echo "==> 仪器测试（./gradlew connectedDebugAndroidTest）"
  ./gradlew :app:connectedDebugAndroidTest --console=plain
  echo "==> 主题巡检像素对比（./scripts/theme-audit.sh --compare）"
  ./scripts/theme-audit.sh --compare
  rm -f build/preflight-skip-reason.txt
else
  SKIP_REASON="未传入 --with-device-tests：跳过 connectedDebugAndroidTest 与 theme-audit.sh --compare，需在带模拟器/设备的环境显式运行。"
  printf '%s\n' "$SKIP_REASON" > build/preflight-skip-reason.txt
  echo "==> $SKIP_REASON"
fi

# 可选只读提示：不安装依赖、不联网、不阻断发布；命令示例见 docs/release.md「android-cli 发布巡检」。
if command -v android >/dev/null 2>&1; then
  ANDROID_CLI_VERSION="$(android --version 2>/dev/null || true)"
  echo "==> android-cli 可用（${ANDROID_CLI_VERSION:-版本未知}）：可用 android preview render/layout/screen capture/analyze 做发布巡检（只读提示，不作为门禁）。"
else
  echo "==> 未检测到 android-cli（可选）：跳过设备/预览巡检提示，见 docs/release.md「android-cli 发布巡检」。"
fi

echo "preflight 通过。"
