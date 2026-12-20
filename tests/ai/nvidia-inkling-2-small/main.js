// Esenho Simple AI Test - Inkling 2 Small (NVIDIA NIM)
// 2400x1800, 3x3 panels, 3 JS brushes, 1 JS pixel filter, no WASM.
"use strict";
var W = 2400, H = 1800;

function parseArgb(c) {
  if (typeof c === "number") return c >>> 0;
  if (typeof c === "string") {
    var h = c.replace(/^#/, "");
    return (h.length === 6 ? (0xff000000 | parseInt(h, 16)) : parseInt(h, 16)) >>> 0;
  }
  return ((((c.a === undefined ? 255 : c.a)) << 24) | (c.r << 16) | (c.g << 8) | c.b) >>> 0;
}
function clamp255(v) { v = Math.round(v); return v < 0 ? 0 : (v > 255 ? 255 : v); }
function clamp01(v) { return v < 0 ? 0 : (v > 1 ? 1 : v); }
function lerp(a, b, t) { return a + (b - a) * t; }
function hexRgb(hex) { var c = parseArgb(hex); return [(c >>> 16) & 255, (c >>> 8) & 255, c & 255, (c >>> 24) & 255]; }
function mixHex(c1, c2, t, alpha) {
  var A = hexRgb(c1), B = hexRgb(c2);
  var a = (alpha === undefined) ? Math.round(lerp(A[3], B[3], t)) : alpha;
  return (((a << 24) | (clamp255(lerp(A[0], B[0], t)) << 16) | (clamp255(lerp(A[1], B[1], t)) << 8) | clamp255(lerp(A[2], B[2], t))) >>> 0);
}
function mulberry32(seed) {
  var a = seed >>> 0;
  return function () {
    a |= 0; a = (a + 0x6D2B79F5) | 0;
    var t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
// ---------- geometry / layers ----------
function newLayer(name) { var id = esenho.layers.add(); if (name) esenho.layers.rename(id, name); return id; }
function panelOrigin(i) { return { x: (i % 3) * 800, y: Math.floor(i / 3) * 600 }; }
function innerRect(i) { var o = panelOrigin(i); return { x: o.x + 16, y: o.y + 16, w: 768, h: 544 }; }
function cellRect(r, i) {
  var col = i % 2, row = Math.floor(i / 2), cw = r.w / 2, ch = r.h / 3;
  return { x: r.x + col * cw, y: r.y + row * ch, w: cw, h: ch, cx: r.x + col * cw + cw / 2, cy: r.y + row * ch + ch / 2 };
}
function gid(g) { return (g && typeof g === "object") ? g.id : g; }
function clipActiveTo(px, py, pw, ph) {
  esenho.selection.rect(px, py, pw, ph, "REPLACE");
  esenho.selection.invert();
  esenho.selection.clearPixels();
  esenho.selection.clear();
}
function stroke(pts, size, color, opts) {
  esenho.brush.setSize(size);
  esenho.brush.setColor(color);
  return esenho.brush.stroke(pts, opts || {});
}
function vGradient(layerId, x, y, w, h, stops) {
  var buf = new Uint32Array(w * h);
  for (var j = 0; j < h; j++) {
    var t = h <= 1 ? 0 : j / (h - 1), s = 0;
    while (s < stops.length - 2 && t > stops[s + 1][0]) s++;
    var t0 = stops[s][0], t1 = stops[s + 1][0];
    var c = mixHex(stops[s][1], stops[s + 1][1], clamp01((t - t0) / Math.max(1e-6, t1 - t0)));
    for (var i = 0; i < w; i++) buf[j * w + i] = c;
  }
  esenho.pixels.writeRect(x, y, w, h, buf, { layerId: layerId, blend: false });
}
function circlePts(cx, cy, r, n) {
  n = n || 26; var p = [];
  for (var i = 0; i < n; i++) { var t = i / n * Math.PI * 2; p.push([cx + Math.cos(t) * r, cy + Math.sin(t) * r]); }
  return p;
}
function ellipsePts(cx, cy, rx, ry, n) {
  n = n || 30; var p = [];
  for (var i = 0; i < n; i++) { var t = i / n * Math.PI * 2; p.push([cx + Math.cos(t) * rx, cy + Math.sin(t) * ry]); }
  return p;
}
