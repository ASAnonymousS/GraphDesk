package com.example.core.shapes

import com.example.core.model.CellStyle
import com.example.core.model.TextAlignMode

data class ShapeLibraryDef(
    val id: String,
    val name: String,
    val shortName: String,
    val description: String,
    val shapes: List<ShapeDef>,
)

data class ShapeDef(
    val key: String,
    val label: String,
    val libraryId: String,
    val defaultWidth: Float = 130f,
    val defaultHeight: Float = 68f,
    val defaultText: String = "",
    val defaultFill: String = "#DAE8FC",
    val defaultStroke: String = "#6C8EBF",
    val rounded: Boolean = false,
    val isContainer: Boolean = false,
    val align: TextAlignMode = TextAlignMode.CENTER,
    val keywords: String = "",
) {
    fun defaultInsertText(): String = ""

    fun toCellStyle(): CellStyle {
        val isTextOnly = key in setOf("text", "heading", "label_plain")
        val is1D = key in setOf("divider_h", "bracket_left", "bracket_right")
        return CellStyle(
            shapeKey = key,
            fillColor = defaultFill,
            strokeColor = if (is1D) "auto" else defaultStroke,
            strokeWidth = if (defaultStroke == "none") 0f else 1.8f,
            rounded = rounded,
            fontColor = when {
                isTextOnly || defaultFill.equals("none", true) -> "auto"
                defaultFill.equals("#1E293B", true) || defaultFill.equals("#0F172A", true) || defaultFill.equals("#2563EB", true) -> "#FFFFFF"
                else -> "#1E293B"
            },
            align = align,
            isContainer = isContainer,
        )
    }
}

/**
 * Complete offline catalog covering all 16 major draw.io shape categories (200+ vector shapes).
 * Vendor-neutral equivalents are provided for cloud & network symbols, and custom .xml
 * <mxlibrary> imports can extend this catalog at runtime.
 */
object ShapeCatalog {

    val libraries: List<ShapeLibraryDef> by lazy {
        listOf(
            ShapeLibraryDef("general", "General", "General", "Universal boxes, text, tables, containers & notes", generalShapes),
            ShapeLibraryDef("flowchart", "Flowchart", "Flow", "Process, decision, terminator, data & connector symbols", flowchartShapes),
            ShapeLibraryDef("basic", "Basic Geometric", "Basic", "Polygons, stars, clouds, banners & geometric solids", basicShapes),
            ShapeLibraryDef("arrows", "Arrows", "Arrows", "Block, curved, double, chevron & split arrows", arrowShapes),
            ShapeLibraryDef("uml", "UML 2.5 & Architecture", "UML", "Classes, interfaces, components, actors & sequence frames", umlShapes),
            ShapeLibraryDef("bpmn", "BPMN 2.0", "BPMN", "Events, tasks, gateways, pools & data objects", bpmnShapes),
            ShapeLibraryDef("er", "Entity Relation (ER)", "ER", "Entities, relationships, attributes & table blocks", erShapes),
            ShapeLibraryDef("network", "Network & Topology", "Network", "Routers, switches, firewalls, servers & devices", networkShapes),
            ShapeLibraryDef("cloud", "Cloud Infrastructure", "Cloud", "Vendor-neutral VPC, compute, storage, K8s & edge", cloudShapes),
            ShapeLibraryDef("rack", "Rack & Server Elevation", "Rack", "1U/2U/4U chassis, blades, UPS, patch panels & cabinets", rackShapes),
            ShapeLibraryDef("mindmap", "Mind Map & Org Chart", "Mind Map", "Central topics, branches, executives & team cards", mindmapShapes),
            ShapeLibraryDef("wireframes", "UI Mockups & Wireframes", "Wireframe", "Phone/browser frames, buttons, inputs, cards & charts", wireframeShapes),
            ShapeLibraryDef("advanced", "Advanced & Swimlanes", "Lanes", "Swimlanes, pools, folders, timelines & regions", advancedShapes),
            ShapeLibraryDef("misc", "Misc & Annotations", "Misc", "Badges, warnings, locks, clocks, pins & status icons", miscShapes),
            ShapeLibraryDef("floorplan", "Floorplans & Spatial", "Floorplan", "Walls, doors, windows, stairs & office furniture", floorplanShapes),
            ShapeLibraryDef("electrical", "Electrical & P&ID", "Electric", "Passives, diodes, logic gates, valves, pumps & tanks", electricalShapes),
        )
    }

    val allShapes: List<ShapeDef> by lazy { libraries.flatMap { it.shapes } }
    private val shapeMap: Map<String, ShapeDef> by lazy { allShapes.associateBy { it.key } }

    fun findByKey(key: String): ShapeDef? = shapeMap[key]

    fun search(query: String, onlyPinnedIds: Set<String>? = null): List<ShapeDef> {
        val q = query.trim().lowercase()
        val pool = if (onlyPinnedIds != null && q.isEmpty()) {
            libraries.filter { it.id in onlyPinnedIds }.flatMap { it.shapes }
        } else {
            allShapes
        }
        if (q.isEmpty()) return pool
        return pool.filter {
            it.label.lowercase().contains(q) ||
                it.key.lowercase().contains(q) ||
                it.keywords.lowercase().contains(q) ||
                it.libraryId.lowercase().contains(q)
        }
    }

