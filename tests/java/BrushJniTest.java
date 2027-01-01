package app.esenho.nativeengine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

// Run with the Android JNI sources built by desktop/CMakeLists.txt.
class EsenhoNativeBridge {
    static native void nativeInit(int w, int h);
    static native int nativePickColor(int x, int y, int composite);
    static native boolean nativeSelectBrush(String name);
    static native void nativeBrushSetParam(int id, int value);
    static native void nativeBrushSetSize(float size);
    static native void nativeBrushSetType(int type);
    static native void nativeBrushSetProceduralOpacity(float opacity);
    static native void nativeBrushSetProceduralSpacing(float spacing);
    static native void nativeDrawRect(int x, int y, int w, int h, int color);
    static native void nativeStrokeExt(int state, float x0, float y0, float x1, float y1, int color, int eraser, int pressure, int tiltX, int tiltY);
    static native int[] nativeBrushPreview(int color);
    static native byte[] nativeJsBrushBegin(byte[] source, byte[] params, float spacing);
    static native void nativeJsBrushSetParam(String name, int value);
    static native byte[] nativeJsBrushSegment(int phase, float x, float y, float pressure, int tx, int ty, int color, boolean erase);
    static native byte[] nativeJsBrushPreview(byte[] code, byte[] params, int[] pixels);
    static native void nativeJsBrushCancel();

    static native long nativeDisplayVersion();
    static native boolean nativeGetDirtyRect(int[] out);
    static native boolean nativeRenderDisplayBitmap(Display bitmap, long previousVersion);
    static native boolean nativeRenderToBitmap(Display bitmap);
    static native boolean nativeApplyFilter(String id, int p1, int p2);
    static native void nativeLayerSetOpacity(int layer, int opacity);
    static native void nativeLayerDrawBitmap(int layer, Display bitmap, int x, int y, int w, int h);
    static native long nativePushUndo();
    static native int nativeSetHistoryLimits(int steps, long maxBytes);
    static native boolean nativeCompactUndoToRect(long token, int left, int top, int right, int bottom);
    static native long nativeUndo();
    static native long nativeRedo();
    static native void nativeCancelStroke();
    static native void nativeSelectRect(int x, int y, int w, int h, int op);
    static native void nativeClearSelectedPixels();
    static native void nativeSelectClear();

    // Implements the desktop bitmap adapter and the engine's version check.
    static class Display {
        final int w, h;
        final ByteBuffer data;
        int writes, area;
        long version;
        Display(int w, int h) {
            this.w = w;
            this.h = h;
            data = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        }
        int getWidth() { return w; }
        int getHeight() { return h; }
        ByteBuffer getRgbaBuffer() { return data; }
        void markDirty() { markDirty(0, 0, w - 1, h - 1); }
        void markDirty(int x, int y, int right, int bottom) {
            ++writes;
            area = (right - x + 1) * (bottom - y + 1);
        }
        void refresh() {
            long current = nativeDisplayVersion();
            if (current == version) return;
            if (!nativeRenderDisplayBitmap(this, version)) throw new AssertionError("Display copy failed");
            version = current;
            assert nativeDisplayVersion() == current;
        }
        void checkFreshCopy() {
            Display fresh = new Display(w, h);
            fresh.refresh();
            assert data.equals(fresh.data) : "Stale display byte " + data.mismatch(fresh.data);
        }
    }

