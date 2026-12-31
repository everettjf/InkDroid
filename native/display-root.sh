#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
src=$1
deps=$2
dest=$3
mkdir -p "$dest"
cp -R "$src/." "$dest/"
cp "$deps/usr/bin/Xvfb" "$dest/usr/bin/"
for so in "$deps"/{usr/lib,lib}/arm-linux-gnueabihf/*.so.*; do
    name=$(basename "$so")
    if [[ ! -e "$dest/lib/$name" && ! -e "$dest/usr/lib/$name" ]]; then cp -L "$so" "$dest/usr/lib/$name"; fi
done
mkdir -p "$dest/usr/share/X11"
cp -RL "$deps/usr/share/X11/xkb" "$dest/usr/share/X11/"