    private val generalShapes = listOf(
        ShapeDef("rect", "Rectangle", "general", 130f, 64f, "", "#DAE8FC", "#6C8EBF", keywords = "square box"),
        ShapeDef("rounded_rect", "Rounded Rect", "general", 130f, 64f, "", "#DAE8FC", "#6C8EBF", rounded = true, keywords = "box card pill"),
        ShapeDef("text", "Text", "general", 120f, 36f, "", "none", "none", align = TextAlignMode.LEFT, keywords = "label caption"),
        ShapeDef("heading", "Heading", "general", 180f, 40f, "", "none", "none", align = TextAlignMode.LEFT, keywords = "title header"),
        ShapeDef("ellipse", "Ellipse", "general", 120f, 76f, "Oval", "#D5E8D4", "#82B366", keywords = "oval circle"),
        ShapeDef("circle", "Circle", "general", 80f, 80f, "", "#D5E8D4", "#82B366", keywords = "round dot"),
        ShapeDef("square", "Square", "general", 84f, 84f, "", "#DAE8FC", "#6C8EBF"),
        ShapeDef("callout", "Callout", "general", 140f, 80f, "Note", "#FFF2CC", "#D6B656", keywords = "speech bubble"),
        ShapeDef("note", "Sticky Note", "general", 126f, 90f, "Note", "#FFF2CC", "#D6B656", keywords = "memo folded"),
        ShapeDef("list_box", "List", "general", 150f, 110f, "List\n• Item 1\n• Item 2\n• Item 3", "#F8FAFC", "#64748B", align = TextAlignMode.LEFT, keywords = "items menu"),
        ShapeDef("table_box", "Table", "general", 210f, 126f, "", "#F8FAFC", "#64748B", keywords = "grid rows columns"),
        ShapeDef("cylinder", "Cylinder", "general", 104f, 92f, "Storage", "#E1D5E7", "#9673A6", keywords = "database barrel"),
        ShapeDef("cube", "Cube", "general", 110f, 96f, "Cube", "#DAE8FC", "#6C8EBF", keywords = "3d box"),
        ShapeDef("tape", "Tape", "general", 130f, 64f, "Tape", "#FFE6CC", "#D79B00", keywords = "ribbon wave"),
        ShapeDef("bevel_card", "Card", "general", 120f, 80f, "Card", "#F5F5F5", "#666666", keywords = "corner cut"),
        ShapeDef("internal_storage", "Internal Storage", "general", 116f, 84f, "Memory", "#E1D5E7", "#9673A6"),
        ShapeDef("bracket_left", "Left Bracket", "general", 44f, 110f, "", "none", "auto", keywords = "curly brace"),
        ShapeDef("bracket_right", "Right Bracket", "general", 44f, 110f, "", "none", "auto", keywords = "curly brace"),
        ShapeDef("divider_h", "Divider Line", "general", 180f, 24f, "", "none", "auto", keywords = "horizontal rule"),
    )

