package app.esenho.scripting

import androidx.annotation.Keep

@Keep
object NativeScriptRuntime {
    init { System.loadLibrary("esenho_script") }
    external fun execute(bootstrap: ByteArray, source: ByteArray, host: Any): ByteArray?
}
