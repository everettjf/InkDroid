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
deps="${INK_DISPLAY_DEPS:-$PWD/work/native-display}"
bash native/fetch-display.sh "$deps"
bash native/display-root.sh "$1" "$deps" "$out/root"
python3 -m pip install --require-hashes --only-binary=:all: --no-deps --target "$out/font-tools" -r native/fonts-requirements.txt
PYTHONPATH="$out/font-tools" python3 native/prepare.py "$out/root" "$out" "$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/llvm-readelf"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/armv7a-linux-androideabi29-clang" -O2 -Wall -fno-stack-protector -static -Wl,--image-base=0x30000000 native/host.c -o "$out/lib/armeabi-v7a/libhost.so"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/clang" --target=armv7a-linux-gnueabihf -fuse-ld=lld -O2 -Wall -nostdlib -fPIE -pie -Wl,--dynamic-linker=/lib/ld-linux-armhf.so.3 -Wl,-z,noexecstack native/render.c "$1/usr/lib/libfpdfemb.so" "$1/lib/libc.so.6" -o "$out/lib/armeabi-v7a/librender.so"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/clang" --target=armv7a-linux-gnueabihf -fuse-ld=lld -O2 -Wall -nostdlib -fPIE -pie -Wl,--dynamic-linker=/lib/ld-linux-armhf.so.3 -Wl,-z,noexecstack native/pointer.c "$1/usr/lib/liblipc.so" "$1/usr/lib/libX11.so.6" "$1/usr/lib/libXtst.so.6" "$1/lib/libc.so.6" -o "$out/lib/armeabi-v7a/libpointer.so"
"$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/clang" --target=armv7a-linux-gnueabihf -fuse-ld=lld -O2 -Wall -fno-builtin-fopen -nostdlib -shared -fPIC -Wl,-z,noexecstack native/compat.c "$1/lib/libc.so.6" -o "$out/lib/armeabi-v7a/libcompat.so"
python3 native/book.py "$out/assets/sample.azw"
swift tests/Book.swift "$out/assets/sample.pdf"
javac --release 11 -cp "$jar" -d "$out/classes" native/*.java
manifest=native/AndroidManifest.xml
if [[ -n ${INK_MOBILE_IMAGE:-} ]]; then
    python3 native/recipe.py "$INK_MOBILE_IMAGE" "$1" "$out" "$deps"
    sed -e 's/package="dev.inkdroid.nativehost"/package="dev.inkdroid.mobile"/' \
        -e 's/versionCode="2"/versionCode="8"/;s/versionName="0.2.0"/versionName="0.1.2"/' \
        -e 's/android:name=".NativeHost"/android:name="dev.inkdroid.nativehost.NativeHost" android:launchMode="singleTask"/' \
        -e 's/android:debuggable="true"/android:multiArch="true" android:debuggable="false" android:usesCleartextTraffic="false"/' \
        -e 's/InkDroid Native/InkDroid/' \
        -e 's|<uses-sdk|<uses-permission android:name="android.permission.INTERNET"/> <uses-sdk|' "$manifest" > "$out/AndroidManifest.xml"
    "$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/clang" --target=armv7a-linux-gnueabihf -fuse-ld=lld -O2 -Wall -fno-builtin-fopen -nostdlib -shared -fPIC -Wl,-z,noexecstack -DINK_DBT native/compat.c "$1/lib/libc.so.6" -o "$out/libcompat-dbt.so"
    bash native/arm64/build.sh "$out"
    manifest="$out/AndroidManifest.xml"
elif [[ ${INK_READER_BUILD:-0} == 1 ]]; then
    sed -e 's/package="dev.inkdroid.nativehost"/package="dev.inkdroid.reader"/' \
        -e 's/android:name=".NativeHost"/android:name="dev.inkdroid.nativehost.NativeHost" android:launchMode="singleTask"/' \
        -e 's/android:debuggable="true"/android:debuggable="false"/' \
        -e 's/InkDroid Native/InkDroid Reader/' "$manifest" > "$out/AndroidManifest.xml"
    manifest="$out/AndroidManifest.xml"
fi
aapt2 link -I "$jar" --manifest "$manifest" -o "$out/base.apk"
cd "$out"
d8 --min-api 29 --lib "$jar" --output . classes/dev/inkdroid/nativehost/*.class
if [[ -n ${INK_MOBILE_IMAGE:-} ]]; then
    zip -q base.apk classes.dex
    (cd public && zip -qr ../base.apk assets lib)
else
    zip -qr -1 base.apk assets classes.dex lib
fi
zipalign -f -P 16 4 base.apk aligned.apk
if [[ -n ${INK_MOBILE_IMAGE:-} ]]; then
    cd ../..
    python3 native/arm64/check.py "$out/aligned.apk"
    bash native/sign-reader.sh "$out/aligned.apk" build/InkDroid-0.1.2.apk
    exit 0
fi
if [[ ${INK_READER_BUILD:-0} == 1 ]]; then
    cd ../..
    bash native/sign-reader.sh "$out/aligned.apk" build/InkDroidReader.apk
    exit 0
fi
if [ ! -f ../debug.jks ]; then
    keytool -genkeypair -alias androiddebugkey -keyalg RSA -keystore ../debug.jks -storepass android -keypass android -validity 3650 -dname "CN=Android Debug"
fi
apksigner sign --ks ../debug.jks --ks-pass pass:android --out ../InkDroidNative.apk aligned.apk
apksigner verify ../InkDroidNative.apk
