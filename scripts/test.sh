#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -eu
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
python3 -m unittest discover -s tests
mkdir -p build/test
"$JAVA_HOME/bin/javac" -d build/test app/src/dev/inkdroid/app/Panel.java native/Firmware.java native/ReleaseCheck.java native/RuntimeHost.java tests/*.java
"$JAVA_HOME/bin/java" -cp build/test dev.inkdroid.app.PanelTest
"$JAVA_HOME/bin/java" -cp build/test dev.inkdroid.nativehost.ReleaseCheckTest
"$JAVA_HOME/bin/java" -cp build/test dev.inkdroid.nativehost.RuntimeHostTest
