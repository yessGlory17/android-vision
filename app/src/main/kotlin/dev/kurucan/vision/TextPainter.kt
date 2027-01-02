package dev.kurucan.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.ceil

class Tex(val id: Int, val width: Int, val height: Int)

enum class Glyph { APPS, ENVIRONMENT, SETTINGS, EXIT, CLOSE, BACK, ROTATE, MINUS, PLUS, NEAR, FAR, CORNER, CINEMA, ARRANGE, RECENTER, IMMERSE, MIC, ASSISTANT, NEXT, SPEAKER, SILENCE, WAKE, SEARCH, CHAT, HISTORY, CLIPBOARD, LINK }

/** Renders text and icons into textures; the same text is never rendered twice. */
class TextPainter(context: Context) {
    private val font = context.resources.getFont(R.font.inter)
    private val cache = LinkedHashMap<String, Tex>(64, 0.75f, true)
    /** Called on GL thread with every live panel, including hidden panels. */
    fun trim(pinned:Set<Int>,budget:Int=400) {
        if(cache.size<=budget) return
        val remove=TextureRetention.evictable(cache.values.map { it.id },pinned,budget).toSet()
        val iterator=cache.entries.iterator()
        while(iterator.hasNext()) {
            val item=iterator.next()
            if(item.value.id in remove) { Gl.delete(item.value.id); iterator.remove() }
        }
    }
    val needsTrim get()=cache.size>400
    private val glyphs = HashMap<Glyph, Tex>()

    fun text(value: String, weight: Int = 500, maxEm: Float = 40f): Tex = cache.getOrPut("$weight|$maxEm|$value") { transientText(value,weight,maxEm) }

