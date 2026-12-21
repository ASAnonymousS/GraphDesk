package com.example.core.model

import com.example.core.shapes.SvgExporter
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Multi-format offline diagram codec for GraphDesk.
 * Supports import & export for draw.io, Excalidraw, tldraw, Visio (.vsdx),
 * PlantUML, Mermaid/Markdown, Miro (.rtb), Lucidchart (.laf), GraphML, Dia,
 * OpenDocument (.odg), SVG, Pencil (.ep/.epz), D2, Graphviz DOT, OmniGraffle,
 * EdrawMax (.eddx), and SmartDraw (.sdr).
 */
enum class DiagramFileFormat(
    val id: String,
    val label: String,
    val extension: String,
    val mimeType: String,
) {
    GDESK("gdesk", "GraphDesk (.gdesk)", "gdesk", "application/x-graphdesk"),
    DRAWIO("drawio", "draw.io (.drawio)", "drawio", "application/xml"),
    XML("xml", "XML (.xml)", "xml", "application/xml"),
    SVG("svg", "SVG Vector (.svg)", "svg", "image/svg+xml"),
    EXCALIDRAW("excalidraw", "Excalidraw (.excalidraw)", "excalidraw", "application/json"),
    TLDRAW("tldraw", "tldraw (.tldr)", "tldr", "application/json"),
    VSDX("vsdx", "Visio (.vsdx)", "vsdx", "application/vnd.ms-visio.drawing.main+xml"),
    PUML("puml", "PlantUML (.puml)", "puml", "text/plain"),
    MERMAID("mmd", "Mermaid (.md)", "md", "text/markdown"),
    GRAPHML("graphml", "GraphML (.graphml)", "graphml", "application/xml"),
    D2("d2", "D2 (.d2)", "d2", "text/plain"),
    DOT("dot", "Graphviz DOT (.dot)", "dot", "text/plain"),
    DIA("dia", "Dia (.dia)", "dia", "application/x-dia-diagram"),
    ODG("odg", "OpenDocument (.odg)", "odg", "application/vnd.oasis.opendocument.graphics"),
    EP("ep", "Pencil (.ep)", "ep", "application/xml"),
    EPZ("epz", "Pencil Zip (.epz)", "epz", "application/zip"),
    RTB("rtb", "Miro Board (.rtb)", "rtb", "application/zip"),
    LAF("laf", "Lucidchart (.laf)", "laf", "application/zip"),
    GRAFFLE("graffle", "OmniGraffle (.graffle)", "graffle", "application/xml"),
    EDDX("eddx", "EdrawMax (.eddx)", "eddx", "application/zip"),
    SDR("sdr", "SmartDraw (.sdr)", "sdr", "application/xml");

    companion object {
        val supportedImportExtensions = setOf(
            "gdesk", "drawio", "xml", "excalidraw", "tldraw", "tldr", "vsdx", "puml",
            "mnd", "mmd", "md", "rtb", "laf", "graphml", "dia", "odg",
            "svg", "ep", "epz", "d2", "dot", "graffle", "eddx", "sdr",
        )
    }
}

object DiagramFormatCodec {

    fun extensionOf(fileName: String?): String {
        val raw = fileName?.substringAfterLast('.', "")?.lowercase()?.trim().orEmpty()
        return if (raw in DiagramFileFormat.supportedImportExtensions) raw else "gdesk"
    }

    fun formatFromExtension(ext: String?): DiagramFileFormat {
        val clean = ext?.trim()?.trimStart('.')?.lowercase().orEmpty()
        return when (clean) {
            "tldr", "tldraw" -> DiagramFileFormat.TLDRAW
            "mmd", "mnd", "md" -> DiagramFileFormat.MERMAID
            else -> DiagramFileFormat.entries.firstOrNull {
                it.extension.equals(clean, ignoreCase = true) || it.id.equals(clean, ignoreCase = true)
            } ?: DiagramFileFormat.GDESK
        }
    }

    fun stripKnownExtension(fileName: String): String {
        val lower = fileName.lowercase()
        for (ext in DiagramFileFormat.supportedImportExtensions) {
            if (lower.endsWith(".$ext")) {
                return fileName.dropLast(ext.length + 1).trim().ifEmpty { "Imported Diagram" }
            }
        }
        return fileName.substringBeforeLast('.').trim().ifEmpty { "Imported Diagram" }
    }

