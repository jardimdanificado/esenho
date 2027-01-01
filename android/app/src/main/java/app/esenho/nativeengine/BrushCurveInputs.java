package app.esenho.nativeengine;

/** Input events determine velocity; render subdivisions only determine distance. */
public final class BrushCurveInputs {
    private float x, y, dabX, dabY, pressure, tilt, direction, speed, distance;
    private float canvasWidth = 1f, canvasHeight = 1f;
    private float colorR = 0f, colorG = 0f, colorB = 0f, colorA = 1f;
    private float strokeProgress = 0f, strokeIndex = 0f, strokeLength = 0f, strokeCurvature = 0f;
    private float strokeBoundsX = 0f, strokeBoundsY = 0f;
    private boolean hasStroke = false;
    private double startedAt, lastAt, elapsed;
    private int strokeSeed;
    private boolean hasDab;

    public void setCanvasAndColor(float width, float height, int argb) {
        this.canvasWidth = Math.max(1f, width);
        this.canvasHeight = Math.max(1f, height);
        this.colorA = ((argb >>> 24) & 0xFF) / 255f;
        this.colorR = ((argb >>> 16) & 0xFF) / 255f;
        this.colorG = ((argb >>> 8) & 0xFF) / 255f;
        this.colorB = (argb & 0xFF) / 255f;
    }

    public void setStrokeMetrics(
        float progress,
        float lineIndexNorm,
        float totalLength,
        float curvature,
        float boundsX,
        float boundsY
    ) {
        this.hasStroke = true;
        this.strokeProgress = clamp(progress);
        this.strokeIndex = clamp(lineIndexNorm);
        this.strokeLength = Math.max(0f, totalLength);
        this.strokeCurvature = clamp(curvature);
        this.strokeBoundsX = clamp(boundsX);
        this.strokeBoundsY = clamp(boundsY);
    }

    public void clearStrokeMetrics() {
        this.hasStroke = false;
        this.strokeProgress = 0f;
        this.strokeIndex = 0f;
        this.strokeLength = 0f;
        this.strokeCurvature = 0f;
        this.strokeBoundsX = 0f;
        this.strokeBoundsY = 0f;
    }

    public void begin(float x, float y, float pressure, float tiltX, float tiltY, double seconds) {
        this.x=x; this.y=y; this.startedAt=seconds; this.lastAt=seconds;
        speed=distance=direction=0; elapsed=0; hasDab=false;
        strokeSeed = hash(strokeSeed + 0x9e3779b9);
        this.pressure=clamp(pressure);
        tilt=clamp((float)Math.hypot(tiltX, tiltY)/90f);
    }
    public void event(float x, float y, float pressure, float tiltX, float tiltY, double seconds) {
        float dx=x-this.x, dy=y-this.y;
        float d=(float)Math.hypot(dx,dy);
        double dt=Math.max(.001, seconds-lastAt);
        float velocity=Math.min(20000, d/(float)dt);
        speed += (velocity-speed)*(float)(1-Math.exp(-dt/.045));
        if (d > .01f) direction=(float)((Math.atan2(dy,dx)/(2*Math.PI)+1)%1);
        this.x=x; this.y=y; this.lastAt=seconds;
        elapsed=Math.max(0, seconds-startedAt);
        this.pressure=clamp(pressure);
        tilt=clamp((float)Math.hypot(tiltX,tiltY)/90f);
    }
    public void dab(float x, float y) {
        if (hasDab) distance += (float)Math.hypot(x-dabX,y-dabY);
        dabX=x; dabY=y; hasDab=true;
    }
    public float value(String input, float scale, boolean repeat, int salt) {
        scale=Math.max(.001f, scale);
        switch (input) {
            case "speed": return clamp(speed/scale);
            case "distance": return phase(distance/scale,repeat);
            case "time": return phase((float)elapsed/scale,repeat);
            case "tilt": return tilt;
            case "direction": return direction;
            case "pos_x": return phase(dabX / canvasWidth, repeat);
            case "pos_y": return phase(dabY / canvasHeight, repeat);
            case "radial_center": {
                float nx = (dabX - canvasWidth * 0.5f) / (canvasWidth * 0.5f);
                float ny = (dabY - canvasHeight * 0.5f) / (canvasHeight * 0.5f);
                return clamp((float)(Math.hypot(nx, ny) / Math.sqrt(2.0)));
            }
            case "color_r": return colorR;
            case "color_g": return colorG;
            case "color_b": return colorB;
            case "color_a": return colorA;
            case "color_luma": return clamp(0.2126f * colorR + 0.7152f * colorG + 0.0722f * colorB);
            case "stroke_progress": return hasStroke ? strokeProgress : phase(distance / scale, repeat);
            case "stroke_index": return hasStroke ? strokeIndex : 0f;
            case "stroke_length": return hasStroke ? clamp(strokeLength / scale) : clamp(distance / scale);
            case "stroke_curvature": return hasStroke ? strokeCurvature : 0f;
            case "stroke_bounds_x": return hasStroke ? strokeBoundsX : phase(dabX / canvasWidth, repeat);
            case "stroke_bounds_y": return hasStroke ? strokeBoundsY : phase(dabY / canvasHeight, repeat);
            case "noise": {
                float p=distance/scale;
                int i=(int)Math.floor(p);
                float t=p-i; t=t*t*(3-2*t);
                float a=random(i,strokeSeed^salt), b=random(i+1,strokeSeed^salt);
                return a+(b-a)*t;
            }
            default: return pressure;
        }
    }
    private static float phase(float value, boolean repeat) { return repeat ? value-(float)Math.floor(value) : clamp(value); }
    private static float clamp(float v) { return Float.isFinite(v) ? Math.max(0,Math.min(1,v)) : 0; }
    private static int hash(int v) { v^=v>>>16; v*=0x7feb352d; v^=v>>>15; v*=0x846ca68b; return v^(v>>>16); }
    private static float random(int index,int seed) { return (hash(index^seed)&65535)/65535f; }
}
