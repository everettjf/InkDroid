#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Personal, offline reader APK. Run from the checkout on Apple Silicon.
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="/opt/homebrew/opt/e2fsprogs/sbin:/opt/homebrew/opt/e2fsprogs/bin:$PATH"
mkdir -p work
if [[ ${1:-} == --download ]]; then
    pin=a991abe423b6f01eb46abe8b36aa759d77ff5d56
    command -v kindletool >/dev/null || { echo "Install KindleTool and add kindletool to PATH" >&2; exit 1; }
    if [[ ! -d work/eink/.git ]]; then
        git clone --no-checkout https://github.com/katadelos/eink-emulator.git work/eink
        git -C work/eink checkout --detach "$pin"
    fi
    [[ $(git -C work/eink rev-parse HEAD) == "$pin" ]] || { echo "Unexpected eink revision. Pass a local rootfs.img instead." >&2; exit 1; }
    (cd work/eink && ./eink download --model kindle-paperwhite-6 5.20.1)
    image=work/eink/firmware/versions/kindle-paperwhite-6/5.20.1/rootfs.img
else
    image=${1:?Usage: bash native/reader.sh path/to/PW6-5.20.1/rootfs.img OR --download}
fi
echo "17638e0a6903294f33478e50f47173704cb04a7b7d238c065f414a733d857d89  $image" | shasum -a 256 -c -
root=$(bash native/extract.sh "$image")
trap 'python3 -c "import shutil,sys; shutil.rmtree(sys.argv[1])" "$root"' EXIT
INK_READER_BUILD=1 bash native/build.sh "$root"
