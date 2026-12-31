#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Called by native/build.sh in the project root, before APK packaging.
set -euo pipefail
out=${1:?build directory}
rev=9da56e633d291ea9b1721135047feba48d43eb57
repo=work/a32rt
if [[ ! -d "$repo/.git" ]]; then
    git clone --no-checkout https://github.com/zw3rk/a32rt.git "$repo"
fi
if ! git -C "$repo" cat-file -e "$rev^{commit}" 2>/dev/null; then
    git -C "$repo" fetch --depth 1 origin "$rev"
fi
mkdir "$out/a32rt"
git -C "$repo" archive "$rev" | tar -x -C "$out/a32rt"
patch -d "$out/a32rt" -p1 < native/arm64/android.patch
make -C "$out/a32rt" -j8 build A32RT_EMBED_IOS=0 \
    CC='zig cc -target aarch64-linux-musl' LDFLAGS='-static -pie -s'
public="$out/public"
mv "$public/lib/armeabi-v7a" "$public/assets/guest"
mkdir "$public/lib/armeabi-v7a"
mv "$public/assets/guest/libhost.so" "$public/lib/armeabi-v7a/"
cp "$out/libcompat-dbt.so" "$public/assets/guest/"
mkdir "$public/lib/arm64-v8a"
cp "$out/a32rt/_build/a32rt" "$public/lib/arm64-v8a/libhost.so"
cp "$out/a32rt/LICENSE" "$public/assets/LICENSE-a32rt"
cp native/arm64/NOTICE "$public/assets/NOTICE-a32rt"
