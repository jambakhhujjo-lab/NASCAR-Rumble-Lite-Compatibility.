#!/usr/bin/env python3
"""Download the verified NASCAR Rumble PS1 front cover and prepare Android launcher icons."""
from pathlib import Path
from urllib.request import Request, urlopen
from PIL import Image, ImageOps
from io import BytesIO

# PSX Data Center identifies this as the NTSC-U front cover for SLUS-01068.
# Source page: https://psxdatacenter.com/images/hires/U/N/SLUS-01068/SLUS-01068-F-ALL.html
URL = "https://psxdatacenter.com/images/hires/U/N/SLUS-01068/SLUS-01068-F-ALL.jpg"
request = Request(URL, headers={"User-Agent": "Mozilla/5.0 NASCAR-Rumble-Burik-Lite build"})
with urlopen(request, timeout=30) as response:
    if response.status != 200:
        raise SystemExit(f"Cover download failed with HTTP {response.status}")
    data = response.read()
if len(data) < 10_000:
    raise SystemExit("Downloaded cover image is unexpectedly small")
cover = Image.open(BytesIO(data))
cover.verify()
cover = Image.open(BytesIO(data)).convert("RGB")
if cover.width < 500 or cover.height < 500:
    raise SystemExit(f"Cover resolution is too small: {cover.size}")

# The source is nearly square (800x786). Center-fit preserves the recognizable
# front-cover art while producing square adaptive-launcher legacy mipmap assets.
cover = ImageOps.fit(cover, (512, 512), method=Image.Resampling.LANCZOS, centering=(0.5, 0.5))
for density, size in {"mdpi":48, "hdpi":72, "xhdpi":96, "xxhdpi":144, "xxxhdpi":192}.items():
    out = Path("app/src/main/res") / f"mipmap-{density}" / "ic_launcher.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    cover.resize((size, size), Image.Resampling.LANCZOS).save(out, format="PNG", optimize=True)
print(f"Prepared NASCAR Rumble PS1 front-cover icon from verified source: {cover.size}")
