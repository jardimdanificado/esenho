#!/usr/bin/env python3
"""Compare BEFORE (real Kotlin/Java + JNI libesenho_core.so) vs AFTER (pure C11 libesenho_wagnostic.so)."""

import os
import struct
import subprocess
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT_DIR = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "bin" / "parity"
BEFORE_DIR = OUT_DIR / "before"
AFTER_DIR = OUT_DIR / "after"
SHEET_DIR = OUT_DIR / "sheets"

SCENES = [
    ("01_curved_stroke", "Curved Classic Brush (4 live curves: size/flow/opacity/hardness)"),
    ("02_bristle_symmetry_wood", "bristle_oil + WOOD surface + 8-way radial symmetry"),
    ("03_watercolor_charcoal_cotton", "watercolor_bleed + charcoal_chalk on COTTON paper"),
    ("04_filter_bloom", "Filter: bloom (3xWxH scratch workspace)"),
    ("05_filter_halftone", "Filter: halftone_dot"),
    ("06_transform_persp_bilinear", "TransformState: Perspective BILINEAR (premultiplied alpha)"),
    ("07_transform_persp_nearest", "TransformState: Perspective NEAREST"),
    ("08_transform_distort_bilinear", "TransformState: Free Distort (2 affine triangles)"),
    ("09_guide_stroke_clip", "Guide Stroke Replay (seed=42, COTTON, circular clip)"),
]


def load_rgba(path: Path) -> Image.Image:
    data = path.read_bytes()
    w, h = struct.unpack_from("<II", data, 0)
    return Image.frombytes("RGBA", (w, h), data[8:])