    static void testDisplay() {
        nativeInit(127, 95);
        nativeDrawRect(0, 0, 127, 95, 0xffffffff);
        Display full = new Display(127, 95), small = new Display(32, 24);
        full.refresh();
        small.refresh();
        for (int i = 0; i < 10; ++i) {
            full.refresh();
            small.refresh();
        }
        assert full.writes == 1 && small.writes == 1;
        long stroke = nativePushUndo();
        assert nativeUndo() == stroke && nativeRedo() == stroke;
        assert nativeDisplayVersion() == full.version;
        long token = nativePushUndo();
        nativeDrawRect(125, 93, 2, 2, 0xff123456);
        assert nativeCompactUndoToRect(token, 125, 93, 126, 94);
        small.refresh();
        assert small.area == 1;
        small.checkFreshCopy();
        nativeDrawRect(0, 0, 2, 2, 0xff123456);
        int[] dirty = new int[4];
        assert nativeGetDirtyRect(dirty) && dirty[0] == 0 && dirty[1] == 0 && dirty[2] == 1 && dirty[3] == 1;
        full.refresh();
        assert full.area == 127 * 95; // missed the previous edge edit
        full.checkFreshCopy();
        assert nativeUndo() == token;
        full.refresh();
        assert full.area == 4 && full.data.getInt(full.data.capacity() - 4) == 0xffffffff;
        assert nativeRedo() == token;
        full.refresh();
        assert full.area == 4 && full.data.getInt(full.data.capacity() - 4) == 0xff123456;
        nativePushUndo();
        Display tile = new Display(1, 1);
        tile.data.putInt(0, 0xff987654);
        nativeLayerDrawBitmap(3, tile, 12, 24, 3, 5);
        full.refresh();
        assert full.area == 15 && full.data.getInt((24 * 127 + 12) * 4) == 0xff987654;
        nativeSelectRect(12, 24, 3, 5, 0);
        nativeClearSelectedPixels();
        nativeSelectClear();
        full.refresh();
        assert full.area == 15 && full.data.getInt((24 * 127 + 12) * 4) != 0xff987654;
        nativeCancelStroke();
        full.refresh();
        assert full.data.getInt((24 * 127 + 12) * 4) == 0xffffffff;
        full.checkFreshCopy();
        nativeDrawRect(1, 1, 1, 1, 0xffabcdef);
        assert nativeApplyFilter("invert", 100, 0);
        full.refresh();
        assert full.area == 127 * 95 && full.data.getInt(full.data.capacity() - 4) == 0xffedcba9;
        System.out.println("Display cache, odd preview, import, clear, filter, regional undo/redo and cancel passed");
    }

    static void testBrushDisplay(String[] ids) {
        nativeInit(640, 560);
        Display display = new Display(640, 560), reference = new Display(640, 560);
        nativeBrushSetType(0);
        nativeBrushSetSize(90);
        nativeBrushSetProceduralSpacing(1f);
        // A large jump followed by sparse dabs leaves some procedural
        // particles painting far behind the current segment.
        int[] xs = {40, 510, 606, 510, 510};
        for (String id : ids) {
            assert nativeSelectBrush(id);
            nativeDrawRect(0, 0, 640, 560, 0xff998877);
            display.refresh();
            for (int i = 0; i < xs.length; i++) {
                int phase = i == 0 ? 0 : i == xs.length - 1 ? 2 : 1;
                int previous = xs[Math.max(0, i - 1)];
                nativeStrokeExt(phase, id.equals("parametric") ? xs[i] : previous, 235,
                    id.equals("parametric") ? previous : xs[i], 235, 0xff1133aa, 0, 1000, 0, 0);
                display.refresh();
                // Force an independent full recomposition of the same layer.
                nativeLayerSetOpacity(3, 254);
                nativeLayerSetOpacity(3, 255);
                assert nativeRenderToBitmap(reference);
                assert display.data.equals(reference.data) :
                    id + ", phase " + phase + ", stale byte " + display.data.mismatch(reference.data);
                display.refresh();
            }
        }
        System.out.println("Incremental JNI display matched full composites for " + ids.length + " brushes");
    }

