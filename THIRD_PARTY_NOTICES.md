# Third-party notices

## PRoot runtime

This application bundles an ARM64 PRoot runtime fetched during CI from the official Termux package repository.

- PRoot: GPL-2.0
- libtalloc: GPL-3.0
- libandroid-shmem: BSD 3-Clause
- Termux package repository: https://packages.termux.dev/apt/termux-main/
- Termux package recipes: https://github.com/termux/termux-packages
- PRoot source fork used by Termux: https://github.com/termux/proot

Pinned binary packages:

| Package | Version | Architecture | SHA-256 |
|---|---:|---|---|
| `proot` | `5.1.107.104` | `aarch64` | `deecd14c8f2e05f2235d9edddc211ba288033091e10dbc06c0619a5af6f064db` |
| `libtalloc` | `2.5.0` | `aarch64` | `556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7` |
| `libandroid-shmem` | `0.7` | `aarch64` | `0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6` |

The CI script downloads the `.deb` files, verifies SHA-256, extracts the needed files, and places them under `app/src/main/jniLibs/arm64-v8a/` with `lib*.so` names so Android extracts them to the native library directory.

## Ubuntu Base

Ubuntu Base 24.04.5 LTS is downloaded from Canonical on the user's first installation and verified with the pinned SHA-256 value before extraction. Ubuntu and all packages inside the root filesystem retain their respective licences.

- Download page: https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/
- File: `ubuntu-base-24.04.5-base-arm64.tar.gz`
- SHA-256: `a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2`
