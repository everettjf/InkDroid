# InkDroid

Run the original Kindle Home, Library and reader on a compatible Android phone. Import a MOBI book, read offline and pick up where you left off. Setup runs entirely on the phone, without root or QEMU.

**[Download InkDroid 0.1.1 APK](https://github.com/everettjf/InkDroid/releases/download/v0.1.1/InkDroid-0.1.1.apk)** · [Pixel 6 demo (MP4, 1:43)](https://github.com/everettjf/InkDroid/releases/download/v0.1.0/InkDroid-0.1.0-Pixel6.mp4) · [Release notes](https://github.com/everettjf/InkDroid/releases/tag/v0.1.1) · [Checksums](https://github.com/everettjf/InkDroid/releases/download/v0.1.1/SHA256SUMS)

| Kindle Home | Local library | Reading after a restart |
|:---:|:---:|:---:|
| ![Kindle Home on Pixel 6](docs/images/home.png) | ![Two imported titles in the Kindle library](docs/images/library.png) | ![Chapter 5 of A River in Winter, resumed at 56%](docs/images/reading.png) |

The demo shows the original 0.1.0 build on a Pixel 6. Only the firmware download is sped up (12×).

## Will it run on my phone?

**Tested on Pixel 6 running Android 17.** The Kindle programs are 32-bit ARM binaries. A phone that only runs 64-bit apps cannot install InkDroid.

| Requirement | What you need |
|---|---|
| Android | Android 10 or later, 32-bit ARM app support (`armeabi-v7a`) and 4 KiB memory pages |
| Free storage | 2.2 GiB for first launch |
| Firmware | Kindle Paperwhite, 12th generation (PW6), version **5.20.1** |
| Books | DRM-free MOBI6/7, including legacy MOBI inside `.azw` files, up to 128 MiB each |

EPUB, AZW3, KFX and PDF imports are unsupported. The reader works offline. Amazon sign-in, the Kindle Store and cloud sync are outside the scope of this release.

## Read your first book

1. Install **InkDroid-0.1.1.apk** and open **InkDroid Reader**. Android may show a compatibility warning for the 32-bit app.
2. Choose **Download from Amazon** (393 MiB) or **Choose a local .bin file**. Both options verify the firmware with SHA-256 before unpacking it. Keep the setup screen open. If a download stops, reopen the app and select **Resume download**.
3. Open **Library**. If prompted to sign in, tap **Cancel**. Try *InkDroid Field Notes* or tap **Import MOBI** to add your own book.
4. Tap the right or left edge to turn pages. Tap **Close book** and reopen the book from your library to resume reading.

## Updating InkDroid

**Coming from 0.1.0?** Download the APK above and install it over your existing mobile app. Update detection starts with 0.1.1.

- Open **Settings → Check for updates** on the setup screen or reader toolbar to check GitHub for a newer stable release. The same menu includes the release notes and language selector.
- After setup, InkDroid checks in the background when the desktop opens. A successful check is valid for 24 hours. Turn off **Daily update check** in Settings to disable automatic checks.
- Choose **Download** to open the APK in your browser, then confirm the update in Android. You can also defer the reminder for a day or skip that version. Manual checks ignore both choices.

These checks update the Android app only. The Kindle firmware stays on 5.20.1. No APK is downloaded or installed automatically.

Books and reading positions stay on the device. Uninstalling or clearing app data deletes them. The mobile app (`dev.inkdroid.mobile`) has a separate library from the developer and personal builds.

## How it works

The APK contains no Amazon firmware. On first launch, InkDroid extracts the required files from a verified update. An ARM32 host runs Kindle processes directly on the Android kernel. A private X11 display forwards touch input and presents the reader. The installer and update checker have network access, while the host limits Kindle processes to local Unix sockets.

## Build from source

Use the [source archive](https://github.com/everettjf/InkDroid/releases/download/v0.1.1/InkDroid-0.1.1-source.zip) or check out `v0.1.1` to build the release APK (version code 7). The [display component sources](https://github.com/everettjf/InkDroid/releases/download/v0.1.1/InkDroid-display-source.zip) are available separately.

On an Apple Silicon Mac, install Python 3.10+, Git, Xcode command line tools, Homebrew e2fsprogs and Android Studio with SDK Platform 35, Build Tools 36.0.0 and NDK 29.0.14206865. The build uses a trusted PW6 5.20.1 root image to generate the extraction manifest.

```sh
bash scripts/test.sh
bash native/mobile.sh /path/to/rootfs.img
shasum -a 256 -c build/InkDroid-0.1.1.apk.sha256
```

Keep the signing material in `work/reader-signing/` private and reuse it for upgrades. Only distribute the firmware-free mobile build.

[Personal and developer builds](native/README.md) · [Full-system QEMU experiment](FULL_SYSTEM.md) · [Original project plan (Chinese)](PLAN.md)

## Acknowledgments and license

[iDroid](https://github.com/tiann/iDroid) informed the host design, [NixBox](https://github.com/ecooxai/nixbox) illustrated how to run Linux user space on Android, and [eink-emulator](https://github.com/katadelos/eink-emulator) provided a reference environment for Kindle boot testing.

InkDroid is an independent project, unaffiliated with Amazon or Google. Use only firmware and books you are entitled to use. Amazon software and third-party components retain their own licenses.

Copyright © 2026 InkDroid contributors. Licensed under the [GNU GPL v3 or later](LICENSE), without warranty.
