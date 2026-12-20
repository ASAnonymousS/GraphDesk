package com.example.core.shapes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Base64
import com.example.core.model.AnchorPort
import com.example.core.model.ArrowType
import com.example.core.model.BoundsF
import com.example.core.model.DashStyle
import com.example.core.model.DiagramCell
import com.example.core.model.DiagramPage
import com.example.core.model.EdgeCell
import com.example.core.model.PointFData
import com.example.core.model.RouteMode
import com.example.core.model.TextAlignMode
import com.example.core.model.VertexCell
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Shared vector renderer powered by android.graphics.Canvas so Compose Canvas editing,
 * miniature library thumbnails, PNG bitmaps, and PdfDocument pages share 100% WYSIWYG parity.
 */
object ShapeVectorRenderer {

    private val bitmapCache = object : LinkedHashMap<Int, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?): Boolean = size > 24
    }

    fun parseColorSafe(hex: String?, fallback: Int = Color.TRANSPARENT): Int {
        if (hex.isNullOrBlank() || hex.equals("none", ignoreCase = true)) return Color.TRANSPARENT
        return try {
            val cleaned = if (hex.startsWith("#")) hex else "#$hex"
            when (cleaned.length) {
                4 -> {
                    val r = cleaned[1]
                    val g = cleaned[2]
                    val b = cleaned[3]
                    Color.parseColor("#$r$r$g$g$b$b")
                }
                else -> Color.parseColor(cleaned)
            }
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }

    fun computePageBounds(page: DiagramPage, margin: Float = 40f): BoundsF {
        val visibleLayers = page.visibleLayerIds()
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var hasContent = false

        val vertexMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }

        page.cells.forEach { cell ->
            if (cell.parentId !in visibleLayers && cell.parentId != "1") return@forEach
            when (cell) {
                is VertexCell -> {
                    hasContent = true
                    minX = min(minX, cell.x)
                    minY = min(minY, cell.y)
                    maxX = max(maxX, cell.x + cell.width)
                    maxY = max(maxY, cell.y + cell.height)
                }
                is EdgeCell -> {
                    hasContent = true
                    val pts = resolveEdgeEndpoints(cell, vertexMap)
                    listOf(pts.first, pts.second).plus(cell.waypoints).forEach { p ->
                        minX = min(minX, p.x)
                        minY = min(minY, p.y)
                        maxX = max(maxX, p.x)
                        maxY = max(maxY, p.y)
                    }
                }
            }
        }
        return if (!hasContent) {
            BoundsF(0f, 0f, page.pageWidth.coerceAtMost(600f), page.pageHeight.coerceAtMost(420f))
        } else {
            BoundsF(minX - margin, minY - margin, maxX + margin, maxY + margin)
        }
    }

    fun renderPage(
        canvas: Canvas,
        page: DiagramPage,
        drawLabels: Boolean = true,
    ) {
        val visibleLayers = page.visibleLayerIds()
        val vertexMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }

        // Render layer-by-layer preserving z-order
        val orderedLayers = page.layers.filter { it.visible }.map { it.id }
        val layerRank = orderedLayers.withIndex().associate { it.value to it.index }

        val visibleCells = page.cells.filter { it.parentId in visibleLayers || (orderedLayers.contains("1") && it.parentId.isBlank()) }
            .sortedBy { layerRank[it.parentId] ?: 0 }

        // Pass 1: containers & swimlanes first
        visibleCells.filterIsInstance<VertexCell>().filter { it.style.isContainer }.forEach {
            drawVertex(canvas, it, drawLabels)
        }
        // Pass 2: edges
        visibleCells.filterIsInstance<EdgeCell>().forEach {
            drawEdge(canvas, it, vertexMap, drawLabels)
        }
        // Pass 3: regular vertices
        visibleCells.filterIsInstance<VertexCell>().filterNot { it.style.isContainer }.forEach {
            drawVertex(canvas, it, drawLabels)
        }
    }

    fun drawShapePreview(canvas: Canvas, shapeDef: ShapeDef, width: Float, height: Float) {
        val pad = min(width, height) * 0.08f
        val availW = (width - pad * 2f).coerceAtLeast(10f)
        val availH = (height - pad * 2f).coerceAtLeast(10f)
        val scale = min(availW / shapeDef.defaultWidth, availH / shapeDef.defaultHeight)
        val w = shapeDef.defaultWidth * scale
        val h = shapeDef.defaultHeight * scale
        val vx = (width - w) / 2f
        val vy = (height - h) / 2f
        val cell = VertexCell(
            id = "preview",
            value = "",
            x = vx,
            y = vy,
            width = w,
            height = h,
            style = shapeDef.toCellStyle().copy(strokeWidth = 1.9f / scale.coerceAtLeast(0.25f)),
        )
        canvas.save()
        drawVertex(canvas, cell, drawLabel = false, overrideStrokePx = 1.9f)
        canvas.restore()
    }

    fun drawVertex(
        canvas: Canvas,
        cell: VertexCell,
        drawLabel: Boolean = true,
        overrideStrokePx: Float? = null,
    ) {
        val s = cell.style
        val alpha = (s.opacity * 255f).toInt().coerceIn(10, 255)
        val fillColor = applyAlpha(parseColorSafe(s.fillColor, Color.TRANSPARENT), alpha)
        val strokeColor = applyAlpha(parseColorSafe(s.strokeColor, Color.TRANSPARENT), alpha)
        val strokeWidth = overrideStrokePx ?: s.strokeWidth

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            this.strokeWidth = strokeWidth
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            pathEffect = when (s.dashStyle) {
                DashStyle.SOLID -> null
                DashStyle.DASHED -> DashPathEffect(floatArrayOf(strokeWidth * 4.5f, strokeWidth * 2.8f), 0f)
                DashStyle.DOTTED -> DashPathEffect(floatArrayOf(strokeWidth * 1.1f, strokeWidth * 2.4f), 0f)
            }
        }

        val rect = RectF(cell.x, cell.y, cell.x + cell.width, cell.y + cell.height)
        canvas.save()
        if (cell.rotation != 0f) {
            canvas.rotate(cell.rotation, rect.centerX(), rect.centerY())
        }

        if (s.shadow && fillColor != Color.TRANSPARENT) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(30, 15, 23, 42)
            }
            val sr = RectF(rect).apply { offset(3f, 4f) }
            canvas.drawRoundRect(sr, if (s.rounded) 12f else 4f, if (s.rounded) 12f else 4f, shadowPaint)
        }

        val hasFill = fillColor != Color.TRANSPARENT
        val hasStroke = strokeColor != Color.TRANSPARENT && strokeWidth > 0f

        when (s.shapeKey) {
            "text", "heading", "label_plain" -> {
                if (hasFill) canvas.drawRect(rect, fillPaint)
            }
            "ellipse", "circle", "use_case", "er_attribute", "er_key_attr", "bpmn_start" -> {
                if (hasFill) canvas.drawOval(rect, fillPaint)
                if (hasStroke) canvas.drawOval(rect, strokePaint)
            }
            "er_multi_attr", "bpmn_intermediate" -> {
                if (hasFill) canvas.drawOval(rect, fillPaint)
                if (hasStroke) {
                    canvas.drawOval(rect, strokePaint)
                    val inner = insetRect(rect, min(rect.width(), rect.height()) * 0.1f)
                    canvas.drawOval(inner, strokePaint)
                }
            }
            "bpmn_end" -> {
                if (hasFill) canvas.drawOval(rect, fillPaint)
                if (hasStroke) {
                    val thick = Paint(strokePaint).apply { this.strokeWidth = strokeWidth * 2.1f }
                    canvas.drawOval(rect, thick)
                }
            }
            "bpmn_timer" -> {
                if (hasFill) canvas.drawOval(rect, fillPaint)
                if (hasStroke) {
                    canvas.drawOval(rect, strokePaint)
                    canvas.drawOval(insetRect(rect, rect.width() * 0.1f), strokePaint)
                    val cx = rect.centerX()
                    val cy = rect.centerY()
                    val r = min(rect.width(), rect.height()) * 0.24f
                    canvas.drawLine(cx, cy, cx, cy - r, strokePaint)
                    canvas.drawLine(cx, cy, cx + r * 0.7f, cy + r * 0.25f, strokePaint)
                }
            }
            "bpmn_message", "icon_mail" -> {
                if (s.shapeKey == "bpmn_message") {
                    if (hasFill) canvas.drawOval(rect, fillPaint)
                    if (hasStroke) canvas.drawOval(rect, strokePaint)
                    val env = insetRect(rect, rect.width() * 0.22f, rect.height() * 0.3f)
                    canvas.drawRect(env, strokePaint)
                    canvas.drawLine(env.left, env.top, env.centerX(), env.centerY() + env.height() * 0.1f, strokePaint)
                    canvas.drawLine(env.right, env.top, env.centerX(), env.centerY() + env.height() * 0.1f, strokePaint)
                } else {
                    if (hasFill) canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
                    if (hasStroke) {
                        canvas.drawRoundRect(rect, 6f, 6f, strokePaint)
                        canvas.drawLine(rect.left + 3f, rect.top + 3f, rect.centerX(), rect.centerY() + 4f, strokePaint)
                        canvas.drawLine(rect.right - 3f, rect.top + 3f, rect.centerX(), rect.centerY() + 4f, strokePaint)
                    }
                }
            }
            "diamond", "decision", "er_relationship", "er_ident_rel", "bpmn_gw_xor", "bpmn_gw_and", "bpmn_gw_or", "sort_shape" -> {
                val p = diamondPath(rect)
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) {
                    canvas.drawPath(p, strokePaint)
                    when (s.shapeKey) {
                        "er_ident_rel" -> canvas.drawPath(diamondPath(insetRect(rect, min(rect.width(), rect.height()) * 0.12f)), strokePaint)
                        "bpmn_gw_xor" -> {
                            val d = min(rect.width(), rect.height()) * 0.16f
                            val thick = Paint(strokePaint).apply { this.strokeWidth = strokeWidth * 1.4f }
                            canvas.drawLine(rect.centerX() - d, rect.centerY() - d, rect.centerX() + d, rect.centerY() + d, thick)
                            canvas.drawLine(rect.centerX() + d, rect.centerY() - d, rect.centerX() - d, rect.centerY() + d, thick)
                        }
                        "bpmn_gw_and" -> {
                            val d = min(rect.width(), rect.height()) * 0.18f
                            val thick = Paint(strokePaint).apply { this.strokeWidth = strokeWidth * 1.4f }
                            canvas.drawLine(rect.centerX() - d, rect.centerY(), rect.centerX() + d, rect.centerY(), thick)
                            canvas.drawLine(rect.centerX(), rect.centerY() - d, rect.centerX(), rect.centerY() + d, thick)
                        }
                        "bpmn_gw_or" -> {
                            val r = min(rect.width(), rect.height()) * 0.18f
                            val thick = Paint(strokePaint).apply { this.strokeWidth = strokeWidth * 1.4f }
                            canvas.drawCircle(rect.centerX(), rect.centerY(), r, thick)
                        }
                        "sort_shape" -> canvas.drawLine(rect.left + 2f, rect.centerY(), rect.right - 2f, rect.centerY(), strokePaint)
                    }
                }
            }
            "triangle", "extract_shape" -> {
                val p = Path().apply {
                    moveTo(rect.centerX(), rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "merge_shape" -> {
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(rect.right, rect.top)
                    lineTo(rect.centerX(), rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "right_triangle" -> {
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "parallelogram", "data_io" -> {
                val skew = rect.width() * 0.16f
                val p = Path().apply {
                    moveTo(rect.left + skew, rect.top)
                    lineTo(rect.right, rect.top)
                    lineTo(rect.right - skew, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "trapezoid" -> {
                val skew = rect.width() * 0.16f
                val p = Path().apply {
                    moveTo(rect.left + skew, rect.top)
                    lineTo(rect.right - skew, rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "pentagon" -> {
                val p = regularPolygon(rect, 5, -PI / 2)
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "hexagon", "preparation" -> {
                val p = hexagonPath(rect)
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "octagon" -> {
                val p = regularPolygon(rect, 8, PI / 8)
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "star4" -> drawStar(canvas, rect, 4, 0.36f, fillPaint, strokePaint, hasFill, hasStroke)
            "star5" -> drawStar(canvas, rect, 5, 0.42f, fillPaint, strokePaint, hasFill, hasStroke)
            "star6" -> drawStar(canvas, rect, 6, 0.48f, fillPaint, strokePaint, hasFill, hasStroke)
            "star8" -> drawStar(canvas, rect, 8, 0.56f, fillPaint, strokePaint, hasFill, hasStroke)
            "cross_shape" -> {
                val p = crossPath(rect)
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "cylinder", "database", "data_store", "cloud_db", "bpmn_data_store", "el_tank" -> {
                drawCylinder(canvas, rect, fillPaint, strokePaint, hasFill, hasStroke)
            }
            "cube", "deploy_node" -> {
                drawCube(canvas, rect, fillPaint, strokePaint, hasFill, hasStroke)
            }
            "cloud", "cloud_cluster", "idea_cloud" -> {
                val p = cloudPath(rect)
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "document", "multi_document", "bpmn_data_object" -> {
                if (s.shapeKey == "multi_document") {
                    val back = RectF(rect.left + 8f, rect.top, rect.right, rect.bottom - 8f)
                    val dpBack = documentPath(back)
                    if (hasFill) canvas.drawPath(dpBack, fillPaint)
                    if (hasStroke) canvas.drawPath(dpBack, strokePaint)
                    val front = RectF(rect.left, rect.top + 8f, rect.right - 8f, rect.bottom)
                    val dpFront = documentPath(front)
                    if (hasFill) canvas.drawPath(dpFront, fillPaint)
                    if (hasStroke) canvas.drawPath(dpFront, strokePaint)
                } else {
                    val dp = documentPath(rect)
                    if (hasFill) canvas.drawPath(dp, fillPaint)
                    if (hasStroke) canvas.drawPath(dp, strokePaint)
                }
            }
            "note", "uml_note", "uml_artifact" -> {
                val fold = min(rect.width(), rect.height()) * 0.22f
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(rect.right - fold, rect.top)
                    lineTo(rect.right, rect.top + fold)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) {
                    canvas.drawPath(p, strokePaint)
                    val fp = Path().apply {
                        moveTo(rect.right - fold, rect.top)
                        lineTo(rect.right - fold, rect.top + fold)
                        lineTo(rect.right, rect.top + fold)
                    }
                    canvas.drawPath(fp, strokePaint)
                }
            }
            "callout" -> {
                val bodyBottom = rect.bottom - rect.height() * 0.22f
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(rect.right, rect.top)
                    lineTo(rect.right, bodyBottom)
                    lineTo(rect.left + rect.width() * 0.42f, bodyBottom)
                    lineTo(rect.left + rect.width() * 0.22f, rect.bottom)
                    lineTo(rect.left + rect.width() * 0.26f, bodyBottom)
                    lineTo(rect.left, bodyBottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "terminator", "pill", "mm_central", "mm_branch" -> {
                val r = min(rect.width(), rect.height()) / 2f
                if (hasFill) canvas.drawRoundRect(rect, r, r, fillPaint)
                if (hasStroke) canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            "subprocess", "bpmn_subprocess" -> {
                val r = if (s.rounded) 10f else 0f
                if (hasFill) canvas.drawRoundRect(rect, r, r, fillPaint)
                if (hasStroke) {
                    canvas.drawRoundRect(rect, r, r, strokePaint)
                    val pad = rect.width() * 0.09f
                    canvas.drawLine(rect.left + pad, rect.top, rect.left + pad, rect.bottom, strokePaint)
                    canvas.drawLine(rect.right - pad, rect.top, rect.right - pad, rect.bottom, strokePaint)
                }
            }
            "uml_actor" -> {
                drawActor(canvas, rect, strokePaint)
            }
            "uml_component" -> {
                val body = RectF(rect.left + 8f, rect.top, rect.right, rect.bottom)
                if (hasFill) canvas.drawRect(body, fillPaint)
                if (hasStroke) canvas.drawRect(body, strokePaint)
                val t1 = RectF(rect.left, rect.top + rect.height() * 0.2f, rect.left + 18f, rect.top + rect.height() * 0.36f)
                val t2 = RectF(rect.left, rect.top + rect.height() * 0.6f, rect.left + 18f, rect.top + rect.height() * 0.76f)
                if (hasFill) {
                    canvas.drawRect(t1, fillPaint)
                    canvas.drawRect(t2, fillPaint)
                }
                if (hasStroke) {
                    canvas.drawRect(t1, strokePaint)
                    canvas.drawRect(t2, strokePaint)
                }
            }
            "package_box", "folder", "tab_container" -> {
                val tabH = min(20f, rect.height() * 0.22f)
                val tabW = rect.width() * 0.42f
                val body = RectF(rect.left, rect.top + tabH, rect.right, rect.bottom)
                val tab = RectF(rect.left, rect.top, rect.left + tabW, rect.top + tabH + 2f)
                if (hasFill) {
                    canvas.drawRect(tab, fillPaint)
                    canvas.drawRect(body, fillPaint)
                }
                if (hasStroke) {
                    canvas.drawRect(tab, strokePaint)
                    canvas.drawRect(body, strokePaint)
                }
            }
            "swimlane", "pool", "seq_frame", "wf_browser" -> {
                val headerH = min(28f, rect.height() * 0.25f)
                if (hasFill) canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
                val headerFill = Paint(fillPaint).apply { color = darken(if (hasFill) fillColor else Color.parseColor("#E2E8F0"), 0.93f) }
                canvas.drawRect(rect.left, rect.top, rect.right, rect.top + headerH, headerFill)
                if (hasStroke) {
                    canvas.drawRoundRect(rect, 4f, 4f, strokePaint)
                    canvas.drawLine(rect.left, rect.top + headerH, rect.right, rect.top + headerH, strokePaint)
                    if (s.shapeKey == "wf_browser") {
                        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8") }
                        canvas.drawCircle(rect.left + 12f, rect.top + headerH / 2f, 3.2f, dotPaint)
                        canvas.drawCircle(rect.left + 22f, rect.top + headerH / 2f, 3.2f, dotPaint)
                        canvas.drawCircle(rect.left + 32f, rect.top + headerH / 2f, 3.2f, dotPaint)
                    }
                }
            }
            "table_box", "cross_table" -> {
                if (hasFill) canvas.drawRect(rect, fillPaint)
                if (hasStroke) {
                    canvas.drawRect(rect, strokePaint)
                    for (i in 1..2) {
                        val y = rect.top + rect.height() * i / 3f
                        val x = rect.left + rect.width() * i / 3f
                        canvas.drawLine(rect.left, y, rect.right, y, strokePaint)
                        canvas.drawLine(x, rect.top, x, rect.bottom, strokePaint)
                    }
                }
            }
            "internal_storage" -> {
                if (hasFill) canvas.drawRect(rect, fillPaint)
                if (hasStroke) {
                    canvas.drawRect(rect, strokePaint)
                    val ox = min(18f, rect.width() * 0.22f)
                    val oy = min(18f, rect.height() * 0.24f)
                    canvas.drawLine(rect.left + ox, rect.top, rect.left + ox, rect.bottom, strokePaint)
                    canvas.drawLine(rect.left, rect.top + oy, rect.right, rect.top + oy, strokePaint)
                }
            }
            "delay" -> {
                val r = rect.height() / 2f
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(rect.right - r, rect.top)
                    arcTo(RectF(rect.right - r * 2f, rect.top, rect.right, rect.bottom), -90f, 180f)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "arrow_right", "arrow_left", "arrow_up", "arrow_down" -> {
                val p = blockArrowPath(rect, s.shapeKey)
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "arrow_double" -> {
                val head = min(rect.width() * 0.22f, rect.height() * 0.55f)
                val barT = rect.top + rect.height() * 0.28f
                val barB = rect.bottom - rect.height() * 0.28f
                val p = Path().apply {
                    moveTo(rect.left, rect.centerY())
                    lineTo(rect.left + head, rect.top)
                    lineTo(rect.left + head, barT)
                    lineTo(rect.right - head, barT)
                    lineTo(rect.right - head, rect.top)
                    lineTo(rect.right, rect.centerY())
                    lineTo(rect.right - head, rect.bottom)
                    lineTo(rect.right - head, barB)
                    lineTo(rect.left + head, barB)
                    lineTo(rect.left + head, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "chevron", "arrow_notched" -> {
                val indent = min(22f, rect.width() * 0.22f)
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(rect.right - indent, rect.top)
                    lineTo(rect.right, rect.centerY())
                    lineTo(rect.right - indent, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    lineTo(rect.left + indent, rect.centerY())
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "shield_shape", "cloud_iam" -> {
                val p = Path().apply {
                    moveTo(rect.centerX(), rect.top)
                    lineTo(rect.right, rect.top + rect.height() * 0.16f)
                    cubicTo(rect.right, rect.top + rect.height() * 0.65f, rect.centerX() + rect.width() * 0.2f, rect.bottom * 0.96f, rect.centerX(), rect.bottom)
                    cubicTo(rect.centerX() - rect.width() * 0.2f, rect.bottom * 0.96f, rect.left, rect.top + rect.height() * 0.65f, rect.left, rect.top + rect.height() * 0.16f)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "heart_shape" -> {
                val p = Path().apply {
                    val w = rect.width()
                    val h = rect.height()
                    moveTo(rect.centerX(), rect.bottom)
                    cubicTo(rect.left - w * 0.1f, rect.top + h * 0.55f, rect.left + w * 0.15f, rect.top, rect.centerX(), rect.top + h * 0.28f)
                    cubicTo(rect.right - w * 0.15f, rect.top, rect.right + w * 0.1f, rect.top + h * 0.55f, rect.centerX(), rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "state_initial" -> {
                canvas.drawOval(rect, Paint(fillPaint).apply { color = strokeColor })
            }
            "state_final" -> {
                canvas.drawOval(rect, strokePaint)
                canvas.drawOval(insetRect(rect, rect.width() * 0.24f), Paint(fillPaint).apply { color = strokeColor })
            }
            "lifeline" -> {
                val boxH = min(46f, rect.height() * 0.36f)
                val head = RectF(rect.left, rect.top, rect.right, rect.top + boxH)
                if (hasFill) canvas.drawRoundRect(head, 6f, 6f, fillPaint)
                if (hasStroke) {
                    canvas.drawRoundRect(head, 6f, 6f, strokePaint)
                    val dash = Paint(strokePaint).apply {
                        pathEffect = DashPathEffect(floatArrayOf(6f, 5f), 0f)
                    }
                    canvas.drawLine(rect.centerX(), head.bottom, rect.centerX(), rect.bottom, dash)
                }
            }
            "er_weak_entity" -> {
                if (hasFill) canvas.drawRect(rect, fillPaint)
                if (hasStroke) {
                    canvas.drawRect(rect, strokePaint)
                    canvas.drawRect(insetRect(rect, 5f), strokePaint)
                }
            }
            "net_router", "net_globe", "badge_info", "badge_check", "badge_cross", "icon_clock", "or_junction", "sum_junction" -> {
                if (hasFill) canvas.drawOval(rect, fillPaint)
                if (hasStroke) {
                    canvas.drawOval(rect, strokePaint)
                    drawCircleIconGlyph(canvas, rect, s.shapeKey, strokePaint)
                }
            }
            "net_firewall" -> {
                if (hasFill) canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
                if (hasStroke) {
                    canvas.drawRoundRect(rect, 4f, 4f, strokePaint)
                    for (r in 1..3) {
                        val y = rect.top + rect.height() * r / 4f
                        canvas.drawLine(rect.left, y, rect.right, y, strokePaint)
                    }
                    canvas.drawLine(rect.centerX(), rect.top, rect.centerX(), rect.top + rect.height() / 4f, strokePaint)
                    canvas.drawLine(rect.left + rect.width() / 4f, rect.top + rect.height() / 4f, rect.left + rect.width() / 4f, rect.centerY(), strokePaint)
                    canvas.drawLine(rect.right - rect.width() / 4f, rect.top + rect.height() / 4f, rect.right - rect.width() / 4f, rect.centerY(), strokePaint)
                }
            }
            "net_server", "rack_1u", "rack_2u", "rack_4u", "rack_patch", "rack_ups", "net_nas" -> {
                if (hasFill) canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
                if (hasStroke) {
                    canvas.drawRoundRect(rect, 4f, 4f, strokePaint)
                    val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#16A34A") }
                    val rx = rect.right - min(14f, rect.width() * 0.14f)
                    canvas.drawCircle(rx, rect.centerY(), min(3.5f, rect.height() * 0.12f), ledPaint)
                    if (rect.height() >= 40f) {
                        canvas.drawLine(rect.left + 8f, rect.top + rect.height() * 0.35f, rect.left + rect.width() * 0.65f, rect.top + rect.height() * 0.35f, strokePaint)
                        canvas.drawLine(rect.left + 8f, rect.top + rect.height() * 0.65f, rect.left + rect.width() * 0.65f, rect.top + rect.height() * 0.65f, strokePaint)
                    }
                }
            }
            "wf_phone" -> {
                if (hasFill) canvas.drawRoundRect(rect, 22f, 22f, fillPaint)
                if (hasStroke) {
                    canvas.drawRoundRect(rect, 22f, 22f, strokePaint)
                    canvas.drawRoundRect(RectF(rect.centerX() - 18f, rect.top + 8f, rect.centerX() + 18f, rect.top + 13f), 3f, 3f, strokePaint)
                    canvas.drawRoundRect(RectF(rect.centerX() - 26f, rect.bottom - 10f, rect.centerX() + 26f, rect.bottom - 7f), 2f, 2f, strokePaint)
                }
            }
            "wf_image" -> {
                if (hasFill) canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
                if (hasStroke) {
                    canvas.drawRoundRect(rect, 6f, 6f, strokePaint)
                    canvas.drawLine(rect.left, rect.top, rect.right, rect.bottom, strokePaint)
                    canvas.drawLine(rect.right, rect.top, rect.left, rect.bottom, strokePaint)
                }
            }
            "wf_toggle" -> {
                val r = rect.height() / 2f
                if (hasFill) canvas.drawRoundRect(rect, r, r, fillPaint)
                val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                canvas.drawCircle(rect.right - r, rect.centerY(), r * 0.72f, knob)
            }
            "wf_chart_bar" -> {
                if (hasFill) canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                if (hasStroke) canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3B82F6") }
                val heights = listOf(0.45f, 0.72f, 0.56f, 0.85f)
                val bw = rect.width() / 7f
                heights.forEachIndexed { idx, frac ->
                    val bx = rect.left + bw * (0.8f + idx * 1.45f)
                    val bh = (rect.height() - 24f) * frac
                    canvas.drawRoundRect(RectF(bx, rect.bottom - 12f - bh, bx + bw, rect.bottom - 12f), 3f, 3f, barPaint)
                }
            }
            "wf_chart_line" -> {
                if (hasFill) canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                if (hasStroke) canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
                val lp = Path().apply {
                    val m = 14f
                    moveTo(rect.left + m, rect.bottom - m - rect.height() * 0.2f)
                    lineTo(rect.left + rect.width() * 0.35f, rect.top + rect.height() * 0.45f)
                    lineTo(rect.left + rect.width() * 0.62f, rect.top + rect.height() * 0.62f)
                    lineTo(rect.right - m, rect.top + m + rect.height() * 0.1f)
                }
                val linePaint = Paint(strokePaint).apply { color = Color.parseColor("#2563EB"); this.strokeWidth = 2.4f }
                canvas.drawPath(lp, linePaint)
            }
            "fp_door" -> {
                canvas.drawLine(rect.left, rect.bottom, rect.left, rect.top, strokePaint)
                canvas.drawArc(RectF(rect.left - rect.width(), rect.top, rect.right, rect.bottom + rect.height()), -90f, 90f, false, strokePaint)
            }
            "fp_stairs" -> {
                if (hasFill) canvas.drawRect(rect, fillPaint)
                if (hasStroke) {
                    canvas.drawRect(rect, strokePaint)
                    val steps = 6
                    for (i in 1 until steps) {
                        val y = rect.top + rect.height() * i / steps
                        canvas.drawLine(rect.left, y, rect.right, y, strokePaint)
                    }
                    canvas.drawLine(rect.centerX(), rect.bottom, rect.centerX(), rect.top + 8f, strokePaint)
                }
            }
            "el_resistor" -> {
                val cy = rect.centerY()
                val p = Path().apply {
                    moveTo(rect.left, cy)
                    lineTo(rect.left + rect.width() * 0.18f, cy)
                    val zStart = rect.left + rect.width() * 0.18f
                    val zSpan = rect.width() * 0.64f / 6f
                    val amp = rect.height() * 0.36f
                    for (i in 0 until 6) {
                        lineTo(zStart + zSpan * (i + 0.5f), if (i % 2 == 0) cy - amp else cy + amp)
                    }
                    lineTo(rect.right - rect.width() * 0.18f, cy)
                    lineTo(rect.right, cy)
                }
                canvas.drawPath(p, strokePaint)
            }
            "el_capacitor" -> {
                val cx = rect.centerX()
                val cy = rect.centerY()
                canvas.drawLine(rect.left, cy, cx - 5f, cy, strokePaint)
                canvas.drawLine(cx - 5f, rect.top + 6f, cx - 5f, rect.bottom - 6f, strokePaint)
                canvas.drawLine(cx + 5f, rect.top + 6f, cx + 5f, rect.bottom - 6f, strokePaint)
                canvas.drawLine(cx + 5f, cy, rect.right, cy, strokePaint)
            }
            "el_ground" -> {
                val cx = rect.centerX()
                canvas.drawLine(cx, rect.top, cx, rect.centerY(), strokePaint)
                canvas.drawLine(rect.left + rect.width() * 0.15f, rect.centerY(), rect.right - rect.width() * 0.15f, rect.centerY(), strokePaint)
                canvas.drawLine(rect.left + rect.width() * 0.28f, rect.centerY() + 9f, rect.right - rect.width() * 0.28f, rect.centerY() + 9f, strokePaint)
                canvas.drawLine(rect.left + rect.width() * 0.4f, rect.centerY() + 18f, rect.right - rect.width() * 0.4f, rect.centerY() + 18f, strokePaint)
            }
            "el_and" -> {
                val midX = rect.centerX()
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(midX, rect.top)
                    arcTo(RectF(rect.left, rect.top, rect.right, rect.bottom), -90f, 180f)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "el_valve" -> {
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.right, rect.top)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                if (hasFill) canvas.drawPath(p, fillPaint)
                if (hasStroke) canvas.drawPath(p, strokePaint)
            }
            "divider_h" -> {
                canvas.drawLine(rect.left, rect.centerY(), rect.right, rect.centerY(), strokePaint)
            }
            "bracket_left" -> {
                val p = Path().apply {
                    moveTo(rect.right, rect.top)
                    quadTo(rect.centerX(), rect.top, rect.centerX(), rect.top + rect.height() * 0.25f)
                    lineTo(rect.centerX(), rect.centerY() - 6f)
                    lineTo(rect.left, rect.centerY())
                    lineTo(rect.centerX(), rect.centerY() + 6f)
                    lineTo(rect.centerX(), rect.bottom - rect.height() * 0.25f)
                    quadTo(rect.centerX(), rect.bottom, rect.right, rect.bottom)
                }
                canvas.drawPath(p, strokePaint)
            }
            "bracket_right" -> {
                val p = Path().apply {
                    moveTo(rect.left, rect.top)
                    quadTo(rect.centerX(), rect.top, rect.centerX(), rect.top + rect.height() * 0.25f)
                    lineTo(rect.centerX(), rect.centerY() - 6f)
                    lineTo(rect.right, rect.centerY())
                    lineTo(rect.centerX(), rect.centerY() + 6f)
                    lineTo(rect.centerX(), rect.bottom - rect.height() * 0.25f)
                    quadTo(rect.centerX(), rect.bottom, rect.left, rect.bottom)
                }
                canvas.drawPath(p, strokePaint)
            }
            "image_embedded" -> {
                val bmp = decodeEmbeddedBitmap(s.imageDataUrl)
                if (bmp != null) {
                    canvas.drawBitmap(bmp, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                } else {
                    if (hasFill) canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                    if (hasStroke) canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
                }
            }
            "progress_bar" -> {
                val r = rect.height() / 2f
                if (hasFill) canvas.drawRoundRect(rect, r, r, fillPaint)
                val bar = RectF(rect.left, rect.top, rect.left + rect.width() * 0.62f, rect.bottom)
                canvas.drawRoundRect(bar, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = strokeColor })
            }
            else -> {
                val radius = if (s.rounded) {
                    min(rect.width(), rect.height()) * (s.cornerRadius.coerceIn(0f, 50f) / 100f)
                } else 0f
                if (hasFill) canvas.drawRoundRect(rect, radius, radius, fillPaint)
                if (hasStroke) canvas.drawRoundRect(rect, radius, radius, strokePaint)
            }
        }

        if (drawLabel && cell.value.isNotBlank()) {
            drawVertexLabel(canvas, rect, cell)
        }
        canvas.restore()
    }

    private fun drawCircleIconGlyph(canvas: Canvas, rect: RectF, shapeKey: String, strokePaint: Paint) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = min(rect.width(), rect.height()) * 0.24f
        when (shapeKey) {
            "net_router" -> {
                canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
                canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)
            }
            "net_globe" -> {
                canvas.drawOval(RectF(cx - r * 0.9f, rect.top + 3f, cx + r * 0.9f, rect.bottom - 3f), strokePaint)
                canvas.drawLine(rect.left + 4f, cy, rect.right - 4f, cy, strokePaint)
            }
            "badge_check" -> {
                val p = Path().apply {
                    moveTo(cx - r, cy)
                    lineTo(cx - r * 0.2f, cy + r * 0.75f)
                    lineTo(cx + r, cy - r * 0.65f)
                }
                canvas.drawPath(p, strokePaint)
            }
            "badge_cross", "sum_junction" -> {
                canvas.drawLine(cx - r, cy - r, cx + r, cy + r, strokePaint)
                canvas.drawLine(cx + r, cy - r, cx - r, cy + r, strokePaint)
            }
            "or_junction" -> {
                canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
                canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)
            }
            "icon_clock" -> {
                canvas.drawLine(cx, cy, cx, cy - r, strokePaint)
                canvas.drawLine(cx, cy, cx + r * 0.7f, cy + r * 0.3f, strokePaint)
            }
        }
    }

    private fun drawVertexLabel(canvas: Canvas, rect: RectF, cell: VertexCell) {
        val s = cell.style
        val textColor = parseColorSafe(s.fontColor, Color.parseColor("#1E293B"))
        val tfStyle = when {
            s.bold && s.italic -> Typeface.BOLD_ITALIC
            s.bold -> Typeface.BOLD
            s.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val baseTypeface = when {
            s.fontFamily.contains("mono", true) || s.fontFamily.contains("jetbrains", true) -> Typeface.MONOSPACE
            s.fontFamily.contains("serif", true) || s.fontFamily.contains("georgia", true) -> Typeface.SERIF
            else -> Typeface.SANS_SERIF
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = s.fontSize
            typeface = Typeface.create(baseTypeface, tfStyle)
            isUnderlineText = s.underline
            isStrikeThruText = s.strikethrough
        }

        val lines = cell.value.split('\n')
        val padH = 10f
        val lineHeight = paint.fontSpacing * 1.05f

        // Containers & swimlanes anchor label in top header strip
        if (s.isContainer || s.shapeKey in setOf("swimlane", "pool", "wf_browser", "seq_frame", "package_box")) {
            paint.textAlign = if (s.align == TextAlignMode.CENTER) Paint.Align.CENTER else Paint.Align.LEFT
            val tx = if (s.align == TextAlignMode.CENTER) rect.centerX() else rect.left + padH + (if (s.shapeKey == "wf_browser") 36f else 0f)
            val ty = rect.top + 18f
            canvas.drawText(lines.firstOrNull().orEmpty(), tx, ty, paint)
            return
        }

        // UML actor renders label below feet
        if (s.shapeKey == "uml_actor") {
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(lines.firstOrNull().orEmpty(), rect.centerX(), rect.bottom + 14f, paint)
            return
        }

        val totalHeight = lines.size * lineHeight
        var y = rect.centerY() - totalHeight / 2f + lineHeight * 0.72f
        if (y < rect.top + lineHeight) y = rect.top + lineHeight * 0.9f

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(s.strokeColor, Color.parseColor("#64748B"))
            strokeWidth = 1f
        }

        lines.forEachIndexed { idx, line ->
            if (line.trim() == "---") {
                val ly = y - lineHeight * 0.34f
                canvas.drawLine(rect.left + 2f, ly, rect.right - 2f, ly, dividerPaint)
                y += lineHeight * 0.65f
                return@forEachIndexed
            }
            paint.typeface = if (idx == 0 && (s.shapeKey.startsWith("uml_") || s.shapeKey == "er_entity")) {
                Typeface.create(baseTypeface, Typeface.BOLD)
            } else {
                Typeface.create(baseTypeface, tfStyle)
            }
            paint.textAlign = when (s.align) {
                TextAlignMode.LEFT -> Paint.Align.LEFT
                TextAlignMode.CENTER -> Paint.Align.CENTER
                TextAlignMode.RIGHT -> Paint.Align.RIGHT
            }
            val tx = when (s.align) {
                TextAlignMode.LEFT -> rect.left + padH
                TextAlignMode.CENTER -> rect.centerX()
                TextAlignMode.RIGHT -> rect.right - padH
            }
            val maxChars = max(4, ((rect.width() - padH * 2f) / (paint.textSize * 0.56f)).toInt())
            val clipped = if (line.length > maxChars && s.shapeKey != "text" && s.shapeKey != "heading") {
                line.take(maxChars - 1) + "…"
            } else {
                line
            }
            canvas.drawText(clipped, tx, y, paint)
            y += lineHeight
        }
    }

    fun resolveEdgeEndpoints(edge: EdgeCell, vertexMap: Map<String, VertexCell>): Pair<PointFData, PointFData> {
        val srcV = edge.sourceId?.let { vertexMap[it] }
        val tgtV = edge.targetId?.let { vertexMap[it] }

        // Draw.io style dynamic perimeter attachment: floating connectors connect cleanly
        // along the shortest path between the closest sides of source and target nodes.
        val srcPt = when {
            srcV != null && edge.exitX != null && edge.exitY != null ->
                PointFData(srcV.x + srcV.width * edge.exitX, srcV.y + srcV.height * edge.exitY)
            srcV != null && tgtV != null -> nearestPortToVertex(srcV, tgtV)
            srcV != null -> nearestPort(srcV, edge.targetPoint)
            else -> edge.sourcePoint
        }
        val tgtPt = when {
            tgtV != null && edge.entryX != null && edge.entryY != null ->
                PointFData(tgtV.x + tgtV.width * edge.entryX, tgtV.y + tgtV.height * edge.entryY)
            tgtV != null && srcV != null -> nearestPortToVertex(tgtV, srcV)
            tgtV != null -> nearestPort(tgtV, srcPt)
            else -> edge.targetPoint
        }
        return srcPt to tgtPt
    }

    /** Returns the port on `from` closest to the center/perimeter of `to` (exact draw.io behavior). */
    private fun nearestPortToVertex(from: VertexCell, to: VertexCell): PointFData {
        val fromCx = from.x + from.width / 2f
        val fromCy = from.y + from.height / 2f
        val toCx = to.x + to.width / 2f
        val toCy = to.y + to.height / 2f
        val dx = toCx - fromCx
        val dy = toCy - fromCy
        return if (kotlin.math.abs(dx / from.width.coerceAtLeast(1f)) >= kotlin.math.abs(dy / from.height.coerceAtLeast(1f))) {
            if (dx >= 0f) PointFData(from.x + from.width, fromCy) else PointFData(from.x, fromCy)
        } else {
            if (dy >= 0f) PointFData(fromCx, from.y + from.height) else PointFData(fromCx, from.y)
        }
    }

    fun nearestPort(vertex: VertexCell, target: PointFData): PointFData {
        return AnchorPort.ALL.map { port ->
            PointFData(vertex.x + vertex.width * port.fx, vertex.y + vertex.height * port.fy)
        }.minByOrNull { hypot(it.x - target.x, it.y - target.y) }
            ?: PointFData(vertex.x + vertex.width / 2f, vertex.y + vertex.height / 2f)
    }

    /** Finds the closest node to a floating pointer coordinate within `snapMarginWorld` (draw.io auto-snap). */
    fun findClosestVertexForSnap(
        vertices: List<VertexCell>,
        point: PointFData,
        snapMarginWorld: Float,
    ): VertexCell? {
        return vertices.minByOrNull { v ->
            val dx = max(0f, max(v.x - point.x, point.x - (v.x + v.width)))
            val dy = max(0f, max(v.y - point.y, point.y - (v.y + v.height)))
            hypot(dx, dy)
        }?.takeIf { v ->
            val dx = max(0f, max(v.x - point.x, point.x - (v.x + v.width)))
            val dy = max(0f, max(v.y - point.y, point.y - (v.y + v.height)))
            hypot(dx, dy) <= snapMarginWorld
        }
    }

    fun buildEdgePath(edge: EdgeCell, start: PointFData, end: PointFData): Path {
        val path = Path()
        path.moveTo(start.x, start.y)
        when {
            edge.waypoints.isNotEmpty() -> {
                edge.waypoints.forEach { path.lineTo(it.x, it.y) }
                path.lineTo(end.x, end.y)
            }
            edge.style.routeMode == RouteMode.STRAIGHT -> {
                path.lineTo(end.x, end.y)
            }
            edge.style.routeMode == RouteMode.CURVED -> {
                val dx = end.x - start.x
                val dy = end.y - start.y
                if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
                    path.cubicTo(start.x + dx * 0.5f, start.y, end.x - dx * 0.5f, end.y, end.x, end.y)
                } else {
                    path.cubicTo(start.x, start.y + dy * 0.5f, end.x, end.y - dy * 0.5f, end.x, end.y)
                }
            }
            else -> {
                // Smooth orthogonal elbow routing
                val dx = end.x - start.x
                val dy = end.y - start.y
                if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
                    val midX = start.x + dx / 2f
                    path.lineTo(midX, start.y)
                    path.lineTo(midX, end.y)
                } else {
                    val midY = start.y + dy / 2f
                    path.lineTo(start.x, midY)
                    path.lineTo(end.x, midY)
                }
                path.lineTo(end.x, end.y)
            }
        }
        return path
    }

    fun drawEdge(
        canvas: Canvas,
        edge: EdgeCell,
        vertexMap: Map<String, VertexCell>,
        drawLabel: Boolean = true,
        isSelected: Boolean = false,
    ) {
        val (start, end) = resolveEdgeEndpoints(edge, vertexMap)
        val strokeColor = if (isSelected) Color.parseColor("#2563EB") else parseColorSafe(edge.style.strokeColor, Color.parseColor("#475569"))
        val sw = edge.style.strokeWidth + (if (isSelected) 1.2f else 0f)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            strokeWidth = sw
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            pathEffect = when (edge.style.dashStyle) {
                DashStyle.SOLID -> null
                DashStyle.DASHED -> DashPathEffect(floatArrayOf(sw * 4.5f, sw * 2.8f), 0f)
                DashStyle.DOTTED -> DashPathEffect(floatArrayOf(sw * 1.1f, sw * 2.4f), 0f)
            }
        }

        val path = buildEdgePath(edge, start, end)
        canvas.drawPath(path, strokePaint)

        // Arrow tangents
        val (endFrom, endTo) = lastSegment(edge, start, end)
        drawArrowHead(canvas, endFrom, endTo, edge.style.endArrow, strokeColor, sw)
        val (startFrom, startTo) = firstSegment(edge, start, end)
        drawArrowHead(canvas, startTo, startFrom, edge.style.startArrow, strokeColor, sw)

        if (drawLabel && edge.value.isNotBlank()) {
            val mid = PointFData((start.x + end.x) / 2f, (start.y + end.y) / 2f)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(edge.style.fontColor, Color.parseColor("#1E293B"))
                textSize = edge.style.fontSize
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val tw = textPaint.measureText(edge.value)
            val pill = RectF(mid.x - tw / 2f - 6f, mid.y - 11f, mid.x + tw / 2f + 6f, mid.y + 7f)
            canvas.drawRoundRect(pill, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) })
            canvas.drawText(edge.value, mid.x, mid.y + 2f, textPaint)
        }
    }

    private fun lastSegment(edge: EdgeCell, start: PointFData, end: PointFData): Pair<PointFData, PointFData> {
        if (edge.waypoints.isNotEmpty()) return edge.waypoints.last() to end
        if (edge.style.routeMode == RouteMode.ORTHOGONAL) {
            val dx = end.x - start.x
            val dy = end.y - start.y
            return if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
                PointFData(start.x + dx / 2f, end.y) to end
            } else {
                PointFData(end.x, start.y + dy / 2f) to end
            }
        }
        return start to end
    }

    private fun firstSegment(edge: EdgeCell, start: PointFData, end: PointFData): Pair<PointFData, PointFData> {
        if (edge.waypoints.isNotEmpty()) return start to edge.waypoints.first()
        if (edge.style.routeMode == RouteMode.ORTHOGONAL) {
            val dx = end.x - start.x
            val dy = end.y - start.y
            return if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
                start to PointFData(start.x + dx / 2f, start.y)
            } else {
                start to PointFData(start.x, start.y + dy / 2f)
            }
        }
        return start to end
    }

    private fun drawArrowHead(
        canvas: Canvas,
        from: PointFData,
        tip: PointFData,
        type: ArrowType,
        color: Int,
        sw: Float,
    ) {
        if (type == ArrowType.NONE) return
        val angle = atan2((tip.y - from.y).toDouble(), (tip.x - from.x).toDouble())
        val size = max(9f, sw * 5f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; this.color = color; strokeWidth = sw }

        canvas.save()
        canvas.translate(tip.x, tip.y)
        canvas.rotate(Math.toDegrees(angle).toFloat())
        when (type) {
            ArrowType.CLASSIC, ArrowType.BLOCK -> {
                val p = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(-size, -size * 0.55f)
                    if (type == ArrowType.CLASSIC) lineTo(-size * 0.72f, 0f)
                    lineTo(-size, size * 0.55f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            ArrowType.OPEN -> {
                canvas.drawLine(-size, -size * 0.55f, 0f, 0f, strokePaint)
                canvas.drawLine(-size, size * 0.55f, 0f, 0f, strokePaint)
            }
            ArrowType.DIAMOND -> {
                val p = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(-size * 0.65f, -size * 0.45f)
                    lineTo(-size * 1.3f, 0f)
                    lineTo(-size * 0.65f, size * 0.45f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            ArrowType.OVAL -> {
                canvas.drawCircle(-size * 0.45f, 0f, size * 0.42f, fillPaint)
            }
            ArrowType.ER_ONE -> {
                canvas.drawLine(-size * 0.55f, -size * 0.5f, -size * 0.55f, size * 0.5f, strokePaint)
            }
            ArrowType.ER_MANY, ArrowType.ER_ONE_MANY, ArrowType.ER_ZERO_MANY -> {
                canvas.drawLine(0f, -size * 0.5f, -size, 0f, strokePaint)
                canvas.drawLine(0f, size * 0.5f, -size, 0f, strokePaint)
                if (type == ArrowType.ER_ONE_MANY) {
                    canvas.drawLine(-size, -size * 0.5f, -size, size * 0.5f, strokePaint)
                }
                if (type == ArrowType.ER_ZERO_MANY) {
                    canvas.drawCircle(-size * 1.25f, 0f, size * 0.28f, Paint(strokePaint).apply { style = Paint.Style.STROKE })
                }
            }
            ArrowType.ER_ZERO_ONE -> {
                canvas.drawLine(-size * 0.45f, -size * 0.48f, -size * 0.45f, size * 0.48f, strokePaint)
                canvas.drawCircle(-size * 1.05f, 0f, size * 0.28f, strokePaint)
            }
            ArrowType.NONE -> Unit
        }
        canvas.restore()
    }

    private fun decodeEmbeddedBitmap(dataUrl: String?): Bitmap? {
        if (dataUrl.isNullOrBlank() || !dataUrl.startsWith("data:image/")) return null
        if (dataUrl.contains("svg+xml")) return null
        val key = dataUrl.hashCode()
        synchronized(bitmapCache) { bitmapCache[key]?.let { return it } }
        return try {
            val base64 = dataUrl.substringAfter("base64,", "")
            if (base64.isEmpty()) return null
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            synchronized(bitmapCache) { bitmapCache[key] = bmp }
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun diamondPath(r: RectF): Path = Path().apply {
        moveTo(r.centerX(), r.top)
        lineTo(r.right, r.centerY())
        lineTo(r.centerX(), r.bottom)
        lineTo(r.left, r.centerY())
        close()
    }

    private fun hexagonPath(r: RectF): Path = Path().apply {
        val dx = r.width() * 0.22f
        moveTo(r.left + dx, r.top)
        lineTo(r.right - dx, r.top)
        lineTo(r.right, r.centerY())
        lineTo(r.right - dx, r.bottom)
        lineTo(r.left + dx, r.bottom)
        lineTo(r.left, r.centerY())
        close()
    }

    private fun regularPolygon(r: RectF, sides: Int, startAngle: Double): Path = Path().apply {
        val cx = r.centerX()
        val cy = r.centerY()
        val rx = r.width() / 2f
        val ry = r.height() / 2f
        for (i in 0 until sides) {
            val a = startAngle + 2.0 * PI * i / sides
            val px = cx + (rx * cos(a)).toFloat()
            val py = cy + (ry * sin(a)).toFloat()
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }

    private fun drawStar(
        canvas: Canvas,
        r: RectF,
        points: Int,
        innerRatio: Float,
        fillPaint: Paint,
        strokePaint: Paint,
        hasFill: Boolean,
        hasStroke: Boolean,
    ) {
        val p = Path()
        val cx = r.centerX()
        val cy = r.centerY()
        val rx = r.width() / 2f
        val ry = r.height() / 2f
        for (i in 0 until points * 2) {
            val a = -PI / 2.0 + PI * i / points
            val ratio = if (i % 2 == 0) 1f else innerRatio
            val px = cx + (rx * ratio * cos(a)).toFloat()
            val py = cy + (ry * ratio * sin(a)).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
        if (hasFill) canvas.drawPath(p, fillPaint)
        if (hasStroke) canvas.drawPath(p, strokePaint)
    }

    private fun crossPath(r: RectF): Path = Path().apply {
        val x1 = r.left + r.width() * 0.32f
        val x2 = r.right - r.width() * 0.32f
        val y1 = r.top + r.height() * 0.32f
        val y2 = r.bottom - r.height() * 0.32f
        moveTo(x1, r.top)
        lineTo(x2, r.top)
        lineTo(x2, y1)
        lineTo(r.right, y1)
        lineTo(r.right, y2)
        lineTo(x2, y2)
        lineTo(x2, r.bottom)
        lineTo(x1, r.bottom)
        lineTo(x1, y2)
        lineTo(r.left, y2)
        lineTo(r.left, y1)
        lineTo(x1, y1)
        close()
    }

    private fun drawCylinder(canvas: Canvas, r: RectF, fillPaint: Paint, strokePaint: Paint, hasFill: Boolean, hasStroke: Boolean) {
        val capH = min(22f, r.height() * 0.28f)
        val topOval = RectF(r.left, r.top, r.right, r.top + capH)
        val botOval = RectF(r.left, r.bottom - capH, r.right, r.bottom)
        val body = Path().apply {
            moveTo(r.left, r.top + capH / 2f)
            lineTo(r.left, r.bottom - capH / 2f)
            arcTo(botOval, 180f, -180f)
            lineTo(r.right, r.top + capH / 2f)
            close()
        }
        if (hasFill) {
            canvas.drawPath(body, fillPaint)
            canvas.drawOval(topOval, fillPaint)
        }
        if (hasStroke) {
            canvas.drawPath(body, strokePaint)
            canvas.drawOval(topOval, strokePaint)
        }
    }

    private fun drawCube(canvas: Canvas, r: RectF, fillPaint: Paint, strokePaint: Paint, hasFill: Boolean, hasStroke: Boolean) {
        val d = min(20f, min(r.width(), r.height()) * 0.22f)
        val front = RectF(r.left, r.top + d, r.right - d, r.bottom)
        val top = Path().apply {
            moveTo(r.left, r.top + d)
            lineTo(r.left + d, r.top)
            lineTo(r.right, r.top)
            lineTo(r.right - d, r.top + d)
            close()
        }
        val side = Path().apply {
            moveTo(r.right - d, r.top + d)
            lineTo(r.right, r.top)
            lineTo(r.right, r.bottom - d)
            lineTo(r.right - d, r.bottom)
            close()
        }
        if (hasFill) {
            canvas.drawRect(front, fillPaint)
            canvas.drawPath(top, Paint(fillPaint).apply { color = lighten(fillPaint.color, 1.07f) })
            canvas.drawPath(side, Paint(fillPaint).apply { color = darken(fillPaint.color, 0.88f) })
        }
        if (hasStroke) {
            canvas.drawRect(front, strokePaint)
            canvas.drawPath(top, strokePaint)
            canvas.drawPath(side, strokePaint)
        }
    }

    private fun documentPath(r: RectF): Path = Path().apply {
        val wave = min(14f, r.height() * 0.18f)
        moveTo(r.left, r.top)
        lineTo(r.right, r.top)
        lineTo(r.right, r.bottom - wave)
        cubicTo(r.centerX() + r.width() * 0.25f, r.bottom - wave * 2.2f, r.centerX() - r.width() * 0.25f, r.bottom + wave * 0.6f, r.left, r.bottom - wave * 0.4f)
        close()
    }

    private fun cloudPath(r: RectF): Path = Path().apply {
        val w = r.width()
        val h = r.height()
        val l = r.left
        val t = r.top
        moveTo(l + w * 0.25f, t + h * 0.68f)
        cubicTo(l + w * 0.02f, t + h * 0.68f, l + w * 0.02f, t + h * 0.34f, l + w * 0.24f, t + h * 0.34f)
        cubicTo(l + w * 0.28f, t + h * 0.06f, l + w * 0.64f, t + h * 0.04f, l + w * 0.72f, t + h * 0.28f)
        cubicTo(l + w * 0.98f, t + h * 0.28f, l + w * 1.0f, t + h * 0.68f, l + w * 0.78f, t + h * 0.76f)
        cubicTo(l + w * 0.68f, t + h * 0.94f, l + w * 0.32f, t + h * 0.94f, l + w * 0.25f, t + h * 0.68f)
        close()
    }

    private fun drawActor(canvas: Canvas, r: RectF, p: Paint) {
        val cx = r.centerX()
        val headR = min(r.width() * 0.24f, r.height() * 0.14f)
        canvas.drawCircle(cx, r.top + headR + 2f, headR, p)
        val neckY = r.top + headR * 2f + 2f
        val hipY = r.top + r.height() * 0.66f
        canvas.drawLine(cx, neckY, cx, hipY, p)
        canvas.drawLine(cx - r.width() * 0.36f, neckY + r.height() * 0.12f, cx + r.width() * 0.36f, neckY + r.height() * 0.12f, p)
        canvas.drawLine(cx, hipY, cx - r.width() * 0.32f, r.bottom - 2f, p)
        canvas.drawLine(cx, hipY, cx + r.width() * 0.32f, r.bottom - 2f, p)
    }

    private fun blockArrowPath(r: RectF, key: String): Path = Path().apply {
        when (key) {
            "arrow_left" -> {
                val h = min(r.width() * 0.32f, r.height() * 0.65f)
                val yt = r.top + r.height() * 0.26f
                val yb = r.bottom - r.height() * 0.26f
                moveTo(r.left, r.centerY())
                lineTo(r.left + h, r.top)
                lineTo(r.left + h, yt)
                lineTo(r.right, yt)
                lineTo(r.right, yb)
                lineTo(r.left + h, yb)
                lineTo(r.left + h, r.bottom)
                close()
            }
            "arrow_up" -> {
                val h = min(r.height() * 0.32f, r.width() * 0.65f)
                val xl = r.left + r.width() * 0.26f
                val xr = r.right - r.width() * 0.26f
                moveTo(r.centerX(), r.top)
                lineTo(r.right, r.top + h)
                lineTo(xr, r.top + h)
                lineTo(xr, r.bottom)
                lineTo(xl, r.bottom)
                lineTo(xl, r.top + h)
                lineTo(r.left, r.top + h)
                close()
            }
            "arrow_down" -> {
                val h = min(r.height() * 0.32f, r.width() * 0.65f)
                val xl = r.left + r.width() * 0.26f
                val xr = r.right - r.width() * 0.26f
                moveTo(r.centerX(), r.bottom)
                lineTo(r.right, r.bottom - h)
                lineTo(xr, r.bottom - h)
                lineTo(xr, r.top)
                lineTo(xl, r.top)
                lineTo(xl, r.bottom - h)
                lineTo(r.left, r.bottom - h)
                close()
            }
            else -> {
                val h = min(r.width() * 0.32f, r.height() * 0.65f)
                val yt = r.top + r.height() * 0.26f
                val yb = r.bottom - r.height() * 0.26f
                moveTo(r.left, yt)
                lineTo(r.right - h, yt)
                lineTo(r.right - h, r.top)
                lineTo(r.right, r.centerY())
                lineTo(r.right - h, r.bottom)
                lineTo(r.right - h, yb)
                lineTo(r.left, yb)
                close()
            }
        }
    }

    private fun insetRect(r: RectF, dx: Float, dy: Float = dx): RectF =
        RectF(r.left + dx, r.top + dy, r.right - dx, r.bottom - dy)

    private fun applyAlpha(color: Int, alpha: Int): Int {
        if (color == Color.TRANSPARENT) return Color.TRANSPARENT
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun darken(color: Int, factor: Float): Int {
        return Color.argb(
            Color.alpha(color),
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255),
        )
    }

    private fun lighten(color: Int, factor: Float): Int = darken(color, factor)
}
