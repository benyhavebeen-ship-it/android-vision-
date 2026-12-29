#!/usr/bin/env python3
"""Download curated 4K equirectangular CC0 HDRIs for fully offline VR use."""
import json, pathlib, subprocess, urllib.request
ROOT = pathlib.Path("app/src/main/assets/environments")
ROOT.mkdir(parents=True, exist_ok=True)
ASSETS = [
    "kloppenheim_02_puresky", "golden_bay", "shanghai_bund",
    "abandoned_factory_canteen_01", "kloofendal_48d_partly_cloudy_puresky", "urban_street_01",
    "poly_haven_studio", "studio_small_06", "studio_small_04", "ferndale_studio_01",
    "modern_buildings", "autumn_park", "rainforest_trail", "venice_sunrise",
    "sunset_forest", "fish_hoek_beach", "satara_night_no_lamps", "industrial_sunset",
    "abandoned_tank_farm_05", "small_empty_room_3"
]
UA = "VisionVR/1.1 (https://github.com/benyhavebeen-ship-it/android-vision-; offline immersive environments)"
def get_json(url):
    req=urllib.request.Request(url,headers={"User-Agent":UA})
    with urllib.request.urlopen(req,timeout=90) as r: return json.load(r)
catalogue = get_json("https://api.polyhaven.com/assets?type=hdris")
missing = [asset for asset in ASSETS if asset not in catalogue]
if missing:
    raise RuntimeError("Poly Haven HDRI IDs unavailable: " + ", ".join(missing))
for asset in ASSETS:
    out=ROOT/f"{asset}.jpg"
    if out.exists() and out.stat().st_size>100_000: continue
    files=get_json(f"https://api.polyhaven.com/files/{asset}")
    item=files["hdri"]["4k"]["hdr"]
    req=urllib.request.Request(item["url"],headers={"User-Agent":UA})
    hdr=ROOT/f"{asset}.hdr"
    with urllib.request.urlopen(req,timeout=240) as r, hdr.open("wb") as f:
        while True:
            block=r.read(1024*1024)
            if not block: break
            f.write(block)
    subprocess.run(["convert",str(hdr),"-resize","4096x2048!","-colorspace","sRGB","-quality","90",str(out)],check=True)
    hdr.unlink()
    if out.stat().st_size<50_000: raise RuntimeError(f"Bad panorama: {asset}")
    print("Prepared",asset,out.stat().st_size)
print(f"Prepared {len(ASSETS)} offline 4K panoramas from Poly Haven (CC0).")
