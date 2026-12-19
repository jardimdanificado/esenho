package app.esenho.parity;

import app.esenho.desktop.graphics.Bitmap;
import app.esenho.desktop.graphics.Canvas;
import app.esenho.desktop.graphics.RectF;
import app.esenho.nativeengine.BrushCurveInputs;
import app.esenho.nativeengine.BrushParameterScope;
import app.esenho.nativeengine.BrushPresetAliases;
import app.esenho.nativeengine.BrushResponseCurve;
import app.esenho.nativeengine.EsenhoNativeBridge;
import app.esenho.nativeengine.TransformState;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * "BEFORE" oracle: executes the real Kotlin/Java classes + JNI libesenho_core.so
 * (exactly the stack Android & Desktop run today) and dumps raw RGBA frames
 * plus numeric curve evaluation traces.
 */
public final class BeforeOracle {
    static int rgba(int r, int g, int b, int a) {
        return ((a & 255) << 24) | ((b & 255) << 16) | ((g & 255) << 8) | (r & 255);
    }

    static int argb(int r, int g, int b, int a) {
        return ((a & 255) << 24) | ((r & 255) << 16) | ((g & 255) << 8) | (b & 255);
    }

    static void saveRgba(File outDir, String name, int w, int h, byte[] rgbaBytes) throws Exception {
        File f = new File(outDir, name + ".rgba");
        try (FileOutputStream fos = new FileOutputStream(f)) {
            ByteBuffer hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
            hdr.putInt(w);
            hdr.putInt(h);
            fos.write(hdr.array());
            fos.write(rgbaBytes);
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

    static void saveArgbAsRgba(File outDir, String name, int w, int h, int[] argbPixels) throws Exception {
        byte[] bytes = new byte[w * h * 4];
        for (int i = 0; i < w * h; i++) {
            int p = argbPixels[i];
            bytes[i * 4 + 0] = (byte) ((p >>> 16) & 255);
            bytes[i * 4 + 1] = (byte) ((p >>> 8) & 255);
            bytes[i * 4 + 2] = (byte) (p & 255);
            bytes[i * 4 + 3] = (byte) ((p >>> 24) & 255);
        }
        saveRgba(outDir, name, w, h, bytes);
    }

    static void dumpNumericCurves(File outDir) throws Exception {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(new File(outDir, "curves_numeric.txt")))) {
            float[] xs = {0f, 0.25f, 0.6f, 1f};
            float[] ys = {0.1f, 0.9f, 0.3f, 0.95f};
            String[] interps = {"linear", "smooth", "steps"};
            for (String interp : interps) {
                BrushResponseCurve c = new BrushResponseCurve(xs, ys, interp);
                for (int i = 0; i <= 40; i++) {
                    float t = i / 40f;
                    float v = c.valueAt(t);
                    float m = BrushResponseCurve.mapOutput(v, 0.1f, 0.9f, 2f, 48f, false);
                    float d = BrushResponseCurve.mapOutput(v, 0.0f, 1.0f, 0f, 10f, true);
                    bw.write(String.format(java.util.Locale.ROOT, "%s %d %08x %08x %08x%n",
                        interp, i, Float.floatToRawIntBits(v), Float.floatToRawIntBits(m), Float.floatToRawIntBits(d)));
                }
            }

            BrushCurveInputs in = new BrushCurveInputs();
            in.setCanvasAndColor(384f, 256f, argb(40, 140, 220, 255));
            in.begin(20f, 128f, 0.2f, 15f, -10f, 1.0);
            in.dab(20f, 128f);
            String[] names = {
                "pressure", "speed", "distance", "time", "tilt", "direction", "noise",
                "pos_x", "pos_y", "radial_center", "color_r", "color_g", "color_b", "color_a", "color_luma",
                "guide_progress", "guide_index", "guide_length", "guide_curvature", "guide_bounds_x", "guide_bounds_y"
            };
            for (int step = 1; step <= 12; step++) {
                float x = 20f + step * 28f;
                float y = 128f + (float) Math.sin(step * 0.65) * 70f;
                float p = 0.2f + 0.8f * (float) Math.sin(step * 0.25);
                in.event(x, y, p, 20f - step * 3f, -10f + step * 2f, 1.0 + step * 0.04);
                in.dab(x, y);
                if (step == 6) in.setGuideMetrics(0.45f, 0.3f, 240f, 0.72f, 0.55f, 0.25f);
                for (String n : names) {
                    float v = in.value(n, 90f, true, 1);
                    bw.write(String.format(java.util.Locale.ROOT, "in %d %s %08x%n", step, n, Float.floatToRawIntBits(v)));
                }
            }
            bw.write("scope " + BrushParameterScope.isCommon(1) + " " + BrushParameterScope.isCommon(3)
                + " " + BrushParameterScope.owner("bristle_oil", 10002)
                + " " + BrushParameterScope.matches("wasm:bristle_oil", "Stiffness", "bristle_oil", 10003, "Stiffness") + "\n");
            bw.write("alias " + BrushPresetAliases.canonicalPresetId("inker")
                + " " + BrushPresetAliases.isAlias("airbrush")
                + " " + BrushPresetAliases.canonicalToolId("preset:inker") + "\n");
        }
    }

