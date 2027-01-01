package app.esenho.desktop

import app.esenho.nativeengine.*
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot

/** Pure geometry/data checks independent of the brush renderer and screen density. */
internal fun trajectoryModelFeaturesTest() {
    val trajectoryInputs = listOf("progress", "index", "length", "curvature", "bounds_x", "bounds_y")
    val metrics = BrushCurveInputs().apply { setTrajectoryMetrics(.2f, .3f, 80f, .4f, .5f, .6f) }
    for ((i, suffix) in trajectoryInputs.withIndex()) {
        val input = "trajectory_$suffix"
        val legacy = "guide_$suffix"
        check(input in BRUSH_CURVE_INPUT_IDS && legacy !in BRUSH_CURVE_INPUT_IDS) { "Trajectory input catalog: $input" }
        val binding = BrushParameterCurve(BrushCurveTarget(1, "Size", 1f, 100f), "test-curve", input)
        check(BrushParameterCurve.fromJson(binding.toJson()) == binding)
        val old = binding.copy(input = legacy)
        check(BrushParameterCurve.fromJson(old.toJson()) == old) { "Lost legacy curve input: $legacy" }
        val expected = listOf(.2f, .3f, .8f, .4f, .5f, .6f)[i]
        check(abs(metrics.value(input, 100f, false, 0) - expected) < .00001f)
        check(metrics.value(input, 100f, false, 0) == metrics.value(legacy, 100f, false, 0))
    }
    check(runCatching { BrushParameterCurve(BrushCurveTarget(1, "Size", 1f, 100f), "test", "invalid_input") }.isFailure)
    val shapes = listOf(
        VectorTrajectoryObject.rectangle(80f, 70f, 120f, 80f),
        VectorTrajectoryObject.ellipse(80f, 70f, 60f, 40f),
        VectorTrajectoryObject.polygon(80f, 70f, 60f, 7),
        VectorTrajectoryObject.star(80f, 70f, 60f, 25f, 9),
        VectorTrajectoryObject(closed = false).apply {
            updateShape(TrajectoryShapeConfig(TrajectoryShapeKind.LINE, 80f, 70f, -120f, 80f))
        },
    )
    for (shape in shapes) {
        val config = checkNotNull(shape.shapeConfig)
        val copy = VectorTrajectoryObject.fromJson(JSONObject(shape.toJson().toString()))
        check(copy.shapeConfig == config && copy.nodes == shape.nodes && copy.closed == shape.closed)
        val id = copy.id
        val original = copy.deepCopy()
        copy.updateShape(config.copy(width = config.width * 1.5f, height = config.height * .75f))
        check(copy.id == id && copy.nodes != original.nodes && original.shapeConfig == config)
        check(copy.sampleContours().single().all { it.first.isFinite() && it.second.isFinite() })
        check(copy.nodes.first() !== original.nodes.first())
        copy.invalidateGeometry()
        check(copy.shapeConfig == null) { "Hand editing retained stale geometric parameters" }
    }
    val ellipse = shapes[1]
    val sampled = ellipse.sampleContours().single()
    check(sampled.size > 100 && sampled.first() == sampled.last())
    for ((x, y) in sampled) check(abs((x-80f)*(x-80f)/3600f + (y-70f)*(y-70f)/1600f - 1f) < .001f)
    check(shapes[2].nodes.size == 7 && shapes[3].nodes.size == 18)
    check(shapes[2].sampleContours(dynamicsOverride=TrajectoryDynamics(pressure=TrajectoryPressure.FIXED,fixed=.37f))
        .flatten().all { abs(it.third-.37f)<.00001f })
    check(runCatching { VectorTrajectoryNode.fromJson(JSONObject().put("x","NaN").put("y",0)) }.isFailure)
    check(runCatching { VectorTrajectoryNode.fromJson(JSONObject().put("x",0).put("y",0).put("outX",2_000_000)) }.isFailure)

    val node = VectorTrajectoryNode(10f, 20f, inX = 5f, inY = 20f, outX = 10f, outY = 35f,
        type = VectorTrajectoryNodeType.SYMMETRIC)
    node.balanceHandles(2)
    check(node.inX == 10f && node.inY == 5f && node.outY == 35f)
    node.type = VectorTrajectoryNodeType.SMOOTH
    node.inX = 0f; node.inY = 20f; node.balanceHandles(1)
    check(abs(node.outX - 25f) < .001f && abs(node.outY - 20f) < .001f)
    node.type = VectorTrajectoryNodeType.LINEAR; node.balanceHandles()
    check(node.inX == node.x && node.outY == node.y)

    val curve = VectorTrajectoryObject(closed = false, nodes = mutableListOf(
        VectorTrajectoryNode(0f,0f, outX=20f,outY=45f), VectorTrajectoryNode(100f,0f,inX=80f,inY=45f)))
    val measure = TrajectoryCurve(curve)
    check(measure.length > 100f && abs(measure.point(.5f).second - 33.75f) < .001f)
    val fragment = measure.slice(.2f,.8f)
    for (i in 0..20) {
        val t=i/20f; val expected=measure.point(.2f+t*.6f); val actual=cubicPoint(fragment.first(),fragment.last(),t)
        check(hypot(actual.first-expected.first,actual.second-expected.second) < .001f)
    }
    check(abs(checkNotNull(measure.nearest(50f,33.75f,1f))-.5f) < .001f)

    val width=checkNotNull(TrajectoryWidthProfile.fromJson(org.json.JSONArray("[[0,1],[0.5,2],[1,0.25]]")))
    check(width.at(0f)==1f && width.at(.25f)==1.5f && width.at(1f)==.25f)
    check(TrajectoryWidthProfile.fromJson(width.toJson())!!.toJson().toString()==width.toJson().toString())
    check(checkNotNull(width.extended(100f,100f,false)).at(.25f)==2f)
    val dynamics=TrajectoryDynamics(pressure=TrajectoryPressure.SPEED, minimum=.2f,maximum=.9f,
        influence=.6f,inverted=true,smoothing=.4f,profile=TrajectoryProfile.TIPS,startLength=.2f,endLength=.3f)
    check(TrajectoryDynamics.fromJson(dynamics.toJson())==dynamics)
    check(dynamics.widthAt(0f)==0f && dynamics.widthAt(1f)==0f && dynamics.widthAt(.5f)>0f)
    val source=listOf(TrajectorySample(0f,0f,.2f,0),TrajectorySample(20f,0f,.5f,100),TrajectorySample(40f,0f,.8f,101))
    val closedWidths=dynamics.previewWidths(source,true)
    val openWidths=dynamics.previewWidths(source,false)
    check(closedWidths.first()>0f && closedWidths.last()>0f && openWidths.first()==0f && openWidths.last()==0f)
    check(TrajectoryBehaviorPreset.builtIns.all { TrajectoryBehaviorPreset.fromJson(it.toJson())==it })

    val area=VectorTrajectoryObject.rectangle(64f,64f,100f,100f).apply {
        evenOdd=true
        subPaths.add(VectorTrajectoryContour(VectorTrajectoryObject.rectangle(64f,64f,30f,30f).nodes,true))
    }
    val mask=VectorTrajectoryApplicator.rasterizeMask(area,128,128)
    check(mask[64*128+64].toInt()==0 && mask[24*128+24].toInt()!=0 && mask[0].toInt()==0)
    val (vertices,ends)=VectorTrajectoryApplicator.regionGeometry(area)
    check(ends.size==2 && ends.last()*2==vertices.size && ends[0]>4)
    for (pattern in BrushFillPattern.entries.filter { it!=BrushFillPattern.CUSTOM_JS && it!=BrushFillPattern.CUSTOM_WASM }) {
        val fill=area.deepCopy().apply {
            applyMode=VectorTrajectoryApplyMode.BRUSH_FILL
            fillConfig=VectorTrajectoryFillConfig(pattern=pattern,spacing=12f,jitter=.25f,seed=712)
        }
        val a=VectorTrajectoryApplicator.generateFillPolylines(fill)
        val b=VectorTrajectoryApplicator.generateFillPolylines(fill)
        check(a==b && a.isNotEmpty()) { "Missing or unstable fill pattern: $pattern" }
        check(a.flatten().all { it.x.isFinite() && it.y.isFinite() && it.pressure in 0f..1f })
        check(VectorTrajectoryFillConfig.fromJson(fill.fillConfig.toJson())==fill.fillConfig)
    }
    val refined=VectorTrajectoryObject(closed=false,nodes=(0..10).mapTo(mutableListOf()) {
        VectorTrajectoryNode(it*10f, if(it%2==0)0f else 2f)
    })
    val smoothing=TrajectoryRefinement(refined,TrajectoryRefineSettings(radius=120f,strength=1f,protectCorners=false),1f)
    smoothing.paint(50f,1f,50f,1f,1f,1f)
    check(smoothing.preview().nodes[5].y<refined.nodes[5].y && refined.nodes[5].y==2f)
    val straight=VectorTrajectoryObject(closed=false,nodes=(0..10).mapTo(mutableListOf()) { VectorTrajectoryNode(it*10f,0f) })
    val simplifying=TrajectoryRefinement(straight,TrajectoryRefineSettings(mode=TrajectoryRefineMode.SIMPLIFY,radius=120f,strength=1f,protectCorners=false),1f)
    simplifying.paint(50f,0f,50f,0f,1f,1f)
    check(simplifying.preview().nodes.size<straight.nodes.size)
    check(simplifying.preview().nodes.first()==straight.nodes.first() && simplifying.preview().nodes.last()==straight.nodes.last())
    println("Trajectory models: retained shapes, Bézier handles/slicing, profiles, dynamics/taper, holes, 17 hatch patterns, refinement/simplification passed")
}
