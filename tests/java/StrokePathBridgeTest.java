package app.esenho.nativeengine;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Real JVM/JNI coverage for stroke metadata, sample arrays and native history. */
class EsenhoNativeBridge {
    static native void nativeInit(int w, int h);
    static native boolean nativeSelectBrush(String id);
    static native void nativeBrushReset();
    static native void nativeBrushSetSize(float size);
    static native void nativeStrokeRecordingIdentity(String id);
    static native void nativeStrokeExt(int phase, float x, float y, float px, float py,
        int color, int eraser, int pressure, int tx, int ty);
    static native String nativeStrokeObjectsList(int layer);
    static native void nativeStrokeObjectsEnable(boolean enabled);
    static native float[] nativeStrokeObjectSamples(int index);
    static native int nativeStrokePathAdd(int layer, float[] path, int replaceIndex, float[] times, int color);
    static native boolean nativeStrokePathSet(int index, float[] path);
    static native String nativeStrokeLegacyData(int index);
    static native String nativeStrokeObjectMetadata(int index);
    static native String nativeStrokeObjectAppearance(int index);
    static native boolean nativeStrokeObjectMetadataSet(int index, String id, String json);
    static native boolean nativeStrokeObjectVisibleSet(int index, boolean visible);
    static native boolean nativeStrokeRegionSet(int index, float[] points, int[] ends,
        boolean evenOdd, int operation, int color, String filterId, int p1, int p2);
    static native boolean nativeStrokePaintSet(int index, float[] points, int[] changes,
        int color, int seed, int surface, boolean eraser);
    static native int nativeStrokeObjectModify(int index, int action, float a, float b, int color);
    static native byte[] nativeStrokeObjectsExport(int layer);
    static native boolean nativeStrokeObjectsImport(int layer, byte[] data);
    static native void nativeStrokeMigrationDefaults(int color);
    static native long nativePushUndo();
    static native long nativeUndo();
    static native long nativeRedo();
    static native boolean nativeLayerGetBitmap(int layer, StrokePathBridgeTest.Bitmap bitmap);
}

