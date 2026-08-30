#!/bin/bash
# 备份验收模拟器上的沙箱应用数据（数据库+偏好设置，含加密后的 Key）。
# 用法: scripts/backup_app_data.sh [输出目录，默认 .local-backup]
set -euo pipefail
PKG=com.xinchen.personallibrary.testsandbox
SERIAL=${ANDROID_SERIAL:-emulator-5554}
OUT=${1:-"$(cd "$(dirname "$0")/.." && pwd)/.local-backup"}
mkdir -p "$OUT"
STAMP=$(date +%Y%m%d-%H%M%S)
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
echo ">> 停止应用以保证一致性"
"$ADB" -s "$SERIAL" shell am force-stop "$PKG"
echo ">> 打包 databases + shared_prefs + files"
"$ADB" -s "$SERIAL" exec-out "run-as $PKG tar cf - databases shared_prefs files 2>/dev/null" > "$OUT/appdata-$STAMP.tar"
ls -la "$OUT/appdata-$STAMP.tar"
echo ">> 完成。恢复: scripts/restore_app_data.sh $OUT/appdata-$STAMP.tar"
