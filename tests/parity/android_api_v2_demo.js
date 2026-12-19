// Runs with the UNMODIFIED Android bootstrap:
//   ./bin/core/esenho-cli tests/parity/android_api_v2_demo.js android/app/src/main/res/raw/esenho_script_api.js
esenho.document.create({ width: 420, height: 300, background: "#ff161b2e" });

const shapes = esenho.layers.create("Shapes");
esenho.color.set("#ff2ad2e0");
const tilted = esenho.spaces.document.translate(110, 90).rotate(22);
esenho.tools.rectangle.stroke({
  space: tilted,
  points: [{ x: -58, y: -34 }, { x: 58, y: 34 }]
});
esenho.color.set("#ffeb4878");
const tilted2 = esenho.spaces.document.translate(310, 200).rotate(-18);
esenho.tools.ellipse.stroke({
  space: tilted2,
  points: [{ x: -64, y: -42 }, { x: 64, y: 42 }]
});

const starLayer = esenho.layers.create("GuideStar");
esenho.brush.set({ size: 5, opacity: 0.9, color: "#ffffc240" });
const g = esenho.guides.star({
  cx: 210, cy: 150, radius: 108, innerRadius: 48, points: 5,
  pattern: "CROSSHATCH", spacing: 9, angle: 28, jitter: 0.25, seed: 99
});
esenho.guides.apply(g);

const strokes = esenho.layers.create("Stroke");
esenho.brush.select("bristle_oil");
esenho.brush.set({ size: 18, opacity: 0.85, color: "#ffff7043" });
const wave = [];
for (let i = 0; i <= 50; i++) {
  const u = i / 50;
  wave.push({ x: 24 + u * 372, y: 150 + Math.sin(u * Math.PI * 3) * 86, pressure: 0.35 + 0.65 * Math.sin(u * Math.PI) });
}
esenho.brush.stroke({ points: wave });

const badge = esenho.layers.create("RotatedBadge");
esenho.color.set("#ff74f0a8");
esenho.tools.rectangle.stroke({ points: [{ x: 165, y: 118 }, { x: 255, y: 182 }] });
esenho.transform.configure({ mode: "SCALE", interpolation: "BILINEAR" });
esenho.transform.begin(false);
esenho.transform.rotate(18);
esenho.transform.scale(0.9, 0.9);
esenho.transform.commit();
esenho.color.adjust({ hue: 20, saturation: 10, value: 5 });

esenho.filters.apply("bloom", 145, 9);

const cid = esenho.curves.save({
  id: "my_s", name: "My S", interpolation: "smooth",
  points: [[0, 0], [0.3, 0.85], [0.7, 0.15], [1, 1]]
});
const ev = esenho.curves.evaluate(cid, 0.5);
esenho.groups.create("Art");
esenho.storage.set("tag", "wagnostic-api-v2");
print("curve(0.5)=" + ev.toFixed(6) + " tag=" + esenho.storage.get("tag") + " layers=" + esenho.layers.list().length);
print("brushes=" + esenho.brush.presets().length + " filters=" + esenho.filters.list().length);

esenho.export.image({ path: "bin/parity3/api_v2_showcase.png", format: "png" });
esenho.export.animation({ path: "bin/parity3/api_v2_anim.gif", format: "gif", fps: 4 });
esenho.project.save("bin/parity3/from_c_api_v2.esenho");

esenho.undo();
esenho.redo();
print("API v2 script OK!");
