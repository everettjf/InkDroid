# Personal and developer builds

For the current mobile release, see the [InkDroid installation guide](../README.md#read-your-first-book).

The personal reader uses `dev.inkdroid.reader`. The developer app uses `dev.inkdroid.nativehost`. They have independent private libraries. Both builds run ARM32 programs from a local PW6 5.20.1 image and require ARM32 app support. They include firmware components and must stay private. For ARM64-only phones use the [universal mobile build](../README.md#build-from-source).

## Build the personal APK on Apple Silicon

Install Python 3.10+ with pip, Git, Swift with AppKit, e2fsprogs, Android Studio JBR, Android SDK platform 35, Build Tools 36.0.0 and NDK 29.0.14206865. The download option also requires KindleTool on PATH. Run from the checkout root.

```sh
bash native/reader.sh work/firmware/versions/kindle-paperwhite-6/5.20.1/rootfs.img
# Optional firmware download with KindleTool
# bash native/reader.sh --download
shasum -a 256 -c build/InkDroidReader.apk.sha256
adb -s "$ANDROID_SERIAL" install -r build/InkDroidReader.apk
```

The script pins the root filesystem digest, extracts it without mounting it and signs a non-debuggable APK. Keep the APK private. Back up `work/reader-signing/` securely for upgrades, or set `INK_SIGNING_DIR` to a durable private directory before the first build. Always reuse the same signing identity. The keystore and its password must stay out of version control. No firmware import or ADB commands are needed on the phone after installation.

## Read a local book

1. Open InkDroid Reader. In the separate developer app, tap **Kindle desktop · experimental**. Wait for the Home and Library tabs.
2. Tap **Import MOBI** and choose a trusted, DRM-free MOBI6/7 file (including legacy MOBI inside .azw) up to 128 MiB. Android grants access to that document only. The app copies it into private storage. The original stays in place.
3. In **Library**, dismiss the optional sign-in prompt with **Cancel**, then tap the book. The sample **InkDroid Field Notes** is also indexed.
4. Dismiss any first-use tips. Tap the right edge to advance, left edge to go back, or top for the Kindle toolbar. **Close book** returns to the desktop. **Exit** leaves the desktop.

The offline catalog persists across restarts and deduplicates identical file bytes. Clearing app data or uninstalling removes imported copies. Each valid KPP updatePosition event saves the visible MOBI offset by book using a synced temporary file and atomic rename. Reopening passes the saved offset as openToPosition. Library percentages are estimates refreshed at startup. An import restarts the offline session to refresh the catalog. The importer does not support EPUB, PDF, KFX, AZW3/KF8 or encrypted files. The initial PDF demo uses the firmware library with separate Android controls.

## Developer APK on Apple Silicon

Use the tools listed in the [main README](../README.md) and a trusted, locally extracted PW6 5.20.1 filesystem. These steps assume a 4 KiB page size and Android support for armeabi-v7a. Android 17 may show a deprecated ABI notice. A 64-bit-only phone cannot run this build.

```sh
root=$(bash native/extract.sh work/firmware/versions/kindle-paperwhite-6/5.20.1/rootfs.img)
bash native/build.sh "$root"
adb -s "$ANDROID_SERIAL" install --no-incremental -r build/InkDroidNative.apk
adb -s "$ANDROID_SERIAL" shell am start -n dev.inkdroid.nativehost/.NativeHost
```

Add `--ez desktop true` to the start command for direct launch. The build fetches SHA-256 pinned Debian armhf display packages and PySquashfsImage. It requires Python 3 with pip, Swift, bsdtar, debugfs and the Android toolchain in build.sh.

Keep the debug APK private. It contains proprietary files copied from the local firmware. The repository contains only the experiment's source. No firmware files, signed APKs or private keys should be committed. Only the generated test documents are bundled.

## How it works

- The build resolves ARM32 dynamic dependencies and packs them in the APK native library directory. The app creates an app-private directory tree of links to installed files. The Pixman copy has the executable-stack flag removed.
- The standalone ARM host maps the firmware's glibc interpreter and supplies an ELF startup stack. Android handles normal Linux calls. Unsupported calls reported to the host via SIGSYS return ENOSYS. This leaves Android permissions unchanged and does not implement all Linux semantics. In particular robust futex registration remains unsupported.
- A small compatibility library supplies the app's own UID information, process-relative paths for Java, and the POSIX accept interface over the app-local D-Bus socket. The PDF client uses the [Foxit Embedded API](https://cdn01.foxitsoftware.com/pub/foxit/special/docs/group___f_p_d_f_a_p_i.html) and its [file access callbacks](https://cdn02.foxitsoftware.com/pub/foxit/special/docs/struct_f_p_d_f_e_m_b___f_i_l_e___a_c_c_e_s_s.html).
- [NixBox](https://github.com/ecooxai/nixbox) and [iDroid](https://github.com/tiann/iDroid) informed the architecture. This prototype uses a separate ARM32 implementation.

## Display and system services

Xvfb runs at 1080 × 1440 and 300 DPI inside the Android app. Panel reads the XWD framebuffer and sends scaled touch coordinates over a pipe to the XTest client. The host maps firmware paths, board data and the display socket into private storage. It serves a synthetic device ID for local offline use. Ordinary Linux calls run directly, without intercepting every syscall.

The app uses D-Bus and LIPC to launch KPP views directly. The build creates an app-owned offline catalog from the local firmware SQL schemas. The importer writes Entries directly. KPP renders its own Library and issues file launches, which the compatibility layer passes to kppReader for the catalog’s generated filenames. The Java catalog scanner, cross-process IPCN, accounts and cloud services remain unavailable. No Android system services are installed. Private logs include files/home.log and files/display.log.

## Startup on Pixel 6

The offline host reports unavailable registration immediately, bounds IPC connection waits and caches the bundled fonts and installed resources. It uses the firmware’s Latin and Chinese fonts. Other scripts may have limited coverage.

On Android 17, launching with `--ez desktop true` took 7.14 seconds with the resource and font caches cleared. Two force-stopped launches with caches retained took 1.80 and 1.66 seconds. These are individual observations. The measurement starts at activity construction and ends after detecting dark and light pixels in the Home navigation strip, before Android presents its first frame. The initial PDF demo and installation are excluded.

## Reading position regression checks

```sh
dir=$(mktemp -d)
cc -Wall -pthread tests/ProgressTest.c -o "$dir/check" && (cd "$dir" && ./check)
```

On the device, turn the sample to chapter 3, close and reopen it, then import another MOBI and turn to chapter 5. Force-stop while reading. Open both books from Library and verify they resume independently. Turn back one page, repeat, and check that the newer position wins.

## Pixel 6 developer checks

Tap **Run system checks** and allow about 15 seconds. Use Back to return. Check the logs after the probes finish.

```sh
adb -s "$ANDROID_SERIAL" shell run-as dev.inkdroid.nativehost cat files/report.txt
adb -s "$ANDROID_SERIAL" shell run-as dev.inkdroid.nativehost cat files/framework.log
```

On Android 17 the original BusyBox, glibc 2.35, Xorg version command, Corretto 21.0.12, D-Bus method call, and LIPC service listing worked. The Java Concierge framework reached the startup of portability-impl and KAF, then exited with code 2. Xorg and KPPMainApp did not produce a desktop during the short probes. The pdfreader executable entered main and exited with 255. The KFX reader printed help. None of those command-line checks establish working GUI services.

One run of the simple sample on pages 3 through 22 measured 30 ms median and 41 ms nearest-rank P95. Timing starts at the Android page request in the worker and ends at bitmap creation. It includes the guest library, pipe transfer and pixel conversion. It excludes input dispatch, display presentation and first-page initialization. A cold app restart restored page 22.
