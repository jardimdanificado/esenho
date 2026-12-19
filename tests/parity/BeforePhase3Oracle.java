package app.esenho.parity;

import app.esenho.desktop.graphics.Bitmap;
import app.esenho.desktop.graphics.Matrix;
import app.esenho.nativeengine.BrushPresetModel;
import app.esenho.nativeengine.EsenhoNativeBridge;
import app.esenho.nativeengine.EsenhoProjectIO;
import app.esenho.nativeengine.SelectionOp;
import app.esenho.nativeengine.TransformState;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/**
 * Phase 3 "BEFORE" oracle:
 *  1. Real Kotlin BrushPresetModel.fromJson -> nativeStrokeExt
 *  2. Real Kotlin EsenhoProjectIO.write -> from_java.esenho (read by C!)
 *  3. Reads bin/parity3/from_c_api_v2.esenho (written by pure C!) via Java ZipInputStream + ImageIO
 *  4. Real nativeDrawAffineShape + nativeSelectEllipse + nativeSelectInvert + nativeLayerAdjustHsv
 */
public final class BeforePhase3Oracle {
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

    static void saveActive(File outDir, String name, int w, int h) throws Exception {
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        Bitmap bmp = new Bitmap(w, h);
        b.nativeLayerGetBitmap(b.nativeLayerGetActive(), bmp);
        ByteBuffer buf = bmp.getRgbaBuffer().duplicate();
        buf.rewind();
        byte[] bytes = new byte[w * h * 4];
        buf.get(bytes);
        saveRgba(outDir, name, w, h, bytes);
    }

    static void saveComposite(File outDir, String name, int w, int h) throws Exception {
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        Bitmap bmp = new Bitmap(w, h);
        b.nativeRenderToBitmap(bmp);
        ByteBuffer buf = bmp.getRgbaBuffer().duplicate();
        buf.rewind();
        byte[] bytes = new byte[w * h * 4];
        buf.get(bytes);
        saveRgba(outDir, name, w, h, bytes);
    }

    static void scenePresetJson(File outDir) throws Exception {
        String json = "{"
            + "\"id\":\"parity_preset\",\"name\":\"Parity Ink\",\"engine\":\"parametric\","
            + "\"size\":28,\"opacity\":90,\"hardness\":72,\"flow\":85,\"spacing\":6,"
            + "\"roundness\":65,\"angle\":30,\"shape\":\"circle\",\"texture\":\"none\","
            + "\"pressure_min\":10,\"pressure_max\":95,\"pressure_curve\":\"s-curve\","
            + "\"color\":\"#ff1c3b7a\""
            + "}";
        BrushPresetModel m = BrushPresetModel.Companion.fromJson(new JSONObject(json));

        final int W = 320, H = 200;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        b.nativeInit(W, H);
        b.nativeSetSurface(0);
        b.nativeSetStrokeReplay(true);
        b.nativeBrushReset();
        b.nativeBrushSetSymmetry(0);
        b.nativeDrawRect(0, 0, W, H, rgba(248, 245, 238, 255));
        b.nativeSelectBrush("classic");
        b.nativeBrushSetSize(m.getSize());
        b.nativeBrushSetParam(2, m.getOpacity());
        b.nativeBrushSetParam(3, m.getHardness());
        b.nativeBrushSetParam(4, m.getFlow());
        b.nativeBrushSetParam(5, m.getSpacing());
        b.nativeBrushSetParam(7, m.getRoundness());
        b.nativeBrushSetParam(6, m.getAngle());
        b.nativeSelectShape(m.getShape());
        b.nativeBrushSetPressureMap(10, 95, 3, 1f);

        int col = rgba(0x1c, 0x3b, 0x7a, 0xff);
        float px = 24f, py = 100f;
        for (int i = 0; i <= 50; i++) {
            float u = i / 50f;
            float x = 24f + u * 272f;
            float y = 100f + (float) Math.sin(u * Math.PI * 2.5) * 60f;
            int p = 150 + Math.round(800f * (float) Math.sin(u * Math.PI));
            int phase = (i == 0) ? 0 : (i == 50 ? 2 : 1);
            b.nativeStrokeExt(phase, px, py, x, y, col, 0, p, 0, 0);
            px = x; py = y;
        }
        saveActive(outDir, "p1_preset_json_stroke", W, H);
    }

    static void sceneAffineShapeHsvSelection(File outDir) throws Exception {
        final int W = 320, H = 220;
        EsenhoNativeBridge b = EsenhoNativeBridge.INSTANCE;
        b.nativeInit(W, H);
        b.nativeSetSurface(0);
        b.nativeBrushReset();
        b.nativeBrushSetSymmetry(0);
        b.nativeDrawRect(0, 0, W, H, rgba(24, 30, 48, 255));

        Matrix mat = new Matrix();
        mat.postRotate(22f, 0f, 0f);
        mat.postTranslate(120f, 105f);
        float[] v = new float[9];
        mat.getValues(v);
        float[] aff = {v[0], v[3], v[1], v[4], v[2], v[5]};
        b.nativeDrawAffineShape(-72f, -44f, 72f, 44f, aff, false, false, rgba(46, 210, 224, 255));

        Matrix mat2 = new Matrix();
        mat2.postRotate(-18f, 0f, 0f);
        mat2.postTranslate(220f, 128f);
        mat2.getValues(v);
        float[] aff2 = {v[0], v[3], v[1], v[4], v[2], v[5]};
        b.nativeDrawAffineShape(-66f, -40f, 66f, 40f, aff2, true, false, rgba(235, 72, 120, 255));

        b.nativeSelectEllipse(70, 35, 180, 150, 0);
        b.nativeSelectInvert();
        b.nativeClearSelectedPixels();
        b.nativeSelectClear();
        b.nativeLayerAdjustHsv(b.nativeLayerGetActive(), 35, 12, 8);
        saveActive(outDir, "p2_affine_select_hsv", W, H);
    }

