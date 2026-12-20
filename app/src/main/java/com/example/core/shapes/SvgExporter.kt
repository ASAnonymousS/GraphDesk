package com.example.core.shapes

import com.example.core.model.ArrowType
import com.example.core.model.DashStyle
import com.example.core.model.DiagramPage
import com.example.core.model.EdgeCell
import com.example.core.model.RouteMode
import com.example.core.model.TextAlignMode
import com.example.core.model.VertexCell
import kotlin.math.abs

/**
 * Generates clean, standards-compliant vector SVG documents matching the active diagram page.
 */
object SvgExporter {

    fun exportPage(page: DiagramPage, includeBackground: Boolean = true): String {
        val bounds = ShapeVectorRenderer.computePageBounds(page, margin = 36f)
        val w = bounds.width
        val h = bounds.height
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" width="${f(w)}" height="${f(h)}" viewBox="${f(bounds.left)} ${f(bounds.top)} ${f(w)} ${f(h)}">""").append('\n')
        sb.append("""  <defs>
    <marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#475569" />
    </marker>
    <marker id="diamond" viewBox="0 0 12 12" refX="11" refY="6" markerWidth="8" markerHeight="8" orient="auto-start-reverse">
      <path d="M 0 6 L 6 1 L 12 6 L 6 11 z" fill="#475569" />
    </marker>
    <marker id="oval" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="6" markerHeight="6">
      <circle cx="5" cy="5" r="4" fill="#475569" />
    </marker>
  </defs>""").append('\n')

        if (includeBackground) {
            val bg = page.backgroundHex ?: "#FFFFFF"
            sb.append("""  <rect x="${f(bounds.left)}" y="${f(bounds.top)}" width="${f(w)}" height="${f(h)}" fill="$bg" />""").append('\n')
        }