    private val flowchartShapes = listOf(
        ShapeDef("process", "Process", "flowchart", 140f, 64f, "Process", "#DAE8FC", "#6C8EBF", rounded = true, keywords = "step action"),
        ShapeDef("diamond", "Decision", "flowchart", 120f, 86f, "Valid?", "#FFF2CC", "#D6B656", keywords = "rhombus branch if"),
        ShapeDef("terminator", "Start / End", "flowchart", 136f, 54f, "Start", "#D5E8D4", "#82B366", rounded = true, keywords = "oval pill begin stop"),
        ShapeDef("subprocess", "Subprocess", "flowchart", 146f, 68f, "Subprocess", "#DAE8FC", "#6C8EBF", keywords = "predefined routine"),
        ShapeDef("parallelogram", "Data (I/O)", "flowchart", 140f, 64f, "Input / Output", "#FFE6CC", "#D79B00", keywords = "input output"),
        ShapeDef("document", "Document", "flowchart", 132f, 76f, "Report", "#F8CECC", "#B85450", keywords = "file page"),
        ShapeDef("multi_document", "Multi-Document", "flowchart", 136f, 82f, "Docs", "#F8CECC", "#B85450", keywords = "stack files"),
        ShapeDef("database", "Database", "flowchart", 104f, 92f, "DB", "#E1D5E7", "#9673A6", keywords = "sql store cylinder"),
        ShapeDef("manual_input", "Manual Input", "flowchart", 136f, 68f, "Input", "#FFE6CC", "#D79B00"),
        ShapeDef("manual_op", "Manual Op", "flowchart", 130f, 68f, "Manual", "#FFE6CC", "#D79B00"),
        ShapeDef("display_shape", "Display", "flowchart", 134f, 64f, "Screen", "#DAE8FC", "#6C8EBF", keywords = "monitor"),
        ShapeDef("preparation", "Preparation", "flowchart", 136f, 66f, "Prepare", "#E1D5E7", "#9673A6", keywords = "hexagon setup"),
        ShapeDef("delay", "Delay", "flowchart", 132f, 64f, "Wait", "#FFF2CC", "#D6B656", keywords = "d shape pause"),
        ShapeDef("stored_data", "Stored Data", "flowchart", 132f, 64f, "Buffer", "#E1D5E7", "#9673A6"),
        ShapeDef("direct_data", "Direct Data", "flowchart", 130f, 68f, "Disk", "#E1D5E7", "#9673A6"),
        ShapeDef("sequential_data", "Sequential Data", "flowchart", 104f, 90f, "Queue", "#E1D5E7", "#9673A6"),
        ShapeDef("merge_shape", "Merge", "flowchart", 100f, 76f, "Merge", "#D5E8D4", "#82B366", keywords = "triangle"),
        ShapeDef("extract_shape", "Extract", "flowchart", 100f, 76f, "Extract", "#D5E8D4", "#82B366", keywords = "triangle up"),
        ShapeDef("collate", "Collate", "flowchart", 84f, 84f, "", "#DAE8FC", "#6C8EBF", keywords = "hourglass"),
        ShapeDef("sort_shape", "Sort", "flowchart", 86f, 86f, "", "#DAE8FC", "#6C8EBF", keywords = "diamond line"),
        ShapeDef("or_junction", "Or Junction", "flowchart", 64f, 64f, "", "#FFF2CC", "#D6B656", keywords = "cross circle"),
        ShapeDef("sum_junction", "Sum Junction", "flowchart", 64f, 64f, "", "#FFF2CC", "#D6B656", keywords = "x circle"),
        ShapeDef("offpage_ref", "Off-Page Ref", "flowchart", 90f, 80f, "A", "#F5F5F5", "#666666", keywords = "pentagon"),
        ShapeDef("onpage_conn", "Connector", "flowchart", 56f, 56f, "1", "#F5F5F5", "#666666", keywords = "circle"),
        ShapeDef("annotation", "Annotation", "flowchart", 132f, 64f, "Comment", "#F8FAFC", "#64748B", align = TextAlignMode.LEFT),
    )

    private val basicShapes = listOf(
        ShapeDef("triangle", "Triangle", "basic", 100f, 86f, "", "#DAE8FC", "#6C8EBF", keywords = "pyramid"),
        ShapeDef("right_triangle", "Right Triangle", "basic", 100f, 86f, "", "#DAE8FC", "#6C8EBF"),
        ShapeDef("trapezoid", "Trapezoid", "basic", 132f, 68f, "", "#FFE6CC", "#D79B00"),
        ShapeDef("pentagon", "Pentagon", "basic", 96f, 92f, "", "#D5E8D4", "#82B366"),
        ShapeDef("hexagon", "Hexagon", "basic", 118f, 86f, "", "#E1D5E7", "#9673A6"),
        ShapeDef("octagon", "Octagon", "basic", 96f, 96f, "", "#F8CECC", "#B85450", keywords = "stop"),
        ShapeDef("star4", "4-Pt Star", "basic", 90f, 90f, "", "#FFF2CC", "#D6B656", keywords = "spark"),
        ShapeDef("star5", "5-Pt Star", "basic", 96f, 92f, "", "#FFF2CC", "#D6B656", keywords = "favorite rating"),
        ShapeDef("star6", "6-Pt Star", "basic", 96f, 96f, "", "#FFF2CC", "#D6B656"),
        ShapeDef("star8", "8-Pt Burst", "basic", 96f, 96f, "", "#FFE6CC", "#D79B00", keywords = "badge"),
        ShapeDef("cross_shape", "Cross / Plus", "basic", 84f, 84f, "", "#D5E8D4", "#82B366"),
        ShapeDef("cloud", "Cloud", "basic", 148f, 88f, "Cloud", "#E0F2FE", "#0284C7", keywords = "weather sky"),
        ShapeDef("heart_shape", "Heart", "basic", 90f, 84f, "", "#FCE7F3", "#DB2777"),
        ShapeDef("shield_shape", "Shield", "basic", 90f, 102f, "", "#DCFCE7", "#16A34A", keywords = "security"),
        ShapeDef("ring_shape", "Ring / Donut", "basic", 88f, 88f, "", "#E0E7FF", "#4F46E5"),
        ShapeDef("pie_shape", "Pie Slice", "basic", 88f, 88f, "", "#FFE4E6", "#E11D48"),
        ShapeDef("banner_shape", "Banner", "basic", 156f, 56f, "Banner", "#FEF3C7", "#D97706", keywords = "ribbon"),
        ShapeDef("arch_shape", "Arch", "basic", 112f, 86f, "", "#E2E8F0", "#475569"),
        ShapeDef("wave_shape", "Wave", "basic", 140f, 64f, "", "#CFFAFE", "#0891B2"),
        ShapeDef("pill", "Capsule / Pill", "basic", 136f, 50f, "Tag", "#DBEAFE", "#2563EB", rounded = true),
    )

