# InkDroid

Run the original Kindle Home, Library and reader on Android. Import a DRM-free MOBI, read offline and pick up where you left off. Setup runs on your phone without a computer, root or QEMU.

**[Download InkDroid 0.1.2 · Universal APK (3.6 MB)](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-0.1.2.apk)** · [Release notes](https://github.com/everettjf/InkDroid/releases/tag/v0.1.2) · [Checksums](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/SHA256SUMS)

**New in 0.1.2** — One APK runs on both Pixel 6 and Pixel 10 Pro. InkDroid automatically runs Kindle's ARM32 programs natively where supported and uses [ARM64 dynamic translation](native/arm64/README.md) on 64-bit-only phones.

## Watch the demos

### Pixel 10 Pro · v0.1.2 · 0:25

https://github.com/user-attachments/assets/66f24808-f0e2-4915-a1e6-cf8371060e52

[Download the Pixel 10 Pro demo (MP4)](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-0.1.2-Pixel10Pro.mp4)

### Pixel 6 · v0.1.0 · 1:43

https://github.com/user-attachments/assets/0789b7c5-e976-491d-9cc3-5d7062d0635f

[Download the Pixel 6 demo (MP4)](https://github.com/everettjf/InkDroid/releases/download/v0.1.0/InkDroid-0.1.0-Pixel6.mp4)

## Screenshots

| Home · Pixel 6 | Library · Pixel 10 Pro | Resuming a book · Pixel 10 Pro |
|:---:|:---:|:---:|
| ![Kindle Home](docs/images/home.png) | ![Field Notes at 4%](docs/images/library.png) | ![Field note 3 after restarting](docs/images/reading.png) |

The Pixel 10 Pro demo shows offline reading and resuming a book. The Pixel 6 demo also covers setup, with the firmware download sped up 12×.

## Will it run on my phone?

InkDroid is an experimental hobby project. Testing has been limited to two phones running Android 17. **Devices using 16 KiB memory pages are unsupported.**

| Phone | Execution | Time to Home after setup |
|---|---|---|
| Pixel 6 | Native ARM32 | 1.6–1.8 s |
| Pixel 10 Pro | ARM64 translation | 11.6–11.9 s |

Times cover three completed cold starts per device, measured until the Kindle display attached. One additional Pixel 10 Pro run was interrupted when another app came to the foreground.

| Requirement | What you need |
|---|---|
| Android | Android 10 or later, ARM32 or ARM64 and 4 KiB memory pages |
| Free storage | 2.2 GiB for first launch |
| Firmware | Kindle Paperwhite, 12th generation (PW6), version **5.20.1** |
| Books | DRM-free MOBI6/7, including legacy MOBI inside `.azw` files, up to 128 MiB each |

EPUB, AZW3, KFX and PDF imports are unsupported. The reader works offline. Amazon sign-in, the Kindle Store and cloud sync are outside the scope of this release.

## Read your first book

1. Install **InkDroid-0.1.2.apk** and open **InkDroid**.
2. Choose **Download from Amazon** (393 MiB) or **Choose a local .bin file**. Both options verify the firmware with SHA-256 before unpacking it. Keep the setup screen open. If a download stops, reopen the app and select **Resume download**.
3. Open **Library**. If prompted to sign in, tap **Cancel**. Try *InkDroid Field Notes* or tap **Import MOBI** to add your own book.
4. Tap the right or left edge to turn pages. Tap **Close book** and reopen the book from your library to resume reading.

## Updating InkDroid

**Upgrading from 0.1.0 or 0.1.1?** Install the APK over your existing mobile app to keep your books and reading positions. The name changed from InkDroid Reader to InkDroid. The package and signing key are unchanged.

- Open **Settings → Check for updates** on the setup screen or reader toolbar to check GitHub for a newer stable release. The same menu includes the release notes and language selector.
- After setup, InkDroid checks in the background when the desktop opens. A successful check is valid for 24 hours. Turn off **Daily update check** in Settings to disable automatic checks.
- Choose **Download** to open the APK in your browser, then confirm the update in Android. You can also defer the reminder for a day or skip that version. Manual checks ignore both choices.

These checks update the Android app only. The Kindle firmware stays on 5.20.1. No APK is downloaded or installed automatically.

Books and reading positions stay on the device. Uninstalling or clearing app data deletes them. The mobile app (`dev.inkdroid.mobile`) has a separate library from the developer and personal builds.

## How it works

The APK contains no Amazon firmware. On first launch, InkDroid extracts the required files from a verified update. The app runs ARM32 Kindle processes directly where supported. On ARM64-only devices it translates them with [a32rt](https://github.com/zw3rk/a32rt). A private X11 display forwards touch input and presents the reader. The installer and update checker have network access, while the host limits Kindle processes to local Unix sockets.

## Build from source

Check out `v0.1.2` or download the [source archive](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-0.1.2-source.zip). The [display component sources](https://github.com/everettjf/InkDroid/releases/download/v0.1.2/InkDroid-display-source.zip) are available separately. The build fetches a pinned revision of [a32rt](https://github.com/zw3rk/a32rt/tree/9da56e633d291ea9b1721135047feba48d43eb57) and applies the [Android patch](native/arm64/android.patch).

On an Apple Silicon Mac, install Python 3.10+, Git, Zig (tested with 0.17.0), Xcode command line tools, Homebrew e2fsprogs and Android Studio with SDK Platform 35, Build Tools 36.0.0 and NDK 29.0.14206865. The build uses a trusted PW6 5.20.1 root image to generate the extraction manifest.

```sh
bash scripts/test.sh
bash native/mobile.sh /path/to/rootfs.img
shasum -a 256 -c build/InkDroid-0.1.2.apk.sha256
```

Keep the signing material in `work/reader-signing/` private and reuse it for upgrades. Only distribute the firmware-free mobile build.

[Personal and developer builds](native/README.md) · [Full-system QEMU experiment](FULL_SYSTEM.md) · [Original project plan (Chinese)](PLAN.md)

## Acknowledgments and license

[iDroid](https://github.com/tiann/iDroid) informed the host design, [NixBox](https://github.com/ecooxai/nixbox) illustrated how to run Linux user space on Android, and [eink-emulator](https://github.com/katadelos/eink-emulator) provided a reference environment for Kindle boot testing.

InkDroid is an independent project, unaffiliated with Amazon or Google. Use only firmware and books you are entitled to use. Amazon software and third-party components retain their own licenses.

Copyright © 2026 InkDroid contributors. Licensed under the [GNU GPL v3 or later](LICENSE), without warranty.
