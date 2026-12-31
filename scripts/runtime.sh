#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Build the custom system emulator on Apple Silicon for the APK's arm64-v8a directory.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
src=$(cd "${1:?supply the eink-emulator checkout}/qemu" && pwd)
test "$(git -C "$src" rev-parse HEAD)" = 8e2b371ddf45231f499e320dff6cc53e16847952 || {
    echo "Use the QEMU commit in README.md" >&2
    exit 1
}
sdk=${ANDROID_HOME:-$HOME/Library/Android/sdk}
export AR="$sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/darwin-x86_64/bin/llvm-ar"
test -x "$AR"
mkdir -p build/cross/{sys,arm}
cd build/cross
work=$PWD
while read -r hash file; do
    case "$file" in
        pix.tar.gz) url=https://cairographics.org/releases/pixman-0.46.4.tar.gz ;;
        *) url=https://dl-cdn.alpinelinux.org/alpine/v3.22/main/aarch64/$file ;;
    esac
    if [ ! -f "$file" ]; then
        curl --fail --location --retry 2 "$url" -o "$file.part"
        mv "$file.part" "$file"
    fi
done < "$root/scripts/deps.sha256"
shasum -a 256 -c "$root/scripts/deps.sha256"
while read -r hash pkg; do
    if [[ "$pkg" == *.apk ]]; then tar -xf "$pkg" -C sys usr; fi
done < "$root/scripts/deps.sha256"
cat > cc <<EOF
#!/bin/sh
export ZIG_GLOBAL_CACHE_DIR="$work/cache"
exec zig cc -target aarch64-linux-musl -O2 -g0 "\$@" -UNDEBUG
EOF
cat > pkg <<EOF
#!/bin/sh
export PKG_CONFIG_LIBDIR="$work/sys/usr/lib/pkgconfig"
export PKG_CONFIG_SYSROOT_DIR="$work/sys"
unset PKG_CONFIG_PATH
exec pkg-config "\$@"
EOF
chmod +x cc pkg
cat > pix.ini <<EOF
[binaries]
c = '$work/cc'
ar = '$AR'
strip = 'strip'
[host_machine]
system = 'linux'
cpu_family = 'aarch64'
cpu = 'aarch64'
endian = 'little'
EOF
if [ ! -d pixman-0.46.4 ]; then tar -xzf pix.tar.gz; fi
meson setup pixbuild pixman-0.46.4 --cross-file pix.ini --default-library static \
    -Dtests=disabled -Ddemos=disabled -Dgtk=disabled
ninja -C pixbuild -j6
cp pixbuild/pixman/libpixman-1.a sys/usr/lib/
cd arm
PKG_CONFIG="$work/pkg" "$src/configure" --python=/opt/homebrew/bin/python3 \
    --cc="$work/cc" --host-cc=clang --cross-prefix= --cpu=aarch64 --static \
    --target-list=aarch64-softmmu --disable-docs --disable-werror --disable-tools \
    --without-default-features --enable-tcg --enable-system --enable-pixman \
    --enable-vnc --enable-fdt=internal --disable-debug-info --disable-linux-user \
    --disable-bsd-user --disable-guest-agent --disable-pvg
ninja -j6 qemu-system-aarch64
