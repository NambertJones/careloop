#!/usr/bin/env bash
# Downloads the on-device models and the speech runtime into this project folder (all git-ignored).
# Usage: scripts/download_assets.sh [--emulator]   (--emulator also fetches the Android 14 test image)
set -euo pipefail
cd "$(dirname "$0")/.."
D=.downloads
fail=0

get() { # url, destination, checksum tool, expected checksum
  mkdir -p "$(dirname "$2")"
  if [ -f "$2" ] && { [ -z "${4:-}" ] || echo "$4  $2" | "$3" -c --status; }; then echo "have $2"; return; fi
  echo "get  $2"
  curl -fL --retry 30 --retry-all-errors --retry-delay 5 -C - -sS -o "$2.part" "$1"
  if [ -n "${4:-}" ] && ! echo "$4  $2.part" | "$3" -c --status; then
    echo "CHECKSUM MISMATCH $2"; fail=1; return
  fi
  mv "$2.part" "$2"; echo "ok   $2"
}

SHERPA=2.0.4
get "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$SHERPA/sherpa-onnx-$SHERPA.aar" mobile/app/libs/sherpa-onnx.aar

ASR=https://huggingface.co/ippocode/indic-asr-onnx/resolve/main/models
asr() { # remote pack, local name, encoder sha256, decoder sha256
  get "$ASR/$1/tokens.txt" "$D/models/$2/tokens.txt"
  get "$ASR/$1/encoder.int8.onnx" "$D/models/$2/encoder.int8.onnx" sha256sum "$3"
  get "$ASR/$1/decoder.int8.onnx" "$D/models/$2/decoder.int8.onnx" sha256sum "$4"
}
asr whisper-tiny en d71c2315088f23b10b9eba8eaa3e7b542475aad969be93d9e248759ed2677605 4f35a102081f83cb7b5d2c3f499fff8a04965b06ccf798c34cba6fb9a122701a
asr whisper-small-ta ta c5564b49e9c89d66da59f9a4d4e957be6658c141e766ba72113034123f660b05 672e9a3e19b1f150b4e8ba854ed11454b7e6543423ff15e482c0a150c4c2f5e3
asr whisper-small-hi hi 37a8f9a573a30b8b0c55e0d5cd577096c666a6208529c4026b6c49a55e0dea7b 9f2ab915e2b46236f4cc191fe1fb6519c7a75a5c3d4bfe6bce5e8e920e6fd99a

if [ "${1:-}" = "--emulator" ]; then
  get https://dl.google.com/android/repository/sys-img/google_apis/x86_64-34_r14.zip "$D/sysimg/x86_64-34_r14.zip" sha1sum e0f6c9a0691aa27bd597d0deb1bcfdc943ac8ca7
fi

get https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm "$D/models/llm/gemma-4-E2B-it.litertlm" sha256sum 3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415
exit $fail
