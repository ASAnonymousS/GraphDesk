package com.example.core.shapes

import com.example.core.model.ArrowType
import com.example.core.model.CellStyle
import com.example.core.model.DashStyle
import com.example.core.model.DiagramLayer
import com.example.core.model.DiagramPage
import com.example.core.model.EdgeCell
import com.example.core.model.EdgeStyle
import com.example.core.model.MxDocument
import com.example.core.model.RouteMode
import com.example.core.model.TextAlignMode
import com.example.core.model.VertexCell

data class TemplateSpec(
    val id: String,
    val title: String,
    val category: String,
    val builder: () -> MxDocument,
)

object StarterTemplates {

    val all: List<TemplateSpec> by lazy {
        listOf(
            TemplateSpec("tpl_flowchart", "User Checkout Flow", "Flowchart") { checkoutFlowchart() },
            TemplateSpec("tpl_microservices", "Cloud Microservices", "Architecture") { microservicesArch() },
            TemplateSpec("tpl_network", "Office Network Topology", "Network") { networkTopology() },
            TemplateSpec("tpl_er", "E-Commerce ER Schema", "Database") { erSchema() },
            TemplateSpec("tpl_mindmap", "Product Launch Mind Map", "Mind Map") { launchMindMap() },
            TemplateSpec("tpl_wireframe", "Mobile App Wireframe", "Wireframe") { mobileWireframe() },
        )
    }

    private fun v(
        id: String,
        key: String,
        label: String,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        fill: String,
        stroke: String,
        rounded: Boolean = false,
        bold: Boolean = false,
        isContainer: Boolean = false,
        align: TextAlignMode = TextAlignMode.CENTER,
        fontColor: String = "#1E293B",
        parent: String = "1",
    ) = VertexCell(
        id = id,
        parentId = parent,
        value = label,
        x = x,
        y = y,
        width = w,
        height = h,
        style = CellStyle(
            shapeKey = key,
            fillColor = fill,
            strokeColor = stroke,
            rounded = rounded,
            bold = bold,
            isContainer = isContainer,
            align = align,
            fontColor = fontColor,
            strokeWidth = 1.6f,
        ),
    )

    private fun e(
        id: String,
        src: String,
        tgt: String,
        label: String = "",
        mode: RouteMode = RouteMode.ORTHOGONAL,
        dashed: Boolean = false,
        color: String = "#475569",
        endArrow: ArrowType = ArrowType.CLASSIC,
        startArrow: ArrowType = ArrowType.NONE,
    ) = EdgeCell(
        id = id,
        sourceId = src,
        targetId = tgt,
        value = label,
        style = EdgeStyle(
            strokeColor = color,
            dashStyle = if (dashed) DashStyle.DASHED else DashStyle.SOLID,
            routeMode = mode,
            startArrow = startArrow,
            endArrow = endArrow,
        ),
    )

    fun checkoutFlowchart(): MxDocument {
        val p1 = DiagramPage(
            id = "page_flow_1",
            name = "Checkout Flow",
            layers = listOf(DiagramLayer("1", "Main Flow")),
            cells = listOf(
                v("f1", "terminator", "Start Order", 220f, 40f, 148f, 52f, "#DCFCE7", "#16A34A", rounded = true, bold = true),
                v("f2", "process", "Review Cart", 220f, 130f, 148f, 60f, "#DBEAFE", "#2563EB", rounded = true),
                v("f3", "diamond", "In Stock?", 224f, 232f, 140f, 88f, "#FEF3C7", "#D97706"),
                v("f4", "process", "Process Payment", 220f, 362f, 148f, 60f, "#DBEAFE", "#2563EB", rounded = true),
                v("f5", "callout", "Notify Restock", 420f, 238f, 140f, 76f, "#FEE2E2", "#DC2626"),
                v("f6", "database", "Orders DB", 420f, 352f, 108f, 84f, "#EDE9FE", "#7C3AED"),
                v("f7", "terminator", "Order Confirmed", 220f, 464f, 148f, 52f, "#DCFCE7", "#16A34A", rounded = true, bold = true),
                e("fe1", "f1", "f2"),
                e("fe2", "f2", "f3"),
                e("fe3", "f3", "f4", "Yes"),
                e("fe4", "f3", "f5", "No", dashed = true, color = "#DC2626"),
                e("fe5", "f4", "f6", "Save"),
                e("fe6", "f4", "f7"),
            ),
        )
        val p2 = DiagramPage(
            id = "page_flow_2",
            name = "Refund Flow",
            cells = listOf(
                v("r1", "terminator", "Request Refund", 160f, 80f, 150f, 54f, "#FEF3C7", "#D97706", rounded = true),
                v("r2", "diamond", "Eligible?", 170f, 180f, 130f, 80f, "#DBEAFE", "#2563EB"),
                v("r3", "terminator", "Issue Credit", 160f, 310f, 150f, 54f, "#DCFCE7", "#16A34A", rounded = true),
                e("re1", "r1", "r2"),
                e("re2", "r2", "r3", "Yes"),
            ),
        )
        return MxDocument(title = "User Checkout Flow", pages = listOf(p1, p2), activePageId = p1.id)
    }

