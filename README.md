# InkDroid

Run the original Kindle Home, Library and reader on an Android phone. Bring your own DRM-free MOBI books, read offline and resume where you left off. Setup runs on the phone without root, a computer or QEMU.

**[Download InkDroid 0.1.2 · Universal APK (3.6 MB)](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-0.1.2.apk)** · [Release notes](https://github.com/everettjf/InkDroid/releases/tag/v0.1.2) · [Checksums](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/SHA256SUMS)

**One APK for both ARM architectures.** InkDroid uses native ARM32 execution where available and translates ARM32 programs on ARM64-only phones. The app selects the runtime automatically.

## Before you install

InkDroid is an experimental hobby project. Device testing is limited to the Pixel 6 and Pixel 10 Pro on Android 17.

| Requirement | Details |
|---|---|
| Phone | ARM Android 10 or later with **4 KiB memory pages**. Devices using 16 KiB pages are unsupported. |
| Storage | At least 2.2 GiB free during setup |
| Firmware | Kindle Paperwhite, 12th generation (PW6), version **5.20.1** |
| Books | DRM-free MOBI6/7 up to 128 MiB each, including legacy MOBI in `.azw` files |
| Language | English or Simplified Chinese. Change it in **Settings → Language**. |

The mobile APK contains no Amazon firmware. EPUB, PDF, KFX and AZW3/KF8 imports, Amazon sign-in, the Kindle Store and cloud sync are unsupported.

## Read your first book

1. Install **InkDroid-0.1.2.apk** and open **InkDroid**. If upgrading, install over your existing mobile app to preserve your library.
2. Choose **Download from Amazon** (393 MiB) or **Choose a local .bin file** with the [matching Amazon update](https://s3.amazonaws.com/firmwaredownloads/update_kindle_all_new_paperwhite_12th_5.20.1.bin). Both paths verify the file size and SHA-256 before extraction. Keep the setup screen open. If interrupted, use **Resume download**.
3. Tap **Library**. If Kindle asks you to sign in, tap **Cancel**. Open *InkDroid Field Notes* or select **Import MOBI**. Importing restarts the reader to refresh the library.
4. Tap the right or left edge to turn pages. Tap **Close book** and reopen the book to resume reading. InkDroid saves each book’s position locally.

## Watch the demos

### Pixel 10 Pro · v0.1.2 · 0:25

Open a local book, turn pages and return to the same passage on an ARM64-only phone.

https://github.com/user-attachments/assets/66f24808-f0e2-4915-a1e6-cf8371060e52

[Download the Pixel 10 Pro demo (MP4)](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-0.1.2-Pixel10Pro.mp4)

### Pixel 6 · v0.1.0 · 1:43

Follow first-time setup through to reading. The firmware download is sped up 12×.

https://github.com/user-attachments/assets/0789b7c5-e976-491d-9cc3-5d7062d0635f

[Download the Pixel 6 demo (MP4)](https://github.com/everettjf/InkDroid/releases/download/v0.1.0/InkDroid-0.1.0-Pixel6.mp4)

## Screenshots

| Home · Pixel 6 | Library · Pixel 10 Pro | Resuming a book · Pixel 10 Pro |
|:---:|:---:|:---:|
| ![Kindle Home](docs/images/home.png) | ![Field Notes at 4%](docs/images/library.png) | ![Field note 3 after restarting](docs/images/reading.png) |

## Compatibility and startup time

| Tested phone | Kindle runtime | Time to Home after setup |
|---|---|---|
| Pixel 6 | Native ARM32 | 1.6–1.8 s |
| Pixel 10 Pro | ARM32 to ARM64 translation | 11.6–11.9 s |

These ranges cover three completed cold starts per phone with firmware already installed. Timing ends when the app attaches the Kindle display. One additional Pixel 10 Pro run was interrupted by another app coming to the foreground. Opening a book for the first time can take a few more seconds.

If you have ADB, check the memory page size with `adb shell getconf PAGE_SIZE`. The supported value is `4096`. The [runtime guide](native/arm64/README.md) explains how to confirm which host the app selected.

## Updating InkDroid

The mobile package is `dev.inkdroid.mobile`. Versions 0.1.0 and 0.1.1 used the name **InkDroid Reader**. Version 0.1.2 retains the package and signing identity. Uninstalling or clearing app data removes your imported copies and reading positions. Personal and developer builds have separate storage.

- For 0.1.0, download the APK above and install it over the existing app.
- From 0.1.1 onward, open **Settings → Check for updates**. After setup, InkDroid also checks GitHub when Home opens and caches a successful check for 24 hours. You can turn off **Daily update check**.
- **Download** opens the release APK in a browser. Android asks you to confirm installation. Updating the app keeps the installed Kindle firmware.

## How it works

The installer uses a build-time extraction recipe to unpack selected files from the verified update. Android installs the compatible hosts from one multi-ABI APK. [RuntimeHost](native/RuntimeHost.java) selects the child process independently of the Android UI’s architecture.

- **Native ARM32** — [host.c](native/host.c) loads the Kindle dynamic linker and runs the firmware programs on the Android kernel.
- **ARM64 translation** — [a32rt](https://github.com/zw3rk/a32rt) translates ARM32 instructions into AArch64 code in user space. The build applies a [pinned Android patch](native/arm64/android.patch).
- **Shared desktop** — A private X11 display supplies the framebuffer. [Panel](native/Panel.java) presents it and sends touch coordinates to the input client. The installer and update checker use the network. Kindle processes are restricted to local Unix sockets.

## Build from source

Use the current checkout for development. To inspect the published build, use [v0.1.2 source](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-0.1.2-source.zip) and its [display component sources](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-display-source.zip).

The tested build environment is an Apple Silicon Mac with Xcode command line tools, Swift and AppKit, Python 3.10+ with pip, Git, Make, Zig (tested with 0.17.0), Homebrew e2fsprogs and Android Studio’s JBR. Install Android SDK Platform 35, Build Tools 36.0.0 and NDK 29.0.14206865. The first build fetches pinned Debian display packages, Python dependencies and a32rt.

For development, supply a trusted, extracted PW6 5.20.1 `rootfs.img`. The build verifies the image digest before generating the extraction recipe. Phone setup uses the original `.bin` update. Run from the repository root.

```sh
bash scripts/test.sh
image=work/firmware/versions/kindle-paperwhite-6/5.20.1/rootfs.img
bash native/mobile.sh "$image"
python3 native/arm64/check.py build/InkDroid-0.1.2.apk
shasum -a 256 -c build/InkDroid-0.1.2.apk.sha256
```

Set `image` to your own path as needed. The first local build creates a private signing identity under `work/reader-signing/` unless you set `INK_SIGNING_DIR`. Keep that directory private and reuse it for upgrades. A different signing key cannot update the official APK in place. Only distribute the firmware-free mobile build.

[Contributor guide](AGENTS.md) · [Runtime selection and device tests](native/arm64/README.md) · [Private builds](native/README.md) · [中文安装说明](native/MOBILE.md)

## Acknowledgments and license

[iDroid](https://github.com/tiann/iDroid) informed the host design, [NixBox](https://github.com/ecooxai/nixbox) illustrated running Linux user space on Android, and [eink-emulator](https://github.com/katadelos/eink-emulator) helped with early firmware testing. The ARM64 host uses [a32rt](native/arm64/NOTICE) under Apache-2.0.

InkDroid is independent of Amazon and Google. Use only firmware and books you are entitled to use. Amazon software and third-party components retain their own licenses.

Copyright © 2026 InkDroid contributors. Licensed under the [GNU GPL v3 or later](LICENSE), without warranty.
