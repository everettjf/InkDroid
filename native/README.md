# InkDroid Native · Pixel 6 experiment

This is an independent Android app, `dev.inkdroid.nativehost`. It runs ARM32 programs from a local PW6 5.20.1 image directly on an ARM32-capable Android kernel. It has no QEMU dependency, emulator backend or network permission. The original full-system app remains separate.

Tap **Kindle desktop · experimental** to start the original KPPMainApp. Allow about a minute for offline services to time out. Home and Library render on the Pixel 6. Cancel the optional sign-in prompt. Select **Open field notes** below the display to open the generated MOBI7 sample in the original KPP reader. Dismiss any first-run tips. Tap the right edge for the next page, the left edge for the previous page, or the top for the reader controls. **Close book** returns to the desktop. Android Back or **Exit** leaves the desktop.

The button sends a LIPC open request directly to the reader. The book is not indexed in Library. This build does not support importing arbitrary books or restoring the original reader's position. The sample PDF on the initial screen uses the stock libfpdfemb.so with Android controls.

## Reproduce on Apple Silicon

Use the tools listed in the [main README](../README.md) and a trusted, locally extracted PW6 5.20.1 filesystem. These steps assume a 4 KiB page size and Android support for armeabi-v7a. Android 17 may show a deprecated ABI notice. A 64-bit-only phone cannot run this build.

```sh
root=$(bash native/extract.sh work/eink/firmware/versions/kindle-paperwhite-6/5.20.1/rootfs.img)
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

The app uses D-Bus and LIPC to launch KPP views directly. The full Java framework, IPCN across processes, catalog indexing, accounts and cloud services remain incomplete. No Android system services are installed. Private logs include files/home.log and files/display.log.

## Pixel 6 checks

Tap **Run system checks** and allow about 15 seconds. Use Back to return. Check the logs after the probes finish.

```sh
adb -s "$ANDROID_SERIAL" shell run-as dev.inkdroid.nativehost cat files/report.txt
adb -s "$ANDROID_SERIAL" shell run-as dev.inkdroid.nativehost cat files/framework.log
```

On Android 17 the original BusyBox, glibc 2.35, Xorg version command, Corretto 21.0.12, D-Bus method call, and LIPC service listing worked. The Java Concierge framework reached the startup of portability-impl and KAF, then exited with code 2. Xorg and KPPMainApp did not produce a desktop during the short probes. The pdfreader executable entered main and exited with 255. The KFX reader printed help. None of those command-line checks establish working GUI services.

One run of the simple sample on pages 3 through 22 measured 30 ms median and 41 ms nearest-rank P95. Timing starts at the Android page request in the worker and ends at bitmap creation. It includes the guest library, pipe transfer and pixel conversion. It excludes input dispatch, display presentation and first-page initialization. A cold app restart restored page 22.