    fun microservicesArch(): MxDocument {
        val page = DiagramPage(
            id = "page_arch",
            name = "System Architecture",
            layers = listOf(DiagramLayer("1", "Services"), DiagramLayer("2", "Infrastructure")),
            cells = listOf(
                v("c0", "cloud_vpc", "Production VPC", 180f, 40f, 420f, 340f, "#F0F9FF", "#0284C7", isContainer = true, align = TextAlignMode.LEFT),
                v("c1", "net_phone", "Mobile App", 40f, 170f, 88f, 96f, "#F1F5F9", "#334155"),
                v("c2", "cloud_gateway", "API Gateway", 210f, 176f, 110f, 80f, "#EDE9FE", "#7C3AED", bold = true),
                v("c3", "cloud_compute", "Auth Service", 380f, 100f, 120f, 66f, "#FFEDD5", "#EA580C"),
                v("c4", "cloud_compute", "Orders API", 380f, 184f, 120f, 66f, "#DBEAFE", "#2563EB"),
                v("c5", "cloud_queue", "Event Bus", 380f, 280f, 120f, 58f, "#FCE7F3", "#DB2777"),
                v("c6", "cloud_db", "Postgres DB", 530f, 172f, 96f, 86f, "#E0E7FF", "#4F46E5"),
                e("ce1", "c1", "c2", "HTTPS"),
                e("ce2", "c2", "c3"),
                e("ce3", "c2", "c4"),
                e("ce4", "c4", "c6", "SQL"),
                e("ce5", "c4", "c5", "Pub", dashed = true),
            ),
        )
        return MxDocument(title = "Cloud Microservices", pages = listOf(page), activePageId = page.id)
    }

    fun networkTopology(): MxDocument {
        val page = DiagramPage(
            id = "page_net",
            name = "LAN Topology",
            cells = listOf(
                v("n1", "net_globe", "Internet", 260f, 40f, 88f, 84f, "#E0F2FE", "#0369A1"),
                v("n2", "net_firewall", "Firewall", 256f, 160f, 96f, 76f, "#FEE2E2", "#B91C1C"),
                v("n3", "net_router", "Core Router", 260f, 272f, 88f, 84f, "#DBEAFE", "#1D4ED8"),
                v("n4", "net_switch", "Floor Switch", 100f, 392f, 112f, 66f, "#DBEAFE", "#1D4ED8"),
                v("n5", "net_server", "App Server", 400f, 382f, 84f, 94f, "#E2E8F0", "#334155"),
                v("n6", "net_wifi", "Wi-Fi AP", 112f, 496f, 86f, 76f, "#CFFAFE", "#0E7490"),
                e("ne1", "n1", "n2"),
                e("ne2", "n2", "n3"),
                e("ne3", "n3", "n4"),
                e("ne4", "n3", "n5"),
                e("ne5", "n4", "n6"),
            ),
        )
        return MxDocument(title = "Office Network Topology", pages = listOf(page), activePageId = page.id)
    }

