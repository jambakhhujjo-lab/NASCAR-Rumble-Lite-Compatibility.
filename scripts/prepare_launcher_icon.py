#!/usr/bin/env python3
"""Fetch the original NASCAR Rumble PS1 front cover and prepare Android launcher icons."""
from pathlib import Path
from urllib.request import Request, urlopen
from PIL import Image, ImageOps
from io import BytesIO

URL = "https://s.pacn.ws/1/p/h1/nascar-rumble-306973.2.jpg?v=r4lnxl"
request = Request(URL, headers={"User-Agent": "Mozilla/5.0 NASCAR-Rumble-Android build"})
with urlopen(request, timeout=30) as response:
    data = response.read()
if len(data) < 10_000:
    raise SystemExit("Downloaded cover image is unexpectedly small")
cover = Image.open(BytesIO(data)).convert("RGB")
# Preserve the actual box-cover composition. The source is square; fit/crop only if its host changes it.
cover = ImageOps.fit(cover, (512, 512), method=Image.Resampling.LANCZOS, centering=(0.5, 0.5))
for density, size in {"mdpi":48, "hdpi":72, "xhdpi":96, "xxhdpi":144, "xxxhdpi":192}.items():
    out = Path("app/src/main/res") / f"mipmap-{density}" / "ic_launcher.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    cover.resize((size, size), Image.Resampling.LANCZOS).save(out, format="PNG", optimize=True)
print(f"Prepared NASCAR Rumble cover icon from web source: {cover.size}")