public final class StrokePathBridgeTest {
    public static final class Bitmap {
        private final ByteBuffer pixels = ByteBuffer.allocateDirect(128 * 96 * 4);
        public int getWidth() { return 128; }
        public int getHeight() { return 96; }
        public ByteBuffer getRgbaBuffer() { return pixels; }
        public void markDirty() {}
        public void markDirty(int x, int y, int right, int bottom) {}
    }
    private static byte[] pixels() {
        Bitmap bitmap = new Bitmap();
        assert EsenhoNativeBridge.nativeLayerGetBitmap(3, bitmap);
        byte[] out = new byte[128 * 96 * 4];
        bitmap.pixels.get(out);
        return out;
    }
    private static long numberField(String json, String key) {
        String prefix = "\"" + key + "\":";
        int start = json.indexOf(prefix) + prefix.length(), end = start;
        while (end < json.length() && (json.charAt(end) == '-' || Character.isDigit(json.charAt(end)))) end++;
        assert start >= prefix.length() && end > start;
        return Long.parseLong(json.substring(start, end));
    }
    private static int[] appearanceParams(String json) {
        String prefix="\"params\":[";
        int start=json.indexOf(prefix)+prefix.length(),end=json.indexOf(']',start);
        return Arrays.stream(json.substring(start,end).split(",")).mapToInt(Integer::parseInt).toArray();
    }
    private static void richObjects() {
        EsenhoNativeBridge.nativeInit(128, 96);
        EsenhoNativeBridge.nativeBrushReset();
        assert EsenhoNativeBridge.nativeSelectBrush("parametric");
        byte[] blank = pixels();
        assert EsenhoNativeBridge.nativeStrokePathAdd(3,
            new float[]{10,10,1,1,80,10,1,1,80,80,1,1,10,80,1,1,10,10,1,1}, -1, null, 0xff123456) == 0;
        byte[] sourceStroke = pixels();
        assert !Arrays.equals(blank, sourceStroke);
        String json = "{\"id\":\"rich-object\",\"name\":\"Traço 雨 🌈\",\"closed\":true,\"folderId\":\"group-1\",\"widthProfile\":[[0,0.2],[1,1]],\"appearance\":{\"color\":123},\"shape\":{\"type\":\"RECT\",\"width\":70}}";
        assert EsenhoNativeBridge.nativeStrokeObjectMetadataSet(0, "rich-object", json);
        assert json.equals(EsenhoNativeBridge.nativeStrokeObjectMetadata(0));
        float[] xy = {10,10,80,10,80,80,10,80,30,30,50,30,50,50,30,50};
        assert EsenhoNativeBridge.nativePushUndo() != 0;
        assert EsenhoNativeBridge.nativeStrokeRegionSet(0, xy, new int[]{4,8}, true, 2, 0xff112233, null, 0, 0);
        byte[] filled = pixels();
        assert !Arrays.equals(blank, filled);
        assert filled[(15*128+15)*4] == 0x33 && filled[(35*128+35)*4+3] == 0;
        byte[] portable = EsenhoNativeBridge.nativeStrokeObjectsExport(3);
        assert portable[4] == 4;
        assert EsenhoNativeBridge.nativeStrokeObjectsImport(3, portable);
        assert Arrays.equals(portable, EsenhoNativeBridge.nativeStrokeObjectsExport(3));
        assert json.equals(EsenhoNativeBridge.nativeStrokeObjectMetadata(0));
        assert EsenhoNativeBridge.nativeUndo() != 0 && Arrays.equals(sourceStroke, pixels());
        assert EsenhoNativeBridge.nativeRedo() != 0 && Arrays.equals(filled, pixels());
        assert EsenhoNativeBridge.nativeStrokeObjectVisibleSet(0, false) && Arrays.equals(blank, pixels());
        assert EsenhoNativeBridge.nativeStrokeObjectsList(3).contains("\"visible\":false");
        assert EsenhoNativeBridge.nativeStrokeObjectVisibleSet(0, true) && Arrays.equals(filled, pixels());
        assert !EsenhoNativeBridge.nativeStrokeRegionSet(0, xy, new int[]{4,9}, true, 2, 0xff112233, null, 0, 0);
        assert !EsenhoNativeBridge.nativeStrokeRegionSet(0, xy, new int[]{4,8}, true, 3, 0, "missing-filter", 1, 0);
        assert Arrays.equals(portable, EsenhoNativeBridge.nativeStrokeObjectsExport(3));
        assert EsenhoNativeBridge.nativeStrokePathAdd(3,
            new float[]{20,20,1,1,60,60,1,1}, -1, null, 0xff123456) == 1;
        assert EsenhoNativeBridge.nativeStrokeObjectMetadataSet(1,"lens-object","{\"id\":\"lens-object\"}");
        assert EsenhoNativeBridge.nativeStrokeRegionSet(1,new float[]{20,20,60,20,60,60,20,60},
            new int[]{4},false,3,0,"invert",100,0);
        byte[] lensed = pixels();
        assert (lensed[(25*128+25)*4]&255) == 255-0x33;
        assert Arrays.equals(Arrays.copyOfRange(lensed,(15*128+15)*4,(15*128+15)*4+4),
            Arrays.copyOfRange(filled,(15*128+15)*4,(15*128+15)*4+4));
        byte[] lens = EsenhoNativeBridge.nativeStrokeObjectsExport(3);
        assert EsenhoNativeBridge.nativeStrokeObjectsImport(3,lens);
        assert EsenhoNativeBridge.nativeStrokeObjectModify(0,0,0,0,0)==0 && Arrays.equals(lensed,pixels());
        assert EsenhoNativeBridge.nativeStrokePaintSet(0,
            new float[]{10,20,600,0,60,25,800,1,60,25,800,2,20,60,700,0,100,65,500,1,100,65,500,2},
            new int[]{0,1,8,0,2,100,1,1,18,3,1,5,3,2,50},0xff123456,1234,0,false);
        byte[] painted=pixels();
        assert !Arrays.equals(lensed,painted) && json.equals(EsenhoNativeBridge.nativeStrokeObjectMetadata(0));
        portable=EsenhoNativeBridge.nativeStrokeObjectsExport(3);
        assert EsenhoNativeBridge.nativeStrokeObjectsImport(3,portable);
        assert EsenhoNativeBridge.nativeStrokeObjectModify(0,0,0,0,0)==0 && Arrays.equals(painted,pixels());
        assert Arrays.equals(portable,EsenhoNativeBridge.nativeStrokeObjectsExport(3));
        assert !EsenhoNativeBridge.nativeStrokePaintSet(0,new float[]{1,2,700,1,3,4,700,2},
            new int[0],0xff000000,1,0,false);
        assert Arrays.equals(portable,EsenhoNativeBridge.nativeStrokeObjectsExport(3));
        assert EsenhoNativeBridge.nativePushUndo()!=0;
        assert EsenhoNativeBridge.nativeStrokeObjectVisibleSet(0,false);
        byte[] hidden=pixels();
        EsenhoNativeBridge.nativeStrokeObjectsEnable(false);
        assert json.equals(EsenhoNativeBridge.nativeStrokeObjectMetadata(0));
        assert EsenhoNativeBridge.nativeUndo()!=0 && Arrays.equals(painted,pixels());
        assert json.equals(EsenhoNativeBridge.nativeStrokeObjectMetadata(0));
        assert EsenhoNativeBridge.nativeRedo()!=0 && Arrays.equals(hidden,pixels());
        EsenhoNativeBridge.nativeStrokeObjectsEnable(true);
        assert EsenhoNativeBridge.nativeStrokeObjectVisibleSet(0,true) && Arrays.equals(painted,pixels());
        assert Arrays.equals(portable,EsenhoNativeBridge.nativeStrokeObjectsExport(3));
        System.out.println("JVM/JNI rich metadata Unicode, compound fill/lens, polygon arrays, visibility, prepared appearance, recording-OFF history and v4 persistence passed");
    }
    public static void main(String[] args) {
        System.loadLibrary("esenho_core");
        EsenhoNativeBridge.nativeInit(128, 96);
        EsenhoNativeBridge.nativeBrushReset();
        assert EsenhoNativeBridge.nativeSelectBrush("parametric");
        EsenhoNativeBridge.nativeBrushSetSize(12);
        EsenhoNativeBridge.nativeStrokeRecordingIdentity("preset:source");
        byte[] blank = pixels();
        EsenhoNativeBridge.nativeStrokeExt(0, 10, 30, 10, 30, 0xff123456, 0, 600, 0, 0);
        EsenhoNativeBridge.nativeStrokeExt(1, 60, 40, 10, 30, 0xff123456, 0, 800, 0, 0);
        EsenhoNativeBridge.nativeStrokeExt(2, 110, 45, 60, 40, 0xff123456, 0, 700, 0, 0);
        byte[] sourceInk = pixels();
        assert !Arrays.equals(blank, sourceInk);
        assert EsenhoNativeBridge.nativeStrokeObjectAppearance(-1) == null;
        assert EsenhoNativeBridge.nativeStrokeObjectAppearance(99) == null;
        byte[] beforeAppearance=EsenhoNativeBridge.nativeStrokeObjectsExport(3);
        String sourceAppearance=EsenhoNativeBridge.nativeStrokeObjectAppearance(0);
        assert sourceAppearance.contains("\"brush\":\"parametric\"") && sourceAppearance.contains("\"assets\":[\"circle\"");
        assert numberField(sourceAppearance,"color") == (int)0xff123456;
        assert numberField(sourceAppearance,"seed") > 0 && numberField(sourceAppearance,"surface") == 0;
        int[] originalParams=appearanceParams(sourceAppearance);
        assert originalParams.length==78 && originalParams[1]==12 && originalParams[2]==100;
        EsenhoNativeBridge.nativeBrushSetSize(97);
        assert sourceAppearance.equals(EsenhoNativeBridge.nativeStrokeObjectAppearance(0));
        assert Arrays.equals(beforeAppearance,EsenhoNativeBridge.nativeStrokeObjectsExport(3));
        float[] samples = EsenhoNativeBridge.nativeStrokeObjectSamples(0);
        assert samples.length == 12 && samples[0] == 10 && samples[4] == 60 && samples[8] == 110;
        // Simulate a real v3 retired flag and a cache that contains no ink.
        byte[] oldGeometry = beforeAppearance.clone();
        oldGeometry[28 + 128 * 96 * 8] = 1;
        assert EsenhoNativeBridge.nativeStrokeObjectVisibleSet(0, false);
        assert Arrays.equals(blank, pixels());
        EsenhoNativeBridge.nativeStrokeMigrationDefaults(0xffabcdef);
        assert EsenhoNativeBridge.nativeStrokeObjectsImport(3, oldGeometry);
        assert Arrays.equals(sourceInk, pixels()); // Stored color wins over fallback.
        assert EsenhoNativeBridge.nativeStrokeObjectsExport(3)[28 + 128 * 96 * 8] == 0;
        assert sourceAppearance.equals(EsenhoNativeBridge.nativeStrokeObjectAppearance(0));
        // Visibility keeps a normal painted stroke editable and replayable.
        assert EsenhoNativeBridge.nativePushUndo() != 0;
        assert EsenhoNativeBridge.nativeStrokeObjectVisibleSet(0, false);
        assert Arrays.equals(blank, pixels());
        assert EsenhoNativeBridge.nativeStrokeObjectsList(3).contains("\"visible\":false");
        assert !EsenhoNativeBridge.nativeStrokeObjectsList(3).contains("inkless");
        assert !EsenhoNativeBridge.nativeStrokeObjectsList(3).contains("guideId");
        assert Arrays.equals(samples, EsenhoNativeBridge.nativeStrokeObjectSamples(0));
        assert EsenhoNativeBridge.nativeStrokeLegacyData(0) == null;
        byte[] hidden = EsenhoNativeBridge.nativeStrokeObjectsExport(3);
        assert hidden[4] == 4 && EsenhoNativeBridge.nativeStrokeObjectsImport(3, hidden);
        assert EsenhoNativeBridge.nativeUndo() != 0 && Arrays.equals(sourceInk, pixels());
        assert EsenhoNativeBridge.nativeRedo() != 0 && Arrays.equals(blank, pixels());
        assert EsenhoNativeBridge.nativeStrokeObjectVisibleSet(0, true);
        assert Arrays.equals(sourceInk, pixels());
        // Editing samples repaints immediately, preserving stored appearance.
        assert EsenhoNativeBridge.nativePushUndo() != 0;
        assert EsenhoNativeBridge.nativeStrokeObjectModify(0, 7, 5, -3, 1) == 0;
        assert EsenhoNativeBridge.nativeStrokeObjectSamples(0)[4] == 65;
        assert !Arrays.equals(sourceInk, pixels());
        assert sourceAppearance.equals(EsenhoNativeBridge.nativeStrokeObjectAppearance(0));
        assert EsenhoNativeBridge.nativeUndo() != 0 && Arrays.equals(sourceInk, pixels());
        assert Arrays.equals(samples, EsenhoNativeBridge.nativeStrokeObjectSamples(0));
        EsenhoNativeBridge.nativeStrokeRecordingIdentity("preset:current");
        EsenhoNativeBridge.nativeBrushSetSize(9);
        assert EsenhoNativeBridge.nativePushUndo() != 0;
        assert EsenhoNativeBridge.nativeStrokePathAdd(3,
            new float[]{10, 20, .5f, 1, 50, 35, .8f, .6f, 100, 50, .7f, 1},
            0, null, 0xffaabbcc) == 0;
        assert EsenhoNativeBridge.nativeStrokeLegacyData(0) == null;
        assert EsenhoNativeBridge.nativeStrokeObjectsList(3).contains("\"id\":\"preset:current\"");
        byte[] replaced = pixels();
        assert !Arrays.equals(blank, replaced) && !Arrays.equals(sourceInk, replaced);
        byte[] ink = EsenhoNativeBridge.nativeStrokeObjectsExport(3);
        assert ink[4] == 3;
        assert EsenhoNativeBridge.nativeUndo() != 0 && Arrays.equals(sourceInk, pixels());
        assert EsenhoNativeBridge.nativeRedo() != 0 && Arrays.equals(replaced, pixels());
        assert EsenhoNativeBridge.nativePushUndo() != 0;
        assert EsenhoNativeBridge.nativeStrokeObjectModify(0, 7, 5, -3, 1) == 0;
        samples = EsenhoNativeBridge.nativeStrokeObjectSamples(0);
        assert samples[4] == 55 && samples[5] == 32 && samples[7] == 8;
        byte[] moved = pixels();
        assert !Arrays.equals(replaced, moved);
        assert EsenhoNativeBridge.nativeUndo() != 0 && Arrays.equals(replaced, pixels());
        assert EsenhoNativeBridge.nativeRedo() != 0 && Arrays.equals(moved, pixels());
        assert EsenhoNativeBridge.nativeStrokeObjectsImport(3, ink);
        assert EsenhoNativeBridge.nativeStrokeObjectModify(0, 0, 0, 0, 0) == 0;
        assert Arrays.equals(replaced, pixels());
        assert EsenhoNativeBridge.nativeStrokePathAdd(3,
            new float[]{5, 10, .3f, 1, 65, 25, .9f, 1}, -1, new float[]{0, 137.5f}, 0xff00ffff) == 1;
        assert EsenhoNativeBridge.nativeStrokeObjectSamples(1)[7] == 137.5f;
        assert !Arrays.equals(replaced, pixels());
        byte[] timed = EsenhoNativeBridge.nativeStrokeObjectsExport(3);
        assert EsenhoNativeBridge.nativeStrokeObjectsImport(3, timed);
        assert EsenhoNativeBridge.nativeStrokeObjectSamples(1)[7] == 137.5f;
        assert EsenhoNativeBridge.nativeStrokePathAdd(3,
            new float[]{5, 10, .3f, 1, 65, 25, .9f, 1}, -1, new float[]{10, 0}, 0xff00ffff) == -1;
        assert Arrays.equals(timed, EsenhoNativeBridge.nativeStrokeObjectsExport(3));
        System.out.println("JVM/JNI direct painted strokes, visibility, sample persistence, node arrays and one-step history passed");
        richObjects();
    }
}