    private val arrowShapes = listOf(
        ShapeDef("arrow_right", "Right Arrow", "arrows", 130f, 52f, "", "#DAE8FC", "#6C8EBF", keywords = "next forward"),
        ShapeDef("arrow_left", "Left Arrow", "arrows", 130f, 52f, "", "#DAE8FC", "#6C8EBF", keywords = "back prev"),
        ShapeDef("arrow_up", "Up Arrow", "arrows", 60f, 110f, "", "#D5E8D4", "#82B366"),
        ShapeDef("arrow_down", "Down Arrow", "arrows", 60f, 110f, "", "#D5E8D4", "#82B366"),
        ShapeDef("arrow_double", "Double Arrow", "arrows", 144f, 48f, "", "#E1D5E7", "#9673A6", keywords = "both bidirectional"),
        ShapeDef("chevron", "Chevron / Step", "arrows", 138f, 60f, "Step", "#FFE6CC", "#D79B00", keywords = "stage phase"),
        ShapeDef("arrow_notched", "Notched Arrow", "arrows", 138f, 56f, "", "#FFE6CC", "#D79B00"),
        ShapeDef("arrow_bent", "Bent Arrow", "arrows", 104f, 96f, "", "#DAE8FC", "#6C8EBF", keywords = "elbow turn"),
        ShapeDef("arrow_uturn", "U-Turn Arrow", "arrows", 96f, 96f, "", "#F8CECC", "#B85450", keywords = "return loop"),
        ShapeDef("arrow_curved", "Curved Arrow", "arrows", 116f, 84f, "", "#D5E8D4", "#82B366"),
        ShapeDef("arrow_circular", "Cycle Arrow", "arrows", 92f, 92f, "", "#E0F2FE", "#0284C7", keywords = "refresh repeat"),
        ShapeDef("arrow_split", "Split Arrow", "arrows", 116f, 96f, "", "#E1D5E7", "#9673A6", keywords = "fork"),
        ShapeDef("arrow_quad", "4-Way Arrow", "arrows", 96f, 96f, "", "#F1F5F9", "#475569", keywords = "move compass"),
    )

    private val umlShapes = listOf(
        ShapeDef("uml_class", "Class", "uml", 168f, 116f, "ClassName\n---\n+ id: String\n+ name: String\n---\n+ save(): Unit", "#F8FAFC", "#475569", align = TextAlignMode.LEFT, keywords = "object oop"),
        ShapeDef("uml_interface", "Interface", "uml", 160f, 94f, "«interface»\nRepository\n---\n+ find(id): Item", "#EFF6FF", "#3B82F6", align = TextAlignMode.LEFT),
        ShapeDef("uml_abstract", "Abstract Class", "uml", 160f, 98f, "«abstract»\nBaseModel\n---\n+ validate()", "#F5F3FF", "#7C3AED", align = TextAlignMode.LEFT),
        ShapeDef("uml_enum", "Enum", "uml", 140f, 96f, "«enum»\nStatus\n---\nOPEN\nCLOSED", "#FEF3C7", "#D97706", align = TextAlignMode.LEFT),
        ShapeDef("uml_component", "Component", "uml", 148f, 80f, "AuthService", "#E0F2FE", "#0284C7", keywords = "module microservice"),
        ShapeDef("uml_artifact", "Artifact", "uml", 120f, 86f, "app.apk", "#F1F5F9", "#475569"),
        ShapeDef("package_box", "Package", "uml", 156f, 108f, "com.example", "#FEF9C3", "#CA8A04", align = TextAlignMode.LEFT, isContainer = true, keywords = "folder namespace"),
        ShapeDef("deploy_node", "Deployment Node", "uml", 152f, 100f, "«device»\nAndroid", "#ECFDF5", "#059669", keywords = "cube host server"),
        ShapeDef("uml_actor", "Actor", "uml", 68f, 100f, "User", "none", "#334155", keywords = "person stick figure"),
        ShapeDef("use_case", "Use Case", "uml", 148f, 70f, "Sign In", "#DBEAFE", "#2563EB", keywords = "oval"),
        ShapeDef("sys_boundary", "System Boundary", "uml", 220f, 150f, "System", "#F8FAFC", "#475569", isContainer = true),
        ShapeDef("lifeline", "Lifeline", "uml", 112f, 150f, ":Service", "#EEF2FF", "#4F46E5", keywords = "sequence"),
        ShapeDef("activation_bar", "Activation Bar", "uml", 28f, 96f, "", "#DBEAFE", "#2563EB", keywords = "sequence"),
        ShapeDef("seq_frame", "Combined Fragment", "uml", 200f, 128f, "alt", "#F8FAFC", "#64748B", isContainer = true, align = TextAlignMode.LEFT, keywords = "loop opt sequence"),
        ShapeDef("state_initial", "Initial State", "uml", 40f, 40f, "", "#1E293B", "#1E293B", keywords = "start dot"),
        ShapeDef("state_final", "Final State", "uml", 44f, 44f, "", "#1E293B", "#1E293B", keywords = "end bullseye"),
        ShapeDef("fork_bar", "Fork / Join Bar", "uml", 140f, 18f, "", "#1E293B", "#1E293B", keywords = "sync bar"),
        ShapeDef("uml_note", "UML Note", "uml", 136f, 80f, "Constraint", "#FEF9C3", "#CA8A04", align = TextAlignMode.LEFT),
    )

