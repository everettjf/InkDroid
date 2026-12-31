#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Read only the required directories from a local PW6 ext filesystem, without mounting it.
set -euo pipefail
cd "$(dirname "$0")/.."
image=${1:?pass the path of the extracted PW6 5.20.1 rootfs.img}
debugfs=${DEBUGFS:-$(command -v debugfs || echo /opt/homebrew/opt/e2fsprogs/sbin/debugfs)}
test -f "$image" && test -x "$debugfs" || { echo "Missing image or debugfs" >&2; exit 1; }
mkdir -p work
out=$(mktemp -d "$PWD/work/native-root.XXXXXX")
mkdir -p "$out/usr" "$out/opt/amazon" "$out/opt/var/local" "$out/usr/share"
for path in lib bin usr/bin usr/lib usr/java app opt/amazon/ebook opt/var/local/reg usr/share/cc usr/share/ccat usr/share/icu etc; do
    "$debugfs" -R "rdump /$path $out/$(dirname "$path")" "$image" 2>>"$out/extract.log"
    test -d "$out/$path" || { echo "See $out/extract.log" >&2; exit 1; }
done
printf '%s\n' "$out"