    fun exportToBytes(
        document: MxDocument,
        format: DiagramFileFormat,
        compressedXml: Boolean = false,
        includeSvgBg: Boolean = true,
    ): ByteArray {
        val page = document.activePage
        return when (format) {
            DiagramFileFormat.GDESK, DiagramFileFormat.DRAWIO, DiagramFileFormat.XML ->
                MxFileCodec.encode(document, compressed = compressedXml).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.SVG ->
                SvgExporter.exportPage(page, includeBackground = includeSvgBg).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.EXCALIDRAW ->
                exportExcalidraw(page).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.TLDRAW ->
                exportTldraw(page).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.GRAPHML ->
                exportGraphMl(page).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.PUML ->
                exportPlantUml(document.title, page).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.MERMAID ->
                exportMermaid(page).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.D2 ->
                exportD2(page).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.DOT ->
                exportDot(document.title, page).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.DIA ->
                gzipBytes(exportDiaXml(page).toByteArray(StandardCharsets.UTF_8))
            DiagramFileFormat.VSDX ->
                exportZipContainer(
                    mapOf(
                        "visio/pages/page1.xml" to exportVisioPageXml(page),
                        "visio/document.xml" to """<?xml version="1.0" encoding="UTF-8"?><VisioDocument xmlns="http://schemas.microsoft.com/office/visio/2012/main"><Pages><Page ID="0" Name="${esc(page.name)}"/></Pages></VisioDocument>""",
                        "graphdesk/diagram.drawio" to MxFileCodec.encode(document, compressed = false),
                    )
                )
            DiagramFileFormat.ODG ->
                exportZipContainer(
                    mapOf(
                        "mimetype" to "application/vnd.oasis.opendocument.graphics",
                        "content.xml" to exportOdgContentXml(page),
                        "graphdesk/diagram.drawio" to MxFileCodec.encode(document, compressed = false),
                    )
                )
            DiagramFileFormat.EP ->
                exportPencilXml(document).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.EPZ ->
                exportZipContainer(
                    mapOf(
                        "content.xml" to exportPencilXml(document),
                        "graphdesk/diagram.drawio" to MxFileCodec.encode(document, compressed = false),
                    )
                )
            DiagramFileFormat.RTB ->
                exportZipContainer(
                    mapOf(
                        "board.json" to exportExcalidraw(page),
                        "graphdesk/diagram.drawio" to MxFileCodec.encode(document, compressed = false),
                    )
                )
            DiagramFileFormat.LAF ->
                exportZipContainer(
                    mapOf(
                        "document.json" to exportExcalidraw(page),
                        "graphdesk/diagram.drawio" to MxFileCodec.encode(document, compressed = false),
                    )
                )
            DiagramFileFormat.EDDX ->
                exportZipContainer(
                    mapOf(
                        "document.xml" to exportGraphMl(page),
                        "graphdesk/diagram.drawio" to MxFileCodec.encode(document, compressed = false),
                    )
                )
            DiagramFileFormat.GRAFFLE ->
                exportGrafflePlist(document).toByteArray(StandardCharsets.UTF_8)
            DiagramFileFormat.SDR ->
                exportSmartDrawXml(document).toByteArray(StandardCharsets.UTF_8)
        }
    }

    fun importFromBytes(fileName: String, bytes: ByteArray): MxDocument {
        val title = stripKnownExtension(fileName)
        val ext = fileName.substringAfterLast('.', "").lowercase()

        // Try embedded ZIP archive first for .vsdx, .odg, .epz, .rtb, .laf, .eddx
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            importFromZip(bytes, title)?.let { return it }
        }

