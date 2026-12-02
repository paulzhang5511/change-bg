#!/usr/bin/env bash
# 交叉编译 Android native 库到 android/jniLibs/<abi>/libchange_bg_ffi.so
# 依赖：rustup target（aarch64/armv7/x86_64-linux-android）、cargo-ndk、Android NDK
set -euo pipefail
cd "$(dirname "$0")/.."

# 自动定位 NDK（cargo-ndk 会选 ANDROID_HOME/ndk 下最新版本）
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [[ ! -d "$ANDROID_HOME" ]]; then
  echo "未找到 Android SDK，请设置 ANDROID_HOME" >&2
  exit 1
fi

rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android >/dev/null

cargo ndk \
  -t arm64-v8a -t armeabi-v7a -t x86_64 \
  -o android/jniLibs \
  build --release -p change-bg-ffi

echo
echo "产物："
find android/jniLibs -name 'libchange_bg_ffi.so' -exec ls -lh {} \;