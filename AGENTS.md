# InkDroid contributor guide

## Scope

The public product is **InkDroid**, package `dev.inkdroid.mobile`. The supported build starts at `native/mobile.sh`. The launcher and reader run in Android user space. The original full-system experiment is retired. Its design notes in `PLAN.md` are historical. Use the [README](README.md) for current requirements and the [runtime guide](native/arm64/README.md) for device testing.

The current release is 0.1.2 (version code 8). Build one universal APK. Preserve the package, signing identity, offline library and saved positions across upgrades. The UI supports English and Simplified Chinese. Keep public README text in English and update the [Chinese mobile guide](native/MOBILE.md) when user-facing steps change.

## Where to make changes

| Area | Files and behavior |
|---|---|
| Packaging | `native/mobile.sh` verifies the root image. `extract.sh` reads ext4 with debugfs. `build.sh` compiles the Java and native code, assembles the manifest, aligns the APK and signs it. The mobile manifest is derived from `native/AndroidManifest.xml`. |
| Firmware | `native/prepare.py` and `native/recipe.py` generate the extraction data. `native/Firmware.java` verifies and extracts the official update. `native/Setup.java` prepares the offline databases and readiness marker. |
| Process selection | `native/RuntimeHost.java` selects the installed ARM32 host when executable and supported, otherwise the ARM64 translator on a 64-bit process. The UI process ABI alone does not establish which child is running. |
| Execution | `native/host.c` loads ARM32 programs directly. `native/arm64/build.sh` exports a pinned a32rt revision and applies `native/arm64/android.patch`. Keep translator changes in the patch. The ignored checkout is a cache. |
| Desktop | `native/NativeHost.java` coordinates setup, services, Home, the reader and session shutdown. `native/Panel.java` displays Xvfb output. `native/pointer.c` forwards touch input. `native/compat.c` includes the display and progress adapters. |
| Books | `native/Library.java` imports DRM-free MOBI6/7 and indexes books. `native/progress.c` persists positions by book. Preserve existing file names, offsets and atomic updates. |
| App updates | `native/ReleaseCheck.java` parses stable GitHub releases and builds download URLs. `native/AppUpdates.java` handles settings, reminders and manual checks. |

## Build and test

Run commands from the repository root. The [build prerequisites](README.md#build-from-source) describe the Apple Silicon toolchain. Use the SDK and NDK versions in `native/build.sh`. The mobile build requires Zig, e2fsprogs and Android Studio's JBR. No emulator, virtual disk, guest kernel or root access is required.

```sh
bash scripts/test.sh
image=work/firmware/versions/kindle-paperwhite-6/5.20.1/rootfs.img
bash native/mobile.sh "$image"
apk=build/InkDroid-0.1.2.apk
python3 native/arm64/check.py "$apk"
shasum -a 256 -c "$apk.sha256"
```

- The fast suite runs sample-book, release-check, runtime-selection and C reading-position tests. It also compiles the firmware integration test. It does not boot the Android UI.
- A full build needs a trusted Paperwhite 12th generation 5.20.1 root image. Set `image` to the actual path if stored elsewhere. The script checks its SHA-256. A phone takes the matching OTA `.bin`. The developer build takes `rootfs.img`.
- The mobile build writes a versioned APK and checksum under `build/`. Rebuilding the same version replaces local outputs. Use an isolated checkout for comparisons with an existing release. Generated sample PDF metadata can change the APK digest. Verify the exact published artifact against its own checksums.
- For firmware changes run the [integration test](native/MOBILE.md) with a verified local OTA or the interrupted-download test. This extracts private files under `build/pw6-*`. Check available space first.
- For a firmware change review URLs, byte length, OTA and root image hashes, recipe coverage, library schema and setup migration together. Keep the existing 4 KiB page check unless both runtimes and extraction have been validated on other page sizes.

## Device checks

Use `adb devices -l` and select the intended serial. Set `ANDROID_SERIAL` for each phone. Use the same APK for both tests.

```sh
adb -s "$ANDROID_SERIAL" shell getprop ro.product.cpu.abilist
adb -s "$ANDROID_SERIAL" shell getconf PAGE_SIZE
adb -s "$ANDROID_SERIAL" install -r "$apk"
adb -s "$ANDROID_SERIAL" shell am start -W -n dev.inkdroid.mobile/dev.inkdroid.nativehost.NativeHost
adb -s "$ANDROID_SERIAL" shell logcat -d -s InkDroid:I
```

1. Expect `ARM32 native` on Pixel 6 and `ARM64 DBT` on Pixel 10 Pro with 4 KiB pages. Confirm the log for the current process and visually check Home. Android activity launch time differs from Kindle display attachment time.
2. For setup changes test a clean install on a disposable profile, Amazon download, local file selection, invalid input, interruption and resume. Preserve user data when testing upgrades. Do not uninstall or clear an existing library without authorization.
3. Open Library, cancel the optional sign-in prompt, open Field Notes, turn pages both ways, close and reopen. Force-stop the app and verify the same location after relaunch. Check a second book independently when changing progress or import.
4. Verify language switching, manual update checks and any affected controls. Record tested devices, results and interruptions. Identify checks that could not run.

## Files, distribution and cleanup

- Keep firmware, extracted Amazon programs, private books, signing material and device data out of Git and public assets. Preserve `work/firmware/`, `work/reader-signing/` and any external `INK_SIGNING_DIR`. Treat firmware inputs as read-only. Check the expected signing key before releasing because a missing key can trigger new key generation.
- `work/native-display/` and `work/a32rt/` supply the active build. Check local edits before cleaning caches. Scope temporary cleanup to known generated paths. Avoid deleting the entire work or build tree.
- Maintain the guest restriction to local Unix sockets in both hosts. The Android installer and update checker use HTTPS. Limit book import to supported unencrypted formats.
- Only the universal mobile build is intended for distribution. [Personal and developer builds](native/README.md) contain firmware components. Keep them private.
- For a requested release, update the version code and name, APK path, tests and docs consistently. Use a stable tag `vX.Y.Z` and filename `InkDroid-X.Y.Z.apk` so the updater finds it. Check the certificate against the previous official APK, verify the archive split and publish checksums for the actual assets. Include project source, display sources from `native/sources.py` and applicable license notices.
- Preserve both README demo attachment URLs on their own lines with blank lines around them. Keep the direct Release MP4 links as fallbacks. When changing demos, test playback and seeking on the public repository page.
