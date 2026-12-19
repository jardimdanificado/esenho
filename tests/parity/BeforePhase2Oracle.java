package app.esenho.parity;

import app.esenho.desktop.graphics.Bitmap;
import app.esenho.nativeengine.BrushFillPattern;
import app.esenho.nativeengine.EsenhoNativeBridge;
import app.esenho.nativeengine.VectorGuideApplicator;
import app.esenho.nativeengine.VectorGuideApplyMode;
import app.esenho.nativeengine.VectorGuideFillConfig;
import app.esenho.nativeengine.VectorGuideLensConfig;
import app.esenho.nativeengine.VectorGuideNode;
import app.esenho.nativeengine.VectorGuideNodeType;
import app.esenho.nativeengine.VectorGuideObject;
import kotlin.Triple;
import kotlin.random.Random;
import kotlin.random.RandomKt;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Phase 2 "BEFORE" oracle: real Kotlin XorWowRandom, VectorGuideApplicator,
 * and QuickJS procedural brushes over JNI (libesenho_core.so).
 */
public final class BeforePhase2Oracle {
    static int rgba(int r, int g, int b, int a) {
        return ((a & 255) << 24) | ((b & 255) << 16) | ((g & 255) << 8) | (r & 255);
    }

    static void saveRgba(File outDir, String name, int w, int h, byte[] bytes) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(new File(outDir, name + ".rgba"))) {
            ByteBuffer hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
            hdr.putInt(w).putInt(h);
            fos.write(hdr.array());
            fos.write(bytes);
        }
    }

    static void saveActiveLayer(File outDir, String name, int w, int h) throws Exception {
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        Bitmap bmp = new Bitmap(w, h);
        b.nativeLayerGetBitmap(b.nativeLayerGetActive(), bmp);
        ByteBuffer buf = bmp.getRgbaBuffer().duplicate();
        buf.rewind();
        byte[] bytes = new byte[w * h * 4];
        buf.get(bytes);
        saveRgba(outDir, name, w, h, bytes);
    }

    static void saveArgbAsRgba(File outDir, String name, int w, int h, int[] argb) throws Exception {
        byte[] bytes = new byte[w * h * 4];
        for (int i = 0; i < w * h; i++) {
            int p = argb[i];
            bytes[i * 4 + 0] = (byte) ((p >>> 16) & 255);
            bytes[i * 4 + 1] = (byte) ((p >>> 8) & 255);
            bytes[i * 4 + 2] = (byte) (p & 255);
            bytes[i * 4 + 3] = (byte) ((p >>> 24) & 255);
        }
        saveRgba(outDir, name, w, h, bytes);
    }

    static VectorGuideObject makeStarGuide(BrushFillPattern pattern) {
        List<VectorGuideNode> nodes = new ArrayList<>();
        int pts = 10;
        for (int i = 0; i < pts; i++) {
            double a = (i * 2.0 * Math.PI) / pts - Math.PI / 2.0;
            float r = (i % 2 == 0) ? 104f : 48f;
            float x = 128f + (float) Math.cos(a) * r;
            float y = 128f + (float) Math.sin(a) * r;
            nodes.add(new VectorGuideNode(x, y, 1f, x, y, x, y, VectorGuideNodeType.CORNER));
        }
        VectorGuideFillConfig cfg = new VectorGuideFillConfig(
            pattern, 10f, 32f, 2f, 0.35f, 4242, "", true
        );
        return new VectorGuideObject(
            "g1", "Star", true, false, true, false,
            nodes, new ArrayList<>(),
            VectorGuideApplyMode.BRUSH_FILL, cfg,
            new VectorGuideLensConfig(), null, null, null, false
        );
    }

    static void dumpXorWow(File outDir) throws Exception {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(new File(outDir, "xorwow_numeric.txt")))) {
            int[] seeds = {0, 1, 42, -7, 1337, 4242};
            for (int seed : seeds) {
                Random rng = RandomKt.Random(seed);
                for (int i = 0; i < 40; i++) {
                    float f = rng.nextFloat();
                    bw.write(String.format(Locale.ROOT, "%d %d %08x%n", seed, i, Float.floatToRawIntBits(f)));
                }
            }
        }
    }

    static void dumpGuidePolysAndFills(File outDir) throws Exception {
        VectorGuideObject sampleGuide = makeStarGuide(BrushFillPattern.PARALLEL);
        List<List<Triple<Float, Float, Float>>> sampled = sampleGuide.sampleContours(3f, false, false);
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(new File(outDir, "star_contour.txt")))) {
            for (List<Triple<Float, Float, Float>> c : sampled) {
                for (Triple<Float, Float, Float> p : c) {
                    bw.write(String.format(Locale.ROOT, "%08x %08x%n",
                        Float.floatToRawIntBits(p.getFirst()), Float.floatToRawIntBits(p.getSecond())));
                }
            }
        }

        BrushFillPattern[] patterns = {
            BrushFillPattern.PARALLEL,
            BrushFillPattern.CROSSHATCH,
            BrushFillPattern.TRIPLE_HATCH,
            BrushFillPattern.DIAMOND_HATCH,
            BrushFillPattern.CONTOUR_INSET,
            BrushFillPattern.CONTOUR_OUTLINE,
            BrushFillPattern.CONCENTRIC_CIRCLES,
            BrushFillPattern.RADIAL_RAYS,
            BrushFillPattern.BRICK_GRID,
            BrushFillPattern.DOT_GRID,
            BrushFillPattern.CROSS_STIPPLE,
            BrushFillPattern.ORGANIC_WEAVE,
            BrushFillPattern.STIPPLING,
            BrushFillPattern.SCRIBBLE,
            BrushFillPattern.ZIGZAG,
            BrushFillPattern.WAVY_FLOW,
            BrushFillPattern.SPIRAL
        };

        try (BufferedWriter bw = new BufferedWriter(new FileWriter(new File(outDir, "guide_polylines.txt")))) {
            for (BrushFillPattern pat : patterns) {
                VectorGuideObject g = makeStarGuide(pat);
                List<List<VectorGuideApplicator.StrokePoint>> lines = VectorGuideApplicator.INSTANCE.generateFillPolylines(g);
                int totalPts = 0;
                for (List<VectorGuideApplicator.StrokePoint> ln : lines) totalPts += ln.size();
                bw.write(pat.name() + " " + lines.size() + " " + totalPts + "\n");
                for (List<VectorGuideApplicator.StrokePoint> ln : lines) {
                    bw.write("L " + ln.size() + "\n");
                    for (VectorGuideApplicator.StrokePoint pt : ln) {
                        bw.write(String.format(Locale.ROOT, "%08x %08x %08x%n",
                            Float.floatToRawIntBits(pt.getX()),
                            Float.floatToRawIntBits(pt.getY()),
                            Float.floatToRawIntBits(pt.getPressure())));
                    }
                }
            }
        }

        // Visual renders for 6 diverse fill patterns
        BrushFillPattern[] visual = {
            BrushFillPattern.CROSSHATCH,
            BrushFillPattern.ORGANIC_WEAVE,
            BrushFillPattern.CONCENTRIC_CIRCLES,
            BrushFillPattern.RADIAL_RAYS,
            BrushFillPattern.CROSS_STIPPLE,
            BrushFillPattern.SPIRAL
        };
        int[] colors = {
            rgba(28, 62, 134, 255),
            rgba(182, 58, 46, 255),
            rgba(22, 122, 108, 255),
            rgba(128, 48, 148, 255),
            rgba(196, 112, 24, 255),
            rgba(40, 52, 72, 255)
        };
        final int W = 256, H = 256;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        for (int vi = 0; vi < visual.length; vi++) {
            BrushFillPattern pat = visual[vi];
            VectorGuideObject g = makeStarGuide(pat);
            List<List<VectorGuideApplicator.StrokePoint>> lines = VectorGuideApplicator.INSTANCE.generateFillPolylines(g);
            int totalPts = 0;
            for (List<VectorGuideApplicator.StrokePoint> ln : lines) totalPts += ln.size();
            float[] pts = new float[totalPts * 4];
            int k = 0;
            for (List<VectorGuideApplicator.StrokePoint> ln : lines) {
                for (int i = 0; i < ln.size(); i++) {
                    VectorGuideApplicator.StrokePoint pt = ln.get(i);
                    float phase = (i == 0) ? 0f : (i == ln.size() - 1 ? 2f : 1f);
                    pts[k * 4 + 0] = pt.getX();
                    pts[k * 4 + 1] = pt.getY();
                    pts[k * 4 + 2] = (float) Math.floor(pt.getPressure() * 1000f + 0.5f);
                    pts[k * 4 + 3] = phase;
                    k++;
                }
            }
            b.nativeInit(W, H);
            b.nativeSetSurface(6);
            b.nativeBrushReset();
            b.nativeBrushSetSymmetry(0);
            b.nativeDrawRect(0, 0, W, H, rgba(248, 244, 236, 255));
            Bitmap scratch = new Bitmap(W, H);
            int[] changes = {0, 1, 5, 0, 2, 92, 0, 3, 85, 0, 4, 100, 0, 5, 8};
            b.nativeGuideStroke(scratch, colors[vi], 4242, 6, "parametric",
                null, null, 0.1f, null, pts, changes, 0, 0, false, false, null, false, 0);
            saveActiveLayer(outDir, String.format(Locale.ROOT, "g%d_%s", vi + 1, pat.name().toLowerCase(Locale.ROOT)), W, H);
        }
    }

    static void sceneJsBrush(File outDir) throws Exception {
        String code = "({"
            + "strokeBegin(s){this.i=0;},"
            + "renderDab(s,x,y,r,p,a,v,col){"
            + "  const rr = Math.max(2, r * (0.4 + 0.6 * p));"
            + "  s.fillCircle(x, y, rr, col);"
            + "  const ang = this.i * 0.45;"
            + "  s.strokeLine(x, y, x + Math.cos(ang)*rr*1.8, y + Math.sin(ang)*rr*1.8, 1.5, s.params.accent, 0.85);"
            + "  this.i++;"
            + "},"
            + "strokeEnd(s){}"
            + "})";
        byte[] src = code.getBytes(StandardCharsets.UTF_8);
        byte[] params = "{\"accent\":4294926390}".getBytes(StandardCharsets.UTF_8); // 0xFFFF6036

        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        int[] preview = new int[200 * 140];
        byte[] err = b.nativeJsBrushPreview(src, params, preview);
        if (err != null) throw new RuntimeException(new String(err, StandardCharsets.UTF_8));
        saveArgbAsRgba(outDir, "js_brush_preview", 200, 140, preview);

        final int W = 256, H = 200;
        b.nativeInit(W, H);
        b.nativeSetSurface(0);
        b.nativeBrushReset();
        b.nativeBrushSetSymmetry(0);
        b.nativeDrawRect(0, 0, W, H, rgba(22, 26, 36, 255));
        err = b.nativeJsBrushBegin(src, params, 0.25f);
        if (err != null) throw new RuntimeException(new String(err, StandardCharsets.UTF_8));
        b.nativeBrushSetSize(22f);
        for (int i = 0; i <= 30; i++) {
            float u = i / 30f;
            float x = 22f + u * 212f;
            float y = 100f + (float) Math.sin(u * Math.PI * 2.0) * 58f;
            float p = 0.3f + 0.7f * (float) Math.sin(u * Math.PI);
            int phase = (i == 0) ? 0 : (i == 30 ? 2 : 1);
            err = b.nativeJsBrushSegment(phase, x, y, p, 0, 0, rgba(72, 214, 240, 255), false);
            if (err != null) throw new RuntimeException(new String(err, StandardCharsets.UTF_8));
        }
        saveActiveLayer(outDir, "js_brush_stroke", W, H);
    }

    public static void main(String[] args) throws Exception {
        File outDir = new File(args[0]);
        outDir.mkdirs();
        dumpXorWow(outDir);
        dumpGuidePolysAndFills(outDir);
        sceneJsBrush(outDir);
        System.out.println("BeforePhase2Oracle done -> " + outDir.getAbsolutePath());
    }
}
