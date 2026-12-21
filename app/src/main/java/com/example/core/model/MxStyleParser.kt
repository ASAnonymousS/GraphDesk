package com.example.core.model

/**
 * Parses and serializes draw.io semicolon-delimited style strings
 * while preserving unknown key/value pairs for round-trip fidelity.
 */
object MxStyleParser {

    fun parseMap(raw: String?): MutableMap<String, String> {
        val result = linkedMapOf<String, String>()
        if (raw.isNullOrBlank()) return result
        raw.split(';').forEach { token ->
            val trimmed = token.trim()
            if (trimmed.isEmpty()) return@forEach
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                result[trimmed.substring(0, eqIdx).trim()] = trimmed.substring(eqIdx + 1).trim()
            } else {
                // Base shape shorthand (e.g., "ellipse", "rhombus", "text", "swimlane")
                result[trimmed] = ""
            }
        }
        return result
    }

    fun toCellStyle(raw: String?): CellStyle {
        val map = parseMap(raw)
        val knownKeys = setOf(
            "shape", "fillColor", "strokeColor", "strokeWidth", "dashed", "dashPattern",
            "opacity", "rounded", "arcSize", "shadow", "fontColor", "fontSize", "fontStyle",
            "fontFamily", "align", "verticalAlign", "swimlane", "container", "image", "ellipse", "rhombus",
            "triangle", "text", "hexagon", "cloud", "actor", "note", "callout", "document",
            "cylinder", "mxgraph.flowchart.decision", "mxgraph.flowchart.terminator",
            "gdP1", "gdP2", "gdApex", "locked",
        )

        val shapeKey = detectShapeKey(map)
        val fillColor = normalizeColor(map["fillColor"], default = if (shapeKey in setOf("text", "heading", "label_plain")) "none" else "#DAE8FC")
        val strokeColor = normalizeColor(
            map["strokeColor"],
            default = when (shapeKey) {
                "text", "heading", "label_plain" -> "none"
                "divider_h", "bracket_left", "bracket_right" -> "auto"
                else -> "#6C8EBF"
            },
        )
        val strokeWidth = map["strokeWidth"]?.toFloatOrNull()?.coerceIn(0.5f, 12f) ?: 1.6f
        val dashStyle = when {
            map["dashed"] == "1" && (map["dashPattern"]?.contains("1") == true || map["dashPattern"]?.contains("2") == true) -> DashStyle.DOTTED
            map["dashed"] == "1" -> DashStyle.DASHED
            else -> DashStyle.SOLID
        }
        val opacity = ((map["opacity"]?.toFloatOrNull() ?: 100f) / 100f).coerceIn(0.05f, 1f)
        val rounded = map["rounded"] == "1" || shapeKey == "rounded_rect" || shapeKey == "pill"
        val cornerRadius = map["arcSize"]?.toFloatOrNull()?.coerceIn(0f, 50f) ?: 12f
        val shadow = map["shadow"] == "1"
        val rawFont = map["fontColor"]
        val fontColor = when {
            rawFont.isNullOrBlank() || rawFont.equals("auto", true) || rawFont.equals("default", true) -> "auto"
            else -> normalizeColor(rawFont, default = "auto")
        }
        val fontSize = map["fontSize"]?.toFloatOrNull()?.coerceIn(8f, 64f) ?: 13f
        val fontFamily = map["fontFamily"]?.takeIf { it.isNotBlank() } ?: "Inter"
        val fontStyleInt = map["fontStyle"]?.toIntOrNull() ?: 0
        val bold = (fontStyleInt and 1) != 0
        val italic = (fontStyleInt and 2) != 0
        val underline = (fontStyleInt and 4) != 0
        val strikethrough = (fontStyleInt and 8) != 0
        val align = TextAlignMode.fromDrawio(map["align"])
        val verticalAlign = VerticalAlignMode.fromDrawio(map["verticalAlign"])
        val isContainer = map["container"] == "1" || map.containsKey("swimlane") || shapeKey == "swimlane" || shapeKey == "group_box"
        val imageUrl = map["image"]
        val lineP1 = parsePoint(map["gdP1"])
        val lineP2 = parsePoint(map["gdP2"])
        val braceApex = map["gdApex"]?.toFloatOrNull()?.coerceIn(0.12f, 0.88f) ?: 0.5f

        val extras = map.filterKeys { it !in knownKeys && it != shapeKey }

        return CellStyle(
            shapeKey = shapeKey,
            fillColor = fillColor,
            strokeColor = strokeColor,
            strokeWidth = strokeWidth,
            dashStyle = dashStyle,
            opacity = opacity,
            rounded = rounded,
            cornerRadius = cornerRadius,
            shadow = shadow,
            fontColor = fontColor,
            fontSize = fontSize,
            fontFamily = fontFamily,
            bold = bold,
            italic = italic,
            underline = underline,
            strikethrough = strikethrough,
            align = align,
            verticalAlign = verticalAlign,
            isContainer = isContainer,
            imageDataUrl = imageUrl,
            lineP1 = lineP1,
            lineP2 = lineP2,
            braceApex = braceApex,
            extraProps = extras,
        )
    }

    private fun detectShapeKey(map: Map<String, String>): String {
        val explicitShape = map["shape"]?.lowercase().orEmpty()
        val gdKey = map["gdShape"]
        if (!gdKey.isNullOrBlank()) return gdKey

        return when {
            explicitShape.isNotBlank() -> mapShapeNameToKey(explicitShape)
            map.containsKey("ellipse") -> "ellipse"
            map.containsKey("rhombus") -> "diamond"
            map.containsKey("triangle") -> "triangle"
            map.containsKey("hexagon") -> "hexagon"
            map.containsKey("cloud") -> "cloud"
            map.containsKey("actor") -> "uml_actor"
            map.containsKey("swimlane") -> "swimlane"
            map.containsKey("text") -> "text"
            map["rounded"] == "1" -> "rounded_rect"
            else -> "rect"
        }
    }

    private fun mapShapeNameToKey(shape: String): String = when {
        shape == "cylinder" || shape == "cylinder3" || shape == "datastore" -> "cylinder"
        shape == "parallelogram" -> "parallelogram"
        shape == "hexagon" -> "hexagon"
        shape == "triangle" -> "triangle"
        shape == "trapezoid" -> "trapezoid"
        shape == "document" || shape.contains("flowchart.document") -> "document"
        shape.contains("multi-document") || shape.contains("multi_document") -> "multi_document"
        shape == "note" -> "note"
        shape == "callout" -> "callout"
        shape == "cloud" -> "cloud"
        shape == "cube" -> "cube"
        shape == "step" -> "chevron"
        shape == "tape" -> "tape"
        shape == "card" -> "bevel_card"
        shape == "umlactor" || shape == "actor" -> "uml_actor"
        shape == "umlframe" -> "seq_frame"
        shape == "component" -> "uml_component"
        shape == "folder" -> "package_box"
        shape == "internalstorage" -> "internal_storage"
        shape == "delay" -> "delay"
        shape == "offpageconnector" -> "offpage_ref"
        shape == "manualinput" -> "manual_input"
        shape == "display" -> "display_shape"
        shape == "preparation" -> "hexagon"
        shape.contains("singleArrow".lowercase()) -> "arrow_right"
        shape.contains("doubleArrow".lowercase()) -> "arrow_double"
        shape.contains("flexArrow".lowercase()) -> "arrow_right"
        shape.contains("process") -> "subprocess"
        shape == "image" -> "image_embedded"
        shape.startsWith("mxgraph.bpmn") -> "bpmn_task"
        shape.startsWith("mxgraph.flowchart.terminator") -> "terminator"
        shape.startsWith("mxgraph.flowchart.decision") -> "diamond"
        shape.startsWith("mxgraph.flowchart.database") -> "cylinder"
        shape.startsWith("mxgraph.flowchart.collate") -> "collate"
        shape.startsWith("mxgraph.flowchart.sort") -> "sort_shape"
        shape.startsWith("mxgraph.flowchart.or") -> "or_junction"
        shape.startsWith("mxgraph.flowchart.summing_function") -> "sum_junction"
        shape.startsWith("mxgraph.aws") || shape.startsWith("mxgraph.azure") || shape.startsWith("mxgraph.gcp") -> "cloud_compute"
        shape.startsWith("mxgraph.cisco") || shape.startsWith("mxgraph.networks") -> "net_router"
        shape.startsWith("mxgraph.rack") -> "rack_2u"
        shape.startsWith("mxgraph.floorplan") -> "fp_room"
        shape.startsWith("mxgraph.electrical") -> "el_resistor"
        shape.startsWith("mxgraph.mockup") -> "wf_card"
        else -> shape.replace("mxgraph.", "").replace('.', '_')
    }

    fun fromCellStyle(style: CellStyle): String {
        val parts = linkedMapOf<String, String>()
        // Preserve base draw.io shape semantics for full desktop compatibility
        when (style.shapeKey) {
            "ellipse", "circle", "er_attribute", "bpmn_start", "bpmn_intermediate", "bpmn_end", "use_case" -> {
                parts["ellipse"] = ""
            }
            "diamond", "decision", "er_relationship", "bpmn_gw_xor", "bpmn_gw_and", "bpmn_gw_or" -> {
                parts["rhombus"] = ""
            }
            "triangle", "right_triangle" -> {
                parts["triangle"] = ""
            }
            "hexagon" -> {
                parts["shape"] = "hexagon"
            }
            "cylinder", "database", "data_store", "cloud_db", "bpmn_data_store" -> {
                parts["shape"] = "cylinder3"
            }
            "cloud", "cloud_cluster", "idea_cloud" -> {
                parts["ellipse"] = ""
                parts["shape"] = "cloud"
            }
            "parallelogram", "data_io" -> {
                parts["shape"] = "parallelogram"
            }
            "trapezoid" -> {
                parts["shape"] = "trapezoid"
            }
            "document", "bpmn_data_object" -> {
                parts["shape"] = "document"
            }
            "note", "uml_note" -> {
                parts["shape"] = "note"
            }
            "callout" -> {
                parts["shape"] = "callout"
            }
            "cube", "deploy_node" -> {
                parts["shape"] = "cube"
            }
            "swimlane", "pool", "cross_table" -> {
                parts["swimlane"] = ""
                parts["container"] = "1"
            }
            "uml_actor" -> {
                parts["shape"] = "umlActor"
            }
            "uml_component" -> {
                parts["shape"] = "component"
            }
            "package_box", "folder" -> {
                parts["shape"] = "folder"
            }
            "subprocess" -> {
                parts["shape"] = "process"
            }
            "text", "heading", "label_plain" -> {
                parts["text"] = ""
            }
            "image_embedded" -> {
                parts["shape"] = "image"
            }
            else -> {
                // Default rounded/rect for desktop draw.io fallback + exact GraphDesk key
                parts["whiteSpace"] = "wrap"
            }
        }

        // Tag exact GraphDesk vector key so reopening preserves 100% shape identity
        parts["gdShape"] = style.shapeKey
        parts["whiteSpace"] = "wrap"
        parts["html"] = "1"
        if (style.rounded) {
            parts["rounded"] = "1"
            parts["arcSize"] = style.cornerRadius.toInt().toString()
        } else {
            parts["rounded"] = "0"
        }
        if (style.shadow) parts["shadow"] = "1"
        if (style.isContainer) parts["container"] = "1"
        parts["fillColor"] = style.fillColor
        parts["strokeColor"] = style.strokeColor
        parts["strokeWidth"] = formatFloat(style.strokeWidth)
        when (style.dashStyle) {
            DashStyle.SOLID -> {}
            DashStyle.DASHED -> parts["dashed"] = "1"
            DashStyle.DOTTED -> {
                parts["dashed"] = "1"
                parts["dashPattern"] = "1 3"
            }
        }
        if (style.opacity < 0.999f) {
            parts["opacity"] = (style.opacity * 100f).toInt().coerceIn(5, 100).toString()
        }
        parts["fontColor"] = style.fontColor
        parts["fontSize"] = style.fontSize.toInt().toString()
        parts["fontFamily"] = style.fontFamily
        val fontStyle = (if (style.bold) 1 else 0) or
            (if (style.italic) 2 else 0) or
            (if (style.underline) 4 else 0) or
            (if (style.strikethrough) 8 else 0)
        if (fontStyle != 0) parts["fontStyle"] = fontStyle.toString()
        parts["align"] = style.align.drawioValue
        parts["verticalAlign"] = style.verticalAlign.drawioValue
        style.imageDataUrl?.let { parts["image"] = it }
        style.lineP1?.let { parts["gdP1"] = "${formatFloat(it.x)},${formatFloat(it.y)}" }
        style.lineP2?.let { parts["gdP2"] = "${formatFloat(it.x)},${formatFloat(it.y)}" }
        if (style.braceApex != 0.5f) parts["gdApex"] = formatFloat(style.braceApex)
        style.extraProps.forEach { (k, v) -> if (k !in parts) parts[k] = v }

        return parts.entries.joinToString(";") { (k, v) ->
            if (v.isEmpty()) k else "$k=$v"
        } + ";"
    }

    fun toEdgeStyle(raw: String?): EdgeStyle {
        val map = parseMap(raw)
        val knownKeys = setOf(
            "strokeColor", "strokeWidth", "dashed", "dashPattern", "edgeStyle",
            "curved", "startArrow", "endArrow", "fontColor", "fontSize",
            "fontFamily", "fontStyle", "labelBackgroundColor",
            "exitX", "exitY", "entryX", "entryY", "gdLblX", "gdLblY", "locked",
        )
        val strokeColor = normalizeColor(map["strokeColor"], default = "#475569")
        val strokeWidth = map["strokeWidth"]?.toFloatOrNull()?.coerceIn(0.5f, 10f) ?: 1.8f
        val dashStyle = when {
            map["dashed"] == "1" && (map["dashPattern"]?.contains("1") == true || map["dashPattern"]?.contains("2") == true) -> DashStyle.DOTTED
            map["dashed"] == "1" -> DashStyle.DASHED
            else -> DashStyle.SOLID
        }
        val routeMode = when {
            map["curved"] == "1" -> RouteMode.CURVED
            map["edgeStyle"]?.contains("orthogonal", ignoreCase = true) == true ||
                map["edgeStyle"]?.contains("elbow", ignoreCase = true) == true ||
                map["edgeStyle"]?.contains("entityRelation", ignoreCase = true) == true -> RouteMode.ORTHOGONAL
            map["edgeStyle"] == "none" -> RouteMode.STRAIGHT
            else -> RouteMode.ORTHOGONAL
        }
        val startArrow = ArrowType.fromDrawio(map["startArrow"])
        val endArrow = if (map.containsKey("endArrow")) ArrowType.fromDrawio(map["endArrow"]) else ArrowType.CLASSIC
        val rawFont = map["fontColor"]
        val fontColor = when {
            rawFont.isNullOrBlank() || rawFont.equals("auto", true) || rawFont.equals("default", true) -> "auto"
            else -> normalizeColor(rawFont, default = "auto")
        }
        val fontSize = map["fontSize"]?.toFloatOrNull()?.coerceIn(8f, 48f) ?: 12f
        val fontFamily = map["fontFamily"]?.takeIf { it.isNotBlank() } ?: "Inter"
        val fontStyleInt = map["fontStyle"]?.toIntOrNull() ?: 0
        val bold = (fontStyleInt and 1) != 0
        val italic = (fontStyleInt and 2) != 0
        val underline = (fontStyleInt and 4) != 0
        val strikethrough = (fontStyleInt and 8) != 0
        val labelBgColor = normalizeColor(map["labelBackgroundColor"], default = "none")
        val extras = map.filterKeys { it !in knownKeys }

        return EdgeStyle(
            strokeColor = strokeColor,
            strokeWidth = strokeWidth,
            dashStyle = dashStyle,
            routeMode = routeMode,
            startArrow = startArrow,
            endArrow = endArrow,
            fontColor = fontColor,
            fontSize = fontSize,
            fontFamily = fontFamily,
            bold = bold,
            italic = italic,
            underline = underline,
            strikethrough = strikethrough,
            labelBgColor = labelBgColor,
            extraProps = extras,
        )
    }

    fun fromEdgeStyle(edge: EdgeCell): String {
        val style = edge.style
        val parts = linkedMapOf<String, String>()
        when (style.routeMode) {
            RouteMode.ORTHOGONAL -> {
                parts["edgeStyle"] = "orthogonalEdgeStyle"
                parts["rounded"] = "1"
                parts["orthogonalLoop"] = "1"
            }
            RouteMode.CURVED -> {
                parts["curved"] = "1"
            }
            RouteMode.STRAIGHT -> {
                parts["edgeStyle"] = "none"
            }
        }
        parts["strokeColor"] = style.strokeColor
        parts["strokeWidth"] = formatFloat(style.strokeWidth)
        when (style.dashStyle) {
            DashStyle.SOLID -> {}
            DashStyle.DASHED -> parts["dashed"] = "1"
            DashStyle.DOTTED -> {
                parts["dashed"] = "1"
                parts["dashPattern"] = "1 3"
            }
        }
        parts["startArrow"] = style.startArrow.drawioValue
        parts["endArrow"] = style.endArrow.drawioValue
        parts["fontColor"] = style.fontColor
        parts["fontSize"] = style.fontSize.toInt().toString()
        parts["fontFamily"] = style.fontFamily
        val fontStyle = (if (style.bold) 1 else 0) or
            (if (style.italic) 2 else 0) or
            (if (style.underline) 4 else 0) or
            (if (style.strikethrough) 8 else 0)
        if (fontStyle != 0) parts["fontStyle"] = fontStyle.toString()
        parts["labelBackgroundColor"] = style.labelBgColor
        if (edge.labelOffsetX != 0f) parts["gdLblX"] = formatFloat(edge.labelOffsetX)
        if (edge.labelOffsetY != 0f) parts["gdLblY"] = formatFloat(edge.labelOffsetY)
        edge.exitX?.let { parts["exitX"] = formatFloat(it) }
        edge.exitY?.let { parts["exitY"] = formatFloat(it) }
        edge.entryX?.let { parts["entryX"] = formatFloat(it) }
        edge.entryY?.let { parts["entryY"] = formatFloat(it) }
        style.extraProps.forEach { (k, v) -> if (k !in parts) parts[k] = v }

        return parts.entries.joinToString(";") { (k, v) -> "$k=$v" } + ";"
    }

    fun normalizeColor(raw: String?, default: String): String {
        if (raw.isNullOrBlank() || raw.equals("default", ignoreCase = true)) return default
        if (raw.equals("auto", ignoreCase = true)) return "auto"
        if (raw.equals("none", ignoreCase = true)) return "none"
        val cleaned = if (raw.startsWith("#")) raw else "#$raw"
        return if (cleaned.length == 4 || cleaned.length == 7 || cleaned.length == 9) cleaned.uppercase() else default
    }

    private fun parsePoint(raw: String?): PointFData? {
        if (raw.isNullOrBlank()) return null
        val p = raw.split(',')
        if (p.size != 2) return null
        val x = p[0].toFloatOrNull() ?: return null
        val y = p[1].toFloatOrNull() ?: return null
        return PointFData(x, y)
    }

    private fun formatFloat(v: Float): String {
        val rounded = kotlin.math.round(v * 100f) / 100f
        return if (rounded == rounded.toInt().toFloat()) rounded.toInt().toString() else rounded.toString()
    }
}
