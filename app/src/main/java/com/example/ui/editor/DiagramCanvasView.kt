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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.core.model.AnchorPort
import com.example.core.model.AppSettings
import com.example.core.model.CanvasBgStyle
import com.example.core.model.DiagramPage
import com.example.core.model.EdgeCell
import com.example.core.model.EditorTool
import com.example.core.model.GridPattern
import com.example.core.model.PointFData
import com.example.core.model.StylusTool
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private enum class DragMode {
    NONE, MOVE, RESIZE_TL, RESIZE_TR, RESIZE_BL, RESIZE_BR,
    CONNECT, REATTACH_SRC, REATTACH_TGT, MARQUEE, PAN,
}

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
    onReattachEdge: (edgeId: String, isSourceEnd: Boolean, newNodeId: String?, point: PointFData, anchor: PointFData?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val portOffsetPx = with(density) { 20.dp.toPx() }
    val portVisualRadiusPx = with(density) { 6.5.dp.toPx() }
    val portVisualHaloPx = with(density) { 9.dp.toPx() }
    val portHitRadiusPx = with(density) { 30.dp.toPx() }
    val cornerHitRadiusPx = with(density) { 26.dp.toPx() }
    val edgeHandleHitRadiusPx = with(density) { 26.dp.toPx() }
    val edgeHitTolPx = with(density) { 18.dp.toPx() }
    val snapMarginPx = with(density) { 38.dp.toPx() }

    val curPage by rememberUpdatedState(page)
    val curSelected by rememberUpdatedState(selectedCellIds)
    val curTool by rememberUpdatedState(activeTool)
    val curViewport by rememberUpdatedState(viewport)
    val curSettings by rememberUpdatedState(settings)

    var connectFromVertex by remember { mutableStateOf<VertexCell?>(null) }
    var connectStartPt by remember { mutableStateOf<PointFData?>(null) }
    var connectEndPt by remember { mutableStateOf<PointFData?>(null) }
    var hoveredTargetVertex by remember { mutableStateOf<VertexCell?>(null) }
    var reattachingEdgeId by remember { mutableStateOf<String?>(null) }
    var reattachingSourceEnd by remember { mutableStateOf(false) }

    var marqueeStart by remember { mutableStateOf<PointFData?>(null) }
    var marqueeEnd by remember { mutableStateOf<PointFData?>(null) }

    var lastTapTime by remember { mutableStateOf(0L) }
    var lastTapCellId by remember { mutableStateOf<String?>(null) }
    var blankTapCount by remember { mutableStateOf(0) }
    var lastBlankTapTime by remember { mutableStateOf(0L) }
    var lastBlankTapScreen by remember { mutableStateOf(Offset.Zero) }

    val canvasBg = when (settings.canvasBgStyle) {
        CanvasBgStyle.PAPER -> PaperCanvasBg
        CanvasBgStyle.BLUEPRINT -> if (isDark) BlueprintBgDark else BlueprintBgLight
        CanvasBgStyle.ADAPTIVE -> if (isDark) Color(0xFF0B0E14) else Color(0xFFF9FAFC)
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
            .clipToBounds() // Prevents canvas shapes/edges from bleeding over left/right sidebars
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

                    val isStylus = firstDown.type == PointerType.Stylus || firstDown.type == PointerType.Eraser
                    val effectiveTool = when {
                        curSettings.stylusModeEnabled && isStylus -> when (curSettings.stylusTool) {
                            StylusTool.SELECT -> EditorTool.SELECT
                            StylusTool.PAN -> EditorTool.PAN
                            StylusTool.CONNECT -> EditorTool.CONNECT
                        }
                        curSettings.stylusModeEnabled && !isStylus -> EditorTool.PAN
                        else -> curTool
                    }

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

                    if (effectiveTool == EditorTool.PAN) {
                        dragMode = DragMode.PAN
                    } else if (effectiveTool == EditorTool.CONNECT) {
                        val hit = hitVertex(vertices, downWorld)
                        if (hit != null) {
                            val sp = ShapeVectorRenderer.nearestPort(hit, downWorld)
                            connectFromVertex = hit
                            connectStartPt = sp
                            connectEndPt = downWorld
                            dragMode = DragMode.CONNECT
                        } else {
                            dragMode = DragMode.PAN
                        }
                    } else {
                        // 1. Check draggable start/end handles on currently selected single edge (draw.io reattach)
                        val selEdge = if (curSelected.size == 1) edges.firstOrNull { it.id == curSelected.first() } else null
                        if (selEdge != null) {
                            val (sp, tp) = ShapeVectorRenderer.resolveEdgeEndpoints(selEdge, vertexMap)
                            val spScreen = Offset(sp.x * vp0.zoom + vp0.offsetX, sp.y * vp0.zoom + vp0.offsetY)
                            val tpScreen = Offset(tp.x * vp0.zoom + vp0.offsetX, tp.y * vp0.zoom + vp0.offsetY)
                            val dSrc = hypot(downScreen.x - spScreen.x, downScreen.y - spScreen.y)
                            val dTgt = hypot(downScreen.x - tpScreen.x, downScreen.y - tpScreen.y)
                            when {
                                dTgt <= edgeHandleHitRadiusPx && dTgt <= dSrc -> {
                                    reattachingEdgeId = selEdge.id
                                    reattachingSourceEnd = false
                                    connectStartPt = sp
                                    connectEndPt = tp
                                    connectFromVertex = selEdge.sourceId?.let { vertexMap[it] }
                                    dragMode = DragMode.REATTACH_TGT
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                dSrc <= edgeHandleHitRadiusPx -> {
                                    reattachingEdgeId = selEdge.id
                                    reattachingSourceEnd = true
                                    connectStartPt = tp
                                    connectEndPt = sp
                                    connectFromVertex = selEdge.targetId?.let { vertexMap[it] }
                                    dragMode = DragMode.REATTACH_SRC
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }

                        // 2. Check screen-space connector ports & resize corners on selected single vertex
                        if (dragMode == DragMode.NONE) {
                            val selSingle = if (curSelected.size == 1) vertices.firstOrNull { it.id == curSelected.first() } else null
                            if (selSingle != null) {
                                val portHit = hitPortScreen(selSingle, downScreen, vp0, portOffsetPx, portHitRadiusPx)
                                val cornerHit = hitCornerScreen(selSingle, downScreen, vp0, cornerHitRadiusPx)
                                when {
                                    portHit != null -> {
                                        connectFromVertex = selSingle
                                        connectStartPt = PointFData(
                                            selSingle.x + selSingle.width * portHit.fx,
                                            selSingle.y + selSingle.height * portHit.fy,
                                        )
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
                        }

                        // 3. Body hit-testing
                        if (dragMode == DragMode.NONE) {
                            val hitV = hitVertex(vertices, downWorld)
                            if (hitV != null) {
                                if (hitV.id !in curSelected) onSelectSingle(hitV.id)
                                dragMode = DragMode.MOVE
                            } else {
                                val hitE = hitEdge(edges, vertexMap, downWorld, edgeHitTolPx / vp0.zoom)
                                if (hitE != null) {
                                    onSelectSingle(hitE.id)
                                    dragMode = DragMode.NONE
                                } else {
                                    dragMode = DragMode.MARQUEE
                                }
                            }
                        }
                    }

                    var lastMulti = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        // Two-finger gesture ALWAYS pans & pinch-zooms up to 10,000% (100f)
                        if (pressed.size >= 2) {
                            lastMulti = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val cur = curViewport
                            val newZoom = (cur.zoom * zoomChange).coerceIn(0.05f, 100f)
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
                                        DragMode.RESIZE_BL -> Quad(
                                            min(curWorld.x, orig.x + orig.width - 36f),
                                            orig.y,
                                            (orig.x + orig.width) - min(curWorld.x, orig.x + orig.width - 36f),
                                            curWorld.y - orig.y,
                                        )
                                        DragMode.RESIZE_TR -> Quad(
                                            orig.x,
                                            min(curWorld.y, orig.y + orig.height - 28f),
                                            curWorld.x - orig.x,
                                            (orig.y + orig.height) - min(curWorld.y, orig.y + orig.height - 28f),
                                        )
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
                            DragMode.CONNECT, DragMode.REATTACH_SRC, DragMode.REATTACH_TGT -> {
                                connectEndPt = curWorld
                                val excludeId = connectFromVertex?.id
                                val candidates = vertices.filterNot { it.id == excludeId }
                                val snapped = ShapeVectorRenderer.findClosestVertexForSnap(
                                    candidates,
                                    curWorld,
                                    snapMarginPx / vp.zoom,
                                )
                                if (snapped?.id != hoveredTargetVertex?.id && snapped != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                hoveredTargetVertex = snapped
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
                            val hitE = hitEdge(edges, vertexMap, downWorld, edgeHitTolPx / vp0.zoom)
                            when {
                                hitV != null -> {
                                    blankTapCount = 0
                                    if (now - lastTapTime < 350L && lastTapCellId == hitV.id) {
                                        onEditLabel(hitV.id)
                                        lastTapTime = 0L
                                    } else {
                                        onSelectSingle(hitV.id)
                                        lastTapTime = now
                                        lastTapCellId = hitV.id
                                    }
                                }
                                hitE != null -> {
                                    blankTapCount = 0
                                    if (now - lastTapTime < 350L && lastTapCellId == hitE.id) {
                                        onEditLabel(hitE.id)
                                        lastTapTime = 0L
                                    } else {
                                        onSelectSingle(hitE.id)
                                        lastTapTime = now
                                        lastTapCellId = hitE.id
                                    }
                                }
                                else -> {
                                    // Triple-tap anywhere on blank canvas inserts & edits a text label
                                    val dist = hypot(downScreen.x - lastBlankTapScreen.x, downScreen.y - lastBlankTapScreen.y)
                                    if (now - lastBlankTapTime < 680L && dist < 56f) {
                                        blankTapCount += 1
                                    } else {
                                        blankTapCount = 1
                                    }
                                    lastBlankTapTime = now
                                    lastBlankTapScreen = downScreen
                                    if (blankTapCount >= 3) {
                                        blankTapCount = 0
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onInsertTextAt(downWorld)
                                    } else {
                                        onSelectSingle(null)
                                    }
                                }
                            }
                        }
                        dragMode == DragMode.CONNECT && movedSignificantly -> {
                            val src = connectFromVertex
                            val sp = connectStartPt
                            val ep = connectEndPt
                            if (src != null && sp != null && ep != null) {
                                val target = hoveredTargetVertex ?: ShapeVectorRenderer.findClosestVertexForSnap(
                                    vertices.filterNot { it.id == src.id },
                                    ep,
                                    snapMarginPx / curViewport.zoom,
                                )
                                // Pass null anchors when attached to both nodes so draw.io floating perimeter routing picks closest sides dynamically
                                onCreateConnector(
                                    src.id,
                                    target?.id,
                                    sp,
                                    target?.let { ShapeVectorRenderer.nearestPort(it, sp) } ?: ep,
                                    null,
                                    null,
                                )
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        (dragMode == DragMode.REATTACH_SRC || dragMode == DragMode.REATTACH_TGT) && movedSignificantly -> {
                            val eId = reattachingEdgeId
                            val ep = connectEndPt
                            if (eId != null && ep != null) {
                                val target = hoveredTargetVertex ?: ShapeVectorRenderer.findClosestVertexForSnap(
                                    vertices.filterNot { it.id == connectFromVertex?.id },
                                    ep,
                                    snapMarginPx / curViewport.zoom,
                                )
                                onReattachEdge(
                                    eId,
                                    dragMode == DragMode.REATTACH_SRC,
                                    target?.id,
                                    target?.let { ShapeVectorRenderer.nearestPort(it, connectStartPt ?: ep) } ?: ep,
                                    null, // Floating closest-side attachment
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
                    connectStartPt = null
                    connectEndPt = null
                    hoveredTargetVertex = null
                    reattachingEdgeId = null
                    marqueeStart = null
                    marqueeEnd = null
                }
            },
    ) {
        val vp = viewport

        // Adaptive grid stride so rendering stays instant from 5% all the way to 10,000%
        if (settings.gridPattern != GridPattern.NONE) {
            var worldStep = settings.gridSize.coerceAtLeast(4f)
            while (worldStep * vp.zoom < 14f) worldStep *= 2f
            val step = worldStep * vp.zoom
            val startX = ((vp.offsetX % step) + step) % step
            val startY = ((vp.offsetY % step) + step) % step
            when (settings.gridPattern) {
                GridPattern.DOTS -> {
                    val dotR = (1.3f * vp.zoom.coerceAtMost(2.5f)).coerceIn(1f, 2.5f)
                    var gx = startX
                    var guardX = 0
                    while (gx < size.width && guardX < 180) {
                        var gy = startY
                        var guardY = 0
                        while (gy < size.height && guardY < 180) {
                            drawCircle(gridColor, radius = dotR, center = Offset(gx, gy))
                            gy += step
                            guardY++
                        }
                        gx += step
                        guardX++
                    }
                }
                GridPattern.LINES -> {
                    var gx = startX
                    var guardX = 0
                    while (gx < size.width && guardX < 180) {
                        drawLine(gridColor.copy(alpha = 0.55f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                        gx += step
                        guardX++
                    }
                    var gy = startY
                    var guardY = 0
                    while (gy < size.height && guardY < 180) {
                        drawLine(gridColor.copy(alpha = 0.55f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                        gy += step
                        guardY++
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

            ShapeVectorRenderer.renderPage(nc, page, drawLabels = true)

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

        // Selection overlays, screen-space resize handles & connector ports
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
                val corners = listOf(
                    Offset(left - 3f, top - 3f),
                    Offset(left + w + 3f, top - 3f),
                    Offset(left - 3f, top + h + 3f),
                    Offset(left + w + 3f, top + h + 3f),
                )
                corners.forEach { c ->
                    drawCircle(Color.White, radius = portVisualHaloPx * 0.92f, center = c)
                    drawCircle(SelectionBlue, radius = portVisualRadiusPx * 0.92f, center = c, style = Stroke(width = 2.4f))
                }
                // Screen-space offset ports stay compact visually but have a large invisible touch radius
                AnchorPort.ALL.forEach { p ->
                    val offsetOut = portScreenCenter(v, p, vp, portOffsetPx)
                    drawCircle(Color.White, radius = portVisualHaloPx, center = offsetOut)
                    drawCircle(PortTeal, radius = portVisualRadiusPx, center = offsetOut)
                }
            }
        }

        // Selected single edge draggable endpoint handles (draw.io style reattach)
        val selectedEdges = page.cells.filterIsInstance<EdgeCell>().filter { it.id in selectedCellIds }
        if (selectedEdges.size == 1 && selectedVertices.isEmpty()) {
            val edge = selectedEdges.first()
            val vMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }
            val (sp, tp) = ShapeVectorRenderer.resolveEdgeEndpoints(edge, vMap)
            listOf(sp, tp).forEach { pt ->
                val center = Offset(pt.x * vp.zoom + vp.offsetX, pt.y * vp.zoom + vp.offsetY)
                drawCircle(Color.White, radius = portVisualHaloPx, center = center)
                drawCircle(PortTeal, radius = portVisualRadiusPx, center = center, style = Stroke(width = 2.5f))
            }
        }

        // Highlight snapping target node during connector drag (exact draw.io behavior)
        hoveredTargetVertex?.let { target ->
            val left = target.x * vp.zoom + vp.offsetX
            val top = target.y * vp.zoom + vp.offsetY
            val w = target.width * vp.zoom
            val h = target.height * vp.zoom
            drawRoundRect(
                color = PortTeal,
                topLeft = Offset(left - 5f, top - 5f),
                size = Size(w + 10f, h + 10f),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 3.2f),
            )
            val snapPt = ShapeVectorRenderer.nearestPort(target, connectStartPt ?: connectEndPt ?: PointFData(target.x, target.y))
            drawCircle(
                color = PortTeal,
                radius = portVisualHaloPx,
                center = Offset(snapPt.x * vp.zoom + vp.offsetX, snapPt.y * vp.zoom + vp.offsetY),
            )
        }

        // Rubber-band connector draft
        val sp = connectStartPt
        val ep = connectEndPt
        if (sp != null && ep != null) {
            val snappedEnd = hoveredTargetVertex?.let { ShapeVectorRenderer.nearestPort(it, sp) } ?: ep
            drawLine(
                color = PortTeal,
                start = Offset(sp.x * vp.zoom + vp.offsetX, sp.y * vp.zoom + vp.offsetY),
                end = Offset(snappedEnd.x * vp.zoom + vp.offsetX, snappedEnd.y * vp.zoom + vp.offsetY),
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

private fun portScreenCenter(v: VertexCell, port: AnchorPort, vp: CanvasViewport, offsetPx: Float): Offset {
    val px = (v.x + v.width * port.fx) * vp.zoom + vp.offsetX
    val py = (v.y + v.height * port.fy) * vp.zoom + vp.offsetY
    return when (port.name) {
        "top" -> Offset(px, py - offsetPx)
        "bottom" -> Offset(px, py + offsetPx)
        "left" -> Offset(px - offsetPx, py)
        else -> Offset(px + offsetPx, py)
    }
}

private fun hitPortScreen(
    v: VertexCell,
    screenPt: Offset,
    vp: CanvasViewport,
    offsetPx: Float,
    hitRadiusPx: Float,
): AnchorPort? {
    return AnchorPort.ALL.map { p ->
        val c = portScreenCenter(v, p, vp, offsetPx)
        p to hypot(c.x - screenPt.x, c.y - screenPt.y)
    }.minByOrNull { it.second }?.takeIf { it.second <= hitRadiusPx }?.first
}

private fun hitCornerScreen(
    v: VertexCell,
    screenPt: Offset,
    vp: CanvasViewport,
    hitRadiusPx: Float,
): DragMode? {
    val left = v.x * vp.zoom + vp.offsetX
    val top = v.y * vp.zoom + vp.offsetY
    val right = left + v.width * vp.zoom
    val bottom = top + v.height * vp.zoom
    val map = listOf(
        DragMode.RESIZE_TL to Offset(left, top),
        DragMode.RESIZE_TR to Offset(right, top),
        DragMode.RESIZE_BL to Offset(left, bottom),
        DragMode.RESIZE_BR to Offset(right, bottom),
    )
    return map.map { it.first to hypot(it.second.x - screenPt.x, it.second.y - screenPt.y) }
        .minByOrNull { it.second }
        ?.takeIf { it.second <= hitRadiusPx }
        ?.first
}

private fun hitVertex(vertices: List<VertexCell>, pt: PointFData): VertexCell? {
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
