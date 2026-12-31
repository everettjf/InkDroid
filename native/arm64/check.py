"""Check the universal APK's host and guest split without installing it."""
# SPDX-License-Identifier: GPL-3.0-or-later
import struct
import sys
import zipfile


def check_elf(apk, name, bits, machine):
    with apk.open(name) as stream:
        header = stream.read(20)
    if (header[:6] != b"\x7fELF" + bytes([bits, 1])
            or struct.unpack_from("<H", header, 18)[0] != machine):
        raise ValueError(f"Unexpected ELF architecture in {name}")


with zipfile.ZipFile(sys.argv[1]) as apk:
    files = [name for name in apk.namelist() if not name.endswith("/")]
    host = "lib/arm64-v8a/libhost.so"
    native = "lib/armeabi-v7a/libhost.so"
    if sorted(name for name in files if name.startswith("lib/")) != [host, native]:
        raise ValueError("APK must expose both ARM hosts")
    check_elf(apk, native, 1, 40)
    check_elf(apk, host, 2, 183)
    for required in ("paths", "recipe", "LICENSE-a32rt", "NOTICE-a32rt"):
        if not apk.getinfo("assets/" + required).file_size:
            raise ValueError(f"Empty {required}")
    guests = {name for name in files if name.startswith("assets/guest/")}
    for required in ("libcompat-dbt.so", "libcompat.so", "libpointer.so", "libpw000.so"):
        if "assets/guest/" + required not in guests:
            raise ValueError(f"Missing {required}")
    for name in guests:
        check_elf(apk, name, 1, 40)
    for row in apk.read("assets/paths").decode().splitlines():
        path, basename = row.split()
        if path in ("app/bin/KPPMainApp", "lib/ld-linux-armhf.so.3") and "assets/guest/" + basename in guests:
            raise ValueError(f"Firmware binary packaged in APK: {path}")
    print(f"Verified ARM32 and ARM64 hosts and {len(guests)} ARM32 guest files")
