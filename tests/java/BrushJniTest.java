package app.esenho.nativeengine;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

// Run with the Android JNI sources built by desktop/CMakeLists.txt.
class EsenhoNativeBridge {
    static native void nativeInit(int w, int h);
    static native int nativePickColor(int x, int y, int composite);
    static native boolean nativeSelectBrush(String name);
    static native void nativeBrushSetParam(int id, int value);
    static native void nativeBrushSetProceduralOpacity(float opacity);
    static native int[] nativeBrushPreview(int color);
    static native byte[] nativeJsBrushBegin(byte[] source, byte[] params, float spacing);
    static native void nativeJsBrushSetParam(String name, int value);
    static native byte[] nativeJsBrushSegment(int phase, float x, float y, float pressure, int tx, int ty, int color, boolean erase);
    static native byte[] nativeJsBrushPreview(byte[] code, byte[] params, int[] pixels);
    static native void nativeJsBrushCancel();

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
        check(nativeJsBrushBegin(code, params, .25f));
        for (int i = 0; i < 3; ++i) check(nativeJsBrushSegment(i, 20+i*8, 25, .5f, 8, -3, 0xff00ff00, false));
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
        System.out.println("QuickJS lifecycle, maps, preview isolation, timeout and " + args.length + " procedural previews passed");
    }
}
