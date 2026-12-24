#!/usr/bin/env python3
"""Builds every Android launcher icon from one square source image.

Usage: python3 tools/make-icons.py <source.png>
The source is assumed to have a plain white background around a coloured mark.
"""
import os
import sys
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app/src/main/res")

DENSITIES = {
    "mdpi": 1.0,
    "hdpi": 1.5,
    "xhdpi": 2.0,
    "xxhdpi": 3.0,
    "xxxhdpi": 4.0,
}


def whiteness_alpha(im):
    """Turns near-white pixels into transparency and keeps the coloured mark."""
    im = im.convert("RGB")
    out = Image.new("RGBA", im.size)
    src = im.load()
    dst = out.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            r, g, b = src[x, y]
            m = min(r, g, b)
            a = 0 if m >= 248 else min(255, (248 - m) * 255 // 200)
            if a <= 0:
                dst[x, y] = (0, 0, 0, 0)
            else:
                # Undo white blending so edges stay saturated.
                rr = min(255, int((r - (255 - a)) * 255 / a)) if a else 0
                gg = min(255, int((g - (255 - a)) * 255 / a)) if a else 0
                bb = min(255, int((b - (255 - a)) * 255 / a)) if a else 0
                dst[x, y] = (rr, gg, bb, a)
    return out


def mask_alpha(im):
    """White silhouette of the mark for the themed (monochrome) icon."""
    im = im.convert("RGB")
    out = Image.new("RGBA", im.size)
    src = im.load()
    dst = out.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            r, g, b = src[x, y]
            m = min(r, g, b)
            a = 0 if m >= 248 else min(255, (248 - m) * 255 // 200)
            dst[x, y] = (255, 255, 255, a)
    return out


def fit_center(canvas, mark, fraction):
    w, h = canvas.size
    mw, mh = mark.size
    scale = min(w * fraction / mw, h * fraction / mh)
    nw, nh = max(1, round(mw * scale)), max(1, round(mh * scale))
    resized = mark.resize((nw, nh), Image.LANCZOS)
    canvas.alpha_composite(resized, ((w - nw) // 2, (h - nh) // 2))
    return canvas


def rounded_mask(size, radius):
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)
    return m


def circle_mask(size):
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    d.ellipse((0, 0, size - 1, size - 1), fill=255)
    return m


def main():
    if len(sys.argv) < 2:
        raise SystemExit("source image required")
    src = Image.open(sys.argv[1]).convert("RGB")
    # Crop to the mark's bounding box so it is centred regardless of margins.
    gray = src.convert("L")
    bbox = gray.point(lambda v: 255 if v < 235 else 0).getbbox()
    mark = src.crop(bbox) if bbox else src
    alpha_mark = whiteness_alpha(mark)
    mono_mark = mask_alpha(mark)

    for name, scale in DENSITIES.items():
        folder = os.path.join(RES, "mipmap-" + name)
        # Adaptive icon layers: 108dp canvas, mark inside the safe zone.
        size = round(108 * scale)
        fg = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        fit_center(fg, alpha_mark, 0.56)
        fg.save(os.path.join(folder, "ic_launcher_foreground.png"))
        bg = Image.new("RGBA", (size, size), (255, 255, 255, 255))
        bg.save(os.path.join(folder, "ic_launcher_background.png"))
        mono = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        fit_center(mono, mono_mark, 0.56)
        mono.save(os.path.join(folder, "ic_launcher_monochrome.png"))
        # Legacy icons: 48dp rounded square and circle on white.
        legacy = round(48 * scale)
        base = Image.new("RGBA", (legacy, legacy), (0, 0, 0, 0))
        plate = Image.new("RGBA", (legacy, legacy), (255, 255, 255, 255))
        fit_center(plate, alpha_mark, 0.68)
        base.paste(plate, mask=rounded_mask(legacy, round(legacy * 0.22)))
        base.save(os.path.join(folder, "ic_launcher.png"))
        rnd = Image.new("RGBA", (legacy, legacy), (0, 0, 0, 0))
        round_plate = Image.new("RGBA", (legacy, legacy), (255, 255, 255, 255))
        fit_center(round_plate, alpha_mark, 0.62)
        rnd.paste(round_plate, mask=circle_mask(legacy))
        rnd.save(os.path.join(folder, "ic_launcher_round.png"))

    store = Image.new("RGBA", (512, 512), (255, 255, 255, 255))
    fit_center(store, alpha_mark, 0.76)
    store.convert("RGB").save(os.path.join(ROOT, "store/icon-512.png"))

    # Missing-artwork fallback inside the app uses a transparent logo.
    logo = Image.new("RGBA", mark.size, (0, 0, 0, 0))
    logo.alpha_composite(alpha_mark)
    logo.thumbnail((720, 720), Image.LANCZOS)
    logo.save(os.path.join(RES, "drawable-nodpi/nava_logo.png"))

    print("icons written from", bbox)


if __name__ == "__main__":
    main()
