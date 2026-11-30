#!/usr/bin/env python3
"""Minimal portable brush consumer using bin/libesenho_brush.so via ctypes."""

import ctypes
import os
import sys

LIB_PATH = os.path.join(os.path.dirname(__file__), "..", "bin", "libesenho_brush.so")


class EsbVec2(ctypes.Structure):
    _fields_ = [("x", ctypes.c_float), ("y", ctypes.c_float)]


class EsbStrokePoint(ctypes.Structure):
    _fields_ = [
        ("x", ctypes.c_float),
        ("y", ctypes.c_float),
        ("pressure", ctypes.c_float),
        ("tilt_x", ctypes.c_float),
        ("tilt_y", ctypes.c_float),
        ("velocity", ctypes.c_float),
        ("time_sec", ctypes.c_float),
    ]


class EsbCurve(ctypes.Structure):
    _fields_ = [
        ("param_id", ctypes.c_int32),
        ("input", ctypes.c_int32),
        ("points", EsbVec2 * 16),
        ("point_count", ctypes.c_uint8),
        ("min_out", ctypes.c_float),
        ("max_out", ctypes.c_float),
        ("enabled", ctypes.c_uint8),
    ]


class EsbSvgSampleOpts(ctypes.Structure):
    _fields_ = [
        ("step_px", ctypes.c_float),
        ("taper_in", ctypes.c_float),
        ("taper_out", ctypes.c_float),
        ("base_pressure", ctypes.c_float),
        ("virtual_speed_px", ctypes.c_float),
        ("curvature_tilt", ctypes.c_float),
        ("seed", ctypes.c_uint32),
    ]


class EsbSurface(ctypes.Structure):
    _fields_ = [
        ("width", ctypes.c_uint32),
        ("height", ctypes.c_uint32),
        ("stride_bytes", ctypes.c_uint32),
        ("pixels", ctypes.POINTER(ctypes.c_uint8)),
        ("format", ctypes.c_int32),
    ]


def main() -> int:
    lib = ctypes.CDLL(os.path.abspath(LIB_PATH))

    lib.esb_abi_version.restype = ctypes.c_uint32
    lib.esb_context_create.restype = ctypes.c_void_p
    lib.esb_context_destroy.argtypes = [ctypes.c_void_p]
    lib.esb_register_builtin_brushes.argtypes = [ctypes.c_void_p]
    lib.esb_find_brush.argtypes = [ctypes.c_void_p, ctypes.c_char_p]
    lib.esb_find_brush.restype = ctypes.c_void_p
    lib.esb_brush_set_curves.argtypes = [ctypes.c_void_p, ctypes.POINTER(EsbCurve), ctypes.c_size_t]
    lib.esb_sample_svg_path.argtypes = [
        ctypes.c_char_p,
        ctypes.POINTER(EsbSvgSampleOpts),
        ctypes.POINTER(EsbStrokePoint),
        ctypes.c_size_t,
        ctypes.POINTER(ctypes.c_size_t),
    ]
    lib.esb_stroke_points_rgba.argtypes = [
        ctypes.c_void_p,
        ctypes.c_void_p,
        ctypes.c_uint32,
        ctypes.c_float,
        ctypes.POINTER(EsbStrokePoint),
        ctypes.c_size_t,
        ctypes.POINTER(EsbSurface),
    ]
    lib.esb_stroke_to_svg_paths.argtypes = [
        ctypes.c_void_p,
        ctypes.c_void_p,
        ctypes.c_uint32,
        ctypes.c_float,
        ctypes.POINTER(EsbStrokePoint),
        ctypes.c_size_t,
        ctypes.c_char_p,
        ctypes.c_size_t,
        ctypes.POINTER(ctypes.c_size_t),
    ]

    ctx = lib.esb_context_create()
    assert ctx, "Failed to create esb_context"
    assert lib.esb_register_builtin_brushes(ctx) == 0
    brush = lib.esb_find_brush(ctx, b"builtin:inker")
    assert brush, "Failed to find builtin:inker"

    # 1. Sample an SVG path with synthetic taper
    svg_d = b"M 16 64 C 44 10, 84 118, 112 64"
    opts = EsbSvgSampleOpts(2.5, 0.2, 0.25, 1.0, 350.0, 0.5, 7)
    count = ctypes.c_size_t(0)
    assert lib.esb_sample_svg_path(svg_d, ctypes.byref(opts), None, 0, ctypes.byref(count)) == 0
    pts = (EsbStrokePoint * count.value)()
    assert lib.esb_sample_svg_path(svg_d, ctypes.byref(opts), pts, count.value, ctypes.byref(count)) == 0

    # 2. Attach response curve: progress (4) -> W_PARAM_SIZE (1)
    curve = EsbCurve()
    curve.param_id = 1
    curve.input = 4
    curve.points[0] = EsbVec2(0.0, 0.15)
    curve.points[1] = EsbVec2(0.5, 1.0)
    curve.points[2] = EsbVec2(1.0, 0.15)
    curve.point_count = 3
    curve.min_out = 2.0
    curve.max_out = 16.0
    curve.enabled = 1
    assert lib.esb_brush_set_curves(brush, ctypes.byref(curve), 1) == 0

    # 3. Rasterize to RGBA buffer
    w, h = 128, 128
    rgba = (ctypes.c_uint8 * (w * h * 4))()
    surface = EsbSurface(w, h, w * 4, rgba, 1)
    assert lib.esb_stroke_points_rgba(ctx, brush, 0xFF224488, 12.0, pts, count.value, ctypes.byref(surface)) == 0
    opaque = sum(1 for i in range(w * h) if rgba[i * 4 + 3] > 0)

    # 4. Expand to pure vector SVG <path>
    svg_len = ctypes.c_size_t(0)
    lib.esb_stroke_to_svg_paths(ctx, brush, 0xFF224488, 12.0, pts, count.value, None, 0, ctypes.byref(svg_len))
    svg_buf = ctypes.create_string_buffer(svg_len.value + 1)
    assert lib.esb_stroke_to_svg_paths(ctx, brush, 0xFF224488, 12.0, pts, count.value, svg_buf, svg_len.value + 1, ctypes.byref(svg_len)) == 0

    lib.esb_context_destroy(ctx)
    ver = lib.esb_abi_version()
    print(f"ABI v{ver >> 16}.{ver & 0xFFFF}: sampled={count.value} pts, raster_opaque={opaque} px, svg_len={svg_len.value} bytes")
    print("SVG preview:", svg_buf.value.decode("utf-8")[:120] + "...")
    return 0


if __name__ == "__main__":
    sys.exit(main())
