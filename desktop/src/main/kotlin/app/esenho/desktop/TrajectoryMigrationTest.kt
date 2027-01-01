package app.esenho.desktop

import app.esenho.desktop.graphics.Color
import app.esenho.nativeengine.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Reads a pre-stroke-object ZIP; then reloads only the new native object log. */
internal fun trajectoryMigrationTest(engine: EsenhoEngine) {
    engine.createDocument(192,144,Color.TRANSPARENT)
    engine.setEditableStrokes(true)
    engine.selectPreset(engine.presetCatalog.first { it.id=="pencil" })
    engine.brushSize=17f; engine.brushOpacity=.63f; engine.currentColor=0xff8351ba.toInt()
    val style=checkNotNull(TrajectoryAppearance.capture(engine)).copy(seed=18273,reversed=true,scaleWidth=true)
    val source=TrajectorySamples(listOf(TrajectorySample(20f,20f,.2f,0,20f,20f),
        TrajectorySample(80f,42f,.9f,37),TrajectorySample(150f,100f,.35f,148)))
    val dynamics=TrajectoryDynamics(pressure=TrajectoryPressure.SPEED,fixed=.63f,minimum=.12f,maximum=.86f,
        influence=.71f,inverted=true,smoothing=.44f,profile=TrajectoryProfile.TIPS,startLength=.2f,
        startAmount=.56f,endLength=.31f,endAmount=.82f)
    val settings=TrajectoryStrokeSettings(stabilization=.28f,smoothing=.38f,simplification=.48f,
        dynamics=dynamics,preserveCorners=true)
    val objectA=VectorTrajectoryObject(id="legacy-a",name="Curva preservada",closed=false,
        nodes=mutableListOf(VectorTrajectoryNode(20f,20f,.2f,outX=46f,outY=3f,type=VectorTrajectoryNodeType.SMOOTH),
            VectorTrajectoryNode(150f,100f,.35f,inX=116f,inY=132f,type=VectorTrajectoryNodeType.SYMMETRIC)),
        appearance=style,stroke=TrajectoryStroke(source,settings,source,true,settings.copy(smoothing=.11f)),
        widthProfile=TrajectoryWidthProfile.fromJson(JSONArray("[[0,0.6],[0.3,1.8],[0.7,0.9],[1,0.2]]")))
    val objectB=VectorTrajectoryObject.rectangle(100f,70f,90f,80f).copy(id="legacy-b",name="Área e lente",
        evenOdd=true,applyMode=VectorTrajectoryApplyMode.LENS_FILTER,
        lensConfig=VectorTrajectoryLensConfig("gaussian_blur",31,17),
        fillConfig=VectorTrajectoryFillConfig(pattern=BrushFillPattern.WAVY_FLOW,spacing=9f,angleDeg=27f,
            overshoot=5f,jitter=.31f,seed=761,customScript="return [[[1,2],[3,4]]];",autoClip=true),
        appearance=style.copy(color=0xffaa1144.toInt()))
    objectB.subPaths.add(VectorTrajectoryContour(VectorTrajectoryObject.ellipse(100f,70f,15f,12f).nodes,true))
    val expected=listOf(objectA,objectB)
    val blank=ByteArrayOutputStream().also { EsenhoProjectIO.save(engine,it) }.toByteArray()
    fun rewrite(archive:ByteArray, change:(String,ByteArray)->ByteArray?):ByteArray {
        val result=ByteArrayOutputStream()
        ZipOutputStream(result).use { output ->
            ZipInputStream(archive.inputStream()).use { input ->
                while(true) {
                    val entry=input.nextEntry ?: break
                    val bytes=change(entry.name,input.readBytes()) ?: continue
                    output.putNextEntry(ZipEntry(entry.name));output.write(bytes);output.closeEntry()
                }
            }
        }
        return result.toByteArray()
    }
    val legacy=rewrite(blank) { name,bytes -> when {
        name.startsWith("strokes/") -> null
        name=="project.json" -> JSONObject(bytes.toString(Charsets.UTF_8)).apply {
            put("format",10);put("vectorGuides",JSONArray().also { array -> expected.forEach { array.put(it.toJson()) } })
            put("selectedVectorGuideId",objectA.id);remove("selectedTrajectoryId")
            put("guideSnapConfig",JSONObject().put("snapEnabled",true).put("gridStep",24))
            remove("trajectorySnapConfig")
            put("rasterGroups",JSONArray().put(JSONObject().put("id","old-folder").put("name","Pasta antiga")
                .put("visible",true).put("collapsed",true).put("layerOrders",JSONArray())
                .put("vectorGuideIds",JSONArray(listOf(objectB.id,objectA.id)))))
            put("rasterGroupOrder",JSONArray(listOf("old-folder")))
            val layers=getJSONArray("layers")
            repeat(layers.length()) { layers.getJSONObject(it).remove("strokeObjectsVersion");layers.getJSONObject(it).remove("strokeObjectsFlattened") }
        }.toString().toByteArray()
        else -> bytes
    } }
    EsenhoProjectIO.load(engine,legacy.inputStream())
    fun verify() {
        check(engine.vectorTrajectories.size==2) { "Migration duplicated/dropped objects" }
        for(reference in expected) {
            val actual=engine.vectorTrajectories.single { it.id==reference.id }
            check(actual.toJson().toString()==reference.toJson().toString()) { "Migration changed ${reference.id} editable source/style/config" }
            check(actual.sampleContours()==reference.sampleContours())
            check(actual.widthProfile?.toJson().toString()==reference.widthProfile?.toJson().toString())
        }
        val folder=checkNotNull(engine.rasterLayerGroups["old-folder"])
        check(folder.name=="Pasta antiga" && folder.collapsed && folder.visible)
        check(folder.vectorTrajectoryIds==listOf(objectB.id,objectA.id)) { "Lost folder order/membership: ${folder.vectorTrajectoryIds}" }
        check(engine.selectedVectorTrajectoryId==objectA.id)
        check(engine.recordedStrokes().count { it.objectId in expected.map { a -> a.id } }==2)
        check(engine.recordedStrokes().all { it.inkless }) { "Legacy edit geometry painted during migration" }
    }
    verify()
    val saved=ByteArrayOutputStream().also { EsenhoProjectIO.save(engine,it) }.toByteArray()
    var nativePayloads=0
    ZipInputStream(saved.inputStream()).use { input -> while(true) {
        val entry=input.nextEntry ?: break;val bytes=input.readBytes()
        if(entry.name.startsWith("strokes/")) nativePayloads++
        if(entry.name=="project.json") {
            val json=JSONObject(bytes.toString(Charsets.UTF_8))
            check(!json.has("vectorGuides") && !json.has("guides") && !json.has("rulerGuides"))
            check(!json.getJSONArray("rasterGroups").getJSONObject(0).has("vectorGuideIds"))
        }
    } }
    check(nativePayloads>0)
    EsenhoProjectIO.load(engine,saved.inputStream());verify()
    // A second save/load must remain idempotent, including folder order and source dynamics.
    val twice=ByteArrayOutputStream().also { EsenhoProjectIO.save(engine,it) }.toByteArray()
    EsenhoProjectIO.load(engine,twice.inputStream());verify()
    println("Trajectory legacy ZIP migration: Bézier/source timing/dynamics/profiles/appearance/compound/fill/lens/folder order and EESO reload passed")
}
