#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Keep one private signing identity per checkout, independent of debug builds.
set -euo pipefail
umask 077
dir="${INK_SIGNING_DIR:-$PWD/work/reader-signing}"
mkdir -p "$dir"
if [[ ! -e "$dir/reader.p12" ]]; then
    if [[ ! -e "$dir/password" ]]; then
        python3 -c 'import secrets;print(secrets.token_hex(32))' > "$dir/password"
    fi
    keytool -genkeypair -keystore "$dir/reader.p12" -storetype PKCS12 \
        -storepass:file "$dir/password" -alias reader -keyalg RSA -keysize 3072 \
        -validity 10000 -dname "CN=InkDroid Personal Reader"
fi
apksigner sign --ks "$dir/reader.p12" --ks-pass "file:$dir/password" --out "$2" "$1"
apksigner verify "$2"
shasum -a 256 "$2" > "$2.sha256"
echo "Personal APK: $2"
