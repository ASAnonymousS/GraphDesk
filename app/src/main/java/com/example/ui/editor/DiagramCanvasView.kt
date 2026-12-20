package com.example.ui.editor

import android.graphics.Color as AColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.core.model.AnchorPort
import com.example.core.model.AppSettings
import com.example.core.model.CanvasBgStyle
import com.example.core.model.DiagramPage
import com.example.core.model.EdgeCell
import com.example.core.model.EditorTool
import com.example.core.model.GridPattern
import com.example.core.model.PointFData
import com.example.core.model.VertexCell
import com.example.core.shapes.ShapeVectorRenderer
import com.example.ui.theme.BlueprintBgDark
import com.example.ui.theme.BlueprintBgLight
import com.example.ui.theme.BlueprintGridDark
import com.example.ui.theme.BlueprintGridLight
import com.example.ui.theme.GuideMagenta
import com.example.ui.theme.PaperCanvasBg
import com.example.ui.theme.PaperCanvasBorder
import com.example.ui.theme.PortTeal
import com.example.ui.theme.SelectionBlue
import com.example.viewmodel.CanvasViewport
import com.example.viewmodel.SmartGuideLine
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private enum class DragMode { NONE, MOVE, RESIZE_TL, RESIZE_TR, RESIZE_BL, RESIZE_BR, CONNECT, MARQUEE, PAN }

