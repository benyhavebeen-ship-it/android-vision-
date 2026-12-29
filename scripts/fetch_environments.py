#!/usr/bin/env python3
"""Download compact equirectangular CC0 HDRIs from Poly Haven for offline use."""
import json, pathlib, subprocess, urllib.request
ROOT = pathlib.Path("app/src/main/assets/environments")
ROOT.mkdir(parents=True, exist_ok=True)
ASSETS = ["kloppenheim_02_puresky","golden_bay","shanghai_bund","abandoned_factory_canteen_01","kloofendal_48d_partly_cloudy_puresky","urban_street_01"]
UA = "VisionVR/1.0 (https://github.com/benyhavebeen-ship-it/android-vision-; offline VR panorama pack)"
def get_json(url):
    req=urllib.request.Request(url,headers={"User-Agent":UA})
    with urllib.request.urlopen(req,timeout=60) as r: return json.load(r)
for asset in ASSETS:
    out=ROOT/f"{asset}.jpg"
    if out.exists() and out.stat().st_size>100_000: continue
    files=get_json(f"https://api.polyhaven.com/files/{asset}")
    item=files["hdri"]["1k"]["hdr"]
    req=urllib.request.Request(item["url"],headers={"User-Agent":UA})
    hdr=ROOT/f"{asset}.hdr"
    with urllib.request.urlopen(req,timeout=180) as r, hdr.open("wb") as f:
        while True:
            block=r.read(1024*1024)
            if not block: break
            f.write(block)
    subprocess.run(["convert",str(hdr),"-resize","2048x1024!","-colorspace","sRGB","-quality","88",str(out)],check=True)
    hdr.unlink()
    if out.stat().st_size<50_000: raise RuntimeError(f"Bad panorama: {asset}")
    print("Prepared",asset,out.stat().st_size)
print("All offline panoramas prepared.")