    private val bpmnShapes = listOf(
        ShapeDef("bpmn_start", "Start Event", "bpmn", 58f, 58f, "", "#DCFCE7", "#16A34A", keywords = "circle begin"),
        ShapeDef("bpmn_intermediate", "Intermediate", "bpmn", 58f, 58f, "", "#FEF3C7", "#D97706", keywords = "double circle"),
        ShapeDef("bpmn_end", "End Event", "bpmn", 58f, 58f, "", "#FEE2E2", "#DC2626", keywords = "thick circle"),
        ShapeDef("bpmn_timer", "Timer Event", "bpmn", 60f, 60f, "", "#FEF3C7", "#D97706", keywords = "clock schedule"),
        ShapeDef("bpmn_message", "Message Event", "bpmn", 60f, 60f, "", "#E0F2FE", "#0284C7", keywords = "envelope email"),
        ShapeDef("bpmn_task", "Task", "bpmn", 140f, 72f, "Review Order", "#EFF6FF", "#2563EB", rounded = true, keywords = "activity"),
        ShapeDef("bpmn_user_task", "User Task", "bpmn", 140f, 72f, "Approve", "#EFF6FF", "#2563EB", rounded = true),
        ShapeDef("bpmn_service_task", "Service Task", "bpmn", 140f, 72f, "Call API", "#F0FDF4", "#16A34A", rounded = true),
        ShapeDef("bpmn_subprocess", "Sub-Process", "bpmn", 160f, 88f, "Fulfillment", "#EFF6FF", "#2563EB", rounded = true),
        ShapeDef("bpmn_gw_xor", "XOR Gateway", "bpmn", 68f, 68f, "", "#FEF3C7", "#D97706", keywords = "exclusive decision"),
        ShapeDef("bpmn_gw_and", "AND Gateway", "bpmn", 68f, 68f, "", "#FEF3C7", "#D97706", keywords = "parallel plus"),
        ShapeDef("bpmn_gw_or", "OR Gateway", "bpmn", 68f, 68f, "", "#FEF3C7", "#D97706", keywords = "inclusive"),
        ShapeDef("bpmn_data_object", "Data Object", "bpmn", 74f, 88f, "Invoice", "#F8FAFC", "#475569"),
        ShapeDef("bpmn_data_store", "Data Store", "bpmn", 96f, 84f, "CRM", "#E1D5E7", "#7C3AED"),
    )

    private val erShapes = listOf(
        ShapeDef("er_entity", "Entity Table", "er", 164f, 114f, "Users\n---\nPK id\nemail\ncreated_at", "#EFF6FF", "#2563EB", align = TextAlignMode.LEFT, keywords = "sql table schema"),
        ShapeDef("er_weak_entity", "Weak Entity", "er", 136f, 64f, "OrderItem", "#FEF3C7", "#D97706", keywords = "double box"),
        ShapeDef("er_relationship", "Relationship", "er", 120f, 78f, "owns", "#DCFCE7", "#16A34A", keywords = "diamond"),
        ShapeDef("er_ident_rel", "Identifying Rel", "er", 126f, 80f, "belongs to", "#DCFCE7", "#16A34A"),
        ShapeDef("er_attribute", "Attribute", "er", 118f, 52f, "email", "#F1F5F9", "#475569", keywords = "oval column"),
        ShapeDef("er_key_attr", "Key Attribute", "er", 118f, 52f, "user_id", "#DBEAFE", "#2563EB", keywords = "pk primary"),
        ShapeDef("er_multi_attr", "Multivalued Attr", "er", 124f, 56f, "phones", "#F3E8FF", "#9333EA"),
        ShapeDef("er_assoc_entity", "Associative", "er", 140f, 78f, "Enrollment", "#FFE4E6", "#E11D48"),
    )

