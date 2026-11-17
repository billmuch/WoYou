#!/usr/bin/env bash
# 卧游 一键部署:下载图片资源 → 打包资源包 → 构建 APK
# 用法: bash scripts/deploy.sh           (完整 92 幅)
#       PACK_COUNT=4 bash scripts/deploy.sh  (快速验证)
set -euo pipefail
cd "$(dirname "$0")/.."
COUNT="${PACK_COUNT:-92}"

echo "[1/4] 内置包 HD 原图(20 幅,Met)..."
HD_DIR=app/src/main/assets/wallpapers_hd
if [ -d "$HD_DIR" ] && [ "$(ls "$HD_DIR" | grep -c '\.jpg$')" -ge 20 ]; then
    echo "  已存在,跳过(如需重抓: rm -rf $HD_DIR)"
else
    python3 scripts/fetch_wallpapers_hd.py
fi

echo "[2/4] 书画资源包(${COUNT} 幅,Cleveland+Met,断点续传)..."
python3 scripts/fetch_pack_culture.py --count "$COUNT"

echo "[3/4] 打包资源包 zip..."
(cd packs/chinese-culture && rm -f ../chinese-culture.zip && zip -qr ../chinese-culture.zip .)

echo "[4/4] 构建 APK..."
./gradlew :app:assembleRelease --no-daemon

cat <<'EOF'

部署完成:
  APK : app/build/outputs/apk/release/app-release.apk
  资源包: packs/chinese-culture.zip

安装到手机:
  adb install -r app/build/outputs/apk/release/app-release.apk
  adb push packs/chinese-culture.zip /sdcard/Android/data/com.neal.suping/files/packs-inbox/
  adb shell am force-stop com.neal.suping
  adb shell am start -n com.neal.suping/.MainActivity
EOF
