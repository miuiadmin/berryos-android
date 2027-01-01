# Third-party notices

BerryOS for Android bundles a QEMU emulator engine and UEFI firmware to boot BerryOS raw images. The user-facing notice shipped inside the APK is `app/src/main/assets/licenses/NOTICE.txt`.

| Component | Version | License | Source |
| --- | --- | --- | --- |
| QEMU (`qemu-system-aarch64`, `qemu-system-x86_64`, headless TCG) | 11.1.4 | GPL-2.0 | https://www.qemu.org/ tag `v11.1.4`; aarch64 binaries from Termux `qemu-system-aarch64-headless` / `qemu-system-x86-64-headless` |
| EDK2 / AAVMF / OVMF firmware (`AAVMF_CODE/VARS.fd`, `OVMF_CODE/VARS.fd`) | edk2 2024-09 prebuilt | BSD-2-Clause-Patent | https://github.com/tianocore/edk2 |
| Termux runtime libraries (69 `.so`) | see `app/src/main/assets/licenses/TERMUX-COMPONENTS.txt` (96 packages) | assorted (LGPL-2.1+, MIT, BSD…) | https://github.com/termux/termux-packages |
| AndroidX / Jetpack Compose / Material 3 / Kotlin | see `app/build.gradle.kts` | Apache-2.0 | https://developer.android.com/jetpack/androidx , https://kotlinlang.org |
| Material Symbols icons (`res/drawable/ic_*.xml`) | Material Symbols | Apache-2.0 | https://fonts.google.com/icons |

## Where the payload comes from

`tools/fetch-engine.py` downloads the Termux package index and the exact `.deb` packages, extracts the two QEMU binaries into `app/src/main/jniLibs/arm64-v8a/` and the runtime closure + firmware + `share/qemu` into `app/src/main/assets/engine/`. It also records the package list in `app/src/main/assets/licenses/TERMUX-COMPONENTS.txt`. The payload itself is not committed to git.

## In-app

Settings → 关于 → 开源许可 shows the bundled notice, the GPL-2.0 / LGPL-2.1 / BSD-2-Clause-Patent / MIT texts and the Termux component list, with links to upstream sources.

## Known caveats

- QEMU is GPL-2.0. Redistributing an APK containing the binaries requires the corresponding source (or a written offer) and the license text. This repo ships the license texts and source pointers; before publishing an APK, attach the exact source archives of the Termux package versions used (or a written offer valid for three years).
- The engine binaries are currently Termux prebuilt packages. A future release should cross-compile QEMU from source in CI (NDK toolchain) to make source provenance and reproducibility self-contained.
