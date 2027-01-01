package app.esenho.nativeengine

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import org.json.JSONObject

/**
 * Evaluates a user-supplied freestanding wasm32 fill-pattern plugin inside the
 * embedded wasm3 runtime with validation, memory cap, deterministic gas limit,
 * and point-count cap.
 */
object VectorTrajectoryWasmPattern {
    const val MAX_TOTAL_POINTS = 12000
    const val MAX_WASM_BYTES = 8 * 1024 * 1024

    fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decodeBase64(b64: String): Pair<ByteArray?, String?> {
        if (b64.isBlank()) return null to "Nenhum módulo WASM carregado"
        return try {
            val bytes = Base64.getMimeDecoder().decode(b64)
            if (bytes.isEmpty() || bytes.size > MAX_WASM_BYTES) {
                null to "Módulo WASM vazio ou grande demais"
            } else {
                bytes to null
            }
        } catch (e: IllegalArgumentException) {
            null to "Base64 WASM inválido: ${e.message ?: "formato inválido"}"
        }
    }

    fun inspect(bytes: ByteArray): JSONObject {
        if (bytes.isEmpty() || bytes.size > MAX_WASM_BYTES) {
            return JSONObject().put("error", "Módulo WASM vazio ou grande demais")
        }
        val raw = EsenhoNativeBridge.nativeWasmPatternInspect(bytes).toString(Charsets.UTF_8)
        return runCatching { JSONObject(raw) }
            .getOrElse { JSONObject().put("error", "Metadados WASM inválidos") }
    }

    fun evaluate(
        trajectory: VectorTrajectoryObject,
        wasmBytesOverride: ByteArray? = null,
        autoClipOverride: Boolean? = null,
    ): VectorTrajectoryJsPattern.EvalResult {
        val bounds = trajectory.bounds()
        if (bounds.width() < 1f || bounds.height() < 1f) {
            return VectorTrajectoryJsPattern.EvalResult(emptyList())
        }
        val cfg = trajectory.fillConfig
        val autoClip = autoClipOverride ?: cfg.autoClip
        val bytes = wasmBytesOverride ?: run {
            val (decoded, err) = decodeBase64(cfg.customWasmBase64)
            if (decoded == null) return VectorTrajectoryJsPattern.EvalResult(emptyList(), err)
            decoded
        }
        if (bytes.isEmpty() || bytes.size > MAX_WASM_BYTES) {
            return VectorTrajectoryJsPattern.EvalResult(emptyList(), "Módulo WASM vazio ou grande demais")
        }

        val packet = EsenhoNativeBridge.nativeWasmPatternEvaluate(
            bytes,
            bounds.left,
            bounds.top,
            bounds.right,
            bounds.bottom,
            cfg.spacing,
            cfg.angleDeg,
            cfg.jitter,
            cfg.seed,
            MAX_TOTAL_POINTS,
        )
        if (packet.isEmpty()) {
            return VectorTrajectoryJsPattern.EvalResult(emptyList(), "Resposta vazia do runtime WASM")
        }
        if (packet[0].toInt() == 0) {
            val msg = if (packet.size > 1) String(packet, 1, packet.size - 1, Charsets.UTF_8) else "Erro WASM"
            return VectorTrajectoryJsPattern.EvalResult(emptyList(), msg)
        }
        val parsed = decodePolylines(packet)
            ?: return VectorTrajectoryJsPattern.EvalResult(emptyList(), "Saída binária WASM inválida")
        val finalLines = if (autoClip) VectorTrajectoryApplicator.clipPolylinesToTrajectory(trajectory, parsed) else parsed
        return VectorTrajectoryJsPattern.EvalResult(finalLines, null)
    }

    private fun decodePolylines(packet: ByteArray): List<List<VectorTrajectoryApplicator.StrokePoint>>? {
        if (packet.size < 5) return null
        val buf = ByteBuffer.wrap(packet, 1, packet.size - 1).order(ByteOrder.LITTLE_ENDIAN)
        val polyCount = buf.int
        if (polyCount < 0 || polyCount > MAX_TOTAL_POINTS) return null
        if (buf.remaining() < polyCount * 4) return null
        val counts = IntArray(polyCount)
        var total = 0
        for (i in 0 until polyCount) {
            val c = buf.int
            if (c < 0 || c > MAX_TOTAL_POINTS - total) return null
            counts[i] = c
            total += c
        }
        if (buf.remaining() < total * 12) return null
        val result = ArrayList<List<VectorTrajectoryApplicator.StrokePoint>>(polyCount)
        for (i in 0 until polyCount) {
            val c = counts[i]
            val poly = ArrayList<VectorTrajectoryApplicator.StrokePoint>(c)
            for (j in 0 until c) {
                val x = buf.float
                val y = buf.float
                val p = buf.float
                if (x.isFinite() && y.isFinite()) {
                    val safeP = if (p.isFinite()) p.coerceIn(0.05f, 1f) else 1f
                    poly += VectorTrajectoryApplicator.StrokePoint(x, y, safeP)
                }
            }
            if (poly.isNotEmpty()) result += poly
        }
        return result
    }
}
