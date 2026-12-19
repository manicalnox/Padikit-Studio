package com.padikit.core

import kotlin.math.roundToInt

enum class UnitOfMeasure(val label: String) { MM("mm"), CM("cm"), IN("in"), PX("px") }
enum class Workspace(val label: String) {
    CREATIVE("Creative"), STUDIO("Studio"), HYBRID("Hybrid"), ENHANCE("Enhance"), PRODUCTION("Production")
}
data class CanvasSpec(val width: Double, val height: Double, val unit: UnitOfMeasure, val dpi: Int = 300) {
    init {
        require(width.isFinite() && height.isFinite() && width > 0 && height > 0)
        require(dpi in 1..2400)
        require(toPixels(width) in 1.0..Int.MAX_VALUE.toDouble() && toPixels(height) in 1.0..Int.MAX_VALUE.toDouble())
    }
    private fun toPixels(value: Double): Double = when(unit) {
        UnitOfMeasure.MM -> value / 25.4 * dpi
        UnitOfMeasure.CM -> value / 2.54 * dpi
        UnitOfMeasure.IN -> value * dpi
        UnitOfMeasure.PX -> value
    }
    fun pixelSize(): Pair<Int, Int> = toPixels(width).roundToInt() to toPixels(height).roundToInt()
    fun swapped(): CanvasSpec = copy(width = height, height = width)
}
data class Preset(val name: String, val category: String, val canvas: CanvasSpec)
object Presets {
    private fun px(name: String, w: Int, h: Int) = Preset(name, "Social", CanvasSpec(w.toDouble(),h.toDouble(),UnitOfMeasure.PX))
    private fun mm(name: String, category: String, w: Double, h: Double) = Preset(name,category,CanvasSpec(w,h,UnitOfMeasure.MM))
    val all = listOf(
        mm("NFC landscape","Cards",86.0,54.0), mm("NFC portrait","Cards",54.0,86.0),
        mm("Calling card","Cards",84.0,54.0), mm("A4","Print",210.0,297.0),
        mm("A3","Print",297.0,420.0), mm("A5","Print",148.0,210.0), mm("A6","Print",105.0,148.0),
        mm("US Letter","Print",215.9,279.4), mm("2 inch sticker","Stickers",50.8,50.8),
        mm("3 inch sticker","Stickers",76.2,76.2), mm("Wedding invitation","Print",127.0,177.8),
        px("Instagram post",1080,1080),px("Instagram portrait",1080,1350),px("Instagram story/reel",1080,1920),
        px("Facebook post",1200,630),px("Facebook cover",820,360),px("Facebook story/reel",1080,1920),
        px("YouTube thumbnail",1280,720),px("YouTube banner",2560,1440),px("TikTok",1080,1920),
        px("Pinterest pin",1000,1500)
    )
}