@Composable
fun DiagramCanvasView(
    page: DiagramPage,
    selectedCellIds: Set<String>,
    activeTool: EditorTool,
    viewport: CanvasViewport,
    settings: AppSettings,
    smartGuides: List<SmartGuideLine>,
    isDark: Boolean,
    onViewportChange: (CanvasViewport) -> Unit,
    onSelectSingle: (String?) -> Unit,
    onSelectMultiple: (Set<String>) -> Unit,
    onEditLabel: (String) -> Unit,
    onInsertTextAt: (PointFData) -> Unit,
    onBeginDrag: () -> Unit,
    onMoveLive: (Float, Float) -> Unit,
    onResizeLive: (String, Float, Float, Float, Float) -> Unit,
    onFinishDrag: () -> Unit,
    onCreateConnector: (String?, String?, PointFData, PointFData, PointFData?, PointFData?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val curPage by rememberUpdatedState(page)
    val curSelected by rememberUpdatedState(selectedCellIds)
    val curTool by rememberUpdatedState(activeTool)
    val curViewport by rememberUpdatedState(viewport)

    var connectFromVertex by remember { mutableStateOf<VertexCell?>(null) }
    var connectFromAnchor by remember { mutableStateOf<AnchorPort?>(null) }
    var connectStartPt by remember { mutableStateOf<PointFData?>(null) }
    var connectEndPt by remember { mutableStateOf<PointFData?>(null) }
    var marqueeStart by remember { mutableStateOf<PointFData?>(null) }
    var marqueeEnd by remember { mutableStateOf<PointFData?>(null) }
    var lastTapTime by remember { mutableStateOf(0L) }
    var lastTapCellId by remember { mutableStateOf<String?>(null) }

    val canvasBg = when (settings.canvasBgStyle) {
        CanvasBgStyle.PAPER -> PaperCanvasBg
        CanvasBgStyle.BLUEPRINT -> if (isDark) BlueprintBgDark else BlueprintBgLight
        CanvasBgStyle.ADAPTIVE -> if (isDark) Color(0xFF131822) else Color(0xFFF9FAFC)
    }
    val gridColor = when (settings.canvasBgStyle) {
        CanvasBgStyle.BLUEPRINT -> if (isDark) BlueprintGridDark.copy(alpha = 0.5f) else BlueprintGridLight.copy(alpha = 0.55f)
        CanvasBgStyle.PAPER -> Color(0xFFDDE4EE)
        CanvasBgStyle.ADAPTIVE -> if (isDark) Color(0xFF283244) else Color(0xFFDAE2EE)
    }
    val pageFrameColor = if (isDark && settings.canvasBgStyle != CanvasBgStyle.PAPER) Color(0xFF334155) else PaperCanvasBorder

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val downScreen = firstDown.position
                    val vp0 = curViewport
                    val downWorld = PointFData(
                        (downScreen.x - vp0.offsetX) / vp0.zoom,
                        (downScreen.y - vp0.offsetY) / vp0.zoom,
                    )

                    val visibleIds = curPage.visibleLayerIds()
                    val lockedIds = curPage.lockedLayerIds()
                    val vertices = curPage.cells.filterIsInstance<VertexCell>()
                        .filter { it.parentId in visibleIds && it.parentId !in lockedIds }
                    val edges = curPage.cells.filterIsInstance<EdgeCell>()
                        .filter { it.parentId in visibleIds && it.parentId !in lockedIds }
                    val vertexMap = curPage.cells.filterIsInstance<VertexCell>().associateBy { it.id }

                    var dragMode = DragMode.NONE
                    var activeResizeVertex: VertexCell? = null
                    var movedSignificantly = false
                    var lastWorld = downWorld
                    var snapshotStarted = false

                    val handleHitRadiusWorld = 24f / vp0.zoom

                    if (curTool == EditorTool.PAN) {
                        dragMode = DragMode.PAN
                    } else if (curTool == EditorTool.CONNECT) {
                        val hit = hitVertex(vertices, downWorld)
                        if (hit != null) {
                            val port = nearestAnchorPort(hit, downWorld)
                            val sp = PointFData(hit.x + hit.width * port.fx, hit.y + hit.height * port.fy)
                            connectFromVertex = hit
                            connectFromAnchor = port
                            connectStartPt = sp
                            connectEndPt = downWorld
                            dragMode = DragMode.CONNECT
                        } else {
                            dragMode = DragMode.PAN
                        }
                    } else {
                        // Check handles / ports on currently selected single vertex first
                        val selSingle = if (curSelected.size == 1) vertices.firstOrNull { it.id == curSelected.first() } else null
                        if (selSingle != null) {
                            val portHit = hitPort(selSingle, downWorld, handleHitRadiusWorld)
                            val cornerHit = hitCorner(selSingle, downWorld, handleHitRadiusWorld)
                            when {
                                portHit != null -> {
                                    connectFromVertex = selSingle
                                    connectFromAnchor = portHit
                                    connectStartPt = PointFData(selSingle.x + selSingle.width * portHit.fx, selSingle.y + selSingle.height * portHit.fy)
                                    connectEndPt = downWorld
                                    dragMode = DragMode.CONNECT
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                cornerHit != null -> {
                                    activeResizeVertex = selSingle
                                    dragMode = cornerHit
                                }
                            }
                        }

                        if (dragMode == DragMode.NONE) {
                            val hitV = hitVertex(vertices, downWorld)
                            if (hitV != null) {
                                if (hitV.id !in curSelected) onSelectSingle(hitV.id)
                                dragMode = DragMode.MOVE
                            } else {
                                val hitE = hitEdge(edges, vertexMap, downWorld, 16f / vp0.zoom)
                                if (hitE != null) {
                                    onSelectSingle(hitE.id)
                                    dragMode = DragMode.NONE
                                } else {
                                    dragMode = if (curTool == EditorTool.SELECT) DragMode.MARQUEE else DragMode.PAN
                                }
                            }
                        }
                    }

                    var lastMulti = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        // Two-finger gesture ALWAYS pans & pinch-zooms from any tool
                        if (pressed.size >= 2) {
                            lastMulti = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val cur = curViewport
                            val newZoom = (cur.zoom * zoomChange).coerceIn(0.2f, 4.0f)
                            val ratio = newZoom / cur.zoom
                            val newOx = centroid.x - (centroid.x - cur.offsetX) * ratio + panChange.x
                            val newOy = centroid.y - (centroid.y - cur.offsetY) * ratio + panChange.y
                            onViewportChange(CanvasViewport(newOx, newOy, newZoom))
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        } else if (lastMulti) {
                            continue
                        }

                        val change = pressed.first()
                        val curScreen = change.position
                        val deltaScreen = curScreen - downScreen
                        if (!movedSignificantly && hypot(deltaScreen.x, deltaScreen.y) > 8f) {
                            movedSignificantly = true
                            if (dragMode in setOf(DragMode.MOVE, DragMode.RESIZE_TL, DragMode.RESIZE_TR, DragMode.RESIZE_BL, DragMode.RESIZE_BR)) {
                                if (!snapshotStarted) {
                                    onBeginDrag()
                                    snapshotStarted = true
                                }
                            }
                        }
                        if (!movedSignificantly) continue

                        val vp = curViewport
                        val curWorld = PointFData(
                            (curScreen.x - vp.offsetX) / vp.zoom,
                            (curScreen.y - vp.offsetY) / vp.zoom,
                        )
                        val dwx = curWorld.x - lastWorld.x
                        val dwy = curWorld.y - lastWorld.y

                        when (dragMode) {
                            DragMode.PAN -> {
                                val pan = event.calculatePan()
                                onViewportChange(vp.copy(offsetX = vp.offsetX + pan.x, offsetY = vp.offsetY + pan.y))
                            }
                            DragMode.MOVE -> {
                                onMoveLive(dwx, dwy)
                            }
                            DragMode.RESIZE_BR, DragMode.RESIZE_BL, DragMode.RESIZE_TR, DragMode.RESIZE_TL -> {
                                val orig = activeResizeVertex
                                if (orig != null) {
                                    val (nx, ny, nw, nh) = when (dragMode) {
                                        DragMode.RESIZE_BR -> Quad(orig.x, orig.y, curWorld.x - orig.x, curWorld.y - orig.y)
                                        DragMode.RESIZE_BL -> Quad(min(curWorld.x, orig.x + orig.width - 36f), orig.y, (orig.x + orig.width) - min(curWorld.x, orig.x + orig.width - 36f), curWorld.y - orig.y)
                                        DragMode.RESIZE_TR -> Quad(orig.x, min(curWorld.y, orig.y + orig.height - 28f), curWorld.x - orig.x, (orig.y + orig.height) - min(curWorld.y, orig.y + orig.height - 28f))
                                        else -> Quad(
                                            min(curWorld.x, orig.x + orig.width - 36f),
                                            min(curWorld.y, orig.y + orig.height - 28f),
                                            (orig.x + orig.width) - min(curWorld.x, orig.x + orig.width - 36f),
                                            (orig.y + orig.height) - min(curWorld.y, orig.y + orig.height - 28f),
                                        )
                                    }
                                    onResizeLive(orig.id, nx, ny, nw, nh)
                                }
                            }
                            DragMode.CONNECT -> {
                                connectEndPt = curWorld
                            }
                            DragMode.MARQUEE -> {
                                marqueeStart = downWorld
                                marqueeEnd = curWorld
                            }
                            DragMode.NONE -> Unit
                        }
                        lastWorld = curWorld
                        change.consume()
                    }

                    // Pointer released — commit action
                    when {
                        !movedSignificantly && !lastMulti -> {
                            val now = System.currentTimeMillis()
                            val hitV = hitVertex(vertices, downWorld)
                            val hitE = hitEdge(edges, vertexMap, downWorld, 16f / vp0.zoom)
                            when {
                                curTool == EditorTool.TEXT -> onInsertTextAt(downWorld)
                                hitV != null -> {
                                    if (now - lastTapTime < 330L && lastTapCellId == hitV.id) {
                                        onEditLabel(hitV.id)
                                        lastTapTime = 0L
                                    } else {
                                        onSelectSingle(hitV.id)
                                        lastTapTime = now
                                        lastTapCellId = hitV.id
                                    }
                                }
                                hitE != null -> {
                                    if (now - lastTapTime < 330L && lastTapCellId == hitE.id) {
                                        onEditLabel(hitE.id)
                                        lastTapTime = 0L
                                    } else {
                                        onSelectSingle(hitE.id)
                                        lastTapTime = now
                                        lastTapCellId = hitE.id
                                    }
                                }
                                else -> onSelectSingle(null)
                            }
                        }
                        dragMode == DragMode.CONNECT && movedSignificantly -> {
                            val src = connectFromVertex
                            val sp = connectStartPt
                            val ep = connectEndPt
                            if (src != null && sp != null && ep != null) {
                                val target = hitVertex(vertices.filterNot { it.id == src.id }, ep)
                                val entryAnchor = target?.let { nearestAnchorPort(it, ep) }
                                onCreateConnector(
                                    src.id,
                                    target?.id,
                                    sp,
                                    target?.let { PointFData(it.x + it.width * entryAnchor!!.fx, it.y + it.height * entryAnchor.fy) } ?: ep,
                                    connectFromAnchor?.let { PointFData(it.fx, it.fy) },
                                    entryAnchor?.let { PointFData(it.fx, it.fy) },
                                )
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        dragMode == DragMode.MARQUEE && movedSignificantly -> {
                            val s = marqueeStart
                            val e = marqueeEnd
                            if (s != null && e != null) {
                                val minX = min(s.x, e.x)
                                val maxX = max(s.x, e.x)
                                val minY = min(s.y, e.y)
                                val maxY = max(s.y, e.y)
                                val ids = vertices.filter { v ->
                                    v.x + v.width >= minX && v.x <= maxX && v.y + v.height >= minY && v.y <= maxY
                                }.map { it.id }.toSet()
                                onSelectMultiple(ids)
                            }
                        }
                        snapshotStarted -> onFinishDrag()
                    }
                    connectFromVertex = null
                    connectFromAnchor = null
                    connectStartPt = null
                    connectEndPt = null
                    marqueeStart = null
                    marqueeEnd = null
                }
            },
    ) {
        val vp = viewport
        val step = (settings.gridSize * vp.zoom).coerceAtLeast(10f)

        // Subtle infinite drafting grid
        if (settings.gridPattern != GridPattern.NONE) {
            val startX = ((vp.offsetX % step) + step) % step
            val startY = ((vp.offsetY % step) + step) % step
            when (settings.gridPattern) {
                GridPattern.DOTS -> {
                    val dotR = (1.3f * vp.zoom).coerceIn(1f, 2.2f)
                    var gx = startX
                    while (gx < size.width) {
                        var gy = startY
                        while (gy < size.height) {
                            drawCircle(gridColor, radius = dotR, center = Offset(gx, gy))
                            gy += step
                        }
                        gx += step
                    }
                }
                GridPattern.LINES -> {
                    var gx = startX
                    while (gx < size.width) {
                        drawLine(gridColor.copy(alpha = 0.55f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                        gx += step
                    }
                    var gy = startY
                    while (gy < size.height) {
                        drawLine(gridColor.copy(alpha = 0.55f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                        gy += step
                    }
                }
                GridPattern.NONE -> Unit
            }
        }

        // World transform
        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            nc.save()
            nc.translate(vp.offsetX, vp.offsetY)
            nc.scale(vp.zoom, vp.zoom)

            // Subtle printable page boundary
            val pageStroke = android.graphics.Paint().apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 1.4f / vp.zoom
                color = AColor.argb(
                    (pageFrameColor.alpha * 255).toInt(),
                    (pageFrameColor.red * 255).toInt(),
                    (pageFrameColor.green * 255).toInt(),
                    (pageFrameColor.blue * 255).toInt(),
                )
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f / vp.zoom, 6f / vp.zoom), 0f)
            }
            nc.drawRect(0f, 0f, page.pageWidth, page.pageHeight, pageStroke)

            // Main diagram render
            ShapeVectorRenderer.renderPage(nc, page, drawLabels = true)

            // Re-render selected edges highlighted
            val vMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }
            page.cells.filterIsInstance<EdgeCell>().filter { it.id in selectedCellIds }.forEach {
                ShapeVectorRenderer.drawEdge(nc, it, vMap, drawLabel = true, isSelected = true)
            }
            nc.restore()
        }

        // Smart alignment guides
        smartGuides.forEach { guide ->
            if (guide.isVertical) {
                val sx = guide.position * vp.zoom + vp.offsetX
                drawLine(GuideMagenta, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            } else {
                val sy = guide.position * vp.zoom + vp.offsetY
                drawLine(GuideMagenta, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            }
        }

        // Selection overlays, resize handles & connector ports
        val selectedVertices = page.cells.filterIsInstance<VertexCell>().filter { it.id in selectedCellIds }
        selectedVertices.forEach { v ->
            val left = v.x * vp.zoom + vp.offsetX
            val top = v.y * vp.zoom + vp.offsetY
            val w = v.width * vp.zoom
            val h = v.height * vp.zoom
            drawRoundRect(
                color = SelectionBlue,
                topLeft = Offset(left - 3f, top - 3f),
                size = Size(w + 6f, h + 6f),
                cornerRadius = CornerRadius(6f, 6f),
                style = Stroke(width = 2.2f),
            )
            if (selectedVertices.size == 1) {
                // Resize corner dots
                val corners = listOf(
                    Offset(left - 3f, top - 3f),
                    Offset(left + w + 3f, top - 3f),
                    Offset(left - 3f, top + h + 3f),
                    Offset(left + w + 3f, top + h + 3f),
                )
                corners.forEach { c ->
                    drawCircle(Color.White, radius = 8.5f, center = c)
                    drawCircle(SelectionBlue, radius = 6f, center = c, style = Stroke(width = 2.4f))
                }
                // Connector ports
                AnchorPort.ALL.forEach { p ->
                    val po = Offset(left + w * p.fx, top + h * p.fy)
                    val offsetOut = when (p.name) {
                        "top" -> Offset(po.x, po.y - 18f)
                        "bottom" -> Offset(po.x, po.y + 18f)
                        "left" -> Offset(po.x - 18f, po.y)
                        else -> Offset(po.x + 18f, po.y)
                    }
                    drawCircle(Color.White, radius = 9f, center = offsetOut)
                    drawCircle(PortTeal, radius = 6.5f, center = offsetOut)
                }
            }
        }

        // Rubber-band connector draft
        val sp = connectStartPt
        val ep = connectEndPt
        if (sp != null && ep != null) {
            drawLine(
                color = PortTeal,
                start = Offset(sp.x * vp.zoom + vp.offsetX, sp.y * vp.zoom + vp.offsetY),
                end = Offset(ep.x * vp.zoom + vp.offsetX, ep.y * vp.zoom + vp.offsetY),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }

        // Marquee multi-select rectangle
        val ms = marqueeStart
        val me = marqueeEnd
        if (ms != null && me != null) {
            val l = min(ms.x, me.x) * vp.zoom + vp.offsetX
            val t = min(ms.y, me.y) * vp.zoom + vp.offsetY
            val w = abs(me.x - ms.x) * vp.zoom
            val h = abs(me.y - ms.y) * vp.zoom
            drawRect(SelectionBlue.copy(alpha = 0.12f), Offset(l, t), Size(w, h))
            drawRect(SelectionBlue, Offset(l, t), Size(w, h), style = Stroke(width = 1.6f))
        }
    }
}

private data class Quad(val x: Float, val y: Float, val w: Float, val h: Float)

private fun hitVertex(vertices: List<VertexCell>, pt: PointFData): VertexCell? {
    // Prefer non-containers over containers, and top-most in draw order
    val regulars = vertices.filterNot { it.style.isContainer }.asReversed()
    regulars.firstOrNull { pt.x >= it.x && pt.x <= it.x + it.width && pt.y >= it.y && pt.y <= it.y + it.height }?.let { return it }
    return vertices.filter { it.style.isContainer }.asReversed()
        .firstOrNull { pt.x >= it.x && pt.x <= it.x + it.width && pt.y >= it.y && pt.y <= it.y + it.height }
}

private fun hitEdge(edges: List<EdgeCell>, vMap: Map<String, VertexCell>, pt: PointFData, tol: Float): EdgeCell? {
    return edges.asReversed().firstOrNull { edge ->
        val (s, t) = ShapeVectorRenderer.resolveEdgeEndpoints(edge, vMap)
        pointToSegmentDistance(pt, s, t) <= tol
    }
}

private fun pointToSegmentDistance(p: PointFData, a: PointFData, b: PointFData): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lenSq = dx * dx + dy * dy
    if (lenSq < 1f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
    val px = a.x + t * dx
    val py = a.y + t * dy
    return hypot(p.x - px, p.y - py)
}

private fun hitCorner(v: VertexCell, pt: PointFData, tol: Float): DragMode? {
    val map = listOf(
        DragMode.RESIZE_TL to PointFData(v.x, v.y),
        DragMode.RESIZE_TR to PointFData(v.x + v.width, v.y),
        DragMode.RESIZE_BL to PointFData(v.x, v.y + v.height),
        DragMode.RESIZE_BR to PointFData(v.x + v.width, v.y + v.height),
    )
    return map.firstOrNull { hypot(it.second.x - pt.x, it.second.y - pt.y) <= tol }?.first
}

private fun hitPort(v: VertexCell, pt: PointFData, tol: Float): AnchorPort? {
    val pad = 16f
    val centers = listOf(
        AnchorPort.TOP to PointFData(v.x + v.width / 2f, v.y - pad),
        AnchorPort.BOTTOM to PointFData(v.x + v.width / 2f, v.y + v.height + pad),
        AnchorPort.LEFT to PointFData(v.x - pad, v.y + v.height / 2f),
        AnchorPort.RIGHT to PointFData(v.x + v.width + pad, v.y + v.height / 2f),
    )
    return centers.firstOrNull { hypot(it.second.x - pt.x, it.second.y - pt.y) <= tol }?.first
}

private fun nearestAnchorPort(v: VertexCell, pt: PointFData): AnchorPort {
    return AnchorPort.ALL.minByOrNull { port ->
        hypot((v.x + v.width * port.fx) - pt.x, (v.y + v.height * port.fy) - pt.y)
    } ?: AnchorPort.RIGHT
}
