package com.padikit.studio

import com.padikit.core.*
import org.json.JSONArray
import org.json.JSONObject

internal object DocumentCodec {
    private fun points(list: List<DocPoint>) = JSONArray().apply {
        list.forEach{put(JSONArray().put(it.x).put(it.y))}
    }
    private fun readPoints(array:JSONArray) = List(array.length()){i ->
        val p=array.getJSONArray(i);DocPoint(p.getDouble(0),p.getDouble(1))
    }
    fun encode(document: StudioDocument): String {
        val canvas=document.canvas
        val layers=JSONArray()
        document.layers.forEach{l ->
            val json=JSONObject().put("id",l.id).put("name",l.name).put("kind",l.kind.name)
                .put("x",l.x).put("y",l.y).put("width",l.width).put("height",l.height)
                .put("argb",l.argb).put("visible",l.visible).put("locked",l.locked)
                .put("asset",l.asset ?: JSONObject.NULL).put("text",l.text)
                .put("font",l.font ?: JSONObject.NULL).put("points",points(l.points))
                .put("strokeMm",l.strokeMm).put("borderArgb",l.borderArgb)
                .put("systemFont",l.systemFont).put("whiteThreshold",l.whiteThreshold)
                .put("rotation",l.rotation).put("flipX",l.flipX).put("flipY",l.flipY).put("opacity",l.opacity).put("aspectLocked",l.aspectLocked)
            l.cut?.let{c ->
                json.put("cut",JSONObject().put("offset",c.offsetMm).put("sample",c.sampleMm)
                    .put("loops",JSONArray().apply{c.loops.forEach{put(points(it))}}))
            }
            layers.put(json)
        }
        return JSONObject().put("schema",3)
            .put("canvas",JSONObject().put("width",canvas.width).put("height",canvas.height)
                .put("unit",canvas.unit.name).put("dpi",canvas.dpi))
            .put("layers",layers).toString()
    }
    fun decode(raw:String):StudioDocument {
        val root=JSONObject(raw)
        require(root.getInt("schema") in 1..3){"Unsupported project version"}
        val c=root.getJSONObject("canvas")
        val canvas=CanvasSpec(c.getDouble("width"),c.getDouble("height"),
            UnitOfMeasure.valueOf(c.getString("unit")),c.getInt("dpi"))
        val layers=root.getJSONArray("layers")
        return StudioDocument(canvas,List(layers.length()){i->
            val l=layers.getJSONObject(i)
            val cut=l.optJSONObject("cut")?.let{
                val loops=it.getJSONArray("loops")
                CutOutline(it.getDouble("offset"),it.getDouble("sample"),
                    List(loops.length()){j->readPoints(loops.getJSONArray(j))})
            }
            Layer(l.getString("id"),l.getString("name"),ShapeKind.valueOf(l.getString("kind")),
                l.getDouble("x"),l.getDouble("y"),l.getDouble("width"),l.getDouble("height"),
                l.getLong("argb"),l.getBoolean("visible"),l.getBoolean("locked"),
                asset=if(l.isNull("asset"))null else l.getString("asset"),
                text=l.optString("text",""),font=if(l.isNull("font"))null else l.getString("font"),
                points=l.optJSONArray("points")?.let{readPoints(it)} ?: emptyList(),
                strokeMm=l.optDouble("strokeMm",0.6),cut=cut,borderArgb=l.optLong("borderArgb",0xFFFFFFFFL),
                systemFont=l.optString("systemFont","sans-serif"),whiteThreshold=l.optInt("whiteThreshold",0),
                rotation=l.optDouble("rotation",0.0),flipX=l.optBoolean("flipX"),flipY=l.optBoolean("flipY"),
                opacity=l.optDouble("opacity",1.0),aspectLocked=l.optBoolean("aspectLocked",true))
        })
    }
}
