# SPDX-License-Identifier: GPL-3.0-or-later
"""Collect Debian source archives for the display components alongside releases."""
import concurrent.futures
import hashlib
import re
import subprocess
import zipfile
from pathlib import Path

dest=Path("build/debian-source")
dest.mkdir(parents=True,exist_ok=True)
def download(url, digest=None):
    file=dest/url.split("/")[-1]
    if not file.exists():
        tmp=file.with_name(file.name+".part")
        subprocess.run(["curl","--fail","--silent","--show-error","--retry","2","-o",tmp,url],check=True)
        tmp.replace(file)
    if digest and hashlib.sha256(file.read_bytes()).hexdigest()!=digest:
        raise ValueError(file)
    return file

pins=dict(line.split()[::-1] for line in Path("native/display-source.sha256").read_text().splitlines())

def collect(url):
    dsc=download(url,pins[url.split("/")[-1]])
    text=dsc.read_text().split("Checksums-Sha256:\n")[1].split("\nFiles:")[0]
    files=[dsc]
    for digest,name in re.findall(r"^ ([0-9a-f]{64}) +[0-9]+ +([a-zA-Z0-9._+~-]+)$",text,re.M):
        files.append(download(url.rsplit("/",1)[0]+"/"+name,digest))
    if len(files)<2:raise ValueError(url)
    return files

urls=set()
for line in Path("native/display-deps.sha256").read_text().splitlines():
    _,path=line.split()
    folder,filename=path.rsplit("/",1)
    version=filename.split("_")[1].split("+b")[0]
    urls.add("https://deb.debian.org/debian/"+folder+"/"+folder.split("/")[-1]+"_"+version+".dsc")
with concurrent.futures.ThreadPoolExecutor(4) as pool:
    groups=list(pool.map(collect,sorted(urls)))
with zipfile.ZipFile("build/InkDroid-display-source.zip","w") as archive:
    for files in groups:
        for file in files:archive.write(file,file.name)