    private val networkShapes = listOf(
        ShapeDef("net_router", "Router", "network", 88f, 88f, "Router", "#DBEAFE", "#1D4ED8", keywords = "cisco gateway"),
        ShapeDef("net_switch", "Switch", "network", 104f, 68f, "Switch", "#DBEAFE", "#1D4ED8", keywords = "lan l2 l3"),
        ShapeDef("net_firewall", "Firewall", "network", 92f, 84f, "Firewall", "#FEE2E2", "#B91C1C", keywords = "security brick"),
        ShapeDef("net_lb", "Load Balancer", "network", 92f, 88f, "LB", "#DCFCE7", "#15803D", keywords = "proxy traffic"),
        ShapeDef("net_server", "Server", "network", 78f, 96f, "Server", "#E2E8F0", "#334155", keywords = "host linux"),
        ShapeDef("net_vm", "Virtual Machine", "network", 102f, 82f, "VM", "#EDE9FE", "#6D28D9"),
        ShapeDef("net_wifi", "Wireless AP", "network", 84f, 84f, "Wi-Fi AP", "#CFFAFE", "#0E7490", keywords = "antenna"),
        ShapeDef("net_laptop", "Laptop", "network", 104f, 76f, "Client", "#F1F5F9", "#334155", keywords = "computer"),
        ShapeDef("net_desktop", "Workstation", "network", 98f, 84f, "PC", "#F1F5F9", "#334155", keywords = "monitor"),
        ShapeDef("net_phone", "Smartphone", "network", 62f, 96f, "Mobile", "#F1F5F9", "#334155", keywords = "android ios"),
        ShapeDef("net_printer", "Printer", "network", 88f, 80f, "Printer", "#F1F5F9", "#334155"),
        ShapeDef("net_nas", "NAS Storage", "network", 84f, 90f, "NAS", "#E0E7FF", "#4338CA", keywords = "san disk"),
        ShapeDef("net_vpn", "VPN Gateway", "network", 96f, 84f, "VPN", "#FEF3C7", "#B45309", keywords = "tunnel"),
        ShapeDef("net_globe", "Internet", "network", 86f, 86f, "WAN", "#E0F2FE", "#0369A1", keywords = "web globe"),
    )

    private val cloudShapes = listOf(
        ShapeDef("cloud_cluster", "Cloud Zone", "cloud", 160f, 96f, "Cloud", "#E0F2FE", "#0284C7", keywords = "aws azure gcp"),
        ShapeDef("cloud_vpc", "VPC / Subnet", "cloud", 230f, 150f, "VPC Boundary", "#F0F9FF", "#0284C7", isContainer = true, align = TextAlignMode.LEFT),
        ShapeDef("cloud_az", "Availability Zone", "cloud", 190f, 130f, "AZ-1", "#F0FDF4", "#16A34A", isContainer = true, align = TextAlignMode.LEFT),
        ShapeDef("cloud_gateway", "API Gateway", "cloud", 104f, 84f, "API GW", "#EDE9FE", "#7C3AED", keywords = "ingress"),
        ShapeDef("cloud_compute", "Compute", "cloud", 96f, 84f, "Compute", "#FFEDD5", "#EA580C", keywords = "ec2 vm"),
        ShapeDef("cloud_container", "Container / Pod", "cloud", 98f, 82f, "Pod", "#DBEAFE", "#2563EB", keywords = "docker k8s"),
        ShapeDef("cloud_function", "Serverless", "cloud", 96f, 84f, "Function", "#FEF3C7", "#D97706", keywords = "lambda"),
        ShapeDef("cloud_db", "Managed DB", "cloud", 98f, 90f, "Cloud DB", "#E0E7FF", "#4F46E5", keywords = "rds postgres"),
        ShapeDef("cloud_bucket", "Object Bucket", "cloud", 96f, 88f, "Bucket", "#DCFCE7", "#16A34A", keywords = "s3 gcs blob"),
        ShapeDef("cloud_queue", "Message Queue", "cloud", 118f, 68f, "Queue", "#FCE7F3", "#DB2777", keywords = "kafka sqs pubsub"),
        ShapeDef("cloud_cdn", "CDN / Edge", "cloud", 96f, 84f, "Edge", "#CFFAFE", "#0891B2"),
        ShapeDef("cloud_iam", "IAM / Auth", "cloud", 90f, 92f, "IAM", "#FEE2E2", "#DC2626", keywords = "shield token"),
        ShapeDef("cloud_logs", "Observability", "cloud", 104f, 80f, "Metrics", "#F1F5F9", "#475569", keywords = "monitoring"),
        ShapeDef("cloud_k8s", "K8s Cluster", "cloud", 104f, 92f, "Cluster", "#DBEAFE", "#1D4ED8", keywords = "kubernetes"),
    )

    private val rackShapes = listOf(
        ShapeDef("rack_cabinet", "Rack Cabinet", "rack", 150f, 220f, "Rack 42U", "#F8FAFC", "#334155", isContainer = true, keywords = "enclosure"),
        ShapeDef("rack_1u", "1U Server", "rack", 180f, 34f, "Web-01", "#E2E8F0", "#475569"),
        ShapeDef("rack_2u", "2U Server", "rack", 180f, 52f, "DB-Primary", "#CBD5E1", "#334155"),
        ShapeDef("rack_4u", "4U Storage", "rack", 180f, 76f, "SAN Array", "#DBEAFE", "#1E40AF"),
        ShapeDef("rack_patch", "Patch Panel", "rack", 180f, 36f, "Patch 24P", "#E2E8F0", "#475569"),
        ShapeDef("rack_ups", "UPS Battery", "rack", 180f, 58f, "UPS 3kVA", "#FEF3C7", "#92400E"),
        ShapeDef("rack_blank", "Blank Plate", "rack", 180f, 28f, "", "#F1F5F9", "#94A3B8"),
    )

