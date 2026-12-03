# Third-party notices

## PRoot runtime

This application bundles PRoot from the Termux packages project.

- PRoot: GPL-2.0
- libtalloc: LGPL-3.0
- libandroid-shmem: Apache-2.0
- Upstream source and Android build recipe: https://github.com/termux/termux-packages/tree/master/packages/proot
- PRoot source fork: https://github.com/termux/proot

The arm64 runtime files are fetched from a pinned revision of the MIT-licensed
`mistqkw/cl0udly-mobile` repository during CI and verified by SHA-256. That
project documents the files as builds of the Termux packages above.

## Ubuntu Base

Ubuntu Base 24.04.5 LTS is downloaded from Canonical on the user's first
installation and verified with the published, pinned SHA-256 value. Ubuntu and
its packages retain their respective licences.

- Download: https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/
- File: `ubuntu-base-24.04.5-base-arm64.tar.gz`
