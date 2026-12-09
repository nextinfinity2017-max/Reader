package com.roudaki.reader

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class ReaderSurface(ctx: Context) : View(ctx) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 23f
        typeface = Typeface.create("serif", Typeface.NORMAL)
    }
    private val controlFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xB0A0A0A0.toInt()
        style = Paint.Style.FILL
    }
    private val controlLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE0000000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val mapBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE0000000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val mapFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xEFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val mapViewport = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99000000.toInt()
        style = Paint.Style.FILL
    }

    private var renderer: PdfRenderer? = null
    private var bitmap: Bitmap? = null
    private var chunks = listOf<String>()
    private var count = 1
    private var page = 0
    private var zoom = 1f
    private var dx = 0f
    private var dy = 0f
    private var key = ""
    private var scrub = false
    private var pinching = false
    private var showMap = false
    private var dist = 0f
    private var baseZoom = 1f
    private var oldX = 0f
    private var oldY = 0f
    private var moved = false

    private val pref get() = context.getSharedPreferences("positions", 0)

    fun setPdf(r: PdfRenderer, k: String) {
        renderer = r
        key = k
        count = r.pageCount.coerceAtLeast(1)
        restore()
        renderPage()
        invalidate()
    }

    fun setText(s: String, k: String) {
        key = k
        chunks = s.replace("\r", "").split("\n").chunked(38).map { it.joinToString("\n") }.ifEmpty { listOf("") }
        count = chunks.size
        restore()
        invalidate()
    }

    private fun restore() {
        page = pref.getInt(key + "p", 0).coerceIn(0, count - 1)
        zoom = pref.getFloat(key + "z", 1f).coerceIn(1f, 5f)
        dx = pref.getFloat(key + "x", 0f)
        dy = pref.getFloat(key + "y", 0f)
    }

    private fun save() {
        pref.edit()
            .putInt(key + "p", page)
            .putFloat(key + "z", zoom)
            .putFloat(key + "x", dx)
            .putFloat(key + "y", dy)
            .apply()
    }

    private fun renderPage() {
        val r = renderer ?: return
        if (width <= 0 || height <= 0) return
        try {
            val p = r.openPage(page)
            val scale = min(width.toFloat() / p.width, height.toFloat() / p.height).coerceAtLeast(.1f)
            val w = (p.width * scale).toInt().coerceAtLeast(1)
            val h = (p.height * scale).toInt().coerceAtLeast(1)
            bitmap?.recycle()
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            p.render(bitmap!!, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            p.close()
        } catch (_: Exception) { }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (renderer != null) renderPage()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.WHITE)
        val save = c.save()
        c.translate(dx, dy)
        c.scale(zoom, zoom)
        val b = bitmap
        if (b != null) {
            c.drawBitmap(b, (width - b.width) / 2f, (height - b.height) / 2f, ink)
        } else if (chunks.isNotEmpty()) {
            var y = 48f
            chunks.getOrNull(page).orEmpty().split("\n").forEach { line ->
                val words = line.split(Regex("\\s+"))
                var part = ""
                words.forEach { word ->
                    val test = if (part.isEmpty()) word else "$part $word"
                    if (ink.measureText(test) > width - 74 && part.isNotEmpty()) {
                        c.drawText(part, 25f, y, ink)
                        y += 32
                        part = word
                    } else part = test
                }
                if (part.isNotEmpty()) {
                    c.drawText(part, 25f, y, ink)
                    y += 32
                }
            }
        }
        c.restoreToCount(save)
        drawControls(c)
        if (showMap && zoom > 1.01f) drawPositionMap(c)
    }

    private fun drawControls(c: Canvas) {
        val x = width - 32f
        val top = height * .30f
        val bottom = height * .70f
        val radius = 20f

        c.drawCircle(x, top, radius, controlFill)
        c.drawLine(x - 8, top + 3, x, top - 6, controlLine)
        c.drawLine(x, top - 6, x + 8, top + 3, controlLine)

        val trackTop = top + 32f
        val trackBottom = bottom - 32f
        c.drawRoundRect(x - 4.5f, trackTop, x + 4.5f, trackBottom, 5f, 5f, controlFill)
        val fraction = if (count <= 1) 0f else page.toFloat() / (count - 1)
        val thumbY = trackTop + (trackBottom - trackTop) * fraction
        c.drawCircle(x, thumbY, 10f, controlFill)
        c.drawCircle(x, thumbY, 10f, controlLine)

        c.drawCircle(x, bottom, radius, controlFill)
        c.drawLine(x - 8, bottom - 3, x, bottom + 6, controlLine)
        c.drawLine(x, bottom + 6, x + 8, bottom - 3, controlLine)
    }

    private fun drawPositionMap(c: Canvas) {
        val mapW = 104f
        val mapH = 70f
        val left = width - mapW - 18f
        val top = height - mapH - 18f
        val right = left + mapW
        val bottom = top + mapH

        c.drawRoundRect(left, top, right, bottom, 4f, 4f, mapFill)
        c.drawRoundRect(left, top, right, bottom, 4f, 4f, mapBorder)

        val maxX = ((zoom - 1f) * width / 2f).coerceAtLeast(1f)
        val maxY = ((zoom - 1f) * height / 2f).coerceAtLeast(1f)
        val nx = (dx / maxX).coerceIn(-1f, 1f)
        val ny = (dy / maxY).coerceIn(-1f, 1f)
        val centerX = (left + right) / 2f - nx * (mapW - 24f) / 2f
        val centerY = (top + bottom) / 2f - ny * (mapH - 20f) / 2f
        val viewW = (mapW / zoom).coerceIn(18f, mapW - 8f)
        val viewH = (mapH / zoom).coerceIn(14f, mapH - 8f)
        c.drawRoundRect(
            centerX - viewW / 2f, centerY - viewH / 2f,
            centerX + viewW / 2f, centerY + viewH / 2f,
            2f, 2f, mapViewport
        )
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val controlX = e.x >= width - 62f
        val top = height * .30f
        val bottom = height * .70f

        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                oldX = e.x
                oldY = e.y
                moved = false
                scrub = controlX && e.y > top + 24f && e.y < bottom - 24f
                if (controlX && !scrub) {
                    if (e.y <= top + 25f) movePage(-1)
                    else if (e.y >= bottom - 25f) movePage(1)
                } else if (scrub) {
                    updateScrub(e.y, top, bottom)
                }
                showMap = false
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.pointerCount >= 2) {
                    dist = distance(e)
                    baseZoom = zoom
                    pinching = true
                    showMap = true
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val d = distance(e)
                    if (dist > 0f) zoom = (baseZoom * d / dist).coerceIn(1f, 5f)
                    pinching = true
                    showMap = zoom > 1.01f
                } else if (scrub) {
                    updateScrub(e.y, top, bottom)
                } else if (zoom > 1f && !controlX) {
                    val mx = e.x - oldX
                    val my = e.y - oldY
                    if (abs(mx) + abs(my) > 1f) {
                        dx += mx
                        dy += my
                        moved = true
                        showMap = true
                    }
                }
                oldX = e.x
                oldY = e.y
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                save()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                save()
                scrub = false
                pinching = false
                showMap = false
                moved = false
                invalidate()
                return true
            }
        }
        return true
    }

    private fun updateScrub(y: Float, top: Float, bottom: Float) {
        val trackTop = top + 32f
        val trackBottom = bottom - 32f
        val q = ((y - trackTop) / (trackBottom - trackTop)).coerceIn(0f, 1f)
        setPage((q * (count - 1)).roundToInt())
    }

    private fun distance(e: MotionEvent) =
        hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    private fun movePage(delta: Int) = setPage((page + delta).coerceIn(0, count - 1))

    private fun setPage(p: Int) {
        if (p != page) {
            page = p
            if (renderer != null) renderPage()
            save()
            invalidate()
        }
    }
}