    /** Caller owns this texture; used for transient typed query text. */
    fun transientText(value:String,weight:Int=500,maxEm:Float=40f):Tex {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            fontVariationSettings = "'wght' $weight"
            textSize = PX
            color = Color.WHITE
            setShadowLayer(3f, 0f, 1f, 0xA6000000.toInt())
        }
        val line = TextUtils.ellipsize(value, paint, maxEm * PX, TextUtils.TruncateAt.END).toString()
        val m = paint.fontMetrics
        val bitmap = Bitmap.createBitmap(
            ceil(paint.measureText(line)).toInt().coerceAtLeast(1) + SpatialTypography.TEXT_PADDING, ceil(m.descent - m.ascent).toInt(), Bitmap.Config.ARGB_8888,
        )
        Canvas(bitmap).drawText(line, 8f, -m.ascent, paint)
        return upload(bitmap)
    }

    fun glyph(glyph: Glyph): Tex = glyphs.getOrPut(glyph) {
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fill = Paint(line).apply { style = Paint.Style.FILL }
        when (glyph) {
            Glyph.SEARCH -> {
                c.drawCircle(40f,40f,24f,line)
                c.drawLine(58f,58f,80f,80f,line)
            }
            Glyph.CHAT -> {
                c.drawPath(Path().apply { moveTo(20f,20f); lineTo(76f,20f); quadTo(84f,20f,84f,28f); lineTo(84f,62f); quadTo(84f,70f,76f,70f); lineTo(40f,70f); lineTo(20f,84f); lineTo(20f,70f); quadTo(12f,70f,12f,62f); lineTo(12f,28f); quadTo(12f,20f,20f,20f); close() },line)
                c.drawLine(28f,38f,68f,38f,line); c.drawLine(28f,52f,55f,52f,line)
            }
            Glyph.HISTORY -> {
                c.drawArc(17f,17f,79f,79f,-130f,290f,false,line)
                c.drawPath(Path().apply { moveTo(15f,15f); lineTo(15f,38f); lineTo(38f,38f) },line)
                c.drawPath(Path().apply { moveTo(48f,30f); lineTo(48f,49f); lineTo(62f,58f) },line)
            }
            Glyph.CLIPBOARD -> {
                c.drawRoundRect(23f,25f,81f,83f,7f,7f,line)
                c.drawRoundRect(14f,13f,62f,66f,7f,7f,line)
            }
            Glyph.LINK -> {
                c.drawRoundRect(10f,31f,54f,65f,16f,16f,line)
                c.drawRoundRect(42f,31f,86f,65f,16f,16f,line)
                c.drawLine(35f,48f,61f,48f,line)
            }
            Glyph.APPS -> for (i in 0..8) c.drawCircle(24f + i % 3 * 24, 24f + i / 3 * 24, 8.5f, fill)
            Glyph.ENVIRONMENT -> {
                c.drawPath(Path().apply { moveTo(10f, 76f); lineTo(38f, 32f); lineTo(54f, 56f); lineTo(64f, 44f); lineTo(86f, 76f); close() }, fill)
                c.drawCircle(70f, 26f, 9f, fill)
            }
            Glyph.SETTINGS -> for ((y, x) in listOf(26f to 62f, 48f to 34f, 70f to 56f)) {
                c.drawLine(16f, y, 80f, y, line)
                c.drawCircle(x, y, 11f, fill)
            }
            Glyph.EXIT -> {
                c.drawPath(Path().apply { moveTo(50f, 18f); lineTo(22f, 18f); lineTo(22f, 78f); lineTo(50f, 78f) }, line)
                c.drawLine(42f, 48f, 80f, 48f, line)
                c.drawPath(Path().apply { moveTo(66f, 33f); lineTo(81f, 48f); lineTo(66f, 63f) }, line)
            }
            Glyph.CLOSE -> { c.drawLine(30f, 30f, 66f, 66f, line); c.drawLine(66f, 30f, 30f, 66f, line) }
            Glyph.BACK -> c.drawPath(Path().apply { moveTo(56f, 26f); lineTo(34f, 48f); lineTo(56f, 70f) }, line)
            Glyph.ROTATE -> {
                c.drawArc(24f, 24f, 72f, 72f, -50f, 290f, false, line)
                c.drawPath(Path().apply { moveTo(64f, 14f); lineTo(64f, 31f); lineTo(81f, 31f) }, line)
            }
            Glyph.FAR, Glyph.NEAR -> {
                // Frame shrinking in perspective: far = arrow up, near = arrow down.
                val up = glyph == Glyph.FAR
                c.drawLine(48f, 26f, 48f, 70f, line)
                val tip = if (up) 26f else 70f
                val back = if (up) 42f else 54f
                c.drawPath(Path().apply { moveTo(32f, back); lineTo(48f, tip); lineTo(64f, back) }, line)
                c.drawLine(if (up) 34f else 24f, if (up) 14f else 82f, if (up) 62f else 72f, if (up) 14f else 82f, line)
            }
            Glyph.CORNER -> {
                c.drawLine(23f, 23f, 73f, 73f, line)
                c.drawPath(Path().apply { moveTo(23f,43f); lineTo(23f,23f); lineTo(43f,23f) },line)
                c.drawPath(Path().apply { moveTo(53f,73f); lineTo(73f,73f); lineTo(73f,53f) },line)
            }
            Glyph.MINUS -> c.drawLine(28f, 48f, 68f, 48f, line)
            Glyph.CINEMA -> {
                c.drawRoundRect(10f, 22f, 86f, 66f, 8f, 8f, line)
                c.drawPath(Path().apply { moveTo(41f, 33f); lineTo(41f, 55f); lineTo(59f, 44f); close() }, fill)
                c.drawLine(32f, 79f, 64f, 79f, line)
            }
            Glyph.ARRANGE -> {
                c.drawRoundRect(8f, 34f, 28f, 66f, 5f, 5f, line)
                c.drawRoundRect(36f, 26f, 60f, 62f, 5f, 5f, line)
                c.drawRoundRect(68f, 34f, 88f, 66f, 5f, 5f, line)
                c.drawArc(android.graphics.RectF(14f, 52f, 82f, 84f), 20f, 140f, false, line)
            }
            Glyph.RECENTER -> {
                c.drawCircle(48f, 48f, 22f, line)
                c.drawCircle(48f, 48f, 6f, fill)
                for ((x1, y1, x2, y2) in listOf(listOf(48f, 8f, 48f, 22f), listOf(48f, 74f, 48f, 88f), listOf(8f, 48f, 22f, 48f), listOf(74f, 48f, 88f, 48f)))
                    c.drawLine(x1, y1, x2, y2, line)
            }
            Glyph.IMMERSE -> {
                c.drawCircle(48f, 48f, 32f, line)
                c.drawArc(android.graphics.RectF(22f, 22f, 74f, 74f), 90f, 180f, true, fill)
            }
            Glyph.NEXT -> c.drawPath(Path().apply { moveTo(40f, 26f); lineTo(62f, 48f); lineTo(40f, 70f) }, line)
            Glyph.ASSISTANT -> {
                c.drawPath(Path().apply { moveTo(48f, 10f); lineTo(58f, 36f); lineTo(84f, 48f); lineTo(58f, 60f); lineTo(48f, 86f); lineTo(38f, 60f); lineTo(12f, 48f); lineTo(38f, 36f); close() }, line)
            }
            Glyph.SPEAKER, Glyph.SILENCE -> {
                c.drawPath(Path().apply { moveTo(14f, 36f); lineTo(30f, 36f); lineTo(48f, 20f); lineTo(48f, 76f); lineTo(30f, 60f); lineTo(14f, 60f); close() }, line)
                if (glyph == Glyph.SPEAKER) {
                    c.drawArc(42f, 29f, 72f, 67f, -65f, 130f, false, line)
                    c.drawArc(37f, 15f, 88f, 81f, -65f, 130f, false, line)
                } else {
                    c.drawLine(62f, 35f, 82f, 61f, line)
                    c.drawLine(82f, 35f, 62f, 61f, line)
                }
            }
            Glyph.WAKE -> {
                c.drawCircle(48f, 48f, 7f, fill)
                for (r in listOf(18f, 32f)) {
                    c.drawArc(48f-r, 48f-r, 48f+r, 48f+r, -55f, 110f, false, line)
                    c.drawArc(48f-r, 48f-r, 48f+r, 48f+r, 125f, 110f, false, line)
                }
            }
            Glyph.MIC -> {
                c.drawRoundRect(36f, 12f, 60f, 58f, 12f, 12f, fill)
                c.drawArc(23f, 26f, 73f, 75f, 0f, 180f, false, line)
                c.drawLine(48f, 75f, 48f, 85f, line)
                c.drawLine(35f, 85f, 61f, 85f, line)
            }
            Glyph.PLUS -> { c.drawLine(28f, 48f, 68f, 48f, line); c.drawLine(48f, 28f, 48f, 68f, line) }
        }
        upload(bitmap)
    }

    private fun upload(bitmap: Bitmap) = Tex(Gl.texture(bitmap), bitmap.width, bitmap.height).also { bitmap.recycle() }

    companion object {
        const val PX = SpatialTypography.TEXT_PX
    }
}
