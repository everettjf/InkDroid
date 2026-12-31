#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
image=${1:?Pass a PW6 5.20.1 rootfs.img}
echo "17638e0a6903294f33478e50f47173704cb04a7b7d238c065f414a733d857d89  $image" | shasum -a 256 -c -
root=$(bash native/extract.sh "$image")
trap 'python3 -c "import shutil,sys; shutil.rmtree(sys.argv[1])" "$root"' EXIT
INK_MOBILE_IMAGE="$image" bash native/build.sh "$root"
