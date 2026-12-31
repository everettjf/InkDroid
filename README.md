# InkDroid

InkDroid aims to run e-reader operating systems locally on Android without root or flashing. The first target is the Kindle Paperwhite 6 interface and reader on an arm64 phone.

**Status** — Early development. No working APK is available yet. See the [implementation plan (中文)](PLAN.md) for milestones and acceptance tests.

## First milestone

Prepare a reader instance on a Mac, import it on Android, and disconnect the computer. In airplane mode, open a DRM-free document in the original reader, turn pages, and resume reading after a restart.

The first prototype will use QEMU system emulation. Native execution is a research option pending firmware compatibility tests. Firmware, books, and prepared device images are not included. Account sign-in, store access, and cloud sync are outside the first release.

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