    private val mindmapShapes = listOf(
        ShapeDef("mm_central", "Central Topic", "mindmap", 168f, 68f, "Main Idea", "#2563EB", "#1D4ED8", rounded = true, keywords = "root hub"),
        ShapeDef("mm_branch", "Branch Topic", "mindmap", 136f, 48f, "Topic", "#DBEAFE", "#3B82F6", rounded = true),
        ShapeDef("mm_subtopic", "Sub-Topic", "mindmap", 122f, 38f, "Detail", "none", "#64748B", keywords = "underline"),
        ShapeDef("idea_cloud", "Idea Bubble", "mindmap", 138f, 78f, "Idea", "#FEF3C7", "#D97706"),
        ShapeDef("org_exec", "Executive Card", "mindmap", 160f, 72f, "VP Product\nJordan Lee", "#1E293B", "#0F172A", rounded = true),
        ShapeDef("org_person", "Member Card", "mindmap", 150f, 64f, "Lead Dev\nSam Patel", "#F8FAFC", "#475569", rounded = true),
        ShapeDef("org_dept", "Department", "mindmap", 176f, 88f, "Engineering", "#ECFDF5", "#059669", isContainer = true),
    )

    private val wireframeShapes = listOf(
        ShapeDef("wf_phone", "Phone Frame", "wireframes", 170f, 290f, "", "#FFFFFF", "#475569", isContainer = true, keywords = "mobile android"),
        ShapeDef("wf_browser", "Browser Window", "wireframes", 240f, 168f, "https://app.local", "#FFFFFF", "#64748B", isContainer = true, keywords = "web desktop"),
        ShapeDef("wf_appbar", "App Bar", "wireframes", 190f, 44f, "Header", "#E2E8F0", "#64748B"),
        ShapeDef("wf_button", "Primary Button", "wireframes", 128f, 42f, "Continue", "#2563EB", "#1D4ED8", rounded = true),
        ShapeDef("wf_button_out", "Outline Button", "wireframes", 128f, 42f, "Cancel", "#FFFFFF", "#2563EB", rounded = true),
        ShapeDef("wf_input", "Text Input", "wireframes", 176f, 42f, "Enter email…", "#FFFFFF", "#94A3B8", align = TextAlignMode.LEFT),
        ShapeDef("wf_search", "Search Bar", "wireframes", 184f, 42f, "Search…", "#F8FAFC", "#94A3B8", rounded = true, align = TextAlignMode.LEFT),
        ShapeDef("wf_card", "Card Placeholder", "wireframes", 170f, 108f, "Card Title", "#FFFFFF", "#CBD5E1", rounded = true),
        ShapeDef("wf_image", "Image Box", "wireframes", 148f, 100f, "", "#F1F5F9", "#94A3B8", keywords = "media photo"),
        ShapeDef("wf_avatar", "Avatar", "wireframes", 56f, 56f, "", "#E2E8F0", "#94A3B8", keywords = "profile user"),
        ShapeDef("wf_toggle", "Toggle Switch", "wireframes", 64f, 34f, "", "#2563EB", "#1D4ED8"),
        ShapeDef("wf_checkbox", "Checkbox", "wireframes", 124f, 30f, "Accept terms", "none", "#475569", align = TextAlignMode.LEFT),
        ShapeDef("wf_slider", "Slider", "wireframes", 160f, 28f, "", "none", "#2563EB"),
        ShapeDef("wf_chart_bar", "Bar Chart", "wireframes", 156f, 100f, "", "#FFFFFF", "#94A3B8"),
        ShapeDef("wf_chart_line", "Line Chart", "wireframes", 156f, 100f, "", "#FFFFFF", "#94A3B8"),
    )

    private val advancedShapes = listOf(
        ShapeDef("swimlane", "Swimlane (H)", "advanced", 300f, 150f, "Phase 1", "#F8FAFC", "#64748B", isContainer = true, align = TextAlignMode.LEFT),
        ShapeDef("pool", "Vertical Pool", "advanced", 180f, 240f, "Department", "#F8FAFC", "#475569", isContainer = true),
        ShapeDef("group_box", "Group Container", "advanced", 220f, 150f, "Group", "#F1F5F9", "#64748B", isContainer = true, align = TextAlignMode.LEFT),
        ShapeDef("cross_table", "Cross Matrix", "advanced", 220f, 150f, "Matrix", "#FFFFFF", "#475569", isContainer = true),
        ShapeDef("tab_container", "Tabbed Box", "advanced", 200f, 120f, "Tab 1", "#F8FAFC", "#64748B", isContainer = true),
        ShapeDef("folder", "Folder", "advanced", 148f, 96f, "Folder", "#FEF3C7", "#D97706"),
        ShapeDef("timeline_band", "Timeline Band", "advanced", 240f, 44f, "Q1  •  Q2  •  Q3", "#E0E7FF", "#4F46E5", rounded = true),
        ShapeDef("card_stack", "Card Stack", "advanced", 140f, 88f, "Items", "#F8FAFC", "#64748B"),
    )

