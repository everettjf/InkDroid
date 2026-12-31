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
targets = ["usr/bin/Xvfb","usr/bin/xkbcomp","usr/bin/xwininfo","usr/lib/libXtst.so.6","usr/bin/lipc-get-prop","usr/bin/lipc-set-prop","app/bin/KPPMainApp","bin/busybox", "usr/bin/dbus-daemon", "usr/bin/dbus-send", "usr/bin/lipc-probe",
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

targets += ["usr/bin/register","usr/bin/xev","usr/bin/dynconfig","usr/bin/get-dynconf-value","usr/bin/devcap-daemon","usr/bin/devcap-get-feature"]
targets += [str(f.relative_to(root)) for sub in ["usr/lib/lua","usr/lib/ccat","usr/lib/pango/1.6.0/modules"] for f in sorted((root/sub).glob("*.so")) if f.name!="libyjextractorE.so"]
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
    for sub in ["opt/var/local/reg/ServerConfig.db","etc/pango","usr/lib/ccat","usr/lib/lua","usr/share/cc","usr/share/ccat","etc/lipc-daemon-props.conf","etc/lipc-daemon-events.conf","etc/version.txt","etc/prettyversion.txt","etc/deviceConfig.conf","etc/deviceTypes.conf","app/contextual_action_bar","app/kux_toolbar","app/kpp_app_cmds.json","usr/share/icu","opt/var/local/reg/prereg.db","usr/share/X11/xkb","app/KPPMainApp","app/registry","usr/java/conf","usr/java/lib/tzdb.dat","usr/java/lib/security","opt/amazon/ebook/lib",
                "opt/amazon/ebook/booklet","opt/amazon/ebook/security","opt/amazon/ebook/config","opt/amazon/ebook/bin/init.xargs"]:
        src=root/sub
        for f in sorted(src.rglob("*")) if src.is_dir() else [src]:
            if not f.is_file() or f.is_symlink():
                continue
            if sub.endswith(("/lib","booklet")) and f.suffix!=".jar":
                continue
            if sub in ("usr/lib/ccat","usr/lib/lua") and f.suffix!=".lua":continue
            rel=f.relative_to(root)
            dest=assets/rel
            dest.parent.mkdir(exist_ok=True,parents=True)
            shutil.copyfile(f,dest)
            print(rel,file=listing)

from PySquashfsImage import SquashFsImage
with SquashFsImage.from_file(str(root/"usr/java/lib/fonts.sqsh")) as image, (assets/"resources").open("a") as listing:
    for font in image:
        name=Path(str(font.path)).name
        if font.is_file and name.endswith((".ttf",".otf")) and name.startswith(("Amazon","Bookerly","Caecilia","Helvetica","Baskerville","STHeitiMedium","STSongMedium","STSongTC","STHeitiTC")):
            rel=Path("usr/java/lib/fonts")/name
            (assets/rel).parent.mkdir(parents=True,exist_ok=True)
            (assets/rel).write_bytes(image.read_file(font.inode))
            print(rel,file=listing)

# glibc's LOCPATH uses individual locale files. The PW6 ships a single
# little-endian locale archive inside a read-only SquashFS volume.
with SquashFsImage.from_file(str(root/"usr/lib/locale.sqsh")) as image:
    archive=image.read_file(next(item.inode for item in image if str(item.path)=="/locale-archive"))
header=struct.unpack_from("<14I",archive)
if header[0]!=0xde020109:
    raise ValueError("Unexpected locale archive")
categories="CTYPE NUMERIC TIME COLLATE MONETARY MESSAGES ALL PAPER NAME ADDRESS TELEPHONE MEASUREMENT IDENTIFICATION".split()
with (assets/"resources").open("a") as listing:
    missing={"en_US.utf8","zh_CN.utf8"}
    for _,name,record in struct.iter_unpack("<III",archive[header[2]:header[2]+12*header[4]]):
        locale=archive[name:archive.index(b"\0",name)].decode() if name else ""
        if locale not in missing:
            continue
        for index,category in enumerate(categories):
            if category=="ALL":continue
            start,size=struct.unpack_from("<II",archive,record+4+8*index)
            if not size or start+size>len(archive):raise ValueError(category)
            rel=Path("usr/lib/locale")/locale/("LC_"+category)
            if category=="MESSAGES":rel=rel/"SYS_LC_MESSAGES"
            (assets/rel).parent.mkdir(parents=True,exist_ok=True)
            (assets/rel).write_bytes(archive[start:start+size])
            print(rel,file=listing)
        missing.remove(locale)
    if missing:raise ValueError(f"Missing PW6 locales: {missing}")
# Initialize offline tables from PW6's own schema, without sync triggers.
import sqlite3
for schema in ("cc", "dcm"):
    sql=(root/"usr/share/cc"/(schema+".sqls")).read_text()
    db=sqlite3.connect(assets/(schema+".db"))
    for section in sql.split("\n--## ")[1:]:
        match=re.match(r"Create: (Entries|Collections|Series|Collation|CollectionsJournal|DeviceContentEntry|EntryUserAssociation):([0-9]+)\s*\n",section)
        if not match: continue
        statement=re.sub(r"--[^\n]*","",section[match.end():]).strip()
        statement=statement[:statement.rfind(")")+1]
        db.execute(re.sub("COLLATE icu","",statement,flags=re.I))
    if schema=="cc":
        db.execute("ALTER TABLE Entries ADD COLUMN p_embeddedCdeKey")
        db.execute("CREATE UNIQUE INDEX local_location ON Entries(p_location)")
    db.commit()
    db.close()
