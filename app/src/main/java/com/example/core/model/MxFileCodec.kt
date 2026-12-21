package com.example.core.model

import android.util.Base64
import android.util.Xml
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.Deflater
import java.util.zip.Inflater

data class CustomLibraryItem(
    val title: String,
    val style: String,
    val width: Float,
    val height: Float,
    val xml: String?,
)

/**
 * Pure Kotlin reader/writer for standard draw.io (.drawio / .xml) mxfile format.
 * Supports both uncompressed XML and raw-DEFLATE + Base64 + URL-encoded <diagram> payloads,
 * multi-page tabs, layers, vertices, edges, waypoints, and custom <mxlibrary> shape packs.
 */
object MxFileCodec {

    fun decode(rawXml: String, fallbackTitle: String = "Untitled Diagram"): MxDocument {
        val trimmed = rawXml.trim()
        if (trimmed.isEmpty()) {
            return MxDocument(title = fallbackTitle)
        }
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(trimmed))

        var host = "GraphDesk Android"
        var version = "24.7.0"
        var modified = ""
        var compressed = false
        val pages = mutableListOf<DiagramPage>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "mxfile" -> {
                        host = parser.getAttributeValue(null, "host") ?: host
                        version = parser.getAttributeValue(null, "version") ?: version
                        modified = parser.getAttributeValue(null, "modified") ?: ""
                        compressed = parser.getAttributeValue(null, "compressed")?.equals("true", true) == true
                    }
                    "diagram" -> {
                        val pageId = parser.getAttributeValue(null, "id") ?: newCellId("page")
                        val pageName = parser.getAttributeValue(null, "name") ?: "Page-${pages.size + 1}"
                        val innerContent = readDiagramInnerContent(parser)
                        val graphModelXml = resolveGraphModelXml(innerContent)
                        if (innerContent.none { it == '<' } && innerContent.isNotBlank()) {
                            compressed = true
                        }
                        pages.add(parseGraphModel(graphModelXml, pageId, pageName))
                    }
                    "mxGraphModel" -> {
                        // Standalone single-page <mxGraphModel> XML file
                        val rawModel = readSubtreeAsXml(parser)
                        pages.add(parseGraphModel(rawModel, newCellId("page"), fallbackTitle))
                    }
                }
            }
            event = parser.next()
        }

        if (pages.isEmpty()) {
            throw IllegalArgumentException("No <diagram> or <mxGraphModel> found in XML.")
        }

        return MxDocument(
            title = fallbackTitle,
            host = host,
            version = version,
            compressed = compressed,
            modifiedIso = modified,
            pages = pages,
            activePageId = pages.first().id,
        )
    }

    fun encode(document: MxDocument, compressed: Boolean = document.compressed): String {
        val sb = StringBuilder()
        val nowIso = isoNow()
        sb.append(
            """<mxfile host="${esc(document.host)}" modified="$nowIso" agent="GraphDesk/1.0" version="${esc(document.version)}" type="device" compressed="$compressed">"""
        )
        sb.append('\n')
        document.pages.forEach { page ->
            sb.append("""  <diagram id="${esc(page.id)}" name="${esc(page.name)}">""")
            val modelXml = buildGraphModelXml(page)
            if (compressed) {
                sb.append(compressDiagramPayload(modelXml))
            } else {
                sb.append('\n')
                sb.append(modelXml.prependIndent("    "))
                sb.append("\n  ")
            }
            sb.append("</diagram>\n")
        }
        sb.append("</mxfile>\n")
        return sb.toString()
    }

    fun parseCustomLibrary(rawXml: String): List<CustomLibraryItem> {
        val trimmed = rawXml.trim()
        val start = trimmed.indexOf('>')
        val end = trimmed.lastIndexOf("</mxlibrary>")
        val jsonText = if (trimmed.contains("<mxlibrary") && start > 0 && end > start) {
            trimmed.substring(start + 1, end).trim()
        } else if (trimmed.startsWith("[")) {
            trimmed
        } else {
            return emptyList()
        }
        val array = JSONArray(jsonText)
        val items = mutableListOf<CustomLibraryItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val title = obj.optString("title", "Custom ${i + 1}")
            val w = obj.optDouble("w", 120.0).toFloat().coerceIn(24f, 480f)
            val h = obj.optDouble("h", 80.0).toFloat().coerceIn(24f, 480f)
            val data = obj.optString("data", "")
            val xml = obj.optString("xml", "").takeIf { it.isNotBlank() }
            val style = when {
                data.startsWith("data:image") -> "shape=image;image=$data;fillColor=none;strokeColor=none;"
                !xml.isNullOrBlank() -> extractFirstStyle(xml)
                else -> "rounded=1;fillColor=#E2E8F0;strokeColor=#475569;"
            }
            items.add(CustomLibraryItem(title = title, style = style, width = w, height = h, xml = xml))
        }
        return items
    }

    private fun extractFirstStyle(xmlFragment: String): String {
        val match = Regex("""style="([^"]+)"""").find(xmlFragment)
        return match?.groupValues?.getOrNull(1) ?: "rounded=1;fillColor=#E2E8F0;strokeColor=#475569;"
    }

    private fun readDiagramInnerContent(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT && depth > 0) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    depth++
                    sb.append('<').append(parser.name)
                    for (i in 0 until parser.attributeCount) {
                        sb.append(' ')
                            .append(parser.getAttributeName(i))
                            .append("=\"")
                            .append(esc(parser.getAttributeValue(i)))
                            .append('"')
                    }
                    sb.append('>')
                }
                XmlPullParser.END_TAG -> {
                    depth--
                    if (depth > 0) sb.append("</").append(parser.name).append('>')
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    val text = parser.text ?: ""
                    if (depth > 1) sb.append(esc(text)) else sb.append(text)
                }
            }
            if (depth > 0) event = parser.next()
        }
        return sb.toString().trim()
    }

    private fun readSubtreeAsXml(parser: XmlPullParser): String {
        val sb = StringBuilder()
        sb.append('<').append(parser.name)
        for (i in 0 until parser.attributeCount) {
            sb.append(' ').append(parser.getAttributeName(i)).append("=\"").append(esc(parser.getAttributeValue(i))).append('"')
        }
        sb.append('>')
        sb.append(readDiagramInnerContent(parser))
        sb.append("</mxGraphModel>")
        return sb.toString()
    }

    private fun resolveGraphModelXml(inner: String): String {
        val trimmed = inner.trim()
        if (trimmed.isEmpty()) return "<mxGraphModel><root><mxCell id=\"0\"/><mxCell id=\"1\" parent=\"0\"/></root></mxGraphModel>"
        if (trimmed.startsWith("<mxGraphModel")) return trimmed
        return decompressDiagramPayload(trimmed)
    }

    fun decompressDiagramPayload(base64Payload: String): String {
        val compact = base64Payload.replace("\\s".toRegex(), "")
        val decodedBytes = Base64.decode(compact, Base64.DEFAULT)
        val inflater = Inflater(true) // raw DEFLATE (no zlib header)
        return try {
            inflater.setInput(decodedBytes)
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput()) break
                }
                output.write(buffer, 0, count)
            }
            val urlEncoded = output.toString(Charsets.UTF_8.name())
            URLDecoder.decode(urlEncoded.replace("+", "%2B"), Charsets.UTF_8.name())
        } finally {
            inflater.end()
        }
    }

    fun compressDiagramPayload(modelXml: String): String {
        val urlEncoded = URLEncoder.encode(modelXml, Charsets.UTF_8.name())
            .replace("+", "%20")
            .replace("%21", "!")
            .replace("%27", "'")
            .replace("%28", "(")
            .replace("%29", ")")
            .replace("%7E", "~")
        val inputBytes = urlEncoded.toByteArray(Charsets.UTF_8)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        return try {
            deflater.setInput(inputBytes)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                out.write(buf, 0, count)
            }
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            deflater.end()
        }
    }

    private fun parseGraphModel(modelXml: String, pageId: String, pageName: String): DiagramPage {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(modelXml))

        var gridEnabled = true
        var gridSize = 20f
        var pageWidth = 1100f
        var pageHeight = 850f
        var backgroundHex: String? = null
        val extraModelAttrs = linkedMapOf<String, String>()
        val layers = mutableListOf<DiagramLayer>()
        val cells = mutableListOf<DiagramCell>()

        var pendingUserTag: String? = null
        var pendingUserId: String? = null
        var pendingUserLabel: String? = null
        var pendingUserAttrs: Map<String, String> = emptyMap()

        var activeCell: RawCell? = null
        var insideArrayPoints = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "mxGraphModel" -> {
                        for (i in 0 until parser.attributeCount) {
                            val k = parser.getAttributeName(i)
                            val v = parser.getAttributeValue(i)
                            when (k) {
                                "grid" -> gridEnabled = v != "0"
                                "gridSize" -> gridSize = v.toFloatOrNull()?.coerceIn(4f, 80f) ?: 20f
                                "pageWidth" -> pageWidth = v.toFloatOrNull()?.coerceIn(300f, 4000f) ?: 1100f
                                "pageHeight" -> pageHeight = v.toFloatOrNull()?.coerceIn(300f, 4000f) ?: 850f
                                "background" -> backgroundHex = if (v.equals("none", true)) null else v
                                else -> extraModelAttrs[k] = v
                            }
                        }
                    }
                    "UserObject", "object" -> {
                        pendingUserTag = parser.name
                        pendingUserId = parser.getAttributeValue(null, "id")
                        pendingUserLabel = parser.getAttributeValue(null, "label")
                        val attrs = linkedMapOf<String, String>()
                        for (i in 0 until parser.attributeCount) {
                            val k = parser.getAttributeName(i)
                            if (k != "id" && k != "label") attrs[k] = parser.getAttributeValue(i)
                        }
                        pendingUserAttrs = attrs
                    }
                    "mxCell" -> {
                        val id = parser.getAttributeValue(null, "id") ?: pendingUserId ?: newCellId()
                        val parent = parser.getAttributeValue(null, "parent") ?: ""
                        val valueRaw = parser.getAttributeValue(null, "value") ?: pendingUserLabel ?: ""
                        val styleRaw = parser.getAttributeValue(null, "style")
                        val isVertex = parser.getAttributeValue(null, "vertex") == "1"
                        val isEdge = parser.getAttributeValue(null, "edge") == "1"
                        val visibleAttr = parser.getAttributeValue(null, "visible")
                        val lockedAttr = parser.getAttributeValue(null, "locked")
                        val src = parser.getAttributeValue(null, "source")
                        val tgt = parser.getAttributeValue(null, "target")

                        activeCell = RawCell(
                            id = id,
                            parentId = parent,
                            value = stripSimpleHtml(valueRaw),
                            styleRaw = styleRaw,
                            isVertex = isVertex,
                            isEdge = isEdge,
                            visible = visibleAttr != "0",
                            locked = lockedAttr == "1" || styleRaw?.contains("locked=1") == true,
                            sourceId = src,
                            targetId = tgt,
                            userObjectTag = pendingUserTag,
                            userAttributes = pendingUserAttrs,
                        )
                    }
                    "mxGeometry" -> {
                        val cell = activeCell
                        if (cell != null) {
                            cell.x = parser.getAttributeValue(null, "x")?.toFloatOrNull() ?: cell.x
                            cell.y = parser.getAttributeValue(null, "y")?.toFloatOrNull() ?: cell.y
                            cell.width = parser.getAttributeValue(null, "width")?.toFloatOrNull() ?: cell.width
                            cell.height = parser.getAttributeValue(null, "height")?.toFloatOrNull() ?: cell.height
                        }
                    }
                    "Array" -> {
                        if (parser.getAttributeValue(null, "as") == "points") {
                            insideArrayPoints = true
                        }
                    }
                    "mxPoint" -> {
                        val cell = activeCell
                        if (cell != null) {
                            val px = parser.getAttributeValue(null, "x")?.toFloatOrNull() ?: 0f
                            val py = parser.getAttributeValue(null, "y")?.toFloatOrNull() ?: 0f
                            when (parser.getAttributeValue(null, "as")) {
                                "sourcePoint" -> cell.sourcePoint = PointFData(px, py)
                                "targetPoint" -> cell.targetPoint = PointFData(px, py)
                                else -> if (insideArrayPoints) cell.waypoints.add(PointFData(px, py))
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "Array" -> insideArrayPoints = false
                    "mxCell" -> {
                        val c = activeCell
                        if (c != null) {
                            when {
                                c.id == "0" -> Unit // Root container
                                c.parentId == "0" && !c.isVertex && !c.isEdge -> {
                                    layers.add(
                                        DiagramLayer(
                                            id = c.id,
                                            name = c.value.ifBlank { if (c.id == "1") "Background" else "Layer ${layers.size + 1}" },
                                            visible = c.visible,
                                            locked = c.locked,
                                        )
                                    )
                                }
                                c.isEdge -> {
                                    val styleMap = MxStyleParser.parseMap(c.styleRaw)
                                    cells.add(
                                        EdgeCell(
                                            id = c.id,
                                            parentId = c.parentId.ifBlank { "1" },
                                            value = c.value,
                                            sourceId = c.sourceId,
                                            targetId = c.targetId,
                                            sourcePoint = c.sourcePoint,
                                            targetPoint = c.targetPoint,
                                            exitX = styleMap["exitX"]?.toFloatOrNull(),
                                            exitY = styleMap["exitY"]?.toFloatOrNull(),
                                            entryX = styleMap["entryX"]?.toFloatOrNull(),
                                            entryY = styleMap["entryY"]?.toFloatOrNull(),
                                            waypoints = c.waypoints.toList(),
                                            labelOffsetX = styleMap["gdLblX"]?.toFloatOrNull() ?: 0f,
                                            labelOffsetY = styleMap["gdLblY"]?.toFloatOrNull() ?: 0f,
                                            style = MxStyleParser.toEdgeStyle(c.styleRaw),
                                            locked = c.locked,
                                        )
                                    )
                                }
                                c.isVertex -> {
                                    val styleMap = MxStyleParser.parseMap(c.styleRaw)
                                    cells.add(
                                        VertexCell(
                                            id = c.id,
                                            parentId = c.parentId.ifBlank { "1" },
                                            value = c.value,
                                            x = c.x,
                                            y = c.y,
                                            width = c.width.coerceAtLeast(24f),
                                            height = c.height.coerceAtLeast(20f),
                                            rotation = styleMap["rotation"]?.toFloatOrNull() ?: 0f,
                                            style = MxStyleParser.toCellStyle(c.styleRaw),
                                            locked = c.locked,
                                            userObjectTag = c.userObjectTag,
                                            userAttributes = c.userAttributes,
                                        )
                                    )
                                }
                            }
                        }
                        activeCell = null
                        pendingUserTag = null
                        pendingUserId = null
                        pendingUserLabel = null
                        pendingUserAttrs = emptyMap()
                    }
                }
            }
            event = parser.next()
        }

        if (layers.isEmpty()) {
            layers.add(DiagramLayer(id = "1", name = "Background"))
        }

        return DiagramPage(
            id = pageId,
            name = pageName,
            gridEnabled = gridEnabled,
            gridSize = gridSize,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            backgroundHex = backgroundHex,
            layers = layers,
            cells = cells,
            extraModelAttrs = extraModelAttrs,
        )
    }

    private fun buildGraphModelXml(page: DiagramPage): String {
        val sb = StringBuilder()
        val extraAttrs = page.extraModelAttrs.entries.joinToString("") { (k, v) ->
            " ${esc(k)}=\"${esc(v)}\""
        }
        val bgAttr = page.backgroundHex?.let { " background=\"${esc(it)}\"" } ?: ""
        sb.append(
            """<mxGraphModel dx="1000" dy="800" grid="${if (page.gridEnabled) 1 else 0}" gridSize="${page.gridSize.toInt()}" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="1" pageScale="1" pageWidth="${page.pageWidth.toInt()}" pageHeight="${page.pageHeight.toInt()}"$bgAttr$extraAttrs>"""
        )
        sb.append("\n  <root>\n")
        sb.append("    <mxCell id=\"0\" />\n")
        page.layers.forEach { layer ->
            val visAttr = if (!layer.visible) " visible=\"0\"" else ""
            val lockStyle = if (layer.locked) " style=\"locked=1;\"" else ""
            val valAttr = if (layer.id == "1" && layer.name == "Background") "" else " value=\"${esc(layer.name)}\""
            sb.append("    <mxCell id=\"${esc(layer.id)}\"$valAttr$lockStyle$visAttr parent=\"0\" />\n")
        }
        page.cells.forEach { cell ->
            when (cell) {
                is VertexCell -> {
                    val styleStr = buildString {
                        append(MxStyleParser.fromCellStyle(cell.style))
                        if (cell.rotation != 0f) append("rotation=${cell.rotation.toInt()};")
                        if (cell.locked) append("locked=1;")
                    }
                    sb.append(
                        """    <mxCell id="${esc(cell.id)}" value="${esc(cell.value)}" style="${esc(styleStr)}" vertex="1" parent="${esc(cell.parentId)}">"""
                    )
                    sb.append("\n")
                    sb.append(
                        """      <mxGeometry x="${fmt(cell.x)}" y="${fmt(cell.y)}" width="${fmt(cell.width)}" height="${fmt(cell.height)}" as="geometry" />"""
                    )
                    sb.append("\n    </mxCell>\n")
                }
                is EdgeCell -> {
                    val styleStr = buildString {
                        append(MxStyleParser.fromEdgeStyle(cell))
                        if (cell.locked) append("locked=1;")
                    }
                    val srcAttr = cell.sourceId?.let { """ source="${esc(it)}"""" } ?: ""
                    val tgtAttr = cell.targetId?.let { """ target="${esc(it)}"""" } ?: ""
                    sb.append(
                        """    <mxCell id="${esc(cell.id)}" value="${esc(cell.value)}" style="${esc(styleStr)}" edge="1" parent="${esc(cell.parentId)}"$srcAttr$tgtAttr>"""
                    )
                    sb.append("\n      <mxGeometry relative=\"1\" as=\"geometry\">\n")
                    if (cell.sourceId == null) {
                        sb.append("""        <mxPoint x="${fmt(cell.sourcePoint.x)}" y="${fmt(cell.sourcePoint.y)}" as="sourcePoint" />""")
                        sb.append("\n")
                    }
                    if (cell.targetId == null) {
                        sb.append("""        <mxPoint x="${fmt(cell.targetPoint.x)}" y="${fmt(cell.targetPoint.y)}" as="targetPoint" />""")
                        sb.append("\n")
                    }
                    if (cell.waypoints.isNotEmpty()) {
                        sb.append("        <Array as=\"points\">\n")
                        cell.waypoints.forEach { pt ->
                            sb.append("""          <mxPoint x="${fmt(pt.x)}" y="${fmt(pt.y)}" />""")
                            sb.append("\n")
                        }
                        sb.append("        </Array>\n")
                    }
                    sb.append("      </mxGeometry>\n    </mxCell>\n")
                }
            }
        }
        sb.append("  </root>\n</mxGraphModel>")
        return sb.toString()
    }

    private fun stripSimpleHtml(raw: String): String {
        if (!raw.contains('<')) return raw
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</div>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .trim()
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun fmt(v: Float): String {
        val r = kotlin.math.round(v * 10f) / 10f
        return if (r == r.toInt().toFloat()) r.toInt().toString() else r.toString()
    }

    private fun isoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private class RawCell(
        val id: String,
        val parentId: String,
        val value: String,
        val styleRaw: String?,
        val isVertex: Boolean,
        val isEdge: Boolean,
        val visible: Boolean,
        val locked: Boolean,
        val sourceId: String?,
        val targetId: String?,
        val userObjectTag: String?,
        val userAttributes: Map<String, String>,
        var x: Float = 80f,
        var y: Float = 80f,
        var width: Float = 120f,
        var height: Float = 60f,
        var sourcePoint: PointFData = PointFData(100f, 100f),
        var targetPoint: PointFData = PointFData(260f, 180f),
        val waypoints: MutableList<PointFData> = mutableListOf(),
    )
}
