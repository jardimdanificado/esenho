// Zero-Java Esenho Wagnostic CLI demo script (runs inside embedded QuickJS)
esenho.document.init(512, 320, "#ff141a2e");
esenho.log("Brushes: " + esenho.brush.list().length + " | Filters: " + esenho.filters.list().length);

esenho.surface.set(6); // COTTON
esenho.symmetry.set(4); // Radial 8-way
esenho.brush.select("bristle_oil");
esenho.brush.set({ size: 22, opacity: 0.82, spacing: 0.08, color: "#ffff6b4a" });

const spiral = [];
for (let i = 0; i <= 52; i++) {
  const u = i / 52;
  const ang = u * Math.PI * 1.5;
  const r = 132 - u * 86;
  spiral.push({
    x: 256 + Math.cos(ang) * r,
    y: 160 + Math.sin(ang) * r,
    pressure: 0.35 + 0.65 * Math.sin(u * Math.PI),
    tiltX: 10,
    tiltY: -6
  });
}
esenho.stroke({ points: spiral });

esenho.symmetry.set(0);
esenho.brush.select("classic");
esenho.brush.set({ size: 12, hardness: 90, opacity: 1.0, flow: 100, color: "#ff48e4f0" });
const wave = [];
for (let i = 0; i <= 60; i++) {
  const u = i / 60;
  wave.push({ x: 32 + u * 448, y: 160 + Math.sin(u * Math.PI * 4) * 92, pressure: 0.4 + 0.6 * Math.sin(u * Math.PI) });
}
esenho.stroke({ points: wave });

esenho.filters.apply("bloom", 140, 10);
esenho.io.savePng("bin/parity2/sheets/cli_demo.png");
esenho.log("Saved bin/parity2/sheets/cli_demo.png | state=" + JSON.stringify(esenho.state()));
