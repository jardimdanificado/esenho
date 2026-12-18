package app.esenho.nativeengine

import org.json.JSONArray
import org.json.JSONObject

fun main() {
    for ((id, name) in listOf("circle", "square", "chisel").withIndex()) {
        for (shape in listOf<Any>(id, id.toString())) {
            val migrated = BrushPresetModel.fromJson(JSONObject().put("shape", shape).put("shape_id", id))
            check(migrated.shape == name && migrated.shapeId == id)
            check(BrushPresetModel.fromJson(migrated.toJson()).shape == name)
        }
    }
    check(BrushPresetModel.fromJson(JSONObject().put("shape", "charcoal")).shape == "charcoal")

    val basic = ParametricBrushParameterState()
    check(!isParametricBrushParameterAvailable(25, basic))
    check(isParametricBrushParameterAvailable(3, basic))
    for (shapeId in listOf(1, 2, 17)) {
        check(!isParametricBrushParameterAvailable(3, basic.copy(shapeId = shapeId)))
    }
    // A missing image is resolved to the circular fallback before reaching policy.
    check(isParametricBrushParameterAvailable(3, basic.copy(shapeId = 0)))
    for (id in listOf(16, 17, 21, 57)) {
        check(!isParametricBrushParameterAvailable(id, basic))
        check(isParametricBrushParameterAvailable(id, basic.copy(hasTexture = true)))
    }
    check(isParametricBrushParameterAvailable(57, basic.copy(granulation = 1)))
    for (id in listOf(16, 17, 21)) {
        check(!isParametricBrushParameterAvailable(id, basic.copy(granulation = 100)))
    }
    for (mode in 0..2) {
        val state = basic.copy(mode = mode)
        check(isParametricBrushParameterAvailable(55, state) == (mode == 0))
        check(isParametricBrushParameterAvailable(11, state) == (mode == 2))
        check(isParametricBrushParameterAvailable(11, state.copy(paperResponse = 1)))
        check(!isParametricBrushParameterAvailable(25, state.copy(hasTexture = true, granulation = 100)))
    }
    for (id in listOf(1, 2, 4, 5, 19, 20, 39, 50, 52, 56, 67, 70, 77)) {
        check(isParametricBrushParameterAvailable(id, basic))
    }

    val declaration = JSONObject("""{
      "params": [
        {"id":"ink","name":"Ink","min":0,"max":100,"default":30},
        {"id":"legacy","name":"Legacy","min":0,"max":100,"default":40,"hidden":true},
        {"id":"width","name":"Width","min":0,"max":100,"default":50,"hidden":false},
        {"id":"unusedColor","name":"Unused Color","type":"color","hidden":true}
      ]
    }""")
    val model = BrushModel.fromJson(declaration, "test_kernel", "Kernel")
    check(model.params.size == 4)
    check(model.params.map { it.hidden } == listOf(false, true, false, true))
    check(model.editableParameters().map { it.index } == listOf(0, 2))
    check(model.editableParameters().map { it.value.id } == listOf("ink", "width"))
    check(model.editableParameters().map { 10000 + it.index } == listOf(10000, 10002))

    val named = model.withSettings(JSONObject().put("parameters", JSONObject()
        .put("ink", 17).put("legacy", 86).put("width", 91).put("unusedColor", 0x336699)))
    check(named.params.map { it.currentVal } == listOf(17, 86, 91, 0x336699))
    check(named.editableParameters().map { it.index } == listOf(0, 2))
    val positional = model.withSettings(JSONObject().put("params", JSONArray().put(12).put(34).put(56).put(78)))
    check(positional.params.map { it.currentVal } == listOf(12, 34, 56, 78))
    check(positional.params[1].hidden && positional.params[3].hidden)

    val preset = model.defaultPreset("Saved")
    val restored = BrushPresetModel.fromJson(JSONObject(preset.toJson().toString()))
    val values = restored.pluginState!!.getJSONObject("parameters")
    check(values.getInt("legacy") == 40 && values.has("unusedColor"))
    restored.validateSettings(model)
    check(model.withSettings(restored.pluginState).params.map { it.id } == model.params.map { it.id })

    // Availability changes editing only: original preset fields survive serialization.
    val oil = BrushPresetModel("oil", "Oil", "", "Paint", mode = 2, impasto = 45, taperOut = 18)
    val before = oil.toJson().toString()
    check(!isParametricBrushParameterAvailable(55, basic.copy(mode = oil.mode)))
    check(!isParametricBrushParameterAvailable(25, basic.copy(mode = oil.mode)))
    check(oil.toJson().toString() == before)
    check(BrushPresetModel.fromJson(oil.toJson()).let { it.impasto == 45 && it.taperOut == 18 })
    println("Brush parameter availability: native dependencies, hidden ABI slots and saved values passed.")
}
