#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Extract only the pinned Debian armhf display server and runtime data.
set -euo pipefail
cd "$(dirname "$0")/.."
deps=${1:-"$PWD/work/native-display"}
mkdir -p "$deps"
while read -r digest path; do
    file="$deps/${path##*/}"
    if ! test -f "$file"; then
        curl --fail --location --retry 2 "https://deb.debian.org/debian/$path" -o "$file.part"
        mv "$file.part" "$file"
    fi
    echo "$digest  $file" | shasum -a 256 -c - >&2
    tar -xOf "$file" data.tar.xz | tar -C "$deps" -xf -
done < native/display-deps.sha256
