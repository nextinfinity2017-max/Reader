package com.roudaki.reader

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class ReaderSurface(ctx: Context) : View(ctx) {
    private val handler = Handler(Looper.getMainLooper())
    private fun dp(v: Float) = v * resources.displayMetrics.density

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = dp(23f)
        typeface = Typeface.create("serif", Typeface.NORMAL)
    }
    private val controlFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC777777.toInt()
        style = Paint.Style.FILL
    }
    private val controlLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(2.4f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAA777777.toInt()
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF444444.toInt()
        style = Paint.Style.FILL
    }
    private val mapBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }
    private val mapFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF2FFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val mapViewport = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC555555.toInt()
        style = Paint.Style.FILL
    }
    private val pageBadgeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xEEFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val pageBadgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val pageBadgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = dp(16f)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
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
    private var showPageBadge = false
    private var dist = 0f
    private var baseZoom = 1f
    private var oldX = 0f
    private var oldY = 0f

    private val hideMapTask = Runnable { showMap = false; invalidate() }
    private val hidePageTask = Runnable { showPageBadge = false; invalidate() }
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
        val saveCount = c.save()
        c.translate(dx, dy)
        c.scale(zoom, zoom)
        val b = bitmap
        if (b != null) {
            c.drawBitmap(b, (width - b.width) / 2f, (height - b.height) / 2f, ink)
        } else if (chunks.isNotEmpty()) {
            var y = dp(48f)
            chunks.getOrNull(page).orEmpty().split("\n").forEach { line ->
                val words = line.split(Regex("\\s+"))
                var part = ""
                words.forEach { word ->
                    val test = if (part.isEmpty()) word else "$part $word"
                    if (ink.measureText(test) > width - dp(74f) && part.isNotEmpty()) {
                        c.drawText(part, dp(25f), y, ink)
                        y += dp(32f)
                        part = word
                    } else part = test
                }
                if (part.isNotEmpty()) {
                    c.drawText(part, dp(25f), y, ink)
                    y += dp(32f)
                }
            }
        }
        c.restoreToCount(saveCount)

        drawControls(c)
        if (showMap && zoom > 1.01f) drawPositionMap(c)
        if (showPageBadge) drawPageBadge(c)
    }

    private fun drawControls(c: Canvas) {
        val x = width - dp(29f)
        val top = height * .30f
        val bottom = height * .70f
        val radius = dp(22f)

        c.drawCircle(x, top, radius, controlFill)
        c.drawLine(x - dp(8f), top + dp(3f), x, top - dp(6f), controlLine)
        c.drawLine(x, top - dp(6f), x + dp(8f), top + dp(3f), controlLine)

        val trackTop = top + dp(34f)
        val trackBottom = bottom - dp(34f)
        c.drawRoundRect(x - dp(5f), trackTop, x + dp(5f), trackBottom, dp(5f), dp(5f), trackPaint)
        val fraction = if (count <= 1) 0f else page.toFloat() / (count - 1)
        val thumbY = trackTop + (trackBottom - trackTop) * fraction
        c.drawCircle(x, thumbY, dp(11f), controlFill)
        c.drawCircle(x, thumbY, dp(11f), controlLine)
        c.drawCircle(x, bottom, radius, controlFill)
        c.drawLine(x - dp(8f), bottom - dp(3f), x, bottom + dp(6f), controlLine)
        c.drawLine(x, bottom + dp(6f), x + dp(8f), bottom - dp(3f), controlLine)
    }

    private fun drawPositionMap(c: Canvas) {
        val mapW = dp(112f)
        val mapH = dp(76f)
        val left = width - mapW - dp(16f)
        val top = height - mapH - dp(16f)
        val right = left + mapW
        val bottom = top + mapH

        c.drawRoundRect(left, top, right, bottom, dp(4f), dp(4f), mapFill)
        c.drawRoundRect(left, top, right, bottom, dp(4f), dp(4f), mapBorder)

        // Map the actual rendered page bounds, not the screen dimensions.
        // PDF pages are centered in the view; text pages use the view as
        // their reference area.
        val b = bitmap
        val contentW = (b?.width?.toFloat() ?: width.toFloat()).coerceAtLeast(1f)
        val contentH = (b?.height?.toFloat() ?: height.toFloat()).coerceAtLeast(1f)
        val originX = if (b != null) (width - contentW) / 2f else 0f
        val originY = if (b != null) (height - contentH) / 2f else 0f

        val pageCenterX = (((width / 2f - dx) / zoom) - originX) / contentW
        val pageCenterY = (((height / 2f - dy) / zoom) - originY) / contentH
        val centerX = left + pageCenterX.coerceIn(0f, 1f) * mapW
        val centerY = top + pageCenterY.coerceIn(0f, 1f) * mapH

        val viewW = (mapW * width / (contentW * zoom)).coerceIn(dp(3f), mapW)
        val viewH = (mapH * height / (contentH * zoom)).coerceIn(dp(3f), mapH)
        val halfW = viewW / 2f
        val halfH = viewH / 2f
        val rectLeft = (centerX - halfW).coerceIn(left, right - viewW)
        val rectTop = (centerY - halfH).coerceIn(top, bottom - viewH)

        c.drawRoundRect(
            rectLeft, rectTop, rectLeft + viewW, rectTop + viewH,
            dp(2f), dp(2f), mapViewport
        )
    }

    private fun drawPageBadge(c: Canvas) {
        val label = "صفحه ${page + 1} از $count"
        val cx = width / 2f
        val cy = height - dp(42f)
        val halfW = max(dp(68f), pageBadgeText.measureText(label) / 2f + dp(16f))
        val halfH = dp(20f)
        c.drawRoundRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH, dp(6f), dp(6f), pageBadgeFill)
        c.drawRoundRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH, dp(6f), dp(6f), pageBadgeBorder)
        c.drawText(label, cx, cy + dp(5.5f), pageBadgeText)
    }

    private fun showPageNumberBriefly() {
        showPageBadge = true
        handler.removeCallbacks(hidePageTask)
        handler.postDelayed(hidePageTask, 1500L)
    }

    private fun showMapBriefly() {
        if (zoom <= 1.01f) return
        showMap = true
        handler.removeCallbacks(hideMapTask)
        handler.postDelayed(hideMapTask, 1100L)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val controlWidth = dp(64f)
        val inControlStrip = e.x >= width - controlWidth
        val top = height * .30f
        val bottom = height * .70f
        val arrowHit = dp(32f)

        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                oldX = e.x
                oldY = e.y
                scrub = inControlStrip && e.y > top + arrowHit && e.y < bottom - arrowHit
                if (inControlStrip && !scrub) {
                    if (e.y <= top + arrowHit) movePage(-1)
                    else if (e.y >= bottom - arrowHit) movePage(1)
                } else if (scrub) {
                    updateScrub(e.y, top, bottom)
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.pointerCount >= 2) {
                    dist = distance(e)
                    baseZoom = zoom
                    pinching = true
                    showMapBriefly()
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val d = distance(e)
                    if (dist > 0f) zoom = (baseZoom * d / dist).coerceIn(1f, 5f)
                    pinching = true
                    if (zoom > 1.01f) showMapBriefly()
                } else if (scrub) {
                    updateScrub(e.y, top, bottom)
                } else if (zoom > 1f && !inControlStrip) {
                    val mx = e.x - oldX
                    val my = e.y - oldY
                    if (abs(mx) + abs(my) > dp(1f)) {
                        dx += mx
                        dy += my
                        showMapBriefly()
                    }
                }
                oldX = e.x
                oldY = e.y
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                save()
                showMapBriefly()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                save()
                if (zoom > 1.01f && (pinching || !scrub)) showMapBriefly()
                scrub = false
                pinching = false
                return true
            }
        }
        return true
    }

    private fun updateScrub(y: Float, top: Float, bottom: Float) {
        val trackTop = top + dp(34f)
        val trackBottom = bottom - dp(34f)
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
            showPageNumberBriefly()
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(hideMapTask)
        handler.removeCallbacks(hidePageTask)
        super.onDetachedFromWindow()
    }
}