    static void sceneCurvedStroke(File outDir) throws Exception {
        final int W = 384, H = 256;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        b.nativeInit(W, H);
        b.nativeSetSurface(0);
        b.nativeSetStrokeReplay(true);
        b.nativeBrushReset();
        b.nativeDrawRect(0, 0, W, H, rgba(248, 245, 238, 255));

        int colorQuad = rgba(24, 58, 128, 255);
        int colorArgb = argb(24, 58, 128, 255);
        b.nativeSelectBrush("classic");
        b.nativeBrushSetType(0);
        b.nativeBrushSetShape(0);
        b.nativeBrushSetSize(38f);
        b.nativeBrushSetParam(2, 100);
        b.nativeBrushSetParam(3, 92);
        b.nativeBrushSetParam(4, 100);
        b.nativeBrushSetParam(5, 4);
        b.nativeBrushSetParam(39, 0); // suppressed like BrushCurveRuntime
        b.nativeBrushSetParam(40, 0);
        b.nativeBrushSetParam(77, 0);

        BrushResponseCurve sizeCurve = new BrushResponseCurve(
            new float[]{0f, 0.35f, 0.7f, 1f}, new float[]{0.15f, 1f, 0.3f, 0.9f}, "smooth");
        BrushResponseCurve flowCurve = new BrushResponseCurve(
            new float[]{0f, 1f}, new float[]{0.35f, 1f}, "linear");
        BrushResponseCurve opCurve = new BrushResponseCurve(
            new float[]{0f, 0.4f, 0.75f, 1f}, new float[]{0.45f, 0.7f, 0.95f, 1f}, "steps");
        BrushResponseCurve hardCurve = new BrushResponseCurve(
            new float[]{0f, 0.5f, 1f}, new float[]{1f, 0.35f, 0.15f}, "smooth");

        BrushCurveInputs in = new BrushCurveInputs();
        in.setCanvasAndColor(W, H, colorArgb);
        float px = 28f, py = 128f;
        int n = 120;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n;
            float x = 28f + u * 328f;
            float y = 128f + (float) Math.sin(u * Math.PI * 3.0) * 74f;
            float p = 0.25f + 0.75f * (float) Math.sin(u * Math.PI);
            double t = 10.0 + i * 0.02;
            if (i == 0) in.begin(x, y, p, 0f, 0f, t);
            else in.event(x, y, p, 0f, 0f, t);
            in.dab(x, y);

            float s = Math.max(1f, Math.min(100f, 38f * (0.15f + 0.85f * sizeCurve.valueAt(in.value("distance", 120f, true, 1)))));
            int fl = Math.round(Math.max(1f, Math.min(100f, 100f * (0.25f + 0.75f * flowCurve.valueAt(in.value("pressure", 1f, false, 4))))));
            int op = Math.round(Math.max(1f, Math.min(100f, 100f * (0.25f + 0.75f * opCurve.valueAt(in.value("noise", 45f, false, 2))))));
            int hd = Math.round(Math.max(1f, Math.min(100f, 92f * (0.2f + 0.8f * hardCurve.valueAt(in.value("radial_center", 1f, false, 3))))));

            b.nativeBrushSetSize(s);
            b.nativeBrushSetParam(4, fl);
            b.nativeBrushSetParam(2, op);
            b.nativeBrushSetProceduralOpacity(op / 100f);
            b.nativeBrushSetParam(3, hd);

            int phase = (i == 0) ? 0 : (i == n ? 2 : 1);
            b.nativeStrokeExt(phase, px, py, x, y, colorQuad, 0, Math.round(p * 1000f), 0, 0);
            px = x;
            py = y;
        }
        saveActiveLayer(outDir, "01_curved_stroke", W, H);
    }

    static void sceneBristleSymmetry(File outDir) throws Exception {
        final int W = 320, H = 320;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        b.nativeInit(W, H);
        b.nativeSetSurface(9); // WOOD
        b.nativeSetStrokeReplay(true);
        b.nativeBrushReset();
        b.nativeDrawRect(0, 0, W, H, rgba(242, 236, 224, 255));
        b.nativeSelectBrush("bristle_oil");
        b.nativeBrushSetSize(22f);
        b.nativeBrushSetParam(2, 78);
        b.nativeBrushSetProceduralOpacity(0.78f);
        b.nativeBrushSetProceduralSpacing(0.08f);
        b.nativeBrushSetSymmetry(4); // radial 8-way

        int color = rgba(196, 68, 42, 255);
        float px = 160f, py = 46f;
        for (int i = 0; i <= 48; i++) {
            float u = i / 48f;
            double ang = u * Math.PI * 1.4;
            float rad = 114f - u * 66f;
            float x = 160f + (float) Math.cos(ang) * rad;
            float y = 160f + (float) Math.sin(ang) * rad;
            int p = 350 + Math.round(600f * (float) Math.sin(u * Math.PI));
            int phase = (i == 0) ? 0 : (i == 48 ? 2 : 1);
            b.nativeStrokeExt(phase, px, py, x, y, color, 0, p, 12, -8);
            px = x;
            py = y;
        }
        saveActiveLayer(outDir, "02_bristle_symmetry_wood", W, H);
    }

    static void sceneCharcoalWatercolor(File outDir) throws Exception {
        final int W = 384, H = 256;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        b.nativeInit(W, H);
        b.nativeSetSurface(6); // COTTON
        b.nativeSetStrokeReplay(true);
        b.nativeBrushReset();
        b.nativeBrushSetSymmetry(0); // esenho_jni nativeInit does not clear symmetry!
        b.nativeDrawRect(0, 0, W, H, rgba(250, 248, 242, 255));

        b.nativeSelectBrush("watercolor_bleed");
        b.nativeBrushSetSize(34f);
        b.nativeBrushSetProceduralOpacity(0.85f);
        b.nativeBrushSetProceduralSpacing(0.10f);
        int c1 = rgba(34, 128, 168, 255);
        float px = 36f, py = 100f;
        for (int i = 0; i <= 40; i++) {
            float u = i / 40f;
            float x = 36f + u * 312f;
            float y = 92f + (float) Math.sin(u * Math.PI * 2.0) * 44f;
            int phase = (i == 0) ? 0 : (i == 40 ? 2 : 1);
            b.nativeStrokeExt(phase, px, py, x, y, c1, 0, 500 + Math.round(450f * u), 10, 5);
            px = x; py = y;
        }

        b.nativeSelectBrush("charcoal_chalk");
        b.nativeBrushSetSize(20f);
        b.nativeBrushSetProceduralOpacity(0.92f);
        b.nativeBrushSetProceduralSpacing(0.06f);
        int c2 = rgba(38, 30, 32, 255);
        px = 40f; py = 188f;
        for (int i = 0; i <= 40; i++) {
            float u = i / 40f;
            float x = 40f + u * 304f;
            float y = 178f - (float) Math.sin(u * Math.PI * 2.5) * 46f;
            int phase = (i == 0) ? 0 : (i == 40 ? 2 : 1);
            b.nativeStrokeExt(phase, px, py, x, y, c2, 0, 400 + Math.round(550f * (1f - u)), -14, 8);
            px = x; py = y;
        }
        saveActiveLayer(outDir, "03_watercolor_charcoal_cotton", W, H);
    }

    static void paintFilterBase(EsenhoNativeBridge b, int W, int H) {
        b.nativeInit(W, H);
        b.nativeSetSurface(0);
        b.nativeSetStrokeReplay(true);
        b.nativeBrushReset();
        b.nativeDrawRect(0, 0, W, H, rgba(20, 26, 48, 255));
        b.nativeDrawCircle(96, 110, 62, rgba(255, 190, 64, 255));
        b.nativeDrawCircle(210, 128, 70, rgba(46, 210, 224, 255));
        b.nativeDrawRect(130, 42, 76, 146, rgba(235, 72, 120, 255));
        b.nativeDrawCircle(262, 66, 28, rgba(255, 255, 255, 255));
        b.nativeSelectBrush("classic");
        b.nativeBrushSetSize(16f);
        b.nativeBrushSetParam(2, 100);
        b.nativeBrushSetParam(3, 80);
        b.nativeBrushSetParam(4, 100);
        for (int i = 0; i <= 24; i++) {
            float x = 24f + i * 11f;
            float y = 200f - (float) Math.sin(i * 0.35) * 40f;
            int phase = (i == 0) ? 0 : (i == 24 ? 2 : 1);
            b.nativeStrokeExt(phase, x - 11f, y, x, y, rgba(255, 244, 180, 255), 0, 900, 0, 0);
        }
    }

    static void sceneFilters(File outDir) throws Exception {
        final int W = 320, H = 240;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        paintFilterBase(b, W, H);
        b.nativeApplyFilter("bloom", 140, 10);
        saveActiveLayer(outDir, "04_filter_bloom", W, H);

        paintFilterBase(b, W, H);
        b.nativeApplyFilter("halftone_dot", 8, 2);
        saveActiveLayer(outDir, "05_filter_halftone", W, H);
    }

    static Bitmap makeTransformSource(int sw, int sh) {
        Bitmap src = new Bitmap(sw, sh);
        int[] px = new int[sw * sh];
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                boolean border = x < 4 || y < 4 || x >= sw - 4 || y >= sh - 4;
                boolean checker = ((x / 16) + (y / 16)) % 2 == 0;
                if (border) {
                    px[y * sw + x] = argb(255, 210, 48, 255);
                } else if (Math.hypot(x - sw * 0.5, y - sh * 0.5) < 34.0) {
                    px[y * sw + x] = argb(24, 212, 232, 220); // translucent center tests premul alpha!
                } else if (checker) {
                    int r = 40 + (x * 190) / sw;
                    int g = 60 + (y * 160) / sh;
                    px[y * sw + x] = argb(r, g, 200, 255);
                } else {
                    px[y * sw + x] = argb(245, 240, 232, 255);
                }
            }
        }
        src.setPixels(px, 0, sw, 0, 0, sw, sh);
        return src;
    }

    static void runTransformCase(
        File outDir, String name, Bitmap src,
        TransformState.Mode mode, TransformState.Interpolation interp, float[] dstPts
    ) throws Exception {
        final int W = 256, H = 256;
        Bitmap dst = new Bitmap(W, H);
        Canvas canvas = new Canvas(dst);
        TransformState ts = new TransformState(src, new RectF(0f, 0f, src.getWidth(), src.getHeight()), false, null);
        ts.setMode(mode);
        ts.setInterpolation(interp);
        System.arraycopy(dstPts, 0, ts.getDstPts(), 0, 8);
        ts.drawTransformedBitmapExact(canvas);
        int[] outPx = new int[W * H];
        dst.getPixels(outPx, 0, W, 0, 0, W, H);
        saveArgbAsRgba(outDir, name, W, H, outPx);
    }

    static void sceneTransforms(File outDir) throws Exception {
        Bitmap src = makeTransformSource(128, 128);
        float[] persp = {34f, 52f, 210f, 24f, 238f, 218f, 20f, 206f};
        runTransformCase(outDir, "06_transform_persp_bilinear", src,
            TransformState.Mode.PERSPECTIVE, TransformState.Interpolation.BILINEAR, persp);
        runTransformCase(outDir, "07_transform_persp_nearest", src,
            TransformState.Mode.PERSPECTIVE, TransformState.Interpolation.NEAREST, persp);
        float[] distort = {26f, 34f, 218f, 62f, 234f, 232f, 54f, 198f};
        runTransformCase(outDir, "08_transform_distort_bilinear", src,
            TransformState.Mode.DISTORT, TransformState.Interpolation.BILINEAR, distort);
    }

    static void sceneGuideStroke(File outDir) throws Exception {
        final int W = 256, H = 256;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        b.nativeInit(W, H);
        b.nativeSetSurface(6);
        b.nativeBrushReset();
        b.nativeDrawRect(0, 0, W, H, rgba(244, 240, 232, 255));

        Bitmap target = new Bitmap(W, H);
        Bitmap mask = new Bitmap(W, H);
        int[] maskPx = new int[W * H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double d = Math.hypot(x - 128.0, y - 128.0);
                int a = d < 92.0 ? 255 : (d < 100.0 ? (int) ((100.0 - d) / 8.0 * 255.0) : 0);
                maskPx[y * W + x] = a << 24;
            }
        }
        mask.setPixels(maskPx, 0, W, 0, 0, W, H);

        int count = 32;
        float[] pts = new float[count * 4];
        for (int i = 0; i < count; i++) {
            float u = i / (float) (count - 1);
            pts[i * 4 + 0] = 24f + u * 208f;
            pts[i * 4 + 1] = 128f + (float) Math.sin(u * Math.PI * 2.0) * 68f;
            pts[i * 4 + 2] = 300f + 700f * (float) Math.sin(u * Math.PI);
            pts[i * 4 + 3] = (i == 0) ? 0f : (i == count - 1 ? 2f : 1f);
        }
        int[] changes = {
            0, 1, 24,
            0, 3, 78,
            0, 4, 100,
            0, 2, 95,
            16, 1, 42
        };
        b.nativeGuideStroke(target, rgba(168, 44, 92, 255), 42, 6, "parametric",
            null, null, 0.1f, null, pts, changes, 0, 0, true, false, mask, false, 0);
        saveActiveLayer(outDir, "09_guide_stroke_clip", W, H);
    }

    public static void main(String[] args) throws Exception {
        File outDir = new File(args[0]);
        outDir.mkdirs();
        dumpNumericCurves(outDir);
        sceneCurvedStroke(outDir);
        sceneBristleSymmetry(outDir);
        sceneCharcoalWatercolor(outDir);
        sceneFilters(outDir);
        sceneTransforms(outDir);
        sceneGuideStroke(outDir);
        System.out.println("BeforeOracle done -> " + outDir.getAbsolutePath());
    }
}