    private val miscShapes = listOf(
        ShapeDef("badge_info", "Info", "misc", 56f, 56f, "", "#DBEAFE", "#2563EB"),
        ShapeDef("badge_warn", "Warning", "misc", 64f, 58f, "", "#FEF3C7", "#D97706", keywords = "alert triangle"),
        ShapeDef("badge_check", "Check", "misc", 56f, 56f, "", "#DCFCE7", "#16A34A", keywords = "done ok"),
        ShapeDef("badge_cross", "Error / X", "misc", 56f, 56f, "", "#FEE2E2", "#DC2626", keywords = "close fail"),
        ShapeDef("icon_lock", "Lock", "misc", 60f, 70f, "", "#E2E8F0", "#334155", keywords = "security auth"),
        ShapeDef("icon_key", "Key", "misc", 76f, 44f, "", "#FEF3C7", "#B45309"),
        ShapeDef("icon_clock", "Clock", "misc", 60f, 60f, "", "#E0F2FE", "#0284C7", keywords = "time schedule"),
        ShapeDef("icon_gear", "Gear / Cog", "misc", 68f, 68f, "", "#E2E8F0", "#475569", keywords = "settings config"),
        ShapeDef("icon_flag", "Flag", "misc", 66f, 78f, "", "#FEE2E2", "#DC2626", keywords = "milestone"),
        ShapeDef("icon_pin", "Location Pin", "misc", 58f, 76f, "", "#FCE7F3", "#DB2777", keywords = "map"),
        ShapeDef("icon_mail", "Envelope", "misc", 84f, 58f, "", "#E0F2FE", "#0284C7", keywords = "email message"),
        ShapeDef("icon_calendar", "Calendar", "misc", 76f, 76f, "", "#FFFFFF", "#2563EB", keywords = "date"),
        ShapeDef("progress_bar", "Progress Bar", "misc", 156f, 26f, "", "#E2E8F0", "#2563EB"),
    )

    private val floorplanShapes = listOf(
        ShapeDef("fp_room", "Room Box", "floorplan", 210f, 150f, "Conference Room", "#F8FAFC", "#334155", isContainer = true),
        ShapeDef("fp_wall", "Wall Segment", "floorplan", 160f, 16f, "", "#334155", "#0F172A"),
        ShapeDef("fp_door", "Door Swing", "floorplan", 68f, 68f, "", "none", "#334155"),
        ShapeDef("fp_window", "Window", "floorplan", 96f, 18f, "", "#E0F2FE", "#0284C7"),
        ShapeDef("fp_stairs", "Staircase", "floorplan", 90f, 130f, "", "#F1F5F9", "#475569"),
        ShapeDef("fp_desk", "Office Desk", "floorplan", 120f, 62f, "", "#FEF3C7", "#92400E"),
        ShapeDef("fp_table", "Round Table", "floorplan", 88f, 88f, "", "#FEF3C7", "#92400E"),
        ShapeDef("fp_chair", "Chair", "floorplan", 44f, 44f, "", "#E2E8F0", "#475569"),
        ShapeDef("fp_sofa", "Sofa", "floorplan", 124f, 58f, "", "#E0E7FF", "#4338CA"),
        ShapeDef("fp_plant", "Plant", "floorplan", 50f, 50f, "", "#DCFCE7", "#15803D"),
    )

    private val electricalShapes = listOf(
        ShapeDef("el_resistor", "Resistor", "electrical", 104f, 36f, "R1", "none", "#1E293B", keywords = "ohm"),
        ShapeDef("el_capacitor", "Capacitor", "electrical", 78f, 48f, "C1", "none", "#1E293B"),
        ShapeDef("el_inductor", "Inductor", "electrical", 104f, 40f, "L1", "none", "#1E293B", keywords = "coil"),
        ShapeDef("el_diode", "Diode", "electrical", 84f, 48f, "D1", "none", "#1E293B"),
        ShapeDef("el_ground", "Ground", "electrical", 52f, 52f, "", "none", "#1E293B", keywords = "gnd"),
        ShapeDef("el_battery", "Power Source", "electrical", 84f, 52f, "5V", "none", "#1E293B"),
        ShapeDef("el_switch", "Switch", "electrical", 88f, 40f, "SW", "none", "#1E293B"),
        ShapeDef("el_and", "AND Gate", "electrical", 92f, 58f, "AND", "#F8FAFC", "#1E293B", keywords = "logic"),
        ShapeDef("el_or", "OR Gate", "electrical", 92f, 58f, "OR", "#F8FAFC", "#1E293B", keywords = "logic"),
        ShapeDef("el_not", "NOT Gate", "electrical", 86f, 54f, "", "#F8FAFC", "#1E293B", keywords = "inverter"),
        ShapeDef("el_valve", "Valve (P&ID)", "electrical", 82f, 52f, "V1", "#E0F2FE", "#0369A1"),
        ShapeDef("el_pump", "Pump (P&ID)", "electrical", 68f, 68f, "", "#DCFCE7", "#15803D"),
        ShapeDef("el_tank", "Tank (P&ID)", "electrical", 84f, 108f, "T1", "#E2E8F0", "#334155"),
    )
}
