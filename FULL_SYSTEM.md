# Experimental full-system build

This separate QEMU experiment uses a desktop-prepared disk image. For the native Android release, see the [mobile instructions](README.md).

## Full-system quick start

1. Build the APK and prepare an archive using the instructions below.
2. Install `build/InkDroid.apk` and copy `Reader.zip` to Downloads on the phone.
3. Launch InkDroid and tap **Import reader**. Select the archive you prepared. Leave the app open during startup. On our Pixel 6 running Android 17 the first boot took about 10½ minutes and the screen can stay blank while the Kindle framework starts.
4. Tap **Library**, dismiss the sign-in prompt with **Cancel**, and open **InkDroid**. Dismiss the first-use reading tips. Tap the right edge to turn pages. Tap the top of a page to show the Kindle toolbar.
5. Use **Save & close** below the reader and wait for InkDroid to exit. Reopen it and tap **Resume reading**. Reserve at least 2.5 GB of free space for this experimental checkpoint. **Open reader** performs a cold boot if no checkpoint is pending. The writable disk stays in app-private storage. Uninstalling the app removes that disk and all reading progress.

Use only your own trusted firmware and DRM-free documents. The archive checksums detect corruption, not who created the archive. The guest has no network device and the app requests no network permission. Account login, store access, cloud sync, and updates inside the guest are outside this preview.

## Build on Apple Silicon

The tested setup uses Homebrew Python 3, Ninja, pkg-config, Meson, Zig 0.17, GLib, Pixman, libslirp, e2fsprogs, KindleTool, Android Studio's JBR, Android SDK platform 35, Build Tools 36.0.0 and NDK 29.0.14206865. Make sure `kindletool` and the e2fsprogs tools are on PATH. Reserve about 20 GB for the source, builds and temporary images.

Run these commands from the InkDroid checkout. The initial build needs internet access for source, build dependencies and the official firmware download. Review [upstream setup instructions](https://github.com/katadelos/eink-emulator#quick-start) first.

```sh
mkdir -p work
git clone https://github.com/katadelos/eink-emulator.git work/eink
git -C work/eink checkout a991abe423b6f01eb46abe8b36aa759d77ff5d56
git -C work/eink -c submodule.qemu.url=https://github.com/katadelos/qemu.git submodule update --init --depth 1 qemu
export PATH="/opt/homebrew/opt/e2fsprogs/sbin:/opt/homebrew/opt/e2fsprogs/bin:$PATH"
bash scripts/runtime.sh work/eink
bash scripts/apk.sh build/cross/arm/qemu-system-aarch64 work/eink/qemu
```

The runtime script checks the custom QEMU revision, builds Pixman from source and links the ARM64 executable against static dependencies. The APK script packages the executable and keymap and signs a local debug build. Keep the debug keystore private. Before redistributing any binaries, review the separate licenses and corresponding source requirements of QEMU and its dependencies.

### Prepare an offline instance

```sh
(
  cd work/eink/qemu
  AR=/usr/bin/ar RANLIB=/usr/bin/ranlib ./configure --python=/opt/homebrew/bin/python3 \
    --target-list=aarch64-softmmu --disable-docs --disable-werror --enable-slirp --disable-pvg -Dqom_cast_debug=false
  ninja -C build -j6 qemu-system-aarch64 qemu-img
  codesign --force --sign - build/qemu-system-aarch64
  codesign --force --sign - build/qemu-img
)
(cd work/eink && ./eink create pw6 --model kindle-paperwhite-6 --profile production --firmware 5.20.1 --no-opkg)
swift tests/Book.swift "$PWD/work/Test.pdf"
python3 tools/pack.py work/eink work/Reader.zip --pdf work/Test.pdf
```

Replace `work/Test.pdf` in the final command with a PDF of your own. The packer starts from the clean base image, adds the document at `/documents/InkDroid.pdf` on the user partition, verifies a readback, and exports a standalone QCOW2 disk plus boot files. It does not export an existing desktop session. The preview accepts one initial import and does not overwrite an installed library.

## Architecture and tests

The ARM64 host runs a separate QEMU process with TCG, a 2 GiB guest, and a 128 MiB translation cache. The original reader programs checked in PW6 5.20.1 are ARM32. A private Unix socket carries RFB display updates and pointer input. The Android activity presents the reader in portrait orientation. **Save & close** pauses the CPU, saves an internal QCOW2 snapshot via the private QMP monitor and quits the emulator. A successful display connection consumes the resume marker. Force-stopping the app can lose reading progress. This build has no background service.

Run `bash scripts/test.sh` for the packer and panel tests. The [desktop smoke client](tests/PanelSmoke.java) uses the same [RFB code](app/src/dev/inkdroid/app/Panel.java) as Android. See [PLAN.md](PLAN.md) for the original plan in Chinese.
