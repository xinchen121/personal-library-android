#!/bin/bash
# 恢复备份到模拟器。用法: scripts/restore_app_data.sh <tar 文件> [序列号]
# 前提: 同一模拟器镜像（Keystore 主密钥相同），且已安装同签名沙箱包。
set -euo pipefail
TAR=${1:?用法: restore_app_data.sh <tar> [序列号]}
SERIAL=${2:-${ANDROID_SERIAL:-emulator-5554}}
PKG=com.xinchen.personallibrary.testsandbox
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
"$ADB" -s "$SERIAL" shell am force-stop "$PKG"
"$ADB" -s "$SERIAL" push "$TAR" /data/local/tmp/restore.tar >/dev/null
"$ADB" -s "$SERIAL" shell "run-as $PKG sh -c 'tar xf /data/local/tmp/restore.tar -C .'" && "$ADB" -s "$SERIAL" shell rm -f /data/local/tmp/restore.tar
echo ">> 已恢复 $TAR 到 $SERIAL"
