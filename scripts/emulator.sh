#!/usr/bin/env bash
# Starts the in-project test phone (see download_assets.sh --emulator). The computer's microphone stays off.
set -euo pipefail
cd "$(dirname "$0")/.."
W="$(pwd -W 2>/dev/null || pwd)"
export ANDROID_SDK_ROOT="$W/.local-sdk" ANDROID_HOME="$W/.local-sdk" ANDROID_AVD_HOME="$W/.local-sdk/avd"
rm -rf .local-sdk/avd/careloop.avd/*.lock
exec .local-sdk/emulator/emulator.exe -avd careloop -no-window -no-snapshot -no-boot-anim -gpu swiftshader_indirect "$@"