    static void testHistoryLimits() {
        final int w = 32, h = 32, fullSnapshot = w * h * 4;
        int[] expected = new int[16];
        // The limit is enforced while pushing: only the latest five remain.
        assert nativeSetHistoryLimits(5, 0L) == 5;
        nativeInit(w, h);
        nativeDrawRect(0, 0, w, h, 0xff010203);
        expected[0] = nativePickColor(8, 8, 0);
        for (int i = 1; i <= 12; i++) {
            assert nativePushUndo() != 0L;
            int color = 0xff000000 | ((i * 37 & 255) << 16) | ((i * 53 & 255) << 8) | (i * 71 & 255);
            nativeDrawRect(0, 0, w, h, color);
            expected[i] = nativePickColor(8, 8, 0);
        }
        for (int i = 11; i >= 7; i--) {
            assert nativeUndo() != 0L : "undo missing at state " + i;
            assert nativePickColor(8, 8, 0) == expected[i] : "undo restored wrong state " + i;
        }
        assert nativeUndo() == 0L;
        for (int i = 8; i <= 12; i++) {
            assert nativeRedo() != 0L : "redo missing at state " + i;
            assert nativePickColor(8, 8, 0) == expected[i] : "redo restored wrong state " + i;
        }
        assert nativeRedo() == 0L;

        // Reducing the setting trims existing undo history oldest-first.
        assert nativeSetHistoryLimits(10, 0L) == 10;
        nativeInit(w, h);
        nativeDrawRect(0, 0, w, h, 0xff010203);
        expected[0] = nativePickColor(8, 8, 0);
        for (int i = 1; i <= 10; i++) {
            assert nativePushUndo() != 0L;
            int color = 0xff000000 | ((i * 37 & 255) << 16) | ((i * 53 & 255) << 8) | (i * 71 & 255);
            nativeDrawRect(0, 0, w, h, color);
            expected[i] = nativePickColor(8, 8, 0);
        }
        assert nativeSetHistoryLimits(5, 0L) == 5;
        for (int i = 9; i >= 5; i--) {
            assert nativeUndo() != 0L : "reduced undo missing at state " + i;
            assert nativePickColor(8, 8, 0) == expected[i] : "reduced undo restored wrong state " + i;
        }
        assert nativeUndo() == 0L;

        // Reducing the setting trims existing redo history farthest-first.
        assert nativeSetHistoryLimits(10, 0L) == 10;
        nativeInit(w, h);
        nativeDrawRect(0, 0, w, h, 0xff010203);
        expected[0] = nativePickColor(8, 8, 0);
        for (int i = 1; i <= 10; i++) {
            assert nativePushUndo() != 0L;
            int color = 0xff000000 | ((i * 37 & 255) << 16) | ((i * 53 & 255) << 8) | (i * 71 & 255);
            nativeDrawRect(0, 0, w, h, color);
            expected[i] = nativePickColor(8, 8, 0);
        }
        for (int i = 9; i >= 0; i--) {
            assert nativeUndo() != 0L;
            assert nativePickColor(8, 8, 0) == expected[i];
        }
        assert nativeSetHistoryLimits(5, 0L) == 5;
        for (int i = 1; i <= 5; i++) {
            assert nativeRedo() != 0L : "reduced redo missing at state " + i;
            assert nativePickColor(8, 8, 0) == expected[i] : "reduced redo restored wrong state " + i;
        }
        assert nativeRedo() == 0L;

        // Memory cap trims oldest full snapshots even below the step limit.
        assert nativeSetHistoryLimits(100, 2L * fullSnapshot) == 100;
        nativeInit(w, h);
        nativeDrawRect(0, 0, w, h, 0xff010203);
        expected[0] = nativePickColor(8, 8, 0);
        for (int i = 1; i <= 5; i++) {
            assert nativePushUndo() != 0L;
            int color = 0xff000000 | ((i * 37 & 255) << 16) | ((i * 53 & 255) << 8) | (i * 71 & 255);
            nativeDrawRect(0, 0, w, h, color);
            expected[i] = nativePickColor(8, 8, 0);
        }
        for (int i = 4; i >= 3; i--) {
            assert nativeUndo() != 0L : "capped undo missing at state " + i;
            assert nativePickColor(8, 8, 0) == expected[i] : "capped undo restored wrong state " + i;
        }
        assert nativeUndo() == 0L;

        // A single snapshot larger than the cap is still kept as the newest floor.
        assert nativeSetHistoryLimits(100, 1L) == 100;
        nativeInit(w, h);
        nativeDrawRect(0, 0, w, h, 0xff010203);
        expected[0] = nativePickColor(8, 8, 0);
        for (int i = 1; i <= 3; i++) {
            assert nativePushUndo() != 0L;
            int color = 0xff000000 | ((i * 37 & 255) << 16) | ((i * 53 & 255) << 8) | (i * 71 & 255);
            nativeDrawRect(0, 0, w, h, color);
            expected[i] = nativePickColor(8, 8, 0);
        }
        assert nativeUndo() != 0L;
        assert nativePickColor(8, 8, 0) == expected[2];
        assert nativeUndo() == 0L;

        assert nativeSetHistoryLimits(1, 0L) == 5;
        assert nativeSetHistoryLimits(1000, 0L) == 100;
        assert nativeSetHistoryLimits(24, 0L) == 24;
        System.out.println("Configurable history step/memory limits and stack trimming passed");
    }