    fun erSchema(): MxDocument {
        val page = DiagramPage(
            id = "page_er",
            name = "Schema",
            cells = listOf(
                v("e1", "er_entity", "Users\n---\nPK id\nemail\nname", 60f, 120f, 164f, 114f, "#EFF6FF", "#2563EB", align = TextAlignMode.LEFT),
                v("e2", "er_entity", "Orders\n---\nPK id\nFK user_id\ntotal_cents", 310f, 120f, 174f, 114f, "#ECFDF5", "#059669", align = TextAlignMode.LEFT),
                v("e3", "er_entity", "Items\n---\nPK id\nFK order_id\nsku / qty", 310f, 290f, 174f, 114f, "#FEF3C7", "#D97706", align = TextAlignMode.LEFT),
                e("ee1", "e1", "e2", "1..*", startArrow = ArrowType.ER_ONE, endArrow = ArrowType.ER_ONE_MANY),
                e("ee2", "e2", "e3", "contains", startArrow = ArrowType.ER_ONE, endArrow = ArrowType.ER_ZERO_MANY),
            ),
        )
        return MxDocument(title = "E-Commerce ER Schema", pages = listOf(page), activePageId = page.id)
    }

    fun launchMindMap(): MxDocument {
        val page = DiagramPage(
            id = "page_mm",
            name = "Launch Plan",
            cells = listOf(
                v("m0", "mm_central", "v2.0 Launch", 220f, 190f, 160f, 64f, "#2563EB", "#1D4ED8", rounded = true, bold = true, fontColor = "#FFFFFF"),
                v("m1", "mm_branch", "Offline Engine", 40f, 80f, 140f, 48f, "#DBEAFE", "#3B82F6", rounded = true),
                v("m2", "mm_branch", "Shape Packs", 420f, 80f, 140f, 48f, "#DCFCE7", "#16A34A", rounded = true),
                v("m3", "mm_branch", "Drive Sync", 40f, 310f, 140f, 48f, "#FEF3C7", "#D97706", rounded = true),
                v("m4", "mm_branch", "Export PDF", 420f, 310f, 140f, 48f, "#FCE7F3", "#DB2777", rounded = true),
                e("me1", "m0", "m1", mode = RouteMode.CURVED, endArrow = ArrowType.NONE),
                e("me2", "m0", "m2", mode = RouteMode.CURVED, endArrow = ArrowType.NONE),
                e("me3", "m0", "m3", mode = RouteMode.CURVED, endArrow = ArrowType.NONE),
                e("me4", "m0", "m4", mode = RouteMode.CURVED, endArrow = ArrowType.NONE),
            ),
        )
        return MxDocument(title = "Product Launch Mind Map", pages = listOf(page), activePageId = page.id)
    }

    fun mobileWireframe(): MxDocument {
        val page = DiagramPage(
            id = "page_wf",
            name = "Onboarding UI",
            cells = listOf(
                v("w0", "wf_phone", "", 180f, 40f, 220f, 410f, "#FFFFFF", "#475569", isContainer = true),
                v("w1", "wf_appbar", "GraphDesk", 196f, 68f, 188f, 40f, "#F1F5F9", "#94A3B8", bold = true),
                v("w2", "wf_image", "", 204f, 126f, 172f, 104f, "#E2E8F0", "#94A3B8"),
                v("w3", "wf_input", "Diagram name…", 204f, 250f, 172f, 40f, "#FFFFFF", "#94A3B8", align = TextAlignMode.LEFT),
                v("w4", "wf_button", "Create Diagram", 204f, 310f, 172f, 44f, "#2563EB", "#1D4ED8", rounded = true, bold = true, fontColor = "#FFFFFF"),
                v("w5", "wf_button_out", "Open .drawio", 204f, 368f, 172f, 42f, "#FFFFFF", "#2563EB", rounded = true, fontColor = "#2563EB"),
            ),
        )
        return MxDocument(title = "Mobile App Wireframe", pages = listOf(page), activePageId = page.id)
    }
}
