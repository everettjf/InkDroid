#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
python3 -m unittest discover -s tests
mkdir -p build/test
"$JAVA_HOME/bin/javac" -d build/test native/Firmware.java native/ReleaseCheck.java native/RuntimeHost.java tests/*.java
"$JAVA_HOME/bin/java" -cp build/test dev.inkdroid.nativehost.ReleaseCheckTest
"$JAVA_HOME/bin/java" -cp build/test dev.inkdroid.nativehost.RuntimeHostTest

# ProgressTest creates a private offline/ catalog and needs a fresh directory.
tmp=$(mktemp -d "$PWD/build/position.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
"${CC:-cc}" -pthread tests/ProgressTest.c -o "$tmp/progress"
(cd "$tmp" && ./progress)
