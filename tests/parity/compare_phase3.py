#!/usr/bin/env python3
"""Phase 3 visual parity + cross-runtime .esenho comparison."""

import os
import struct
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(sys.argv[1])
BEFORE = OUT / "before"
AFTER = OUT / "after"
SHEETS = OUT / "sheets"

SCENES = [
    ("p1_preset_json_stroke", "Preset JSON (BrushPresetModel -> ec_brush_apply_preset_json)"),
    ("p2_affine_select_hsv", "Affine Shapes + Select Ellipse/Invert/Erase + HSV Adjust"),
    ("p3_java_to_c_layer0", ".esenho Java->C Roundtrip: Layer 0 (Fundo, DEFLATE PNG)"),
    ("p3_java_to_c_layer1", ".esenho Java->C Roundtrip: Layer 1 (Sol, alphaLock=true)"),
]


def load_rgba(p: Path) -> Image.Image:
    d = p.read_bytes()
    w, h = struct.unpack_from("<II", d, 0)
    return Image.frombytes("RGBA", (w, h), d[8:])


def checker(img: Image.Image) -> Image.Image:
    w, h = img.size
    bg = Image.new("RGBA", (w, h), (225, 225, 225, 255))
    dr = ImageDraw.Draw(bg)
    step = 12
    for y in range(0, h, step):
        for x in range(0, w, step):
            if ((x // step) + (y // step)) % 2 == 1:
                dr.rectangle([x, y, x + step - 1, y + step - 1], fill=(196, 196, 196, 255))
    return Image.alpha_composite(bg, img).convert("RGB")


def diff_img_stats(a: Image.Image, b: Image.Image):
    ab, bb = a.tobytes(), b.tobytes()
    w, h = a.size
    diff_px = 0
    max_ch = 0
    amp = bytearray(len(ab))
    for i in range(0, len(ab), 4):
        m = max(abs(ab[i] - bb[i]), abs(ab[i + 1] - bb[i + 1]), abs(ab[i + 2] - bb[i + 2]), abs(ab[i + 3] - bb[i + 3]))
        if m:
            diff_px += 1
            if m > max_ch:
                max_ch = m
            amp[i], amp[i + 1], amp[i + 2], amp[i + 3] = min(255, m * 20), min(255, m * 10), 255, 255
        else:
            amp[i], amp[i + 1], amp[i + 2], amp[i + 3] = 16, 20, 28, 255
    return diff_px, w * h, max_ch, Image.frombytes("RGBA", (w, h), bytes(amp)).convert("RGB")


def get_font(sz: int):
    for p in ("/usr/share/fonts/dejavu-sans-fonts/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/liberation-sans/LiberationSans-Bold.ttf"):
        if os.path.exists(p):
            return ImageFont.truetype(p, sz)
    return ImageFont.load_default()


def main():
    SHEETS.mkdir(parents=True, exist_ok=True)
    f_title = get_font(15)
    f_sub = get_font(12)
    rows = []
    print("PIXEL COMPARISON PHASE 3:")
    for name, title in SCENES:
        ba = load_rgba(BEFORE / f"{name}.rgba")
        af = load_rgba(AFTER / f"{name}.rgba")
        dpx, tot, mch, dimg = diff_img_stats(ba, af)
        pct = 100.0 * dpx / tot
        stats = f"{dpx} px diff / {tot} ({pct:.4f}%) | max_delta={mch}/255"
        print(f"  [{'BIT-EXACT' if dpx == 0 else 'DIFF':9s}] {name:24s}: {stats}")

        w, h = ba.size
        pad, hdr, lbl = 14, 50, 24
        sh = Image.new("RGB", (w * 3 + pad * 4, hdr + lbl + h + pad), (18, 22, 30))
        dr = ImageDraw.Draw(sh)
        dr.text((pad, 8), title, fill=(242, 245, 250), font=f_title)
        dr.text((pad, 28), stats, fill=(72, 220, 140) if dpx == 0 else (255, 198, 72), font=f_sub)
        for idx, (label, lc, im) in enumerate([
            ("ANTES (Kotlin/Java + JNI)", (235, 195, 120), checker(ba)),
            ("DEPOIS (C11 puro, 0 Java)", (110, 232, 165), checker(af)),
            ("DIFF x20 (preto = identico)", (160, 190, 255), dimg),
        ]):
            x = pad + idx * (w + pad)
            dr.text((x, hdr + 4), label, fill=lc, font=f_sub)
            sh.paste(im, (x, hdr + lbl))
        rows.append(sh)

    pad = 12
    mw = max(r.width for r in rows)
    mh = pad + sum(r.height + pad for r in rows)
    c = Image.new("RGB", (mw + pad * 2, mh), (10, 12, 18))
    y = pad
    for r in rows:
        c.paste(r, (pad, y))
        y += r.height + pad
    c.save(SHEETS / "phase3_comparison.png")
    print(f"Saved {SHEETS / 'phase3_comparison.png'}")


if __name__ == "__main__":
    main()
