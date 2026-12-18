/** Generates the procedural texture and tip tables embedded in the native core. */
const Buf = Buffer;

function createProceduralTextures() {
  const map = new Map();
  let randomState = 0x6e624eb7;
  const random = () => {
    randomState ^= randomState << 13;
    randomState ^= randomState >>> 17;
    randomState ^= randomState << 5;
    return (randomState >>> 0) / 4294967296;
  };
  // Avalanche both coordinates before reading bits: linear hashes create grids.
  const grainHash = (x, y, seed) => {
    let n = (Math.imul(x, 374761393) + Math.imul(y, 668265263) + seed) | 0;
    n = Math.imul(n ^ (n >>> 13), 1274126177);
    return ((n ^ (n >>> 16)) >>> 0) / 4294967295;
  };
  // Seamless value noise, with local irregularities instead of repeating symbols.
  const grainNoise = (x, y, sx, sy, seed) => {
    const gx = x / sx, gy = y / sy;
    const ix = Math.floor(gx), iy = Math.floor(gy);
    let u = gx - ix, v = gy - iy;
    u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v);
    const at = (a, b) => grainHash(a & (256 / sx - 1), b & (256 / sy - 1), seed);
    const a = at(ix, iy) * (1 - u) + at(ix + 1, iy) * u;
    const b = at(ix, iy + 1) * (1 - u) + at(ix + 1, iy + 1) * u;
    return a * (1 - v) + b * v;
  };
  const materialGrain = (x, y, seed, base, depth, sx = 2, sy = 2) => {
    const tooth = grainNoise(x, y, sx, sy, seed);
    const fine = grainHash(x, y, seed + 71);
    return Math.max(0, Math.min(255, Math.round(base + depth * (tooth - 0.5) + 65 * (fine - 0.5))));
  };

  // Builtin Shapes (64x64 Alpha Masks)
  // 1. Circle
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = y - 32;
      for (let x = 0; x < w; x++) {
        const dx = x - 32;
        const inside = (dx * dx + dy * dy <= 31 * 31);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF;
        buf[idx + 1] = 0xFF;
        buf[idx + 2] = 0xFF;
        buf[idx + 3] = inside ? 0xFF : 0x00;
      }
    }
    map.set('circle', { width: w, height: h, data: buf, wasmId: 0, category: 'shape' });
  }

  // 2. Square
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    buf.fill(0xFF);
    map.set('square', { width: w, height: h, data: buf, wasmId: 1, category: 'shape' });
  }

  // 3. Chisel
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const inside = (y >= 24 && y < 40);
      for (let x = 0; x < w; x++) {
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF;
        buf[idx + 1] = 0xFF;
        buf[idx + 2] = 0xFF;
        buf[idx + 3] = inside ? 0xFF : 0x00;
      }
    }
    map.set('chisel', { width: w, height: h, data: buf, wasmId: 2, category: 'shape' });
  }

  // 4. Bristle (3-strand vertical fine bristles, 64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = Math.abs(y - 32);
      const falloff = dy <= 26 ? (1 - dy / 26) : 0;
      for (let x = 0; x < w; x++) {
        const isB1 = Math.abs(x - 22) <= 3;
        const isB2 = Math.abs(x - 32) <= 3;
        const isB3 = Math.abs(x - 42) <= 3;
        const inside = (isB1 || isB2 || isB3) && falloff > 0;
        const a = inside ? Math.floor(255 * falloff) : 0;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('bristle', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 5. Rake (5-strand rake fan, 64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = Math.abs(y - 32);
      const falloff = dy <= 28 ? (1 - dy / 28) : 0;
      for (let x = 0; x < w; x++) {
        const strand = (x % 11 === 0 || (x + 1) % 11 === 0) && x >= 8 && x <= 56;
        const a = (strand && falloff > 0) ? Math.floor(255 * falloff) : 0;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('rake', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 6. Charcoal Grit Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = y - 32;
      for (let x = 0; x < w; x++) {
        const dx = x - 32;
        const d = Math.sqrt(dx * dx + dy * dy);
        let a = 0;
        if (d <= 30) {
          const edge = 1 - d / 30;
          const noise = ((x * 179 + y * 283) ^ (x * y * 7)) & 0xFF;
          a = (noise > 70) ? Math.floor(edge * 255) : 0;
        }
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('charcoal_tip', { width: w, height: h, data: buf, category: 'shape' });
    map.set('charcoal', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 7. Dagger / Teardrop Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const widthAtY = (y / 64) * 26;
      for (let x = 0; x < w; x++) {
        const dx = Math.abs(x - 32);
        const inside = dx <= widthAtY && y >= 6 && y <= 58;
        const a = inside ? 0xFF : 0x00;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('dagger', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 8. Stipple Multi-Point Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    const points = [
      [32,32,4],[22,26,3],[42,24,3],[20,38,3],[44,36,3],[32,18,2],[30,46,2],[14,30,2],[50,30,2],[26,30,2],[38,32,2]
    ];
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        let inside = false;
        for (const [px, py, pr] of points) {
          const dx = x - px, dy = y - py;
          if (dx * dx + dy * dy <= pr * pr) { inside = true; break; }
        }
        const a = inside ? 0xFF : 0x00;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('stipple', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 9. Splatter Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    const drops = [
      [32,32,8],[18,20,3],[46,18,4],[14,42,3],[48,46,4],[28,52,2],[36,12,3],[10,28,2],[54,32,2],[24,40,3],[40,24,3]
    ];
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        let inside = false;
        for (const [px, py, pr] of drops) {
          const dx = x - px, dy = y - py;
          if (dx * dx + dy * dy <= pr * pr) { inside = true; break; }
        }
        const a = inside ? 0xFF : 0x00;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('splatter', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 10. Cloud / Foliage Cluster (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    const lobes = [[32,32,18],[22,26,12],[42,26,12],[24,38,12],[40,38,12]];
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        let maxA = 0;
        for (const [lx, ly, lr] of lobes) {
          const dx = x - lx, dy = y - ly;
          const d = Math.sqrt(dx * dx + dy * dy);
          if (d <= lr) {
            const edge = Math.floor(255 * (1 - d / lr));
            if (edge > maxA) maxA = edge;
          }
        }
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = maxA;
      }
    }
    map.set('cloud', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 11. Soft Round Airbrush (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = y - 32;
      for (let x = 0; x < w; x++) {
        const dx = x - 32;
        const d = Math.sqrt(dx * dx + dy * dy);
        const a = d <= 31 ? Math.floor(255 * Math.cos((d / 31) * (Math.PI / 2))) : 0;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('soft_round', { width: w, height: h, data: buf, category: 'shape' });
    map.set('soft', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 12. Oval / Calligraphy 45° Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    const cos45 = Math.SQRT1_2, sin45 = Math.SQRT1_2;
    for (let y = 0; y < h; y++) {
      const dy = y - 32;
      for (let x = 0; x < w; x++) {
        const dx = x - 32;
        const u = dx * cos45 + dy * sin45;
        const v = -dx * sin45 + dy * cos45;
        const inside = (u * u) / (28 * 28) + (v * v) / (9 * 9) <= 1;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = inside ? 0xFF : 0;
      }
    }
    map.set('oval', { width: w, height: h, data: buf, category: 'shape' });
    map.set('calligraphy', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 13. Sharp Triangle Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const halfW = ((y - 8) / 48) * 26;
      for (let x = 0; x < w; x++) {
        const inside = (y >= 8 && y <= 56 && Math.abs(x - 32) <= halfW);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = inside ? 0xFF : 0;
      }
    }
    map.set('triangle', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 14. Diamond / Rhombus Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = Math.abs(y - 32);
      for (let x = 0; x < w; x++) {
        const dx = Math.abs(x - 32);
        const inside = (dx + dy <= 28);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = inside ? 0xFF : 0;
      }
    }
    map.set('diamond', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 15. Fan Brush Arc Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = y - 56;
      for (let x = 0; x < w; x++) {
        const dx = x - 32;
        const dist = Math.sqrt(dx * dx + dy * dy);
        const ang = Math.atan2(-dy, dx);
        const inArc = dist >= 22 && dist <= 48 && ang >= Math.PI * 0.25 && ang <= Math.PI * 0.75;
        const bristle = ((x * 7 + y * 13) % 5 <= 2);
        const a = (inArc && bristle) ? 0xFF : 0x00;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('fan', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 16. Dry Brush Streaks Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = Math.abs(y - 32);
      const falloff = dy <= 24 ? (1 - dy / 24) : 0;
      for (let x = 0; x < w; x++) {
        const dx = Math.abs(x - 32);
        const streak = ((x * 29 + (y >> 1) * 31) ^ (x * y)) & 0xFF;
        const inside = dx <= 26 && falloff > 0 && streak > 80;
        const a = inside ? Math.floor(falloff * 255) : 0;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = a;
      }
    }
    map.set('dry_brush', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 17. Star Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      const dy = y - 32;
      for (let x = 0; x < w; x++) {
        const dx = x - 32;
        const r = Math.sqrt(dx * dx + dy * dy);
        let ang = Math.atan2(dy, dx) + Math.PI / 2;
        if (ang < 0) ang += Math.PI * 2;
        const arm = Math.floor((ang / (Math.PI * 2)) * 5);
        const relAng = ang - arm * (Math.PI * 2 / 5);
        const maxR = 28 * (0.45 + 0.55 * Math.max(0, Math.cos(relAng * 2.5)));
        const inside = r <= maxR;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = inside ? 0xFF : 0;
      }
    }
    map.set('star', { width: w, height: h, data: buf, category: 'shape' });
  }

  // 18. Pixel Block Tip (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const inside = (x >= 16 && x < 48 && y >= 16 && y < 48);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = 0xFF; buf[idx + 1] = 0xFF; buf[idx + 2] = 0xFF; buf[idx + 3] = inside ? 0xFF : 0;
      }
    }
    map.set('pixel', { width: w, height: h, data: buf, category: 'shape' });
  }

  // Procedural Textures
  // Irregular paper material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 201, 185, 110, 2, 2);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('paper', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular canvas material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 202, 190, 85, 2, 4);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('canvas', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 3. Noise (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let i = 0; i < w * h; i++) {
      const v = Math.floor(random() * 256);
      buf[i * 4 + 0] = v; buf[i * 4 + 1] = v; buf[i * 4 + 2] = v; buf[i * 4 + 3] = 0xFF;
    }
    map.set('noise', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 4. Dots (32x32)
  {
    const w = 32, h = 32;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const dx = (x % 16) - 8;
        const dy = (y % 16) - 8;
        const d = Math.sqrt(dx * dx + dy * dy);
        const v = d < 5 ? 240 : 40;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('dots', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 5. Grid (32x32)
  {
    const w = 32, h = 32;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const isLine = (x % 16 === 0 || y % 16 === 0);
        const v = isLine ? 240 : 40;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('grid', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular grunge material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 206, 150, 190, 8, 8);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('grunge', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 7. Hatch (32x32)
  {
    const w = 32, h = 32;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const isLine = ((x + y) % 8 === 0 || (x + y) % 8 === 1);
        const v = isLine ? 240 : 40;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('hatch', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular watercolor material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 208, 180, 155, 4, 4);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('watercolor', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular charcoal tooth material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 209, 170, 220, 2, 2);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('charcoal_tooth', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 10. Wood Grain (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const wave = Math.floor(x + (y * y / 120) % 24);
        const ring = (wave % 12 < 3) ? 245 : 75;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = ring; buf[idx + 1] = ring; buf[idx + 2] = ring; buf[idx + 3] = 0xFF;
      }
    }
    map.set('wood', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular leather material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 211, 185, 150, 4, 4);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('leather', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular linen material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 212, 190, 90, 2, 4);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('linen', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 13. Marble Veins (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const turb = Math.sin(x * 0.04 + Math.sin(y * 0.06) * 4.0) * 128 + 128;
        const v = Math.max(0, Math.min(255, Math.floor(turb)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('marble', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 14. Cloud / Perlin Noise Grain (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const c1 = Math.sin(x * 0.03) * Math.cos(y * 0.03) * 60;
        const c2 = Math.sin(x * 0.08 + y * 0.06) * 35;
        const c3 = Math.cos(x * 0.15 - y * 0.12) * 20;
        const v = Math.max(0, Math.min(255, Math.floor(128 + c1 + c2 + c3)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('cloud_grain', { width: w, height: h, data: buf, category: 'texture' });
    map.set('perlin', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 15. Basket Weave (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const bx = Math.floor(x / 8) % 2, by = Math.floor(y / 8) % 2;
        const stripe = (bx ^ by) ? ((x % 4 < 2) ? 230 : 60) : ((y % 4 < 2) ? 230 : 60);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = stripe; buf[idx + 1] = stripe; buf[idx + 2] = stripe; buf[idx + 3] = 0xFF;
      }
    }
    map.set('weave', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular sandpaper material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 216, 160, 210, 1, 1);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('sandpaper', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 17. Halftone Radial Screen (32x32)
  {
    const w = 32, h = 32;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const dx = (x % 16) - 8, dy = (y % 16) - 8;
        const d = Math.sqrt(dx * dx + dy * dy);
        const v = Math.max(0, Math.min(255, Math.floor((1 - d / 8.5) * 255)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('halftone', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 18. Crackle Fissures (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const c = Math.abs(Math.sin(x * 0.08 + Math.cos(y * 0.06) * 3) * Math.sin(y * 0.08));
        const v = c < 0.12 ? 30 : 235;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('crackle', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular washi material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 219, 185, 125, 2, 8);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('washi', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 20. Concrete / Rough Stone (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const p1 = Math.sin(x * 0.08) * Math.sin(y * 0.08) * 45;
        const p2 = ((x * 133 + y * 277) ^ (x * y * 17)) & 0xFF;
        const v = Math.max(0, Math.min(255, Math.floor(140 + p1 + (p2 > 130 ? 60 : -60) + (random() - 0.5) * 40)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('concrete', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular parchment material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 221, 195, 110, 8, 8);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('parchment', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 22. Stipple Fine Noise (128x128)
  {
    const w = 128, h = 128;
    const buf = Buf.alloc(w * h * 4);
    for (let i = 0; i < w * h; i++) {
      const r = random();
      const v = r > 0.65 ? 245 : (r > 0.3 ? 140 : 35);
      buf[i * 4 + 0] = v; buf[i * 4 + 1] = v; buf[i * 4 + 2] = v; buf[i * 4 + 3] = 0xFF;
    }
    map.set('stipple_noise', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 23. Spatter Droplets (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    buf.fill(240);
    for (let i = 0; i < 90; i++) {
      const cx = Math.floor(random() * w);
      const cy = Math.floor(random() * h);
      const rad = Math.floor(1 + random() * 4);
      for (let dy = -rad; dy <= rad; dy++) {
        for (let dx = -rad; dx <= rad; dx++) {
          if (dx * dx + dy * dy <= rad * rad) {
            const px = (cx + dx + w) % w, py = (cy + dy + h) % h;
            const idx = (py * w + px) * 4;
            buf[idx + 0] = 30; buf[idx + 1] = 30; buf[idx + 2] = 30; buf[idx + 3] = 0xFF;
          }
        }
      }
    }
    map.set('spatter_drops', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 24. Heavy Fiber Pulp (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const clump = ((Math.floor(x / 4) * 31 + Math.floor(y / 4) * 47) ^ (x * 3)) & 0xFF;
        const v = Math.max(0, Math.min(255, Math.floor(200 + (clump > 140 ? 45 : -70) + (random() - 0.5) * 45)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('fiber_pulp', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 25. Coarse Halftone (32x32)
  {
    const w = 32, h = 32;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const dx = (x % 16) - 8, dy = (y % 16) - 8;
        const d = Math.sqrt(dx * dx + dy * dy);
        const v = d <= 6.5 ? 255 : 20;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('halftone_coarse', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 26. Fine Crosshatch (16x16)
  {
    const w = 16, h = 16;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const h1 = (x + y) % 4 === 0;
        const h2 = (x - y + 16) % 4 === 0;
        const v = (h1 || h2) ? 250 : 30;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('crosshatch_fine', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 27. Rust Distress (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const r1 = Math.sin(x * 0.04) * Math.cos(y * 0.04) * 80;
        const r2 = Math.sin(x * 0.12 - y * 0.1) * 40;
        const g = ((x * 19 + y * 43) ^ (x * y)) & 0xFF;
        const v = Math.max(0, Math.min(255, Math.floor(130 + r1 + r2 + (g > 160 ? 55 : -55))));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('rust_distress', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular dry scrape material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 228, 170, 190, 8, 1);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('dry_scrape', { width: w, height: h, data: buf, category: 'texture' });
  }

  // Irregular pastel board material grain (256x256).
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const v = materialGrain(x, y, 229, 165, 210, 2, 2);
        const idx = (y * w + x) * 4;
        buf[idx] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 255;
      }
    }
    map.set('pastel_board', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 30. Organic Tree Bark Grain (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const wave = Math.sin(y * 0.04) * 14 + Math.sin(y * 0.12) * 5;
        const xPerturb = (x + wave + 2560) % 32;
        const fissure = Math.abs(xPerturb - 16) / 16;
        const fiberNoise = ((x * 47 + y * 13) % 17 < 3) ? -35 : 20;
        const v = Math.max(0, Math.min(255, Math.floor(180 * Math.pow(fissure, 0.6) + fiberNoise + (random() - 0.5) * 30)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('bark', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 31. Fine 60-Line Manga Tone (32x32, 45-degree angle)
  {
    const w = 32, h = 32;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = ((x + y) * 0.7071) % 8;
        const v = ((-x + y) * 0.7071 + 800) % 8;
        const du = u - 4, dv = v - 4;
        const dist = Math.sqrt(du * du + dv * dv);
        const val = dist <= 2.2 ? 255 : 30;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = val; buf[idx + 1] = val; buf[idx + 2] = val; buf[idx + 3] = 0xFF;
      }
    }
    map.set('manga_dots', { width: w, height: h, data: buf, category: 'texture' });
    map.set('screentone_dots', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 32. Manga Sandtone Shading (128x128)
  {
    const w = 128, h = 128;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const g1 = ((x * 127 + y * 311) ^ (x * 19)) & 0xFF;
        const g2 = ((x * 37 - y * 97 + 1000) ^ (y * 23)) & 0xFF;
        const v = (g1 > 170 || (g2 > 210 && (x + y) % 2 === 0)) ? 245 : 35;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('manga_sand', { width: w, height: h, data: buf, category: 'texture' });
    map.set('screentone_sand', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 33. Natural Sea Sponge Porous (128x128)
  {
    const w = 128, h = 128;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const c1 = Math.sin(x * 0.12) * Math.cos(y * 0.12) * 50;
        const c2 = Math.sin(x * 0.28 - y * 0.22) * 35;
        const pore = ((Math.floor(x / 6) * 17 + Math.floor(y / 6) * 29) % 19 < 3) ? -80 : 20;
        const v = Math.max(0, Math.min(255, Math.floor(160 + c1 + c2 + pore + (random() - 0.5) * 40)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('sponge', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 34. Rough Stucco Plaster (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const sweep = Math.sin((x + y * 0.6) * 0.04) * 60;
        const trowel = Math.abs(Math.sin((x * 0.03 - y * 0.05))) * 50;
        const v = Math.max(0, Math.min(255, Math.floor(150 + sweep + trowel + (random() - 0.5) * 35)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('rough_plaster', { width: w, height: h, data: buf, category: 'texture' });
    map.set('stucco', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 35. Denim Twill Weave (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const twill = (x * 2 + y) % 6;
        const ridge = twill < 3 ? 240 : 60;
        const threadNoise = ((x * 19 + y * 23) % 7 < 2) ? -25 : 15;
        const v = Math.max(0, Math.min(255, ridge + threadNoise));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('denim', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 36. Impasto Palette Knife Peaks (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const ridge = Math.abs(Math.sin((x + y * 0.4) * 0.05) * Math.cos((x * 0.4 - y) * 0.05));
        const crest = Math.pow(ridge, 0.35) * 220;
        const gouge = Math.sin(x * 0.1 + y * 0.08) * 30;
        const v = Math.max(0, Math.min(255, Math.floor(40 + crest + gouge)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('oil_impasto', { width: w, height: h, data: buf, category: 'texture' });
    map.set('impasto', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 37. Dusty Chalk Tooth (128x128)
  {
    const w = 128, h = 128;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const streak = Math.sin(x * 0.15 + (random() - 0.5) * 0.8) * 40;
        const grain = ((x * 199 + y * 337) ^ (x * y * 5)) & 0xFF;
        const v = Math.max(0, Math.min(255, Math.floor(130 + streak + (grain > 120 ? 80 : -70))));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('dry_chalk', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 38. Vintage Engraving Line Screen (32x32)
  {
    const w = 32, h = 32;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const wave = Math.sin(x * 0.4) * 2;
        const line = ((y + wave + 320) % 6);
        const v = line < 3 ? 245 : 30;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('engraving_lines', { width: w, height: h, data: buf, category: 'texture' });
    map.set('woodcut', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 39. Granite Mineral Flecks (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const f1 = ((x * 17 + y * 73) ^ (x * 3)) & 0xFF;
        const f2 = ((x * 89 + y * 13) ^ (y * 5)) & 0xFF;
        let v = 160;
        if (f1 > 220) v = 250;
        else if (f2 > 230) v = 30;
        else v = 120 + ((f1 + f2) >> 2);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('granite', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 40. Watercolor Salt Bloom (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    buf.fill(200);
    const blooms = [
      [40,50,28],[130,80,35],[200,45,25],[70,170,32],[170,160,40],[225,210,26],[30,225,24],[110,230,30]
    ];
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        let bloomVal = 200;
        for (const [bx, by, br] of blooms) {
          const dx = x - bx, dy = y - by;
          const dist = Math.sqrt(dx * dx + dy * dy);
          if (dist <= br) {
            const edge = dist / br;
            const ring = Math.sin(edge * Math.PI) * (edge > 0.75 ? 90 : -70);
            bloomVal = Math.max(30, Math.min(255, Math.floor(bloomVal + ring)));
          }
        }
        const idx = (y * w + x) * 4;
        buf[idx + 0] = bloomVal; buf[idx + 1] = bloomVal; buf[idx + 2] = bloomVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('salt_bloom', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 41. Coarse Jute Burlap Weave (64x64)
  {
    const w = 64, h = 64;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const threadX = (x % 8 < 4) ? 220 : 50;
        const threadY = (y % 8 < 4) ? 220 : 50;
        const block = (Math.floor(x / 8) + Math.floor(y / 8)) % 2 === 0;
        const v = block ? threadX : threadY;
        const slub = (random() - 0.5) * 30;
        const fin = Math.max(0, Math.min(255, Math.floor(v + slub)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = fin; buf[idx + 1] = fin; buf[idx + 2] = fin; buf[idx + 3] = 0xFF;
      }
    }
    map.set('burlap', { width: w, height: h, data: buf, category: 'texture' });
    map.set('jute', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 42. Drying Mud Cracked Earth (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const c1 = Math.abs(Math.sin(x * 0.05 + Math.sin(y * 0.05) * 2.0));
        const c2 = Math.abs(Math.cos(y * 0.05 + Math.cos(x * 0.05) * 2.0));
        const crack = Math.min(c1, c2);
        const v = crack < 0.15 ? 30 : Math.min(255, Math.floor(180 + crack * 70 + (random() - 0.5) * 25));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('cracked_earth', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 43. Cyber PCB Circuit Board (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const cx = x % 32, cy = y % 32;
        const dx = cx - 16, dy = cy - 16;
        const d2 = dx * dx + dy * dy;
        const isPad = d2 <= 25;
        const isHole = d2 <= 4;
        const isTrace = cx === 16 || cy === 16 || ((cx + cy) % 32 === 0 && cx >= 6 && cx <= 26);
        const v = isHole ? 35 : (isPad || isTrace ? 250 : 55);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = v; buf[idx + 1] = v; buf[idx + 2] = v; buf[idx + 3] = 0xFF;
      }
    }
    map.set('circuit_board', { width: w, height: h, data: buf, category: 'texture' });
    map.set('circuits', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 44. Foliage & Organic Leaves (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 32) - 16, v = (y % 32) - 16;
        const lu = Math.round((u + v) * 0.7071), lv = Math.round((-u + v) * 0.7071);
        const wMax = Math.max(0, 6 - Math.floor((lu * lu) / 28));
        const inLeaf = lu >= -13 && lu <= 13 && lv >= -wMax && lv <= wMax;
        const isStem = inLeaf && lv === 0;
        const vVal = inLeaf ? (isStem ? 45 : 230) : 35;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('foliage_leaves', { width: w, height: h, data: buf, category: 'texture' });
    map.set('leaves', { width: w, height: h, data: buf, category: 'texture' });
    map.set('foliage', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 45. Grass Blades Lawn (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 16) - 8, v = y % 32;
        const curve = Math.floor(((32 - v) * (32 - v)) / 160);
        const du = Math.abs(u - curve);
        const wBlade = Math.floor(((32 - v) * 3) / 32);
        const vVal = du <= wBlade ? Math.max(35, 245 - v * 3) : 35;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('grass_blades', { width: w, height: h, data: buf, category: 'texture' });
    map.set('grass', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 46. Butterfly Wings Motif (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = Math.abs((x % 40) - 20), v = (y % 40) - 20;
        const dUp = (u - 10)*(u - 10) + (v + 6)*(v + 6);
        const dDn = (u - 7)*(u - 7) + (v - 8)*(v - 8);
        const inWing = dUp <= 64 || dDn <= 36 || (u <= 2 && v >= -14 && v <= 14);
        const vein = inWing && ((u * 3 + v * 2) % 7 < 2);
        const vVal = inWing ? (vein ? 65 : 240) : 30;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('butterfly_motif', { width: w, height: h, data: buf, category: 'texture' });
    map.set('butterfly', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 47. Mystic Surreal Eyes (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 48) - 24, v = (y % 32) - 16;
        const vAbs = Math.abs(v);
        const vBound = Math.max(0, 12 - Math.floor((u * u) / 48));
        const inEye = vAbs <= vBound;
        const d2 = u * u + v * v;
        const isPupil = d2 <= 12;
        const isIris = d2 <= 56;
        const isLid = vAbs >= vBound - 2 && vAbs <= vBound + 1;
        const vVal = isPupil ? 25 : (isIris ? 230 : (inEye ? 180 : (isLid ? 245 : 30)));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('mystic_eyes', { width: w, height: h, data: buf, category: 'texture' });
    map.set('eyes', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 48. Steampunk Gears & Cogs (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 36) - 18, v = (y % 36) - 18;
        const r = Math.round(Math.sqrt(u * u + v * v));
        const ang = Math.round(((Math.atan2(v, u) * 180 / Math.PI) + 360) % 360);
        const cog = Math.floor((ang * 8) / 360) % 2 === 0;
        const rMax = cog ? 15 : 12;
        const inGear = r <= rMax && r >= 5;
        const isHole = r <= 4;
        const vVal = isHole ? 30 : (inGear ? 240 : 40);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('steampunk_gears', { width: w, height: h, data: buf, category: 'texture' });
    map.set('gears', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 49. Kitty Silhouettes & Paw Prints (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = x % 36, v = y % 36;
        const dMain = (u - 18)*(u - 18) + (v - 22)*(v - 22);
        const d1 = (u - 11)*(u - 11) + (v - 11)*(v - 11);
        const d2 = (u - 15)*(u - 15) + (v - 8)*(v - 8);
        const d3 = (u - 21)*(u - 21) + (v - 8)*(v - 8);
        const d4 = (u - 25)*(u - 25) + (v - 11)*(v - 11);
        const isPaw = dMain <= 49 || d1 <= 9 || d2 <= 9 || d3 <= 9 || d4 <= 9;
        const vVal = isPaw ? 245 : 35;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('kitty_paws', { width: w, height: h, data: buf, category: 'texture' });
    map.set('cats', { width: w, height: h, data: buf, category: 'texture' });
    map.set('paw_prints', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 50. Dragon / Reptile Armor Scales (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const row = Math.floor(y / 16);
        const off = row % 2 === 0 ? 0 : 12;
        const u = ((x + off) % 24) - 12, v = y % 16;
        const d = Math.round(Math.sqrt(u * u + (v - 16) * (v - 16)));
        const vVal = d <= 14 && d >= 11 ? 255 : (d < 11 ? Math.min(255, 150 + v * 6) : 35);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('dragon_scales', { width: w, height: h, data: buf, category: 'texture' });
    map.set('scales', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 51. Starry Cosmos & Constellations (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = Math.abs((x % 40) - 20), v = Math.abs((y % 40) - 20);
        const isStar = u * v <= 6 && u + v <= 16;
        const isTiny = (u === 8 && v === 10) || (u === 12 && v === 12);
        const neb = (((x * 31 + y * 67) ^ (x * y * 7)) >>> 0) & 0x3F;
        const vVal = isStar ? 255 : (isTiny ? 230 : 35 + neb);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('starry_cosmos', { width: w, height: h, data: buf, category: 'texture' });
    map.set('cosmos', { width: w, height: h, data: buf, category: 'texture' });
    map.set('stars', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 52. Sci-Fi Cyber Hex Tech (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = Math.floor((x * 0.866 + y * 0.5) % 16);
        const v = Math.floor((-x * 0.866 + y * 0.5 + 1600) % 16);
        const isBorder = u <= 2 || u >= 14 || v <= 2 || v >= 14;
        const isNode = u >= 7 && u <= 9 && v >= 7 && v <= 9;
        const vVal = isNode ? 255 : (isBorder ? 210 : 35);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('hex_tech', { width: w, height: h, data: buf, category: 'texture' });
    map.set('cyber_hex', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 53. Bubble & Soap Foam Clusters (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const c1x = (x % 28) - 14, c1y = (y % 28) - 14;
        const d1 = Math.round(Math.sqrt(c1x * c1x + c1y * c1y));
        const c2x = ((x + 14) % 20) - 10, c2y = ((y + 10) % 20) - 10;
        const d2 = Math.round(Math.sqrt(c2x * c2x + c2y * c2y));
        const isWall = (d1 >= 11 && d1 <= 13) || (d2 >= 8 && d2 <= 9);
        const isGlint = d1 < 11 && c1x <= -5 && c1y <= -5;
        const vVal = isGlint ? 255 : (isWall ? 235 : (d1 < 11 ? 120 : 35));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('bubble_foam', { width: w, height: h, data: buf, category: 'texture' });
    map.set('bubbles', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 54. Celtic Knot Interlaced Ribbons (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = x % 24, v = y % 24;
        const b1 = (u + v) % 12;
        const b2 = (u - v + 24) % 12;
        const s1 = b1 >= 4 && b1 <= 8;
        const s2 = b2 >= 4 && b2 <= 8;
        const over = (Math.floor(u / 12) ^ Math.floor(v / 12)) !== 0;
        const vVal = (s1 && s2) ? (over ? (b1 === 4 || b1 === 8 ? 40 : 240) : (b2 === 4 || b2 === 8 ? 40 : 240)) : ((s1 || s2) ? 230 : 35);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('celtic_knot', { width: w, height: h, data: buf, category: 'texture' });
    map.set('celtic', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 55. Skulls & Crossbones Motif (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 36) - 18, v = (y % 36) - 18;
        const dHead = u * u + (v + 4) * (v + 4);
        const inJaw = u >= -5 && u <= 5 && v >= 4 && v <= 10;
        const inHead = dHead <= 81 || inJaw;
        const inEye1 = (u + 4)*(u + 4) + (v + 2)*(v + 2) <= 6;
        const inEye2 = (u - 4)*(u - 4) + (v + 2)*(v + 2) <= 6;
        const inNose = u * u + (v - 3) * (v - 3) <= 2;
        const vVal = (inEye1 || inEye2 || inNose) ? 25 : (inHead ? 245 : 35);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('skulls_bones', { width: w, height: h, data: buf, category: 'texture' });
    map.set('skulls', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 56. Hearts & Sweet Cupid Motif (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 32) - 16, v = (y % 32) - 14;
        const uAbs = Math.abs(u);
        const topY = Math.round(Math.sqrt(uAbs * 6));
        const d2 = u * u + (v - topY) * (v - topY);
        const inHeart = d2 <= 64 && v <= 12;
        const glint = inHeart && u >= -8 && u <= -4 && v >= -4 && v <= 0;
        const vVal = glint ? 255 : (inHeart ? 235 : 35);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('hearts_cupid', { width: w, height: h, data: buf, category: 'texture' });
    map.set('hearts', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 57. Traditional Japanese Waves (Seigaiha) (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const row = Math.floor(y / 12);
        const off = row % 2 === 0 ? 0 : 16;
        const u = ((x + off) % 32) - 16, v = y % 12;
        const d = Math.round(Math.sqrt(u * u + (v - 12) * (v - 12)));
        const isArch = d <= 20 && d % 4 < 2;
        const vVal = isArch ? 245 : 45;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('seigaiha_waves', { width: w, height: h, data: buf, category: 'texture' });
    map.set('seigaiha', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 58. Musical Notation & Staff (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = x % 40, v = y % 32;
        const isStaff = v === 8 || v === 12 || v === 16 || v === 20 || v === 24;
        const n1 = (u - 14)*(u - 14) + (v - 20)*(v - 20) <= 12;
        const s1 = u === 17 && v >= 6 && v <= 20;
        const n2 = (u - 28)*(u - 28) + (v - 16)*(v - 16) <= 12;
        const s2 = u === 31 && v >= 2 && v <= 16;
        const beam = u >= 17 && u <= 31 && v >= 2 && v <= 5;
        const isNote = n1 || s1 || n2 || s2 || beam;
        const vVal = (isNote || isStaff) ? 245 : 40;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('music_notes', { width: w, height: h, data: buf, category: 'texture' });
    map.set('music', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 59. Classic Houndstooth (Pied-de-Poule) (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = x % 16, v = y % 16;
        const q1 = u < 8 && v < 8;
        const q4 = u >= 8 && v >= 8;
        const teeth = u + v >= 8 && u + v <= 16 && ((u < 8) ^ (v < 8));
        const isHt = q1 || q4 || teeth;
        const vVal = isHt ? 245 : 35;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('houndstooth', { width: w, height: h, data: buf, category: 'texture' });
    map.set('pied_de_poule', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 60. Bird Feathers & Plumage (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 20) - 10, v = y % 40;
        const uAbs = Math.abs(u);
        const spine = uAbs === 0;
        const barb = (v - uAbs * 2) % 5 < 2 && uAbs <= 9;
        const vVal = spine ? 255 : (barb ? 220 : 35);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('feathers_plumage', { width: w, height: h, data: buf, category: 'texture' });
    map.set('feathers', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 61. Interlinked Chainmail Armor (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const row = Math.floor(y / 8);
        const off = row % 2 === 0 ? 0 : 8;
        const u = ((x + off) % 16) - 8, v = (y % 8) - 4;
        const d = Math.round(Math.sqrt(u * u + v * v * 3));
        const ring = d >= 5 && d <= 8;
        const vVal = ring ? 240 : 35;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('chainmail', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 62. Vintage Damask & Floral Paisley (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 36) - 18, v = (y % 36) - 18;
        const r = Math.round(Math.sqrt(u * u + v * v));
        const ang = Math.round(((Math.atan2(v, u) * 180 / Math.PI) + 360) % 360);
        const swirl = (r * 8 - Math.floor(ang / 15)) % 24 < 8;
        const vVal = swirl ? 235 : 45;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('damask_paisley', { width: w, height: h, data: buf, category: 'texture' });
    map.set('paisley', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 63. Argyle Diamond Plaid (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = Math.abs((x % 32) - 16), v = Math.abs((y % 48) - 24);
        const dVal = u * 3 + v * 2;
        const isDiamond = dVal <= 48;
        const isStitch = (u * 3 + v * 2) % 8 < 4 && dVal >= 46 && dVal <= 50;
        const vVal = isStitch ? 255 : (isDiamond ? 210 : 50);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('argyle_diamonds', { width: w, height: h, data: buf, category: 'texture' });
    map.set('argyle', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 64. Masonry Brick Wall & Mortar (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const row = Math.floor(y / 12);
        const off = row % 2 === 0 ? 0 : 16;
        const u = (x + off) % 32, v = y % 12;
        const isMortar = u < 2 || v < 2;
        const bNoise = (((x * 13 + y * 29) ^ (x * 7)) >>> 0) & 0x1F;
        const vVal = isMortar ? 40 : 180 + bNoise;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('brick_wall', { width: w, height: h, data: buf, category: 'texture' });
    map.set('brick', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 65. Liquid Molten Magma / Lava (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const n1 = (((x * 179 + y * 313) ^ (x * y * 7)) >>> 0) & 0xFF;
        const w1 = (x * 3 + y * 2 + (n1 >> 2)) % 48;
        const fissure = Math.abs(w1 - 24);
        const vVal = fissure <= 4 ? 255 : (fissure <= 10 ? 190 : 35);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('lava_magma', { width: w, height: h, data: buf, category: 'texture' });
    map.set('lava', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 66. Geometric Labyrinth Maze (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = x % 24, v = y % 24;
        const wall = u === 0 || v === 0 || (u >= 6 && u <= 18 && (v === 6 || v === 18)) || (u === 12 && v >= 6 && v <= 14);
        const vVal = wall ? 245 : 35;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('labyrinth_maze', { width: w, height: h, data: buf, category: 'texture' });
    map.set('maze', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 67. Lightning Electric Arcs (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const jag = (y * 13) % 17;
        const bolt = (x + jag - 24 + 480) % 48;
        const vVal = bolt <= 2 ? 255 : (bolt <= 5 ? 140 : 25);
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('lightning_arcs', { width: w, height: h, data: buf, category: 'texture' });
    map.set('lightning', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 68. Radial Spiderweb (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const u = (x % 48) - 24, v = (y % 48) - 24;
        const r = Math.round(Math.sqrt(u * u + v * v));
        const uAbs = Math.abs(u), vAbs = Math.abs(v);
        const ring = r % 8 <= 1 && r <= 24;
        const spoke = (u === 0 || v === 0 || uAbs === vAbs) && r <= 24;
        const vVal = (ring || spoke) ? 245 : 30;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('spider_web', { width: w, height: h, data: buf, category: 'texture' });
    map.set('spiderweb', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 69. Crystal Facets & Gemstones (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const cx = (x % 24) - 12, cy = (y % 24) - 12;
        const cxAbs = Math.abs(cx), cyAbs = Math.abs(cy);
        const diff = Math.abs(cxAbs - cyAbs);
        const isEdge = diff <= 1 || cxAbs === 11 || cyAbs === 11;
        const vVal = isEdge ? 30 : Math.max(0, Math.min(255, 175 + cx * 4 - cy * 3));
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('voronoi_crystals', { width: w, height: h, data: buf, category: 'texture' });
    map.set('crystals', { width: w, height: h, data: buf, category: 'texture' });
  }

  // 70. 8-Bit Retro Space Pixel Invaders (256x256)
  {
    const w = 256, h = 256;
    const buf = Buf.alloc(w * h * 4);
    const sprite = [0x00, 0x04, 0x02, 0x07, 0x0D, 0x0F, 0x0A, 0x05];
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        const bx = Math.floor((x % 24) / 3);
        const by = Math.floor((y % 24) / 3);
        const symX = bx > 3 ? (7 - bx) : bx;
        const isPixel = (sprite[by & 7] & (1 << symX)) !== 0;
        const vVal = isPixel ? 245 : 30;
        const idx = (y * w + x) * 4;
        buf[idx + 0] = vVal; buf[idx + 1] = vVal; buf[idx + 2] = vVal; buf[idx + 3] = 0xFF;
      }
    }
    map.set('pixel_invaders', { width: w, height: h, data: buf, category: 'texture' });
    map.set('space_invaders', { width: w, height: h, data: buf, category: 'texture' });
  }

  return map;
}

module.exports = { createProceduralTextures };
