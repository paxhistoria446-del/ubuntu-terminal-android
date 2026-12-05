#!/usr/bin/env bash
set -euo pipefail

# Fetches a pinned ARM64 PRoot runtime from the official Termux package
# repository and installs it under jniLibs with lib*.so names so Android
# extracts the files to applicationInfo.nativeLibraryDir, an executable path.
#
# The APK currently supports arm64-v8a only. Add more ABI sections here when
# x86_64 or armeabi-v7a support is implemented in the app.

TERMUX_REPO_BASE="${TERMUX_REPO_BASE:-https://packages.termux.dev/apt/termux-main}"
POOL_BASE="$TERMUX_REPO_BASE/pool/main"
ABI="arm64-v8a"
TERMUX_ARCH="aarch64"
DEST="app/src/main/jniLibs/$ABI"
WORK="$(mktemp -d)"

trap 'rm -rf "$WORK"' EXIT

mkdir -p "$DEST"
rm -f \
  "$DEST/libproot.so" \
  "$DEST/libproot-loader.so" \
  "$DEST/libtalloc.so" \
  "$DEST/libandroid-shmem.so"

download_deb() {
  local label="$1"
  local url="$2"
  local sha256="$3"
  local output="$WORK/$label.deb"

  # This function is used in command substitution. Keep stdout reserved for
  # the resulting file path and send all progress/check output to stderr.
  echo "Downloading $label from $url" >&2
  curl --fail --location --retry 3 --retry-delay 2 --silent --show-error "$url" -o "$output"
  printf '%s  %s\n' "$sha256" "$output" | sha256sum --check --strict >&2
  echo "$output"
}

extract_deb() {
  local deb="$1"
  local output="$2"
  local ar_dir="$output.ar"
  local data_archive=""

  mkdir -p "$output" "$ar_dir"
  (cd "$ar_dir" && ar x "$deb")
  data_archive="$(find "$ar_dir" -maxdepth 1 -type f -name 'data.tar.*' -print -quit)"
  if [[ -z "$data_archive" ]]; then
    echo "No data.tar.* member found in $deb" >&2
    exit 1
  fi
  tar -xf "$data_archive" -C "$output"
}

termux_prefix_for() {
  local root="$1"
  local prefix="$root/data/data/com.termux/files/usr"
  if [[ -d "$prefix" ]]; then
    echo "$prefix"
    return
  fi

  prefix="$(find "$root" -type d -path '*/data/data/com.termux/files/usr' -print -quit)"
  if [[ -n "$prefix" ]]; then
    echo "$prefix"
    return
  fi

  echo "Could not find Termux prefix inside extracted package: $root" >&2
  exit 1
}

install_file() {
  local source="$1"
  local target="$2"
  local mode="$3"

  if [[ ! -e "$source" ]]; then
    echo "Missing expected package file: $source" >&2
    exit 1
  fi

  cp -L "$source" "$target"
  chmod "$mode" "$target"
  test -s "$target"
}

PROOT_DEB="$(download_deb \
  "proot_5.1.107.104_${TERMUX_ARCH}" \
  "$POOL_BASE/p/proot/proot_5.1.107.104_${TERMUX_ARCH}.deb" \
  "deecd14c8f2e05f2235d9edddc211ba288033091e10dbc06c0619a5af6f064db")"

TALLOC_DEB="$(download_deb \
  "libtalloc_2.5.0_${TERMUX_ARCH}" \
  "$POOL_BASE/libt/libtalloc/libtalloc_2.5.0_${TERMUX_ARCH}.deb" \
  "556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7")"

SHMEM_DEB="$(download_deb \
  "libandroid-shmem_0.7_${TERMUX_ARCH}" \
  "$POOL_BASE/liba/libandroid-shmem/libandroid-shmem_0.7_${TERMUX_ARCH}.deb" \
  "0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6")"

PROOT_OUT="$WORK/proot"
TALLOC_OUT="$WORK/libtalloc"
SHMEM_OUT="$WORK/libandroid-shmem"

extract_deb "$PROOT_DEB" "$PROOT_OUT"
extract_deb "$TALLOC_DEB" "$TALLOC_OUT"
extract_deb "$SHMEM_DEB" "$SHMEM_OUT"

PROOT_PREFIX="$(termux_prefix_for "$PROOT_OUT")"
TALLOC_PREFIX="$(termux_prefix_for "$TALLOC_OUT")"
SHMEM_PREFIX="$(termux_prefix_for "$SHMEM_OUT")"

install_file "$PROOT_PREFIX/bin/proot" "$DEST/libproot.so" 0755
install_file "$PROOT_PREFIX/libexec/proot/loader" "$DEST/libproot-loader.so" 0755
install_file "$TALLOC_PREFIX/lib/libtalloc.so" "$DEST/libtalloc.so" 0644
install_file "$SHMEM_PREFIX/lib/libandroid-shmem.so" "$DEST/libandroid-shmem.so" 0644

echo "Installed pinned PRoot runtime into $DEST"
sha256sum "$DEST"/lib*.so
