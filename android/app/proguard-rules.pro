# Preserve JNI entry points and reflected host callbacks.
-keepclasseswithmembernames class * {
    native <methods>;
}

-keep class app.esenho.nativeengine.EsenhoNativeBridge {
    *;
}

-keep class app.esenho.scripting.NativeScriptRuntime {
    *;
}

-keep class app.esenho.scripting.NativeScriptHost {
    *;
}

-keep class app.esenho.nativeengine.VectorGuideJsPattern$PatternHost {
    *;
}

-keep @androidx.annotation.Keep class * {
    *;
}

-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

-keep class app.esenho.ui.CanvasHost {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
