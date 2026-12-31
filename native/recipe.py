# SPDX-License-Identifier: GPL-3.0-or-later
"""Build a byte-range recipe for exactly one verified PW6 rootfs.
Only path names, offsets, stack flag locations and digests go into the APK.
"""
import hashlib
import shutil
import sys
import zlib
from pathlib import Path

if not __debug__:
    raise RuntimeError("Build with Python assertions enabled")
image, root, stage, deps = map(Path, sys.argv[1:])
raw = image.read_bytes()
assert hashlib.sha256(raw).hexdigest() == '17638e0a6903294f33478e50f47173704cb04a7b7d238c065f414a733d857d89'
assets = stage/'assets'
libs = stage/'lib/armeabi-v7a'
out = stage/'public/assets'
dest = stage/'public/lib/armeabi-v7a'
out.mkdir(parents=True)
dest.mkdir(parents=True)
for name in ('libhost.so','libpointer.so','libcompat.so'):
    shutil.copyfile(libs/name, dest/name)
for name in ('paths','sample.pdf','sample.azw'):
    shutil.copyfile(assets/name,out/name)
shutil.copytree(deps/'usr/share/X11/xkb',out/'usr/share/X11/xkb')
for notice in (deps/'usr/share/doc').glob('*/copyright'):
    shutil.copyfile(notice,out/('NOTICE-'+notice.parent.name))

# Index ext4 block starts. Verify every run byte-for-byte, including short tails.
starts = {}
for i in range(0,len(raw),1024):
    starts.setdefault(raw[i:i+32],[]).append(i)

def runs(data):
    i = 0
    while i < len(data):
        prefix = data[i:i+32]
        if len(prefix)<32:
            at = raw.index(prefix)
        else:
            at = next(a for a in starts[prefix] if raw[a:a+1024].startswith(data[i:i+1024]))
        n = min(1024,len(data)-i)
        while i+n < len(data) and raw[at+n:at+n+1024].startswith(data[i+n:i+n+1024]):
            n += min(1024,len(data)-i-n)
        yield f'{at}:{n}'
        i += n

recipe = (out/'recipe').open('w')
def record(source,name,data,parts,patch='-'):
    print(source,hashlib.sha256(data).hexdigest(),patch,','.join(parts) or '-', name,file=recipe)

def squash(path):
    data=(root/path).read_bytes()
    # The pinned SquashFS volumes store consecutive zlib-compressed data blocks.
    pos=96
    decoded=bytearray()
    while pos+2<len(data) and data[pos]==120:
        stream=zlib.decompressobj()
        block=data[pos:pos+150000]
        decoded.extend(stream.decompress(block))
        assert stream.eof
        pos+=len(block)-len(stream.unused_data)
    record('root',path,data[:pos],runs(data[:pos]))
    return decoded

fonts=squash('usr/java/lib/fonts.sqsh')
locale=squash('usr/lib/locale.sqsh')
debian=[]
for name in (assets/'resources').read_text().splitlines()+['usr/java/lib/modules','usr/java/lib/jvm.cfg','usr/java/release']:
    data=(assets/name).read_bytes()
    if name.startswith('usr/share/X11/xkb/'):
        assert (out/name).read_bytes()==data
        debian.append(name)
    elif name.startswith(('usr/java/lib/fonts/','usr/lib/locale/')):
        source='fonts' if name.startswith('usr/java') else 'locale'
        at=(fonts if source=='fonts' else locale).index(data)
        record(source,name,data,[f'{at}:{len(data)}'])
    else:
        assert (root/name).read_bytes()==data
        record('root',name,data,runs(data))
(out/'resources').write_text(''.join(n+'\n' for n in debian))
seen=set()
for row in (assets/'paths').read_text().splitlines():
    path,name=row.split()
    if name in seen: continue
    seen.add(name)
    src=root/path
    if not src.exists() and not src.is_symlink():
        candidates=[deps/path,deps/'lib/arm-linux-gnueabihf'/src.name,deps/'usr/lib/arm-linux-gnueabihf'/src.name]
        binary=next(p for p in candidates if p.is_file())
        assert binary.read_bytes()==(libs/name).read_bytes()
        shutil.copyfile(binary,dest/name)
        continue
    while src.is_symlink():
        link=src.readlink()
        src=root/str(link).lstrip('/') if link.is_absolute() else src.parent/link
    data=src.read_bytes()
    expected=(libs/name).read_bytes()
    patch='-'
    if data!=expected:
        changes=[i for i,(a,b) in enumerate(zip(data,expected)) if a!=b]
        assert len(changes)==1 and data[changes[0]]^1==expected[changes[0]]
        patch=str(changes[0])
    record('root','runtime/'+name,expected,runs(data),patch)
recipe.close()
assert len((out/"recipe").read_text().splitlines()) == 2075