    static void sceneProjectJavaToC(File rootDir, File outDir) throws Exception {
        final int W = 256, H = 192;
        Bitmap l0 = new Bitmap(W, H);
        Bitmap l1 = new Bitmap(W, H);
        int[] p0 = new int[W * H];
        int[] p1 = new int[W * H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                p0[y * W + x] = (0xff << 24) | ((20 + x * 180 / W) << 16) | ((40 + y * 140 / H) << 8) | 120;
                double d = Math.hypot(x - 128.0, y - 96.0);
                p1[y * W + x] = d < 64.0 ? ((0xff << 24) | (245 << 16) | (180 << 8) | 48) : 0;
            }
        }
        l0.setPixels(p0, 0, W, 0, 0, W, H);
        l1.setPixels(p1, 0, W, 0, 0, W, H);

        List<EsenhoProjectIO.LayerSnapshot> layers = List.of(
            new EsenhoProjectIO.LayerSnapshot("Fundo", l0, 255, true, 0, false, false),
            new EsenhoProjectIO.LayerSnapshot("Sol", l1, 180, true, 1, true, false)
        );
        EsenhoProjectIO.Snapshot snap = new EsenhoProjectIO.Snapshot(
            W, H, 1, layers,
            Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
            false, Collections.emptyList(),
            12, 0, 0, true, false, 1, 1, 0.35f, 0xff00ff00, 0xffff0000,
            SelectionOp.REPLACE, 32, true,
            TransformState.Mode.SCALE, TransformState.Interpolation.NEAREST, true,
            Collections.emptyList(), null, Collections.emptyList(), null
        );
        File proj = new File(rootDir, "from_java.esenho");
        try (FileOutputStream fos = new FileOutputStream(proj)) {
            EsenhoProjectIO.INSTANCE.write(snap, fos);
        }
        // Dump straight RGBA of both layers for byte-exact check against C loader
        byte[] b0 = new byte[W * H * 4];
        byte[] b1 = new byte[W * H * 4];
        for (int i = 0; i < W * H; i++) {
            int q0 = p0[i], q1 = p1[i];
            b0[i*4]=(byte)((q0>>>16)&255); b0[i*4+1]=(byte)((q0>>>8)&255); b0[i*4+2]=(byte)(q0&255); b0[i*4+3]=(byte)((q0>>>24)&255);
            b1[i*4]=(byte)((q1>>>16)&255); b1[i*4+1]=(byte)((q1>>>8)&255); b1[i*4+2]=(byte)(q1&255); b1[i*4+3]=(byte)((q1>>>24)&255);
        }
        saveRgba(outDir, "p3_java_to_c_layer0", W, H, b0);
        saveRgba(outDir, "p3_java_to_c_layer1", W, H, b1);
    }

    static void verifyCProjectReadableByJava(File rootDir) throws Exception {
        File cProj = new File(rootDir, "from_c_api_v2.esenho");
        int pngCount = 0;
        JSONObject meta = null;
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(cProj))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                byte[] data = zip.readAllBytes();
                if (e.getName().equals("project.json")) {
                    meta = new JSONObject(new String(data, StandardCharsets.UTF_8));
                } else if (e.getName().startsWith("layers/") && e.getName().endsWith(".png")) {
                    BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
                    if (img == null || img.getWidth() != 420 || img.getHeight() != 300) {
                        throw new AssertionError("Invalid PNG in C .esenho: " + e.getName());
                    }
                    pngCount++;
                }
                zip.closeEntry();
            }
        }
        if (meta == null || meta.getInt("format") != 9 || meta.getInt("width") != 420 || meta.getInt("height") != 300) {
            throw new AssertionError("Invalid project.json in C .esenho: " + meta);
        }
        if (pngCount != meta.getJSONArray("layers").length()) {
            throw new AssertionError("Layer count mismatch in C .esenho: " + pngCount);
        }
        System.out.println("C->JAVA .esenho VALID: format=9 size=420x300 layers=" + pngCount);
    }

    public static void main(String[] args) throws Exception {
        File rootDir = new File(args[0]);
        File outDir = new File(rootDir, "before");
        outDir.mkdirs();
        scenePresetJson(outDir);
        sceneAffineShapeHsvSelection(outDir);
        sceneProjectJavaToC(rootDir, outDir);
        verifyCProjectReadableByJava(rootDir);
        System.out.println("BeforePhase3Oracle done -> " + outDir.getAbsolutePath());
    }
}
