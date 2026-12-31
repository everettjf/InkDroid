# One APK for ARM32 and ARM64

InkDroid 0.1.2 uses the mobile package `dev.inkdroid.mobile` and the existing signing identity. The separate debug package `dev.inkdroid.arm64` has its own storage. Installing the mobile APK leaves that app's library untouched.

## Build and verify

Use the [mobile prerequisites](../../README.md#build-from-source) including Zig (tested with 0.17.0). From the repository root run

```sh
bash scripts/test.sh
bash native/mobile.sh /absolute/path/to/rootfs.img
python3 native/arm64/check.py build/InkDroid-0.1.2.apk
adb install -r build/InkDroid-0.1.2.apk
```

The build exports a pinned [a32rt](https://github.com/zw3rk/a32rt/tree/9da56e633d291ea9b1721135047feba48d43eb57) tree, applies [the Android changes](android.patch) and builds a static ARM64 PIE. Both hosts are named libhost.so in their respective ABI directories. Android extracts supported hosts through multiArch. The ARM32 display tools and compatibility libraries are shared assets. Kindle binaries come from the verified PW6 5.20.1 firmware at setup.

## Runtime selection

The Android UI can run in a 64-bit process on both phones. The [runtime selector](../RuntimeHost.java) chooses the child executable independently.

| Device capability | Kindle execution |
|---|---|
| 32-bit Android process | Primary ARM32 host |
| 64-bit process with armeabi-v7a support and an executable secondary ARM32 host | Secondary ARM32 host |
| 64-bit process without an available ARM32 host | ARM64 translator |

The translator starts with the firmware's ARM32 dynamic linker. a32rt translates ARM32 blocks into AArch64 instructions and falls back to its interpreter for some instructions. Both hosts limit guest sockets to local Unix IPC. The Android patch reserves room for the fixed-address KPP executable, expands the mapping and JIT caches, implements msync and virtual UUIDs, uses accept4 and rejects identity changes. The APK includes the Apache 2.0 license and [attribution](NOTICE).

## Regression test

Run on each phone using the same signed APK. Keep 2.2 GiB free for a fresh installation. Select **Download from Amazon** or choose the local firmware. For an upgrade, confirm that existing books and progress survive without another download. Open Library, cancel the optional sign-in prompt, open InkDroid Field Notes and turn to chapter 3. Close and reopen it. Then force-stop while reading and verify that the same location opens again.

```sh
adb shell am force-stop dev.inkdroid.mobile
adb shell am start -W -n dev.inkdroid.mobile/dev.inkdroid.nativehost.NativeHost
adb shell logcat -d -s InkDroid:I
```

Look for ARM32 native on Pixel 6 and ARM64 DBT on Pixel 10 Pro. Display attachment time measures startup inside the app and excludes firmware setup on subsequent launches. Both devices use 4 KiB pages. Devices with 16 KiB pages remain unsupported.
