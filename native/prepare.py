# SPDX-License-Identifier: GPL-3.0-or-later
"""Collect ARM32 runtime files from an extracted PW6 5.20.1 image for a local test APK."""
import re
import struct
import shutil
import subprocess
import sys
from pathlib import Path

root, out, readelf = map(Path, sys.argv[1:])
root = root.resolve()
libs = out / "lib/armeabi-v7a"
assets = out / "assets"
libs.mkdir(parents=True)
assets.mkdir()
targets = ["app/bin/KPPMainApp","bin/busybox", "usr/bin/dbus-daemon", "usr/bin/dbus-send", "usr/bin/lipc-probe",
           "usr/bin/lipc-daemon", "usr/bin/Xorg", "usr/bin/pdfreader", "usr/bin/kfxreader",
           "usr/bin/appmgrd", "usr/bin/app_ereader", "usr/java/bin/java", "lib/ld-linux-armhf.so.3"]
targets += [str(p.relative_to(root)) for p in sorted((root / "usr/java/lib").glob("lib*.so"))
            if p.name not in ("libjdwp.so","libdt_socket.so","libattach.so")]
targets.append("usr/java/lib/server/libjvm.so")
dirs = ["app/lib","app/lib/KPPReactNative","lib","usr/lib","usr/java/lib","usr/java/lib/server"]

def resolve(path):
    for _ in range(10):
        if not path.is_symlink():
            break
        link = path.readlink()
        path = root / str(link).lstrip("/") if link.is_absolute() else path.parent / link
    path = path.resolve()
    path.relative_to(root)
    return path

seen = {}
mapping = {}
while targets:
    rel = targets.pop(0)
    if rel in mapping:
        continue
    src = resolve(root / rel)
    if src not in seen:
        with src.open("rb") as f:
            header = f.read(20)
        if header[:5] != b"\x7fELF\x01" or header[18:] != b"\x28\0":
            raise ValueError(f"{src} is not ARM32 ELF")
        name = f"libpw{len(seen):03}.so"
        # Retain Android non-executable stacks for firmware libraries.
        image = bytearray(src.read_bytes())
        offset, = struct.unpack_from("<I", image, 28)
        stride, count = struct.unpack_from("<HH", image, 42)
        for i in range(count):
            pos = offset + i*stride
            if struct.unpack_from("<I", image, pos)[0] == 0x6474e551 and image[pos+24] & 1:
                print("Non-executable stack:", rel)
                image[pos+24] &= ~1
        (libs/name).write_bytes(image)
        seen[src] = name
        text = subprocess.check_output([readelf, "-d", src], text=True)
        for dep in re.findall(r'NEEDED.*?\[(.*?)\]', text):
            for d in dirs:
                p = root / d / dep
                if p.is_symlink() or p.is_file():
                    targets.append(f"{d}/{dep}")
                    break
            else:
                print("Unresolved",rel,dep)
    mapping[rel] = seen[src]
with (assets/"paths").open("w") as f:
    for rel, name in mapping.items():
        print(rel,name,file=f)
for rel in ["usr/java/lib/modules", "usr/java/lib/jvm.cfg", "usr/java/release"]:
    if (root/rel).is_file():
        (assets/rel).parent.mkdir(exist_ok=True,parents=True)
        shutil.copyfile(root/rel,assets/rel)
print(len(seen),"ARM32 files")


# Only unpack the runtime and GUI files needed for this private offline experiment.
with (assets/"resources").open("w") as listing:
    for sub in ["usr/java/conf","usr/java/lib/tzdb.dat","usr/java/lib/security","opt/amazon/ebook/lib",
                "opt/amazon/ebook/booklet","opt/amazon/ebook/config","opt/amazon/ebook/bin/init.xargs"]:
        src=root/sub
        for f in sorted(src.rglob("*")) if src.is_dir() else [src]:
            if not f.is_file() or f.is_symlink():
                continue
            if sub.endswith(("/lib","booklet")) and f.suffix!=".jar":
                continue
            rel=f.relative_to(root)
            dest=assets/rel
            dest.parent.mkdir(exist_ok=True,parents=True)
            shutil.copyfile(f,dest)
            print(rel,file=listing)
