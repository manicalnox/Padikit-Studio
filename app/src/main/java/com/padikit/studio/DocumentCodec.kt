package com.padikit.studio

import com.padikit.core.*
import org.json.JSONArray
import org.json.JSONObject

/** Versioned single-workspace snapshot. Assets and multi-project archives will follow. */
internal object DocumentCodec {
    fun encode(document: StudioDocument): String {
        val canvas = document.canvas
        val layers = JSONArray()
        document.layers.forEach { layer ->
            layers.put(JSONObject()
                .put("id",layer.id).put("name",layer.name).put("kind",layer.kind.name)
                .put("x",layer.x).put("y",layer.y).put("width",layer.width).put("height",layer.height)
                .put("argb",layer.argb).put("visible",layer.visible).put("locked",layer.locked))
        }
        return JSONObject().put("schema",1)
            .put("canvas",JSONObject().put("width",canvas.width).put("height",canvas.height)
                .put("unit",canvas.unit.name).put("dpi",canvas.dpi))
            .put("layers",layers).toString()
    }
    fun decode(raw: String): StudioDocument {
        val root = JSONObject(raw)
        require(root.getInt("schema") == 1) { "Unsupported project version" }
        val c = root.getJSONObject("canvas")
        val canvas = CanvasSpec(c.getDouble("width"),c.getDouble("height"),
            UnitOfMeasure.valueOf(c.getString("unit")),c.getInt("dpi"))
        val layers = root.getJSONArray("layers")
        require(layers.length() <= 2000) { "Too many layers" }
        return StudioDocument(canvas,List(layers.length()) { i ->
            val l = layers.getJSONObject(i)
            Layer(l.getString("id"),l.getString("name"),ShapeKind.valueOf(l.getString("kind")),
                l.getDouble("x"),l.getDouble("y"),l.getDouble("width"),l.getDouble("height"),
                l.getLong("argb"),l.getBoolean("visible"),l.getBoolean("locked"))
        })
    }
}
