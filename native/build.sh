#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export PATH="$JAVA_HOME/bin:$sdk/build-tools/36.0.0:$PATH"
jar="$sdk/platforms/android-35/android.jar"
mkdir -p build
out=$(mktemp -d "$PWD/build/native.XXXXXX")
trap 'python3 -c "import shutil,sys; shutil.rmtree(sys.argv[1])" "$out"' EXIT
mkdir -p "$out/classes"
python3 native/prepare.py "$1" "$out" "$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/llvm-readelf"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/armv7a-linux-androideabi29-clang" -O2 -Wall -fno-stack-protector -static -Wl,--image-base=0x30000000 native/host.c -o "$out/lib/armeabi-v7a/libhost.so"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/clang" --target=armv7a-linux-gnueabihf -fuse-ld=lld -O2 -Wall -nostdlib -fPIE -pie -Wl,--dynamic-linker=/lib/ld-linux-armhf.so.3 -Wl,-z,noexecstack native/render.c "$1/usr/lib/libfpdfemb.so" "$1/lib/libc.so.6" -o "$out/lib/armeabi-v7a/librender.so"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/clang" --target=armv7a-linux-gnueabihf -fuse-ld=lld -O2 -Wall -nostdlib -shared -fPIC -Wl,-z,noexecstack native/compat.c "$1/lib/libc.so.6" -o "$out/lib/armeabi-v7a/libcompat.so"
swift tests/Book.swift "$out/assets/sample.pdf"
javac --release 11 -cp "$jar" -d "$out/classes" native/*.java
aapt2 link -I "$jar" --manifest native/AndroidManifest.xml -o "$out/base.apk"
cd "$out"
d8 --min-api 29 --lib "$jar" --output . classes/dev/inkdroid/nativehost/*.class
zip -qr -1 base.apk assets classes.dex lib
zipalign -f -P 16 4 base.apk aligned.apk
if [ ! -f ../debug.jks ]; then
    keytool -genkeypair -alias androiddebugkey -keyalg RSA -keystore ../debug.jks -storepass android -keypass android -validity 3650 -dname "CN=Android Debug"
fi
apksigner sign --ks ../debug.jks --ks-pass pass:android --out ../InkDroidNative.apk aligned.apk
apksigner verify ../InkDroidNative.apk
