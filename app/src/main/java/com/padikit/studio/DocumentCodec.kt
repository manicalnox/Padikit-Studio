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
            if(l.look!=Look())with(l.look){
                json.put("look",JSONArray().put(light).put(contrast).put(saturation).put(warmth)
                    .put(frame).put(effect).put(tracking).put(bleed))
            }
            l.groupId?.let{json.put("group",it)}
            if(l.vector.isNotEmpty())json.put("vector",JSONArray().apply{l.vector.forEach{put(points(it))}})
            l.cut?.let{c ->
                json.put("cut",JSONObject().put("offset",c.offsetMm).put("sample",c.sampleMm)
                    .put("fillCount",c.fillCount)
                    .put("offsetStack",c.recipe?.let{r->JSONObject().put("source",JSONArray().apply{r.source.forEach{put(points(it))}})
                        .put("distances",JSONArray(r.distances)).put("corner",r.corner.name).put("miter",r.miter).put("holes",r.holes)})
                    .put("open",JSONArray(c.open.toList()))
                    .put("handles",JSONArray().apply{c.handles.forEach{(node,h)->
                        put(JSONArray().put(node.loop).put(node.index).put(points(listOf(h.incoming,h.outgoing))).put(h.smooth))
                    }})
                    .put("loops",JSONArray().apply{c.loops.forEach{put(points(it))}}))
            }
            layers.put(json)
        }
        return JSONObject().put("registration",document.registration).put("schema",if(document.others.isNotEmpty()||document.layers.any{it.look!=Look()})6 else if(document.registration)5 else if(document.layers.any{it.cut?.open?.isNotEmpty()==true||it.cut?.recipe!=null||it.cut?.fillCount!=it.cut?.loops?.size})5 else if(document.layers.any{it.groupId!=null||it.vector.isNotEmpty()||it.cut?.handles?.isNotEmpty()==true||(it.cut?.offsetMm?:0.0)<0})4 else 3)
            .put("canvas",JSONObject().put("width",canvas.width).put("height",canvas.height)
                .put("unit",canvas.unit.name).put("dpi",canvas.dpi))
            .put("layers",layers).apply{
                if(document.others.isNotEmpty()){
                    put("page",document.page)
                    put("others",JSONArray().apply{document.others.forEach{put(JSONObject(encode(it)))}})
                }
            }.toString()
    }
    fun decode(raw:String):StudioDocument {
        val root=JSONObject(raw)
        require(root.getInt("schema") in 1..6){"Unsupported project version"}
        val others=root.optJSONArray("others")?.let{arr->List(arr.length()){i->
            val sub=arr.getJSONObject(i)
            require(!sub.has("others"))
            decode(sub.toString())
        }}?:emptyList()
        val c=root.getJSONObject("canvas")
        val canvas=CanvasSpec(c.getDouble("width"),c.getDouble("height"),
            UnitOfMeasure.valueOf(c.getString("unit")),c.getInt("dpi"))
        val layers=root.getJSONArray("layers")
        return StudioDocument(canvas,List(layers.length()){i->
            val l=layers.getJSONObject(i)
            val cut=l.optJSONObject("cut")?.let{
                val loops=it.getJSONArray("loops")
                val handles=mutableMapOf<CutNode,Handles>()
                it.optJSONArray("handles")?.let{arr->repeat(arr.length()){j->
                    val row=arr.getJSONArray(j);val pts=readPoints(row.getJSONArray(2))
                    handles[CutNode(row.getInt(0),row.getInt(1))]=Handles(pts[0],pts[1],row.getBoolean(3))
                }}
                CutOutline(it.getDouble("offset"),it.getDouble("sample"),
                    List(loops.length()){j->readPoints(loops.getJSONArray(j))},handles,
                    it.optJSONArray("open")?.let{arr->List(arr.length()){j->arr.getInt(j)}.toSet()}?:emptySet(),
                    it.optJSONObject("offsetStack")?.let{r->
                        val base=r.getJSONArray("source");val distances=r.getJSONArray("distances")
                        OffsetStack(List(base.length()){j->readPoints(base.getJSONArray(j))},
                            List(distances.length()){j->distances.getDouble(j)},Corner.valueOf(r.getString("corner")),r.getDouble("miter"),r.getBoolean("holes"))
                    },it.optInt("fillCount",loops.length()))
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
                opacity=l.optDouble("opacity",1.0),aspectLocked=l.optBoolean("aspectLocked",true),
                look=l.optJSONArray("look")?.let{v->Look(v.getInt(0),v.getInt(1),v.getInt(2),v.getInt(3),
                    v.getString(4),v.getString(5),v.getInt(6),v.getInt(7))}?:Look(),
                groupId=if(l.isNull("group"))null else l.getString("group"),
                vector=l.optJSONArray("vector")?.let{arr->List(arr.length()){j->readPoints(arr.getJSONArray(j))}}?:emptyList())
        },root.optBoolean("registration",false),others,root.optInt("page",0))
    }
}