        val visibleLayers = page.visibleLayerIds()
        val vertexMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }
        val visible = page.cells.filter { it.parentId in visibleLayers || it.parentId == "1" }

        visible.filterIsInstance<VertexCell>().filter { it.style.isContainer }.forEach { appendVertex(sb, it) }
        visible.filterIsInstance<EdgeCell>().forEach { appendEdge(sb, it, vertexMap) }
        visible.filterIsInstance<VertexCell>().filterNot { it.style.isContainer }.forEach { appendVertex(sb, it) }

        sb.append("</svg>\n")
        return sb.toString()
    }

    private fun appendVertex(sb: StringBuilder, v: VertexCell) {
        val s = v.style
        val fill = if (s.fillColor.equals("none", true)) "none" else s.fillColor
        val stroke = if (s.strokeColor.equals("none", true)) "none" else s.strokeColor
        val dash = when (s.dashStyle) {
            DashStyle.SOLID -> ""
            DashStyle.DASHED -> """ stroke-dasharray="7 4""""
            DashStyle.DOTTED -> """ stroke-dasharray="2 4""""
        }
        val op = if (s.opacity < 0.99f) """ opacity="${f(s.opacity)}"""" else ""
        val rot = if (v.rotation != 0f) """ transform="rotate(${f(v.rotation)} ${f(v.x + v.width / 2f)} ${f(v.y + v.height / 2f)})"""" else ""

        sb.append("""  <g$op$rot>""").append('\n')
        val cx = v.x + v.width / 2f
        val cy = v.y + v.height / 2f
        when (s.shapeKey) {
            "text", "heading", "label_plain" -> Unit
            "ellipse", "circle", "use_case", "er_attribute", "er_key_attr", "bpmn_start", "bpmn_intermediate", "bpmn_end", "bpmn_timer" -> {
                sb.append("""    <ellipse cx="${f(cx)}" cy="${f(cy)}" rx="${f(v.width / 2f)}" ry="${f(v.height / 2f)}" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}"$dash />""").append('\n')
            }
            "diamond", "decision", "er_relationship", "er_ident_rel", "bpmn_gw_xor", "bpmn_gw_and", "bpmn_gw_or" -> {
                val pts = "${f(cx)},${f(v.y)} ${f(v.x + v.width)},${f(cy)} ${f(cx)},${f(v.y + v.height)} ${f(v.x)},${f(cy)}"
                sb.append("""    <polygon points="$pts" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}"$dash />""").append('\n')
            }
            "triangle", "extract_shape" -> {
                val pts = "${f(cx)},${f(v.y)} ${f(v.x + v.width)},${f(v.y + v.height)} ${f(v.x)},${f(v.y + v.height)}"
                sb.append("""    <polygon points="$pts" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}"$dash />""").append('\n')
            }
            "parallelogram", "data_io" -> {
                val sk = v.width * 0.16f
                val pts = "${f(v.x + sk)},${f(v.y)} ${f(v.x + v.width)},${f(v.y)} ${f(v.x + v.width - sk)},${f(v.y + v.height)} ${f(v.x)},${f(v.y + v.height)}"
                sb.append("""    <polygon points="$pts" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}"$dash />""").append('\n')
            }
            "hexagon", "preparation" -> {
                val dx = v.width * 0.22f
                val pts = "${f(v.x + dx)},${f(v.y)} ${f(v.x + v.width - dx)},${f(v.y)} ${f(v.x + v.width)},${f(cy)} ${f(v.x + v.width - dx)},${f(v.y + v.height)} ${f(v.x + dx)},${f(v.y + v.height)} ${f(v.x)},${f(cy)}"
                sb.append("""    <polygon points="$pts" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}"$dash />""").append('\n')
            }
            "cylinder", "database", "data_store", "cloud_db", "bpmn_data_store" -> {
                val ch = (v.height * 0.16f).coerceAtMost(14f)
                sb.append("""    <path d="M ${f(v.x)} ${f(v.y + ch)} V ${f(v.y + v.height - ch)} A ${f(v.width / 2f)} ${f(ch)} 0 0 0 ${f(v.x + v.width)} ${f(v.y + v.height - ch)} V ${f(v.y + ch)} Z" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}" />""").append('\n')
                sb.append("""    <ellipse cx="${f(cx)}" cy="${f(v.y + ch)}" rx="${f(v.width / 2f)}" ry="${f(ch)}" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}" />""").append('\n')
            }
            "image_embedded" -> {
                if (!s.imageDataUrl.isNullOrBlank()) {
                    sb.append("""    <image x="${f(v.x)}" y="${f(v.y)}" width="${f(v.width)}" height="${f(v.height)}" href="${esc(s.imageDataUrl)}" />""").append('\n')
                }
            }
            else -> {
                val rx = when {
                    s.shapeKey in setOf("terminator", "pill", "mm_central", "mm_branch") -> minOf(v.width, v.height) / 2f
                    s.rounded -> minOf(v.width, v.height) * (s.cornerRadius.coerceIn(0f, 50f) / 100f)
                    else -> 0f
                }
                sb.append("""    <rect x="${f(v.x)}" y="${f(v.y)}" width="${f(v.width)}" height="${f(v.height)}" rx="${f(rx)}" ry="${f(rx)}" fill="$fill" stroke="$stroke" stroke-width="${f(s.strokeWidth)}"$dash />""").append('\n')
            }
        }

        if (v.value.isNotBlank()) {
            val anchor = when (s.align) {
                TextAlignMode.LEFT -> "start"
                TextAlignMode.CENTER -> "middle"
                TextAlignMode.RIGHT -> "end"
            }
            val tx = when (s.align) {
                TextAlignMode.LEFT -> v.x + 10f
                TextAlignMode.CENTER -> cx
                TextAlignMode.RIGHT -> v.x + v.width - 10f
            }
            val lines = v.value.split('\n').filter { it.trim() != "---" }
            val lh = s.fontSize * 1.25f
            var ty = if (s.isContainer) v.y + 19f else cy - (lines.size - 1) * lh / 2f + s.fontSize * 0.35f
            val weight = if (s.bold) "700" else "400"
            val fStyle = if (s.italic) "italic" else "normal"
            val deco = buildList {
                if (s.underline) add("underline")
                if (s.strikethrough) add("line-through")
            }.joinToString(" ").ifEmpty { "none" }
            lines.forEach { line ->
                sb.append("""    <text x="${f(tx)}" y="${f(ty)}" font-family="${esc(s.fontFamily)}, sans-serif" font-size="${f(s.fontSize)}" font-weight="$weight" font-style="$fStyle" text-decoration="$deco" fill="${s.fontColor}" text-anchor="$anchor">${esc(line)}</text>""").append('\n')
                ty += lh
            }
        }
        sb.append("  </g>\n")
    }

    private fun appendEdge(sb: StringBuilder, e: EdgeCell, vertexMap: Map<String, VertexCell>) {
        val (s, t) = ShapeVectorRenderer.resolveEdgeEndpoints(e, vertexMap)
        val d = buildString {
            append("M ${f(s.x)} ${f(s.y)}")
            when {
                e.waypoints.isNotEmpty() -> {
                    e.waypoints.forEach { append(" L ${f(it.x)} ${f(it.y)}") }
                    append(" L ${f(t.x)} ${f(t.y)}")
                }
                e.style.routeMode == RouteMode.STRAIGHT -> append(" L ${f(t.x)} ${f(t.y)}")
                e.style.routeMode == RouteMode.CURVED -> {
                    val dx = t.x - s.x
                    val dy = t.y - s.y
                    if (abs(dx) >= abs(dy)) {
                        append(" C ${f(s.x + dx * 0.5f)} ${f(s.y)}, ${f(t.x - dx * 0.5f)} ${f(t.y)}, ${f(t.x)} ${f(t.y)}")
                    } else {
                        append(" C ${f(s.x)} ${f(s.y + dy * 0.5f)}, ${f(t.x)} ${f(t.y - dy * 0.5f)}, ${f(t.x)} ${f(t.y)}")
                    }
                }
                else -> {
                    val dx = t.x - s.x
                    val dy = t.y - s.y
                    if (abs(dx) >= abs(dy)) {
                        val mx = s.x + dx / 2f
                        append(" L ${f(mx)} ${f(s.y)} L ${f(mx)} ${f(t.y)} L ${f(t.x)} ${f(t.y)}")
                    } else {
                        val my = s.y + dy / 2f
                        append(" L ${f(s.x)} ${f(my)} L ${f(t.x)} ${f(my)} L ${f(t.x)} ${f(t.y)}")
                    }
                }
            }
        }
        val dash = when (e.style.dashStyle) {
            DashStyle.SOLID -> ""
            DashStyle.DASHED -> """ stroke-dasharray="7 4""""
            DashStyle.DOTTED -> """ stroke-dasharray="2 4""""
        }
        val endMarker = when (e.style.endArrow) {
            ArrowType.NONE -> ""
            ArrowType.DIAMOND -> """ marker-end="url(#diamond)""""
            ArrowType.OVAL -> """ marker-end="url(#oval)""""
            else -> """ marker-end="url(#arrow)""""
        }
        val startMarker = when (e.style.startArrow) {
            ArrowType.NONE -> ""
            ArrowType.DIAMOND -> """ marker-start="url(#diamond)""""
            ArrowType.OVAL -> """ marker-start="url(#oval)""""
            else -> """ marker-start="url(#arrow)""""
        }
        sb.append("""  <path d="$d" fill="none" stroke="${e.style.strokeColor}" stroke-width="${f(e.style.strokeWidth)}"$dash$startMarker$endMarker />""").append('\n')
        if (e.value.isNotBlank()) {
            val mx = (s.x + t.x) / 2f
            val my = (s.y + t.y) / 2f
            sb.append("""  <text x="${f(mx)}" y="${f(my - 4f)}" font-family="Inter, sans-serif" font-size="${f(e.style.fontSize)}" fill="${e.style.fontColor}" text-anchor="middle">${esc(e.value)}</text>""").append('\n')
        }
    }

    private fun f(v: Float): String = String.format(java.util.Locale.US, "%.1f", v)
    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
