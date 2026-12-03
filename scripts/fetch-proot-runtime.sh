#!/usr/bin/env bash
set -euo pipefail

# Pinned arm64 Termux PRoot runtime. The .so names make Android extract the
# executables to nativeLibraryDir, the location allowed to execute on Android 10+.
SOURCE_COMMIT="247f729e9eff7f974b12833d12de8eb4289219e4"
BASE="https://raw.githubusercontent.com/mistqkw/cl0udly-mobile/${SOURCE_COMMIT}/app/src/main/jniLibs/arm64-v8a"
DEST="app/src/main/jniLibs/arm64-v8a"
mkdir -p "$DEST"

fetch() {
  local file="$1" sha256="$2"
  curl --fail --location --retry 3 --silent --show-error "$BASE/$file" -o "$DEST/$file"
  echo "$sha256  $DEST/$file" | sha256sum --check --strict
}

fetch libandroid-shmem.so "6946fa439e0262fe0bbf6d56fa0b41099a2683090287369107616091967e1c9b"
fetch libproot-loader.so "60aa7eb7990016092700714c49b8fd1c833d19ded6fa6a04a2535dd4992c6cdf"
fetch libproot.so "REPLACE_PROOT_SHA256"
fetch libtalloc.so "REPLACE_TALLOC_SHA256"
