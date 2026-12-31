# InkDroid

Run the original Kindle Home, Library and reader on a compatible Android phone. InkDroid runs the ARM32 programs directly, without root, QEMU or a computer.

**[Download InkDroid 0.1.0 · English / 简体中文](https://github.com/everettjf/InkDroid/releases/download/v0.1.0/InkDroid-0.1.0-bilingual.apk)** · [Pixel 6 video demo](https://github.com/everettjf/InkDroid/releases/download/v0.1.0/InkDroid-0.1.0-Pixel6.mp4) · [Release notes and checksums](https://github.com/everettjf/InkDroid/releases/tag/v0.1.0) · [中文安装指南](native/MOBILE.md)

## Language / 语言

InkDroid follows the phone language by default. Chinese uses Simplified Chinese and other languages use English. Tap **EN** or **中文** on the setup screen or the bottom toolbar to change it. The reader restarts and remembers your choice. Reopen your book from the library to resume reading.

默认跟随系统语言。点首次设置页或底栏的 **EN** 或 **中文**，可选择跟随系统、英语或简体中文。切换后阅读器重启，书库和进度保留，图书原文不会被翻译。

Already using 0.1.0? Install the bilingual APK over the original to keep your books. The [bilingual source archive](https://github.com/everettjf/InkDroid/releases/download/v0.1.0/InkDroid-0.1.0-bilingual-source.zip) corresponds to this update. The original tag still identifies the initial build.

## Before you install

- **Tested on Pixel 6 running Android 17.** Requires Android 10 or later, support for 32-bit ARM apps (`armeabi-v7a`) and 4 KiB memory pages. A 64-bit-only phone cannot install this APK.
- **Reserve 2.2 GiB for setup.** The APK contains no Amazon firmware. You can supply a local update or download approximately 393 MiB over Wi-Fi.
- **Use your own DRM-free books.** The reader supports MOBI6/7, including legacy MOBI in `.azw` files, up to 128 MiB per book. EPUB, AZW3, KFX, PDF import and cloud sync are unsupported.

## Start reading

1. Install the APK and open **InkDroid Reader**. Android may show a compatibility warning for the 32-bit app.
2. Choose **Download from Amazon** or **Choose a local .bin file**. Both paths require Kindle Paperwhite 12th generation (PW6) firmware **5.20.1**. InkDroid verifies SHA-256 and prepares the files on your phone. Keep the screen open. If interrupted, choose **Resume download**.
3. Open **Library** and tap **Cancel** if prompted to sign in. Try *InkDroid Field Notes* or tap **Import MOBI** to add a book.
4. Tap the right or left edge to turn pages. Tap **Close book** to return to the library. Reopen a book to continue where you left off, even after restarting the app.

Books and reading positions stay on this device. Uninstalling the app or clearing its data removes them. The mobile release uses `dev.inkdroid.mobile` and keeps a separate library from the earlier personal and developer builds.

The [demo](https://github.com/everettjf/InkDroid/releases/download/v0.1.0/InkDroid-0.1.0-Pixel6.mp4) shows first launch, firmware setup, an English MOBI import and reading progress after a restart. Only the download wait is sped up (12×). The English recording uses the original 0.1.0 interface with a separate app ID to preserve the existing library. The bilingual build adds a language button.

## Build and development

See the [mobile build and verification guide](native/MOBILE.md) for the release build. Maintainers use a verified PW6 root image to generate an extraction manifest. The Android installer handles downloads, while the native host limits reader socket creation to local Unix sockets. Amazon software remains subject to its own terms. Use only software you are entitled to use.

[Personal and developer builds](native/README.md) · [Original project plan](PLAN.md) · [Experimental QEMU build](FULL_SYSTEM.md)

## Design references

- [eink-emulator](https://github.com/katadelos/eink-emulator) provides the reference environment for virtual e-reader hardware and desktop boot tests.
- [iDroid](https://github.com/tiann/iDroid) informs the Android host architecture and the display and input interfaces.
- [NixBox](https://github.com/ecooxai/nixbox) illustrates how Linux user space can run on Android.

InkDroid is an independent project. It is not affiliated with or endorsed by Amazon, Google, or the projects listed above.

## License

Copyright © 2026 InkDroid contributors

InkDroid is free software. You may redistribute it and modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

InkDroid is distributed without any warranty, including the implied warranties of merchantability or fitness for a particular purpose. See the [GNU General Public License](LICENSE) for details.

SPDX-License-Identifier: GPL-3.0-or-later
