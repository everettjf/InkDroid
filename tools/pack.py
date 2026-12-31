#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build an offline PW6 instance from an eink-emulator base and optional PDF."""
import argparse
import hashlib
import json
import shutil
import struct
import subprocess
import tempfile
import zipfile
from pathlib import Path

MODEL = "kindle-paperwhite-6"
VERSION = "5.20.1"
BOOT = ("bl2.img", "tee.img", "quickboot.img", "u-boot.bin")


def partition(disk):
    with disk.open("rb") as f:
        f.seek(512)
        header = f.read(512)
        if header[:8] != b"EFI PART":
            raise ValueError("missing GPT")
        sector, count, size = struct.unpack_from("<QII", header, 72)
        if count > 256 or size != 128:
            raise ValueError("unsupported GPT")
        f.seek(sector * 512)
        for _ in range(count):
            entry = f.read(size)
            if entry[56:].decode("utf-16-le").strip("\0") == "userstore":
                start, end = struct.unpack_from("<QQ", entry, 32)
                return start * 512 + 8192, (end + 1) * 512
    raise ValueError("userstore missing")


def copy_sparse(src, dest, length):
    while length:
        block = src.read(min(1024 * 1024, length))
        if not block:
            raise EOFError()
        if block.count(0) == len(block):
            dest.seek(len(block), 1)
        else:
            dest.write(block)
        length -= len(block)


def add_pdf(raw, pdf):
    debugfs = shutil.which("debugfs") or "/opt/homebrew/opt/e2fsprogs/sbin/debugfs"
    offset, end = partition(raw)
    folder = raw.parent
    fs = folder / "userstore.ext4"
    with raw.open("rb") as src, fs.open("wb") as dest:
        src.seek(offset)
        copy_sparse(src, dest, end - offset)
        dest.truncate(end - offset)
    shutil.copyfile(pdf, folder / "book.pdf")
    for command in ["mkdir /documents", "write book.pdf /documents/InkDroid.pdf",
                    "dump /documents/InkDroid.pdf check.pdf"]:
        subprocess.run([debugfs, "-w", "-R", command, fs.name], cwd=folder, check=True)
    if digest(folder / "check.pdf") != digest(pdf):
        raise ValueError("document verification failed")
    with fs.open("rb") as src, raw.open("r+b") as dest:
        dest.seek(offset)
        shutil.copyfileobj(src, dest, 1024 * 1024)


def digest(path):
    with path.open("rb") as f:
        h = hashlib.sha256()
        for block in iter(lambda: f.read(1024 * 1024), b""):
            h.update(block)
        return h.hexdigest()


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("checkout", type=Path)
    p.add_argument("output", type=Path)
    p.add_argument("--pdf", type=Path)
    args = p.parse_args()
    root = args.checkout.resolve()
    info = json.loads((root / "machines/pw6/machine.json").read_text())
    if (info["model"], info["firmware_version"], info["profile"]) != (MODEL, VERSION, "production"):
        p.error("expected PW6 production 5.20.1")
    if args.output.exists():
        p.error("output already exists")
    base = (root / info["base"]).resolve()
    base.relative_to(root / "build/images")
    fw = root / "firmware/versions" / MODEL / VERSION
    convert = [root / "qemu/build/qemu-img", "convert"]
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.output.parent.resolve()) as name:
        tmp = Path(name)
        disk = tmp / "disk.qcow2"
        if args.pdf:
            raw = tmp / "disk.raw"
            subprocess.run(convert + ["-O", "raw", base, raw], check=True)
            add_pdf(raw, args.pdf)
            base = raw
        subprocess.run(convert + ["-O", "qcow2", base, disk], check=True)
        files = [fw / item for item in BOOT] + [disk]
        manifest = dict(model=MODEL, version=VERSION, sha256={f.name: digest(f) for f in files})
        with zipfile.ZipFile(tmp / "bundle", "x") as z:
            z.writestr("manifest.json", json.dumps(manifest))
            for f in files:
                z.write(f, f.name)
        (tmp / "bundle").rename(args.output)


if __name__ == "__main__":
    main()