def checker_composite(img: Image.Image) -> Image.Image:
    w, h = img.size
    bg = Image.new("RGBA", (w, h), (225, 225, 225, 255))
    draw = ImageDraw.Draw(bg)
    step = 12
    for y in range(0, h, step):
        for x in range(0, w, step):
            if ((x // step) + (y // step)) % 2 == 1:
                draw.rectangle([x, y, x + step - 1, y + step - 1], fill=(196, 196, 196, 255))
    return Image.alpha_composite(bg, img).convert("RGB")


def diff_metrics(a: Image.Image, b: Image.Image):
    ab = a.tobytes()
    bb = b.tobytes()
    assert len(ab) == len(bb), f"Size mismatch: {a.size} vs {b.size}"
    w, h = a.size
    diff_px = 0
    max_ch = 0
    sum_ch = 0
    amp = bytearray(len(ab))
    for i in range(0, len(ab), 4):
        dr = abs(ab[i] - bb[i])
        dg = abs(ab[i + 1] - bb[i + 1])
        db = abs(ab[i + 2] - bb[i + 2])
        da = abs(ab[i + 3] - bb[i + 3])
        m = max(dr, dg, db, da)
        if m > 0:
            diff_px += 1
            if m > max_ch:
                max_ch = m
            sum_ch += dr + dg + db + da
            amp[i] = min(255, m * 20)
            amp[i + 1] = min(255, (dg + da) * 10)
            amp[i + 2] = 255 if m > 0 else 0
            amp[i + 3] = 255
        else:
            amp[i] = 16
            amp[i + 1] = 20
            amp[i + 2] = 28
            amp[i + 3] = 255
    total_px = w * h
    mae = sum_ch / (total_px * 4)
    diff_img = Image.frombytes("RGBA", (w, h), bytes(amp)).convert("RGB")
    return diff_px, total_px, max_ch, mae, diff_img


def compare_numeric(before_txt: Path, after_txt: Path):
    bl = before_txt.read_text().splitlines()
    al = after_txt.read_text().splitlines()
    assert len(bl) == len(al), f"Numeric line count mismatch: {len(bl)} vs {len(al)}"
    exact = 0
    mismatches = []
    for i, (x, y) in enumerate(zip(bl, al)):
        if x == y:
            exact += 1
        else:
            mismatches.append((i + 1, x, y))
    print(f"NUMERIC CURVES/SCOPE/ALIAS: {exact}/{len(bl)} bit-exact lines")
    for line_no, x, y in mismatches[:10]:
        print(f"  DIFF line {line_no}:\n    BEFORE: {x}\n    AFTER:  {y}")
    return exact, len(bl), len(mismatches)


def get_font(size: int):
    for p in ("/usr/share/fonts/dejavu-sans-fonts/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/liberation-sans/LiberationSans-Bold.ttf"):
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def build_sheet(name: str, title: str, before: Image.Image, after: Image.Image, diff_img: Image.Image, stats: str):
    w, h = before.size
    pad = 16
    header = 54
    label_h = 26
    sheet_w = w * 3 + pad * 4
    sheet_h = header + label_h + h + pad
    sheet = Image.new("RGB", (sheet_w, sheet_h), (18, 22, 30))
    d = ImageDraw.Draw(sheet)
    f_title = get_font(16)
    f_sub = get_font(13)

    d.text((pad, 10), title, fill=(242, 245, 250), font=f_title)
    color = (72, 220, 140) if "0 px diff" in stats else (255, 198, 72)
    d.text((pad, 32), stats, fill=color, font=f_sub)

    labels = [
        ("ANTES (Java/Kotlin + JNI)", (235, 195, 120)),
        ("DEPOIS (C11 puro, 0 Java)", (110, 232, 165)),
        ("DIFF x20 (preto/azul = identico)", (160, 190, 255)),
    ]
    imgs = [checker_composite(before), checker_composite(after), diff_img]
    for i, ((lbl, lc), im) in enumerate(zip(labels, imgs)):
        x = pad + i * (w + pad)
        d.text((x, header + 4), lbl, fill=lc, font=f_sub)
        sheet.paste(im, (x, header + label_h))
    sheet.save(SHEET_DIR / f"{name}.png")
    return sheet


def build_overview(rows):
    pad = 18
    thumbs = []
    for name, title, sheet, stats, diff_px in rows:
        target_w = 1080
        scale = target_w / sheet.width
        th = sheet.resize((target_w, int(sheet.height * scale)), Image.Resampling.LANCZOS)
        thumbs.append(th)
    total_h = pad + sum(t.height + pad for t in thumbs)
    canvas = Image.new("RGB", (1080 + pad * 2, total_h), (10, 12, 18))
    y = pad
    for t in thumbs:
        canvas.paste(t, (pad, y))
        y += t.height + pad
    canvas.save(SHEET_DIR / "overview_all.png")


def main():
    BEFORE_DIR.mkdir(parents=True, exist_ok=True)
    AFTER_DIR.mkdir(parents=True, exist_ok=True)
    SHEET_DIR.mkdir(parents=True, exist_ok=True)

    exact, total_lines, num_mm = compare_numeric(
        BEFORE_DIR / "curves_numeric.txt",
        AFTER_DIR / "curves_numeric.txt",
    )

    rows = []
    print("\nPIXEL COMPARISON (BEFORE Java/Kotlin+JNI vs AFTER pure C11):")
    for name, title in SCENES:
        before = load_rgba(BEFORE_DIR / f"{name}.rgba")
        after = load_rgba(AFTER_DIR / f"{name}.rgba")
        diff_px, total_px, max_ch, mae, diff_img = diff_metrics(before, after)
        pct = 100.0 * diff_px / total_px
        stats = f"{diff_px} px diff / {total_px} ({pct:.4f}%) | max_delta={max_ch}/255 | MAE={mae:.5f}"
        status = "BIT-EXACT" if diff_px == 0 else "DIFF"
        print(f"  [{status:9s}] {name:30s}: {stats}")
        sheet = build_sheet(name, title, before, after, diff_img, stats)
        rows.append((name, title, sheet, stats, diff_px))

    build_overview(rows)
    # Build two focused contact sheets so every pixel detail reads clearly in review.
    mid = len(rows) // 2 + 1
    for group_idx, grp in enumerate([rows[:mid], rows[mid:]], start=1):
        pad = 14
        w = max(r[2].width for r in grp)
        h = pad + sum(r[2].height + pad for r in grp)
        img = Image.new("RGB", (w + pad * 2, h), (10, 12, 18))
        y = pad
        for r in grp:
            img.paste(r[2], (pad, y))
            y += r[2].height + pad
        img.save(SHEET_DIR / f"comparison_part{group_idx}.png")

    print(f"\nSaved visual sheets to {SHEET_DIR}")
    if num_mm > 0:
        print(f"WARNING: {num_mm} numeric line mismatches")


if __name__ == "__main__":
    main()
