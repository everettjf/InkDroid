#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -eu
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export PATH="$JAVA_HOME/bin:$sdk/build-tools/36.0.0:$PATH"
jar="$sdk/platforms/android-35/android.jar"
mkdir -p build
out=$(mktemp -d "$PWD/build/apk.XXXXXX")
mkdir -p "$out/classes" "$out/lib/arm64-v8a"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/llvm-strip" -o "$out/lib/arm64-v8a/libink.so" "${1:?supply ARM64 static QEMU executable}"
javac --release 11 -cp "$jar" -d "$out/classes" app/src/dev/inkdroid/app/*.java
aapt2 compile --dir app/res -o "$out/resources.zip"
aapt2 link "$out/resources.zip" -I "$jar" --manifest app/AndroidManifest.xml -o "$out/base.apk"
mkdir -p "$out/assets/keymaps"
cp "${2:?supply QEMU source directory}/pc-bios/keymaps/en-us" "$out/assets/keymaps/"
cd "$out"
d8 --min-api 29 --lib "$jar" --output . classes/dev/inkdroid/app/*.class
zip -q base.apk assets/keymaps/en-us classes.dex lib/arm64-v8a/libink.so
zipalign -f -P 16 4 base.apk aligned.apk
if [ ! -f ../debug.jks ]; then
    keytool -genkeypair -alias androiddebugkey -keyalg RSA -keystore ../debug.jks -storepass android -keypass android -validity 3650 -dname "CN=Android Debug"
fi
apksigner sign --ks ../debug.jks --ks-pass pass:android --out ../InkDroid.apk aligned.apk
apksigner verify --verbose ../InkDroid.apk