        // Try gzipped XML (e.g. .dia)
        if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
            val unzipped = runCatching {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().toString(StandardCharsets.UTF_8) }
            }.getOrNull()
            if (unzipped != null) {
                return parseTextFormat(ext, unzipped, title)
            }
        }

        val text = bytes.toString(StandardCharsets.UTF_8)
        return parseTextFormat(ext, text, title)
    }

    private fun parseTextFormat(ext: String, text: String, title: String): MxDocument {
        val trimmed = text.trimStart()
        // Native GraphDesk (.gdesk) / draw.io XML / embedded mxfile
        if (ext == "gdesk" || ext == "drawio" || ext == "xml" || trimmed.startsWith("<mxfile") || trimmed.startsWith("<mxGraphModel")) {
            return runCatching { MxFileCodec.decode(text, fallbackTitle = title) }
                .getOrElse { parseGenericXml(text, title) }
        }
        return when {
            ext == "excalidraw" || (trimmed.startsWith("{") && text.contains("\"elements\"")) ->
                importExcalidraw(text, title)
            ext == "tldraw" || ext == "tldr" || (trimmed.startsWith("{") && text.contains("\"records\"")) ->
                importTldraw(text, title)
            ext == "graphml" || trimmed.contains("<graphml") ->
                importGraphMl(text, title)
            ext == "svg" || trimmed.contains("<svg") ->
                importSvgBasic(text, title)
            ext == "puml" || trimmed.contains("@startuml") ->
                importPlantUml(text, title)
            ext == "mnd" || ext == "mmd" || ext == "md" || text.contains("```mermaid") || trimmed.startsWith("flowchart") || trimmed.startsWith("graph ") ->
                importMermaid(text, title)
            ext == "dot" || trimmed.startsWith("digraph") || trimmed.startsWith("graph ") ->
                importDot(text, title)
            ext == "d2" ->
                importD2(text, title)
            text.contains("<mxfile") ->
                MxFileCodec.decode(text.substringAfter("<mxfile").let { "<mxfile$it" }, fallbackTitle = title)
            trimmed.startsWith("<") ->
                parseGenericXml(text, title)
            else ->
                importD2(text, title)
        }
    }

    private fun importFromZip(bytes: ByteArray, title: String): MxDocument? {
        val entries = linkedMapOf<String, ByteArray>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    if (!e.isDirectory && entries.size < 64) {
                        entries[e.name.lowercase()] = zis.readBytes()
                    }
                    e = zis.nextEntry
                }
            }
        }
        entries["graphdesk/diagram.drawio"]?.let { raw ->
            return runCatching { MxFileCodec.decode(raw.toString(StandardCharsets.UTF_8), title) }.getOrNull()
        }
        entries["board.json"]?.let { raw ->
            return runCatching { importExcalidraw(raw.toString(StandardCharsets.UTF_8), title) }.getOrNull()
        }
        entries["document.json"]?.let { raw ->
            return runCatching { importExcalidraw(raw.toString(StandardCharsets.UTF_8), title) }.getOrNull()
        }
        entries.entries.firstOrNull { it.key.endsWith("content.xml") || it.key.contains("pages/page") || it.key.endsWith("document.xml") }
            ?.let { (_, raw) ->
                val xml = raw.toString(StandardCharsets.UTF_8)
                if (xml.contains("<graphml")) return runCatching { importGraphMl(xml, title) }.getOrNull()
                return runCatching { parseGenericXml(xml, title) }.getOrNull()
            }
        return null
    }

    // ---- JSON Formats ----

    private fun exportExcalidraw(page: DiagramPage): String {
        val root = JSONObject()
        root.put("type", "excalidraw")
        root.put("version", 2)
        root.put("source", "GraphDesk Android")
        val elements = JSONArray()
        val vMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }
        page.cells.forEach { cell ->
            when (cell) {
                is VertexCell -> {
                    val type = when {
                        cell.style.shapeKey in setOf("ellipse", "circle", "use_case") -> "ellipse"
                        cell.style.shapeKey in setOf("diamond", "decision") -> "diamond"
                        cell.style.shapeKey in setOf("text", "heading") -> "text"
                        else -> "rectangle"
                    }
                    elements.put(
                        JSONObject()
                            .put("id", cell.id)
                            .put("type", type)
                            .put("x", cell.x.toDouble())
                            .put("y", cell.y.toDouble())
                            .put("width", cell.width.toDouble())
                            .put("height", cell.height.toDouble())
                            .put("angle", Math.toRadians(cell.rotation.toDouble()))
                            .put("strokeColor", if (cell.style.strokeColor in listOf("none", "auto")) "#1e293b" else cell.style.strokeColor)
                            .put("backgroundColor", if (cell.style.fillColor == "none") "transparent" else cell.style.fillColor)
                            .put("strokeWidth", cell.style.strokeWidth.toDouble())
                            .put("opacity", (cell.style.opacity * 100).toInt())
                            .put("text", cell.value)
                    )
                }
                is EdgeCell -> {
                    val (sp, tp) = com.example.core.shapes.ShapeVectorRenderer.resolveEdgeEndpoints(cell, vMap)
                    val pts = JSONArray()
                        .put(JSONArray().put(0.0).put(0.0))
                        .put(JSONArray().put((tp.x - sp.x).toDouble()).put((tp.y - sp.y).toDouble()))
                    elements.put(
                        JSONObject()
                            .put("id", cell.id)
                            .put("type", "arrow")
                            .put("x", sp.x.toDouble())
                            .put("y", sp.y.toDouble())
                            .put("width", (tp.x - sp.x).toDouble())
                            .put("height", (tp.y - sp.y).toDouble())
                            .put("strokeColor", cell.style.strokeColor)
                            .put("strokeWidth", cell.style.strokeWidth.toDouble())
                            .put("points", pts)
                            .put("text", cell.value)
                    )
                }
            }
        }
        root.put("elements", elements)
        return root.toString(2)
    }

    private fun importExcalidraw(json: String, title: String): MxDocument {
        val root = JSONObject(json)
        val elements = root.optJSONArray("elements") ?: JSONArray()
        val cells = mutableListOf<DiagramCell>()
        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val id = el.optString("id", newCellId("ex"))
            val type = el.optString("type", "rectangle")
            val x = el.optDouble("x", 80.0).toFloat()
            val y = el.optDouble("y", 80.0).toFloat()
            val w = el.optDouble("width", 120.0).toFloat().coerceAtLeast(0.1f)
            val h = el.optDouble("height", 60.0).toFloat().coerceAtLeast(0.1f)
            val stroke = el.optString("strokeColor", "#475569").takeIf { it != "transparent" } ?: "none"
            val fill = el.optString("backgroundColor", "#DAE8FC").let { if (it == "transparent") "none" else it }
            val text = el.optString("text", "")
            when (type) {
                "arrow", "line" -> {
                    val pts = el.optJSONArray("points")
                    val endPt = if (pts != null && pts.length() >= 2) {
                        val last = pts.optJSONArray(pts.length() - 1)
                        PointFData(x + (last?.optDouble(0, w.toDouble()) ?: w.toDouble()).toFloat(), y + (last?.optDouble(1, h.toDouble()) ?: h.toDouble()).toFloat())
                    } else PointFData(x + w, y + h)
                    cells.add(EdgeCell(id = id, value = text, sourcePoint = PointFData(x, y), targetPoint = endPt, style = EdgeStyle(strokeColor = stroke, endArrow = if (type == "arrow") ArrowType.CLASSIC else ArrowType.NONE)))
                }
                else -> {
                    val shapeKey = when (type) {
                        "ellipse" -> "ellipse"
                        "diamond" -> "diamond"
                        "text" -> "text"
                        else -> "rect"
                    }
                    cells.add(
                        VertexCell(
                            id = id,
                            value = text,
                            x = x,
                            y = y,
                            width = w,
                            height = h,
                            rotation = Math.toDegrees(el.optDouble("angle", 0.0)).toFloat(),
                            style = CellStyle(shapeKey = shapeKey, fillColor = fill, strokeColor = stroke),
                        )
                    )
                }
            }
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    private fun exportTldraw(page: DiagramPage): String {
        val records = JSONArray()
        page.cells.forEach { cell ->
            if (cell is VertexCell) {
                records.put(
                    JSONObject()
                        .put("id", "shape:${cell.id}")
                        .put("typeName", "shape")
                        .put("type", "geo")
                        .put("x", cell.x.toDouble())
                        .put("y", cell.y.toDouble())
                        .put(
                            "props",
                            JSONObject()
                                .put("w", cell.width.toDouble())
                                .put("h", cell.height.toDouble())
                                .put("text", cell.value)
                                .put("geo", if (cell.style.shapeKey.contains("ellipse")) "ellipse" else if (cell.style.shapeKey.contains("diamond")) "diamond" else "rectangle")
                        )
                )
            }
        }
        return JSONObject().put("tldrawFileFormatVersion", 1).put("records", records).toString(2)
    }

    private fun importTldraw(json: String, title: String): MxDocument {
        val root = JSONObject(json)
        val records = root.optJSONArray("records") ?: JSONArray()
        val cells = mutableListOf<DiagramCell>()
        for (i in 0 until records.length()) {
            val rec = records.optJSONObject(i) ?: continue
            if (rec.optString("typeName") != "shape") continue
            val props = rec.optJSONObject("props") ?: JSONObject()
            val geo = props.optString("geo", "rectangle")
            val shapeKey = when (geo) {
                "ellipse", "oval" -> "ellipse"
                "diamond" -> "diamond"
                else -> "rect"
            }
            cells.add(
                VertexCell(
                    id = newCellId("tl"),
                    value = props.optString("text", ""),
                    x = rec.optDouble("x", 100.0).toFloat(),
                    y = rec.optDouble("y", 100.0).toFloat(),
                    width = props.optDouble("w", 140.0).toFloat().coerceAtLeast(0.1f),
                    height = props.optDouble("h", 72.0).toFloat().coerceAtLeast(0.1f),
                    style = CellStyle(shapeKey = shapeKey),
                )
            )
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    // ---- Text Diagram Languages (PlantUML, Mermaid, D2, DOT) ----

    private fun exportPlantUml(title: String, page: DiagramPage): String = buildString {
        appendLine("@startuml ${title.replace(" ", "_")}")
        val vertices = page.cells.filterIsInstance<VertexCell>()
        vertices.forEachIndexed { idx, v ->
            val alias = "n$idx"
            val label = v.value.ifBlank { v.style.shapeKey }
            appendLine("""rectangle "$label" as $alias""")
        }
        val idToAlias = vertices.withIndex().associate { it.value.id to "n${it.index}" }
        page.cells.filterIsInstance<EdgeCell>().forEach { e ->
            val a = idToAlias[e.sourceId]
            val b = idToAlias[e.targetId]
            if (a != null && b != null) {
                val lbl = if (e.value.isNotBlank()) " : ${e.value}" else ""
                appendLine("$a --> $b$lbl")
            }
        }
        appendLine("@enduml")
    }

    private fun importPlantUml(text: String, title: String): MxDocument {
        val cells = mutableListOf<DiagramCell>()
        val nodeIds = linkedMapOf<String, String>()
        var y = 80f
        text.lines().forEach { raw ->
            val line = raw.trim()
            val arrowMatch = Regex("""^([\w.-]+)\s*-+>\s*([\w.-]+)(?:\s*:\s*(.*))?$""").find(line)
            if (arrowMatch != null) {
                val a = arrowMatch.groupValues[1]
                val b = arrowMatch.groupValues[2]
                val lbl = arrowMatch.groupValues[3].trim()
                val aId = nodeIds.getOrPut(a) {
                    val id = newCellId("v")
                    cells.add(VertexCell(id = id, value = a, x = 120f, y = y, width = 140f, height = 64f))
                    y += 110f
                    id
                }
                val bId = nodeIds.getOrPut(b) {
                    val id = newCellId("v")
                    cells.add(VertexCell(id = id, value = b, x = 380f, y = y - 110f, width = 140f, height = 64f))
                    y += 110f
                    id
                }
                cells.add(EdgeCell(id = newCellId("e"), value = lbl, sourceId = aId, targetId = bId))
            } else {
                val boxMatch = Regex("""^(?:rectangle|node|class|component|database|actor)\s+"([^"]+)"(?:\s+as\s+([\w.-]+))?""").find(line)
                if (boxMatch != null) {
                    val label = boxMatch.groupValues[1]
                    val alias = boxMatch.groupValues[2].ifBlank { label }
                    if (alias !in nodeIds) {
                        val id = newCellId("v")
                        nodeIds[alias] = id
                        cells.add(VertexCell(id = id, value = label, x = 120f + (nodeIds.size % 3) * 200f, y = y, width = 140f, height = 64f))
                        if (nodeIds.size % 3 == 0) y += 110f
                    }
                }
            }
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    private fun exportMermaid(page: DiagramPage): String = buildString {
        appendLine("```mermaid")
        appendLine("flowchart LR")
        val vertices = page.cells.filterIsInstance<VertexCell>()
        val idToAlias = vertices.withIndex().associate { it.value.id to "N${it.index}" }
        vertices.forEachIndexed { idx, v ->
            val lbl = v.value.replace("\"", "'").ifBlank { v.style.shapeKey }
            appendLine("""  N$idx["$lbl"]""")
        }
        page.cells.filterIsInstance<EdgeCell>().forEach { e ->
            val a = idToAlias[e.sourceId]
            val b = idToAlias[e.targetId]
            if (a != null && b != null) {
                val lbl = if (e.value.isNotBlank()) "|${e.value}|" else ""
                appendLine("  $a -->$lbl $b")
            }
        }
        appendLine("```")
    }

    private fun importMermaid(text: String, title: String): MxDocument {
        val cells = mutableListOf<DiagramCell>()
        val nodeIds = linkedMapOf<String, String>()
        var y = 80f
        text.lines().forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("```") || line.startsWith("flowchart") || line.startsWith("graph ") || line.isEmpty()) return@forEach
            val edgeMatch = Regex("""^(\w+)(?:\[[^\]]*\])?\s*--+>\|?([^|]*)\|?\s*(\w+)(?:\[[^\]]*\])?$""").find(line)
            if (edgeMatch != null) {
                val a = edgeMatch.groupValues[1]
                val lbl = edgeMatch.groupValues[2].trim()
                val b = edgeMatch.groupValues[3]
                val aId = nodeIds.getOrPut(a) {
                    val id = newCellId("v")
                    cells.add(VertexCell(id = id, value = a, x = 100f, y = y, width = 140f, height = 64f))
                    y += 100f
                    id
                }
                val bId = nodeIds.getOrPut(b) {
                    val id = newCellId("v")
                    cells.add(VertexCell(id = id, value = b, x = 360f, y = y - 100f, width = 140f, height = 64f))
                    y += 100f
                    id
                }
                cells.add(EdgeCell(id = newCellId("e"), value = lbl, sourceId = aId, targetId = bId))
            } else {
                val nodeMatch = Regex("""^(\w+)\["?([^"\]]+)"?\]$""").find(line)
                if (nodeMatch != null) {
                    val key = nodeMatch.groupValues[1]
                    val lbl = nodeMatch.groupValues[2]
                    if (key !in nodeIds) {
                        val id = newCellId("v")
                        nodeIds[key] = id
                        cells.add(VertexCell(id = id, value = lbl, x = 100f + (nodeIds.size % 3) * 190f, y = y, width = 140f, height = 64f))
                        if (nodeIds.size % 3 == 0) y += 100f
                    }
                }
            }
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    private fun exportD2(page: DiagramPage): String = buildString {
        val vertices = page.cells.filterIsInstance<VertexCell>()
        val idToKey = vertices.withIndex().associate { it.value.id to "n${it.index}" }
        vertices.forEachIndexed { idx, v ->
            val lbl = v.value.replace("\"", "'").ifBlank { v.style.shapeKey }
            appendLine("""n$idx: "$lbl"""")
        }
        page.cells.filterIsInstance<EdgeCell>().forEach { e ->
            val a = idToKey[e.sourceId]
            val b = idToKey[e.targetId]
            if (a != null && b != null) {
                val lbl = if (e.value.isNotBlank()) ": ${e.value}" else ""
                appendLine("$a -> $b$lbl")
            }
        }
    }

    private fun importD2(text: String, title: String): MxDocument {
        val cells = mutableListOf<DiagramCell>()
        val nodeIds = linkedMapOf<String, String>()
        var y = 80f
        text.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val arrow = Regex("""^([\w.-]+)\s*->\s*([\w.-]+)(?:\s*:\s*(.*))?$""").find(line)
            if (arrow != null) {
                val a = arrow.groupValues[1]
                val b = arrow.groupValues[2]
                val lbl = arrow.groupValues[3].trim()
                val aId = nodeIds.getOrPut(a) {
                    val id = newCellId("v")
                    cells.add(VertexCell(id = id, value = a, x = 100f, y = y, width = 140f, height = 64f))
                    y += 100f
                    id
                }
                val bId = nodeIds.getOrPut(b) {
                    val id = newCellId("v")
                    cells.add(VertexCell(id = id, value = b, x = 360f, y = y - 100f, width = 140f, height = 64f))
                    y += 100f
                    id
                }
                cells.add(EdgeCell(id = newCellId("e"), value = lbl, sourceId = aId, targetId = bId))
            } else {
                val kv = Regex("""^([\w.-]+)\s*:\s*"?([^"]+)"?$""").find(line)
                if (kv != null) {
                    val key = kv.groupValues[1]
                    val lbl = kv.groupValues[2].trim()
                    if (key !in nodeIds) {
                        val id = newCellId("v")
                        nodeIds[key] = id
                        cells.add(VertexCell(id = id, value = lbl, x = 100f + (nodeIds.size % 3) * 190f, y = y, width = 140f, height = 64f))
                        if (nodeIds.size % 3 == 0) y += 100f
                    }
                }
            }
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    private fun exportDot(title: String, page: DiagramPage): String = buildString {
        appendLine("digraph \"${title.replace("\"", "'")}\" {")
        val vertices = page.cells.filterIsInstance<VertexCell>()
        val idToKey = vertices.withIndex().associate { it.value.id to "n${it.index}" }
        vertices.forEachIndexed { idx, v ->
            val lbl = v.value.replace("\"", "'").ifBlank { v.style.shapeKey }
            appendLine("""  n$idx [label="$lbl"];""")
        }
        page.cells.filterIsInstance<EdgeCell>().forEach { e ->
            val a = idToKey[e.sourceId]
            val b = idToKey[e.targetId]
            if (a != null && b != null) {
                val lbl = if (e.value.isNotBlank()) """ [label="${e.value.replace("\"", "'")}"]""" else ""
                appendLine("  $a -> $b$lbl;")
            }
        }
        appendLine("}")
    }

    private fun importDot(text: String, title: String): MxDocument {
        val cells = mutableListOf<DiagramCell>()
        val nodeIds = linkedMapOf<String, String>()
        var y = 80f
        Regex("""(\w+)\s*->\s*(\w+)(?:\s*\[label="([^"]*)"\])?""").findAll(text).forEach { m ->
            val a = m.groupValues[1]
            val b = m.groupValues[2]
            val lbl = m.groupValues[3]
            val aId = nodeIds.getOrPut(a) {
                val id = newCellId("v")
                cells.add(VertexCell(id = id, value = a, x = 100f, y = y, width = 140f, height = 64f))
                y += 100f
                id
            }
            val bId = nodeIds.getOrPut(b) {
                val id = newCellId("v")
                cells.add(VertexCell(id = id, value = b, x = 360f, y = y - 100f, width = 140f, height = 64f))
                y += 100f
                id
            }
            cells.add(EdgeCell(id = newCellId("e"), value = lbl, sourceId = aId, targetId = bId))
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    // ---- XML Formats (GraphML, Dia, Visio, ODG, Pencil, OmniGraffle, SmartDraw, SVG) ----

    private fun exportGraphMl(page: DiagramPage): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<graphml xmlns="http://graphml.graphdrawing.org/xmlns">""")
        appendLine("""  <key id="label" for="all" attr.name="label" attr.type="string"/>""")
        appendLine("""  <key id="x" for="node" attr.name="x" attr.type="double"/>""")
        appendLine("""  <key id="y" for="node" attr.name="y" attr.type="double"/>""")
        appendLine("""  <key id="w" for="node" attr.name="w" attr.type="double"/>""")
        appendLine("""  <key id="h" for="node" attr.name="h" attr.type="double"/>""")
        appendLine("""  <graph id="G" edgedefault="directed">""")
        page.cells.filterIsInstance<VertexCell>().forEach { v ->
            appendLine("""    <node id="${esc(v.id)}"><data key="label">${esc(v.value)}</data><data key="x">${v.x}</data><data key="y">${v.y}</data><data key="w">${v.width}</data><data key="h">${v.height}</data></node>""")
        }
        page.cells.filterIsInstance<EdgeCell>().forEach { e ->
            if (e.sourceId != null && e.targetId != null) {
                appendLine("""    <edge id="${esc(e.id)}" source="${esc(e.sourceId)}" target="${esc(e.targetId)}"><data key="label">${esc(e.value)}</data></edge>""")
            }
        }
        appendLine("  </graph>")
        appendLine("</graphml>")
    }

    private fun importGraphMl(xml: String, title: String): MxDocument {
        val cells = mutableListOf<DiagramCell>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        var curId = ""
        var curSrc: String? = null
        var curTgt: String? = null
        var curKey = ""
        var inNode = false
        var inEdge = false
        var lbl = ""
        var x = 100f
        var y = 100f
        var w = 130f
        var h = 64f
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "node" -> {
                        inNode = true; curId = parser.getAttributeValue(null, "id") ?: newCellId("v")
                        lbl = ""; x = 100f + (cells.size % 4) * 180f; y = 100f + (cells.size / 4) * 120f; w = 130f; h = 64f
                    }
                    "edge" -> {
                        inEdge = true; curId = parser.getAttributeValue(null, "id") ?: newCellId("e")
                        curSrc = parser.getAttributeValue(null, "source"); curTgt = parser.getAttributeValue(null, "target"); lbl = ""
                    }
                    "data" -> curKey = parser.getAttributeValue(null, "key").orEmpty()
                }
                XmlPullParser.TEXT -> if (curKey.isNotEmpty()) {
                    val t = parser.text.trim()
                    when (curKey) {
                        "label" -> lbl = t
                        "x" -> x = t.toFloatOrNull() ?: x
                        "y" -> y = t.toFloatOrNull() ?: y
                        "w" -> w = t.toFloatOrNull() ?: w
                        "h" -> h = t.toFloatOrNull() ?: h
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "data" -> curKey = ""
                    "node" -> {
                        if (inNode) cells.add(VertexCell(id = curId, value = lbl, x = x, y = y, width = w, height = h))
                        inNode = false
                    }
                    "edge" -> {
                        if (inEdge) cells.add(EdgeCell(id = curId, value = lbl, sourceId = curSrc, targetId = curTgt))
                        inEdge = false
                    }
                }
            }
            ev = parser.next()
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    private fun exportDiaXml(page: DiagramPage): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<dia:diagram xmlns:dia="http://www.lysator.liu.se/~alla/dia/">""")
        appendLine("""  <dia:layer name="${esc(page.name)}" visible="true">""")
        page.cells.filterIsInstance<VertexCell>().forEach { v ->
            appendLine("""    <dia:object type="Standard - Box" id="${esc(v.id)}"><dia:attribute name="obj_pos"><dia:point val="${v.x},${v.y}"/></dia:attribute><dia:attribute name="elem_width"><dia:real val="${v.width}"/></dia:attribute><dia:attribute name="elem_height"><dia:real val="${v.height}"/></dia:attribute><dia:attribute name="text"><dia:string>#${esc(v.value)}#</dia:string></dia:attribute></dia:object>""")
        }
        appendLine("  </dia:layer>")
        appendLine("</dia:diagram>")
    }

    private fun exportVisioPageXml(page: DiagramPage): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<PageContents xmlns="http://schemas.microsoft.com/office/visio/2012/main"><Shapes>""")
        page.cells.filterIsInstance<VertexCell>().forEachIndexed { idx, v ->
            appendLine("""  <Shape ID="${idx + 1}" Name="${esc(v.id)}"><Cell N="PinX" V="${(v.x + v.width / 2f) / 96f}"/><Cell N="PinY" V="${(v.y + v.height / 2f) / 96f}"/><Cell N="Width" V="${v.width / 96f}"/><Cell N="Height" V="${v.height / 96f}"/><Text>${esc(v.value)}</Text></Shape>""")
        }
        appendLine("</Shapes></PageContents>")
    }

    private fun exportOdgContentXml(page: DiagramPage): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0" xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:drawing><draw:page draw:name="${esc(page.name)}">""")
        page.cells.filterIsInstance<VertexCell>().forEach { v ->
            appendLine("""  <draw:custom-shape svg:x="${v.x}px" svg:y="${v.y}px" svg:width="${v.width}px" svg:height="${v.height}px"><text:p>${esc(v.value)}</text:p></draw:custom-shape>""")
        }
        appendLine("</draw:page></office:drawing></office:body></office:document-content>")
    }

    private fun exportPencilXml(document: MxDocument): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<Document title="${esc(document.title)}"><Pages>""")
        document.pages.forEach { p ->
            appendLine("""  <Page name="${esc(p.name)}">""")
            p.cells.filterIsInstance<VertexCell>().forEach { v ->
                appendLine("""    <Shape id="${esc(v.id)}" x="${v.x}" y="${v.y}" width="${v.width}" height="${v.height}" text="${esc(v.value)}" />""")
            }
            appendLine("  </Page>")
        }
        appendLine("</Pages></Document>")
    }

    private fun exportGrafflePlist(document: MxDocument): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<plist version="1.0"><dict><key>SheetTitle</key><string>${esc(document.title)}</string><key>GraphicsList</key><array>""")
        document.activePage.cells.filterIsInstance<VertexCell>().forEach { v ->
            appendLine("""  <dict><key>Class</key><string>ShapedGraphic</string><key>Bounds</key><string>{{${v.x}, ${v.y}}, {${v.width}, ${v.height}}}</string><key>Text</key><string>${esc(v.value)}</string></dict>""")
        }
        appendLine("</array></dict></plist>")
    }

    private fun exportSmartDrawXml(document: MxDocument): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<SmartDrawDocument title="${esc(document.title)}">""")
        document.activePage.cells.filterIsInstance<VertexCell>().forEach { v ->
            appendLine("""  <Object id="${esc(v.id)}" x="${v.x}" y="${v.y}" w="${v.width}" h="${v.height}" label="${esc(v.value)}" />""")
        }
        appendLine("</SmartDrawDocument>")
    }

    private fun importSvgBasic(svg: String, title: String): MxDocument {
        val cells = mutableListOf<DiagramCell>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(svg))
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "rect" -> {
                        val w = parser.getAttributeValue(null, "width")?.toFloatOrNull() ?: 120f
                        val h = parser.getAttributeValue(null, "height")?.toFloatOrNull() ?: 60f
                        val x = parser.getAttributeValue(null, "x")?.toFloatOrNull() ?: 0f
                        val y = parser.getAttributeValue(null, "y")?.toFloatOrNull() ?: 0f
                        val fill = parser.getAttributeValue(null, "fill") ?: "#DAE8FC"
                        val stroke = parser.getAttributeValue(null, "stroke") ?: "#6C8EBF"
                        if (w < 900f || h < 700f) {
                            cells.add(VertexCell(id = newCellId("svg"), x = x, y = y, width = w.coerceAtLeast(0.1f), height = h.coerceAtLeast(0.1f), style = CellStyle(shapeKey = "rect", fillColor = fill, strokeColor = stroke)))
                        }
                    }
                    "ellipse", "circle" -> {
                        val cx = parser.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 100f
                        val cy = parser.getAttributeValue(null, "cy")?.toFloatOrNull() ?: 100f
                        val rx = parser.getAttributeValue(null, "rx")?.toFloatOrNull() ?: parser.getAttributeValue(null, "r")?.toFloatOrNull() ?: 40f
                        val ry = parser.getAttributeValue(null, "ry")?.toFloatOrNull() ?: rx
                        val fill = parser.getAttributeValue(null, "fill") ?: "#D5E8D4"
                        val stroke = parser.getAttributeValue(null, "stroke") ?: "#82B366"
                        cells.add(VertexCell(id = newCellId("svg"), x = cx - rx, y = cy - ry, width = rx * 2f, height = ry * 2f, style = CellStyle(shapeKey = "ellipse", fillColor = fill, strokeColor = stroke)))
                    }
                }
            }
            ev = parser.next()
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    private fun parseGenericXml(xml: String, title: String): MxDocument {
        val cells = mutableListOf<DiagramCell>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                val n = parser.name.lowercase()
                if (n in setOf("shape", "object", "node", "custom-shape")) {
                    val x = parser.getAttributeValue(null, "x")?.removeSuffix("px")?.toFloatOrNull() ?: (100f + (cells.size % 4) * 180f)
                    val y = parser.getAttributeValue(null, "y")?.removeSuffix("px")?.toFloatOrNull() ?: (100f + (cells.size / 4) * 110f)
                    val w = (parser.getAttributeValue(null, "width") ?: parser.getAttributeValue(null, "w"))?.removeSuffix("px")?.toFloatOrNull() ?: 130f
                    val h = (parser.getAttributeValue(null, "height") ?: parser.getAttributeValue(null, "h"))?.removeSuffix("px")?.toFloatOrNull() ?: 64f
                    val label = parser.getAttributeValue(null, "text")
                        ?: parser.getAttributeValue(null, "label")
                        ?: parser.getAttributeValue(null, "name")
                        ?: ""
                    cells.add(VertexCell(id = newCellId("imp"), value = label, x = x, y = y, width = w.coerceAtLeast(0.1f), height = h.coerceAtLeast(0.1f)))
                }
            }
            ev = parser.next()
        }
        return MxDocument(title = title, pages = listOf(DiagramPage(name = "Page-1", cells = cells)))
    }

    private fun exportZipContainer(entries: Map<String, String>): ByteArray {
        return ByteArrayOutputStream().use { bos ->
            ZipOutputStream(bos).use { zos ->
                entries.forEach { (name, content) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(StandardCharsets.UTF_8))
                    zos.closeEntry()
                }
            }
            bos.toByteArray()
        }
    }

    private fun gzipBytes(input: ByteArray): ByteArray {
        return ByteArrayOutputStream().use { bos ->
            GZIPOutputStream(bos).use { it.write(input) }
            bos.toByteArray()
        }
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