    static void check(byte[] error) {
        if (error != null) throw new AssertionError(new String(error, StandardCharsets.UTF_8));
    }
    public static void main(String[] args) {
        System.loadLibrary("esenho_core");
        nativeInit(128, 96);
        byte[] code = """
            ({strokeBegin(s){this.i=0}, renderDab(s,x,y,r,p,a,v,col){
              s.fillCircle(x,y,2,col); s.strokeLine(x,y,x+2,y,1,col,.4);
              s.setPixel(1+this.i++,1,s.params.ink);
              if(s.getPixel(1,1)!==s.params.ink) throw Error('pixel');
              s.water(0,0,123); s.heightMap(0,0,76);
              if(s.water(0,0)!==123 || s.heightMap(0,0)!==76) throw Error('maps');
            }, strokeEnd(s){s.setPixel(2,3,0xff123456)}})
            """.getBytes(StandardCharsets.UTF_8);
        byte[] params = "{\"ink\":4294901760}".getBytes(StandardCharsets.UTF_8);
        int[] pixels = new int[200*140];
        check(nativeJsBrushPreview(code, params, pixels));
        assert pixels[201] == 0xffff0000 && pixels[602] == 0xff123456;
        assert nativePickColor(1,1,0) == 0;
        assert nativeJsBrushPreview("({renderDab(){while(true){}}})".getBytes(), params, pixels) != null;
        assert nativeJsBrushPreview("({})".getBytes(), params, pixels) != null;
        Display jsDisplay = new Display(128, 96);
        jsDisplay.refresh();
        check(nativeJsBrushBegin(code, params, .25f));
        for (int i = 0; i < 3; ++i) {
            check(nativeJsBrushSegment(i, 20+i*8, 25, .5f, 8, -3, 0xff00ff00, false));
            jsDisplay.refresh();
        }
        assert jsDisplay.data.getInt((3 * 128 + 2) * 4) == 0xff563412;
        assert nativePickColor(5,1,0) == 0xffff0000;
        assert nativePickColor(2,3,0) == 0xff123456;
        assert nativePickColor(28,25,0) == 0xff00ff00;
        check(nativeJsBrushBegin(code, params, .25f));
        nativeJsBrushCancel();
        check(nativeJsBrushBegin("({renderDab(s){s.setPixel(7,7,s.params.ink)}})".getBytes(), params, .25f));
        nativeJsBrushSetParam("ink", 0xff654321);
        nativeJsBrushSetParam(null, 10);
        check(nativeJsBrushSegment(0, 20, 25, 1, 0, 0, 0, false));
        check(nativeJsBrushSegment(2, 20, 25, 1, 0, 0, 0, false));
        assert nativePickColor(7,7,0) == 0xff654321;
        assert nativeSelectBrush("parametric");
        for (String id : args) {
            assert nativeSelectBrush(id) : id;
            int[] sample = nativeBrushPreview(0xff808080);
            assert sample != null && sample.length == 320*88 : id;
            assert Arrays.stream(sample).anyMatch(p -> (p >>> 24) != 0) : "Empty preview: " + id;
            if (id.equals("blending_stump") || id.equals("kneaded_eraser") || id.equals("liquify_warp")) {
                nativeBrushSetProceduralOpacity(0f);
                int[] ink = nativeBrushPreview(0xff808080);
                nativeBrushSetProceduralOpacity(1f);
                assert Arrays.stream(ink).anyMatch(p -> p == 0xff808080) : id;
                assert !Arrays.equals(ink, sample) : "No visible brush effect: " + id;
                assert ink[0] == 0 && sample[0] == 0 : id;
            }
        }
        assert nativePickColor(1,1,0) == 0xffff0000;
        // Verify SMUDGE and BLEND work for JS brush and every registered C brush.
        nativeInit(64, 64);
        nativeBrushSetSize(16f);
        nativeBrushSetProceduralOpacity(1f);
        nativeDrawRect(0, 0, 32, 64, 0xff0000ff); // red (ABGR) on left half
        nativeDrawRect(32, 0, 32, 64, 0xffff0000); // blue (ABGR) on right half
        byte[] jsDisc = "({renderDab(s,x,y,r,p,a,v,col){s.fillCircle(x,y,10,col)}})".getBytes(StandardCharsets.UTF_8);
        nativeBrushSetType(1); // SMUDGE
        check(nativeJsBrushBegin(jsDisc, "{}".getBytes(StandardCharsets.UTF_8), 0.1f));
        check(nativeJsBrushSegment(0, 26, 32, 1f, 0, 0, 0xff00ff00, false));
        check(nativeJsBrushSegment(1, 36, 32, 1f, 0, 0, 0xff00ff00, false));
        check(nativeJsBrushSegment(2, 36, 32, 1f, 0, 0, 0xff00ff00, false));
        int jsSmudged = nativePickColor(34, 32, 0);
        int jsSr = (jsSmudged >>> 16) & 0xff, jsSg = (jsSmudged >>> 8) & 0xff, jsSb = jsSmudged & 0xff;
        assert jsSr > 20 && jsSg == 0 : "JS smudge did not smear red cleanly: " + Integer.toHexString(jsSmudged);

        nativeInit(64, 64);
        nativeDrawRect(0, 0, 32, 64, 0xff0000ff); // red (ABGR)
        nativeDrawRect(32, 0, 32, 64, 0xffff0000); // blue (ABGR)
        nativeBrushSetType(2); // BLEND
        nativeBrushSetParam(11, 100); // wetness = 100% (no brush tint)
        check(nativeJsBrushBegin(jsDisc, "{}".getBytes(StandardCharsets.UTF_8), 0.1f));
        check(nativeJsBrushSegment(0, 32, 32, 1f, 0, 0, 0xff00ff00, false));
        check(nativeJsBrushSegment(2, 32, 32, 1f, 0, 0, 0xff00ff00, false));
        int jsBlended = nativePickColor(32, 32, 0);
        int jsBr = (jsBlended >>> 16) & 0xff, jsBg = (jsBlended >>> 8) & 0xff, jsBb = jsBlended & 0xff;
        assert jsBr > 20 && jsBb > 20 && jsBg == 0 : "JS blend did not mix red+blue cleanly: " + Integer.toHexString(jsBlended);

        for (String id : args) {
            int tw = 128, th = 256, midX = 64, midY = 96;
            nativeInit(tw, th);
            nativeBrushSetSize(16f);
            nativeBrushSetProceduralOpacity(1f);
            nativeBrushSetParam(10, 80); // smudge_strength
            nativeBrushSetParam(11, 100); // wetness
            assert nativeSelectBrush(id) : id;
            nativeDrawRect(0, 0, midX, th, 0xff0000ff); // red (ABGR)
            nativeDrawRect(midX, 0, tw - midX, th, 0xffff0000); // blue (ABGR)
            nativeBrushSetType(1); // SMUDGE
            nativeStrokeExt(0, midX - 6, midY, midX - 6, midY, 0xff00ff00, 0, 1000, 0, 0);
            if (id.equals("parametric")) {
                nativeStrokeExt(1, midX + 4, midY, midX - 6, midY, 0xff00ff00, 0, 1000, 0, 0);
            } else {
                nativeStrokeExt(1, midX - 6, midY, midX + 4, midY, 0xff00ff00, 0, 1000, 0, 0);
            }
            nativeStrokeExt(2, midX + 4, midY, midX + 4, midY, 0xff00ff00, 0, 1000, 0, 0);
            boolean smudged = false;
            for (int y = 0; y < th && !smudged; y++) {
                for (int x = midX; x < tw; x++) {
                    int p = nativePickColor(x, y, 0);
                    int pr = (p >>> 16) & 0xff, pg = (p >>> 8) & 0xff;
                    if (pr > 0 && pg == 0) { smudged = true; break; }
                }
            }
            assert smudged : "SMUDGE failed on brush: " + id;

            nativeInit(tw, th);
            nativeBrushSetSize(16f);
            nativeBrushSetProceduralOpacity(1f);
            nativeBrushSetParam(11, 100); // wetness
            assert nativeSelectBrush(id) : id;
            nativeDrawRect(0, 0, midX, th, 0xff0000ff); // red (ABGR)
            nativeDrawRect(midX, 0, tw - midX, th, 0xffff0000); // blue (ABGR)
            nativeBrushSetType(2); // BLEND
            nativeStrokeExt(0, midX, midY, midX, midY, 0xff00ff00, 0, 1000, 0, 0);
            if (id.equals("parametric")) {
                nativeStrokeExt(1, midX + 4, midY, midX, midY, 0xff00ff00, 0, 1000, 0, 0);
            } else {
                nativeStrokeExt(1, midX, midY, midX + 4, midY, 0xff00ff00, 0, 1000, 0, 0);
            }
            nativeStrokeExt(2, midX + 4, midY, midX + 4, midY, 0xff00ff00, 0, 1000, 0, 0);
            boolean blended = false;
            for (int y = 0; y < th && !blended; y++) {
                for (int x = midX - 4; x <= midX + 6; x++) {
                    int p = nativePickColor(x, y, 0);
                    int pr = (p >>> 16) & 0xff, pg = (p >>> 8) & 0xff, pb = p & 0xff;
                    if (pr > 0 && pb > 0 && pg == 0) { blended = true; break; }
                }
            }
            assert blended : "BLEND failed on brush: " + id;
        }
        System.out.println("QuickJS lifecycle, maps, preview isolation, timeout, " + args.length + " procedural previews, and SMUDGE/BLEND across all brushes passed");
        testHistoryLimits();
        testDisplay();
        testBrushDisplay(args);
    }
}
