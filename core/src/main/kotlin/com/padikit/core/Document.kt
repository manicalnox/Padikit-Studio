package com.padikit.core

/** Physical geometry remains in millimetres when print DPI changes. */
fun CanvasSpec.widthMm(): Double = toMm(width)
fun CanvasSpec.heightMm(): Double = toMm(height)
private fun CanvasSpec.toMm(value: Double): Double = when (unit) {
    UnitOfMeasure.MM -> value
    UnitOfMeasure.CM -> value * 10
    UnitOfMeasure.IN -> value * 25.4
    UnitOfMeasure.PX -> value * 25.4 / dpi
}

enum class ShapeKind { RECTANGLE, ELLIPSE, TRIANGLE, STAR, IMAGE, TEXT, STROKE, CUT_PATH }
data class DocPoint(val x: Double, val y: Double) {
    init { require(x.isFinite() && y.isFinite()) }
}
/** Coordinates are in millimetres relative to the layer origin. */
data class CutOutline(val offsetMm: Double, val sampleMm: Double, val loops: List<List<DocPoint>>, val handles:Map<CutNode,Handles> = emptyMap(), val open:Set<Int> = emptySet(),
    val recipe:OffsetStack?=null,val fillCount:Int=loops.size) {
    init {
        require(offsetMm.isFinite() && sampleMm.isFinite() && sampleMm >= 0)
        require(fillCount in 1..loops.size)
        require(open.all{it in loops.indices})
        require(handles.keys.all{it.loop in loops.indices && it.index in loops[it.loop].indices})
        require(loops.isNotEmpty() && loops.all { it.size >= 3 })
    }
}

data class Layer(
    val id: String,
    val name: String,
    val kind: ShapeKind,
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val argb: Long = 0xFFFFDE59,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val asset: String? = null,
    val text: String = "",
    val font: String? = null,
    val points: List<DocPoint> = emptyList(), // normalized stroke coordinates
    val strokeMm: Double = 0.6,
    val cut: CutOutline? = null,
    val borderArgb: Long = 0xFFFFFFFF,
    val systemFont: String = "sans-serif",
    val whiteThreshold: Int = 0,
    val rotation: Double = 0.0,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val opacity: Double = 1.0,
    val aspectLocked: Boolean = true,
    val groupId:String? = null,
    val vector:List<List<DocPoint>> = emptyList(),
    val look:Look = Look()
) {
    init {
        require(vector.all{it.size>=3})
        require(id.isNotBlank() && name.isNotBlank())
        require(listOf(x, y, width, height).all { it.isFinite() && kotlin.math.abs(it) <= 1e12 })
        require(width > 0 && height > 0)
        require(argb in 0..0xFFFFFFFFL && borderArgb in 0..0xFFFFFFFFL)
        require(strokeMm.isFinite() && strokeMm > 0)
        require(systemFont.isNotBlank() && whiteThreshold in 0..255)
        require(rotation.isFinite() && opacity.isFinite() && opacity in 0.0..1.0)
        val hash = Regex("[a-f0-9]{64}")
        require(asset == null || hash.matches(asset))
        require(font == null || hash.matches(font))
        require(kind != ShapeKind.IMAGE || asset != null)
        require(kind != ShapeKind.STROKE || points.size >= 2)
    }
    fun contains(px: Double, py: Double): Boolean {
        if (!visible) return false
        val local=worldToLocal(DocPoint(px,py))
        if(local.x < -1e-8 || local.y < -1e-8 || local.x > width+1e-8 || local.y > height+1e-8)return false
        if(vector.isNotEmpty()){
            val u=local.x/width;val v=local.y/height
            var inside=false
            for(ring in vector)for(i in ring.indices){
                val a=ring[i];val b=ring[(i+1)%ring.size]
                if((a.y>v)!=(b.y>v)&&u<(b.x-a.x)*(v-a.y)/(b.y-a.y)+a.x)inside=!inside
            }
            return inside
        }
        if (kind != ShapeKind.ELLIPSE) return true
        val dx = local.x / width * 2 - 1
        val dy = local.y / height * 2 - 1
        return dx * dx + dy * dy <= 1
    }
}

data class StudioDocument(val canvas: CanvasSpec, val layers: List<Layer> = emptyList(), val registration:Boolean=false,
    val others:List<StudioDocument> = emptyList(),val page:Int=0) {
    init {require(page in 0..others.size && others.all{it.others.isEmpty()})}
    init { require(layers.map { it.id }.distinct().size == layers.size) }
    /** Bottom-to-top stack, including locked layers so they remain selectable. */
    fun hit(x: Double, y: Double): Layer? =
        if (x in 0.0..canvas.widthMm() && y in 0.0..canvas.heightMm())
            layers.lastOrNull { it.contains(x, y) } else null
    fun add(layer: Layer) = copy(layers = layers + layer)
    fun setLayer(layer: Layer) = copy(layers = layers.map { if (it.id == layer.id) layer else it })
    fun move(id: String, dx: Double, dy: Double): StudioDocument {
        val l = layers.find { it.id == id } ?: return this
        if (l.locked || !l.visible) return this
        return setLayer(l.copy(x = l.x + dx, y = l.y + dy))
    }
    fun delete(id: String) = copy(layers = layers.filterNot { it.id == id && !it.locked })
    fun reorder(id: String, direction: Int): StudioDocument {
        val from = layers.indexOfFirst { it.id == id }
        if (from < 0 || layers[from].locked) return this
        val to = (from + direction.coerceIn(-1, 1)).coerceIn(0, layers.lastIndex)
        if (from == to) return this
        val stack = layers.toMutableList()
        stack.add(to, stack.removeAt(from))
        return copy(layers = stack.toList())
    }
}

data class EditorHistory(
    val current: StudioDocument,
    val past: List<StudioDocument> = emptyList(),
    val future: List<StudioDocument> = emptyList()
) {
    fun record(next: StudioDocument): EditorHistory =
        if (current == next) this else EditorHistory(next, (past + current).takeLast(50), emptyList())
    fun undo(): EditorHistory =
        if (past.isEmpty()) this else EditorHistory(past.last(), past.dropLast(1), listOf(current) + future)
    fun redo(): EditorHistory =
        if (future.isEmpty()) this else EditorHistory(future.first(), (past + current).takeLast(50), future.drop(1))
}
