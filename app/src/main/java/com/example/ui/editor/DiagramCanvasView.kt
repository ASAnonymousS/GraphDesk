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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.example.core.model.DiagramCell
import com.example.core.model.DiagramPage
import com.example.core.model.EdgeCell
import com.example.core.model.EditorTool
import com.example.core.model.GridPattern
import com.example.core.model.PointFData
import com.example.core.model.RouteMode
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private enum class DragMode {
    NONE,
    MOVE,
    RESIZE_TL, RESIZE_TR, RESIZE_BL, RESIZE_BR,
    ROTATE,
    LINE_P1, LINE_P2, BRACE_APEX,
    CONNECT, REATTACH_SRC, REATTACH_TGT,
    EDGE_MID_ORTHO, EDGE_MID_CURVE,
    EDGE_LABEL_DRAG,
    MARQUEE,
    PAN,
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
    onEditTableCell: (String, Int, Int) -> Unit,
    onInsertTextAt: (PointFData) -> Unit,
    onBeginDrag: () -> Unit,
    onMoveLive: (Float, Float) -> Unit,
    onResizeLive: (String, Float, Float, Float, Float) -> Unit,
    onRotateLive: (String, Float) -> Unit,
    onUpdate1DEndpointsLive: (String, PointFData, PointFData) -> Unit,
    onUpdateBraceApexLive: (String, Float) -> Unit,
    onUpdateEdgeWaypointsLive: (String, List<PointFData>) -> Unit,
    onUpdateEdgeLabelOffsetLive: (String, Float, Float) -> Unit,
    onFinishDrag: () -> Unit,
    onCreateConnector: (String?, String?, PointFData, PointFData, PointFData?, PointFData?) -> Unit,
    onReattachEdge: (edgeId: String, isSourceEnd: Boolean, newNodeId: String?, point: PointFData, anchor: PointFData?) -> Unit,
    onLongPressLockedCell: (DiagramCell) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val portOffsetPx = with(density) { 20.dp.toPx() }
    val rotateOffsetPx = with(density) { 54.dp.toPx() }
    val rotateRadiusPx = with(density) { 14.dp.toPx() }
    val rotateHitRadiusPx = with(density) { 28.dp.toPx() }
    val portVisualRadiusPx = with(density) { 6.5.dp.toPx() }
    val portVisualHaloPx = with(density) { 9.dp.toPx() }
    val portHitRadiusPx = with(density) { 30.dp.toPx() }
    val cornerHitRadiusPx = with(density) { 26.dp.toPx() }
    val edgeHandleHitRadiusPx = with(density) { 26.dp.toPx() }
    val edgeHitTolPx = with(density) { 18.dp.toPx() }
    val snapMarginPx = with(density) { 38.dp.toPx() }
    val labelHitHalfW = with(density) { 36.dp.toPx() }
    val labelHitHalfH = with(density) { 20.dp.toPx() }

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

    val isDarkCanvas = isDark && settings.canvasBgStyle != CanvasBgStyle.PAPER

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
    val pageFrameColor = if (isDarkCanvas) Color(0xFF334155) else PaperCanvasBorder

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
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
                    val allVisibleVertices = curPage.cells.filterIsInstance<VertexCell>()
                        .filter { it.parentId in visibleIds }
                    val allVisibleEdges = curPage.cells.filterIsInstance<EdgeCell>()
                        .filter { it.parentId in visibleIds }
                    val vertices = allVisibleVertices
                        .filter { it.parentId !in lockedIds && !it.locked }
                    val edges = allVisibleEdges
                        .filter { it.parentId !in lockedIds && !it.locked }
                    val lockedOnlyVertices = allVisibleVertices.filter { it.locked }
                    val lockedOnlyEdges = allVisibleEdges.filter { it.locked }
                    val vertexMap = curPage.cells.filterIsInstance<VertexCell>().associateBy { it.id }

                    var dragMode = DragMode.NONE
                    var activeResizeVertex: VertexCell? = null
                    var active1DVertex: VertexCell? = null
                    var active1DP1 = PointFData(0f, 0f)
                    var active1DP2 = PointFData(0f, 0f)
                    var activeRotateVertex: VertexCell? = null
                    var rotateStartAngleDeg = 0f
                    var rotateInitialDeg = 0f

                    var activeEdge: EdgeCell? = null
                    var activeOrthoPts: List<PointFData> = emptyList()
                    var activeOrthoSegIdx = -1
                    var labelDragStartOffset = PointFData(0f, 0f)

                    var movedSignificantly = false
                    var lastWorld = downWorld
                    var snapshotStarted = false

                    if (effectiveTool == EditorTool.PAN) {
                        dragMode = DragMode.PAN
                    } else if (effectiveTool == EditorTool.CONNECT) {
                        val hit = hitVertex(vertices, downWorld, edgeHitTolPx / vp0.zoom)
                        if (hit != null && !ShapeVectorRenderer.is1DShape(hit.style.shapeKey)) {
                            val sp = ShapeVectorRenderer.nearestPort(hit, downWorld)
                            connectFromVertex = hit
                            connectStartPt = sp
                            connectEndPt = downWorld
                            dragMode = DragMode.CONNECT
                        } else {
                            dragMode = DragMode.PAN
                        }
                    } else {
                        // 1. Check selected single edge handles: endpoint reattach, label drag, curve/elbow midpoint
                        val selEdge = if (curSelected.size == 1) edges.firstOrNull { it.id == curSelected.first() } else null
                        if (selEdge != null) {
                            val (sp, tp) = ShapeVectorRenderer.resolveEdgeEndpoints(selEdge, vertexMap)
                            val spScreen = worldToScreen(sp, vp0)
                            val tpScreen = worldToScreen(tp, vp0)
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

                            // Check draggable connector label
                            if (dragMode == DragMode.NONE && selEdge.value.isNotBlank()) {
                                val lblWorld = ShapeVectorRenderer.edgeLabelAnchor(selEdge, sp, tp)
                                val lblScreen = worldToScreen(lblWorld, vp0)
                                val halfW = max(labelHitHalfW, selEdge.value.length * selEdge.style.fontSize * 0.35f * vp0.zoom)
                                if (abs(downScreen.x - lblScreen.x) <= halfW && abs(downScreen.y - lblScreen.y) <= labelHitHalfH) {
                                    activeEdge = selEdge
                                    labelDragStartOffset = PointFData(selEdge.labelOffsetX, selEdge.labelOffsetY)
                                    dragMode = DragMode.EDGE_LABEL_DRAG
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }

                            // Check curve or elbow midpoint handle(s)
                            if (dragMode == DragMode.NONE) {
                                when (selEdge.style.routeMode) {
                                    RouteMode.CURVED -> {
                                        val mid = ShapeVectorRenderer.edgeMidpoint(selEdge, sp, tp)
                                        val midScreen = worldToScreen(mid, vp0)
                                        if (hypot(downScreen.x - midScreen.x, downScreen.y - midScreen.y) <= edgeHandleHitRadiusPx) {
                                            activeEdge = selEdge
                                            dragMode = DragMode.EDGE_MID_CURVE
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                    RouteMode.ORTHOGONAL -> {
                                        val pts = ShapeVectorRenderer.computeOrthoPolyline(selEdge, sp, tp)
                                        var bestIdx = -1
                                        var bestDist = edgeHandleHitRadiusPx
                                        for (i in 0 until pts.size - 1) {
                                            val aS = worldToScreen(pts[i], vp0)
                                            val bS = worldToScreen(pts[i + 1], vp0)
                                            if (hypot(bS.x - aS.x, bS.y - aS.y) < 18f) continue
                                            val mS = Offset((aS.x + bS.x) / 2f, (aS.y + bS.y) / 2f)
                                            val d = hypot(downScreen.x - mS.x, downScreen.y - mS.y)
                                            if (d <= bestDist) {
                                                bestDist = d
                                                bestIdx = i
                                            }
                                        }
                                        if (bestIdx >= 0) {
                                            activeEdge = selEdge
                                            activeOrthoPts = pts
                                            activeOrthoSegIdx = bestIdx
                                            dragMode = DragMode.EDGE_MID_ORTHO
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                    RouteMode.STRAIGHT -> Unit
                                }
                            }
                        }

                        // 2. Check selected single vertex handles (1D line/brace OR regular rotate/ports/corners)
                        if (dragMode == DragMode.NONE) {
                            val selSingle = if (curSelected.size == 1) vertices.firstOrNull { it.id == curSelected.first() } else null
                            if (selSingle != null) {
                                if (ShapeVectorRenderer.is1DShape(selSingle.style.shapeKey)) {
                                    val (p1, p2) = ShapeVectorRenderer.resolve1DEndpoints(selSingle)
                                    val p1S = worldToScreen(p1, vp0)
                                    val p2S = worldToScreen(p2, vp0)
                                    val d1 = hypot(downScreen.x - p1S.x, downScreen.y - p1S.y)
                                    val d2 = hypot(downScreen.x - p2S.x, downScreen.y - p2S.y)
                                    var dApex = Float.MAX_VALUE
                                    if (ShapeVectorRenderer.is1DBrace(selSingle.style.shapeKey)) {
                                        val apexPt = ShapeVectorRenderer.braceCenterPoint(selSingle)
                                        val apexS = worldToScreen(apexPt, vp0)
                                        dApex = hypot(downScreen.x - apexS.x, downScreen.y - apexS.y)
                                    }
                                    when {
                                        dApex <= edgeHandleHitRadiusPx && dApex <= d1 && dApex <= d2 -> {
                                            active1DVertex = selSingle
                                            active1DP1 = p1
                                            active1DP2 = p2
                                            dragMode = DragMode.BRACE_APEX
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        d1 <= edgeHandleHitRadiusPx && d1 <= d2 -> {
                                            active1DVertex = selSingle
                                            active1DP1 = p1
                                            active1DP2 = p2
                                            dragMode = DragMode.LINE_P1
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        d2 <= edgeHandleHitRadiusPx -> {
                                            active1DVertex = selSingle
                                            active1DP1 = p1
                                            active1DP2 = p2
                                            dragMode = DragMode.LINE_P2
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                } else {
                                    val rotScreen = rotateHandleScreenCenter(selSingle, vp0, rotateOffsetPx)
                                    val dRot = hypot(downScreen.x - rotScreen.x, downScreen.y - rotScreen.y)
                                    val portHit = hitPortScreen(selSingle, downScreen, vp0, portOffsetPx, portHitRadiusPx)
                                    val cornerHit = hitCornerScreen(selSingle, downScreen, vp0, cornerHitRadiusPx)
                                    when {
                                        dRot <= rotateHitRadiusPx -> {
                                            activeRotateVertex = selSingle
                                            val cx = selSingle.x + selSingle.width / 2f
                                            val cy = selSingle.y + selSingle.height / 2f
                                            rotateStartAngleDeg = Math.toDegrees(atan2((downWorld.y - cy).toDouble(), (downWorld.x - cx).toDouble())).toFloat()
                                            rotateInitialDeg = selSingle.rotation
                                            dragMode = DragMode.ROTATE
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        portHit != null -> {
                                            connectFromVertex = selSingle
                                            val localPt = PointFData(
                                                selSingle.x + selSingle.width * portHit.fx,
                                                selSingle.y + selSingle.height * portHit.fy,
                                            )
                                            connectStartPt = rotatePointAroundCenter(selSingle, localPt)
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
                        }

                        // 3. Body hit-testing
                        if (dragMode == DragMode.NONE) {
                            val hitV = hitVertex(vertices, downWorld, edgeHitTolPx / vp0.zoom)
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

                    val hitLockedCell: DiagramCell? = if (dragMode == DragMode.MARQUEE || dragMode == DragMode.PAN || dragMode == DragMode.NONE) {
                        hitVertex(lockedOnlyVertices, downWorld, edgeHitTolPx / vp0.zoom)
                            ?: hitEdge(lockedOnlyEdges, vertexMap, downWorld, edgeHitTolPx / vp0.zoom)
                    } else null
                    var lastMulti = false
                    var longPressTriggered = false
                    val downTimeMs = System.currentTimeMillis()

                    while (true) {
                        val remainingMs = if (!movedSignificantly && hitLockedCell != null && !longPressTriggered) {
                            (550L - (System.currentTimeMillis() - downTimeMs)).coerceAtLeast(1L)
                        } else null
                        val event = if (remainingMs != null) {
                            withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                        } else {
                            awaitPointerEvent()
                        }
                        if (event == null) {
                            if (!movedSignificantly && hitLockedCell != null && !longPressTriggered) {
                                longPressTriggered = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressLockedCell(hitLockedCell)
                                dragMode = DragMode.NONE
                            }
                            continue
                        }
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        // Two-finger gesture ALWAYS pans & pinch-zooms with no zoom limit
                        if (pressed.size >= 2) {
                            lastMulti = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val cur = curViewport
                            val rawZoom = cur.zoom * zoomChange
                            val newZoom = if (rawZoom.isFinite() && rawZoom > 0f) rawZoom else cur.zoom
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
                            val needsUndo = dragMode in setOf(
                                DragMode.MOVE,
                                DragMode.RESIZE_TL, DragMode.RESIZE_TR, DragMode.RESIZE_BL, DragMode.RESIZE_BR,
                                DragMode.ROTATE,
                                DragMode.LINE_P1, DragMode.LINE_P2, DragMode.BRACE_APEX,
                                DragMode.EDGE_MID_ORTHO, DragMode.EDGE_MID_CURVE,
                                DragMode.EDGE_LABEL_DRAG,
                            )
                            if (needsUndo && !snapshotStarted) {
                                onBeginDrag()
                                snapshotStarted = true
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
                            DragMode.ROTATE -> {
                                val rv = activeRotateVertex
                                if (rv != null) {
                                    val cx = rv.x + rv.width / 2f
                                    val cy = rv.y + rv.height / 2f
                                    val curAngle = Math.toDegrees(atan2((curWorld.y - cy).toDouble(), (curWorld.x - cx).toDouble())).toFloat()
                                    var nextRot = rotateInitialDeg + (curAngle - rotateStartAngleDeg)
                                    // Normalize to -180..180
                                    while (nextRot > 180f) nextRot -= 360f
                                    while (nextRot < -180f) nextRot += 360f
                                    // Gentle magnetic snap to cardinal angles
                                    listOf(-180f, -90f, 0f, 90f, 180f).forEach { target ->
                                        if (abs(nextRot - target) < 4f) nextRot = target
                                    }
                                    onRotateLive(rv.id, nextRot)
                                }
                            }
                            DragMode.LINE_P1 -> {
                                active1DVertex?.let { v ->
                                    onUpdate1DEndpointsLive(v.id, curWorld, active1DP2)
                                }
                            }
                            DragMode.LINE_P2 -> {
                                active1DVertex?.let { v ->
                                    onUpdate1DEndpointsLive(v.id, active1DP1, curWorld)
                                }
                            }
                            DragMode.BRACE_APEX -> {
                                active1DVertex?.let { v ->
                                    val vx = active1DP2.x - active1DP1.x
                                    val vy = active1DP2.y - active1DP1.y
                                    val lenSq = vx * vx + vy * vy
                                    if (lenSq > 1f) {
                                        val proj = ((curWorld.x - active1DP1.x) * vx + (curWorld.y - active1DP1.y) * vy) / lenSq
                                        onUpdateBraceApexLive(v.id, proj.coerceIn(0.12f, 0.88f))
                                    }
                                }
                            }
                            DragMode.EDGE_MID_CURVE -> {
                                activeEdge?.let { edge ->
                                    onUpdateEdgeWaypointsLive(edge.id, listOf(curWorld))
                                }
                            }
                            DragMode.EDGE_MID_ORTHO -> {
                                activeEdge?.let { edge ->
                                    if (activeOrthoSegIdx >= 0 && activeOrthoSegIdx < activeOrthoPts.lastIndex) {
                                        val nextWaypoints = shiftOrthoSegment(activeOrthoPts, activeOrthoSegIdx, curWorld)
                                        onUpdateEdgeWaypointsLive(edge.id, nextWaypoints)
                                    }
                                }
                            }
                            DragMode.EDGE_LABEL_DRAG -> {
                                activeEdge?.let { edge ->
                                    val dxTotal = curWorld.x - downWorld.x
                                    val dyTotal = curWorld.y - downWorld.y
                                    onUpdateEdgeLabelOffsetLive(
                                        edge.id,
                                        labelDragStartOffset.x + dxTotal,
                                        labelDragStartOffset.y + dyTotal,
                                    )
                                }
                            }
                            DragMode.RESIZE_BR, DragMode.RESIZE_BL, DragMode.RESIZE_TR, DragMode.RESIZE_TL -> {
                                val orig = activeResizeVertex
                                if (orig != null) {
                                    val (nx, ny, nw, nh) = when (dragMode) {
                                        DragMode.RESIZE_BR -> Quad(orig.x, orig.y, curWorld.x - orig.x, curWorld.y - orig.y)
                                        DragMode.RESIZE_BL -> Quad(
                                            min(curWorld.x, orig.x + orig.width - 0.1f),
                                            orig.y,
                                            (orig.x + orig.width) - min(curWorld.x, orig.x + orig.width - 0.1f),
                                            curWorld.y - orig.y,
                                        )
                                        DragMode.RESIZE_TR -> Quad(
                                            orig.x,
                                            min(curWorld.y, orig.y + orig.height - 0.1f),
                                            curWorld.x - orig.x,
                                            (orig.y + orig.height) - min(curWorld.y, orig.y + orig.height - 0.1f),
                                        )
                                        else -> Quad(
                                            min(curWorld.x, orig.x + orig.width - 0.1f),
                                            min(curWorld.y, orig.y + orig.height - 0.1f),
                                            (orig.x + orig.width) - min(curWorld.x, orig.x + orig.width - 0.1f),
                                            (orig.y + orig.height) - min(curWorld.y, orig.y + orig.height - 0.1f),
                                        )
                                    }
                                    onResizeLive(orig.id, nx, ny, nw, nh)
                                }
                            }
                            DragMode.CONNECT, DragMode.REATTACH_SRC, DragMode.REATTACH_TGT -> {
                                connectEndPt = curWorld
                                val excludeId = connectFromVertex?.id
                                val candidates = vertices.filterNot { it.id == excludeId || ShapeVectorRenderer.is1DShape(it.style.shapeKey) }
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
                        longPressTriggered -> Unit
                        !movedSignificantly && !lastMulti -> {
                            val now = System.currentTimeMillis()
                            val hitV = hitVertex(vertices, downWorld, edgeHitTolPx / vp0.zoom)
                            val hitE = hitEdge(edges, vertexMap, downWorld, edgeHitTolPx / vp0.zoom)
                            when {
                                hitV != null -> {
                                    blankTapCount = 0
                                    if (now - lastTapTime < 350L && lastTapCellId == hitV.id) {
                                        if (ShapeVectorRenderer.isTableShape(hitV.style.shapeKey)) {
                                            val local = unrotatePointAroundCenter(hitV, downWorld)
                                            val col = ((local.x - hitV.x) / (hitV.width / 3f)).toInt().coerceIn(0, 2)
                                            val row = ((local.y - hitV.y) / (hitV.height / 3f)).toInt().coerceIn(0, 2)
                                            onEditTableCell(hitV.id, row, col)
                                        } else {
                                            onEditLabel(hitV.id)
                                        }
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
                                    vertices.filterNot { it.id == src.id || ShapeVectorRenderer.is1DShape(it.style.shapeKey) },
                                    ep,
                                    snapMarginPx / curViewport.zoom,
                                )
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
                                    vertices.filterNot { it.id == connectFromVertex?.id || ShapeVectorRenderer.is1DShape(it.style.shapeKey) },
                                    ep,
                                    snapMarginPx / curViewport.zoom,
                                )
                                onReattachEdge(
                                    eId,
                                    dragMode == DragMode.REATTACH_SRC,
                                    target?.id,
                                    target?.let { ShapeVectorRenderer.nearestPort(it, connectStartPt ?: ep) } ?: ep,
                                    null,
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

        // Adaptive grid stride so rendering stays instant at any zoom level
        if (settings.gridPattern != GridPattern.NONE && vp.zoom.isFinite() && vp.zoom > 0f) {
            var worldStep = settings.gridSize.coerceAtLeast(1f)
            var guardScale = 0
            while (worldStep * vp.zoom < 14f && guardScale < 64) {
                worldStep *= 2f
                guardScale++
            }
            val step = worldStep * vp.zoom
            if (step.isFinite() && step >= 4f) {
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

            ShapeVectorRenderer.renderPage(nc, page, drawLabels = true, darkCanvas = isDarkCanvas)

            val vMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }
            page.cells.filterIsInstance<EdgeCell>().filter { it.id in selectedCellIds }.forEach {
                ShapeVectorRenderer.drawEdge(nc, it, vMap, drawLabel = true, isSelected = true, darkCanvas = isDarkCanvas)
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

        // Selection overlays
        val selectedVertices = page.cells.filterIsInstance<VertexCell>().filter { it.id in selectedCellIds }
        selectedVertices.forEach { v ->
            if (ShapeVectorRenderer.is1DShape(v.style.shapeKey)) {
                // 1D figures: NO bounding box — only key control nodes!
                val (p1, p2) = ShapeVectorRenderer.resolve1DEndpoints(v)
                val p1S = worldToScreen(p1, vp)
                val p2S = worldToScreen(p2, vp)
                drawCircle(Color.White, radius = portVisualHaloPx, center = p1S)
                drawCircle(SelectionBlue, radius = portVisualRadiusPx, center = p1S, style = Stroke(width = 2.6f))
                drawCircle(Color.White, radius = portVisualHaloPx, center = p2S)
                drawCircle(SelectionBlue, radius = portVisualRadiusPx, center = p2S, style = Stroke(width = 2.6f))
                if (ShapeVectorRenderer.is1DBrace(v.style.shapeKey)) {
                    val apexPt = ShapeVectorRenderer.braceCenterPoint(v)
                    val apexS = worldToScreen(apexPt, vp)
                    drawCircle(Color.White, radius = portVisualHaloPx, center = apexS)
                    drawCircle(PortTeal, radius = portVisualRadiusPx, center = apexS)
                }
            } else {
                val cx = (v.x + v.width / 2f) * vp.zoom + vp.offsetX
                val cy = (v.y + v.height / 2f) * vp.zoom + vp.offsetY
                val left = v.x * vp.zoom + vp.offsetX
                val top = v.y * vp.zoom + vp.offsetY
                val w = v.width * vp.zoom
                val h = v.height * vp.zoom

                rotate(degrees = v.rotation, pivot = Offset(cx, cy)) {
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

                        // Rotate stem & circular handle with dashed refresh-arrow icon
                        val topMid = Offset(cx, top - 3f)
                        val handleCenter = Offset(cx, top - rotateOffsetPx)
                        drawLine(
                            color = SelectionBlue,
                            start = topMid,
                            end = Offset(cx, handleCenter.y + rotateRadiusPx),
                            strokeWidth = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)),
                        )
                        drawCircle(
                            color = if (isDarkCanvas) Color(0xFF1E293B) else Color.White,
                            radius = rotateRadiusPx,
                            center = handleCenter,
                        )
                        drawCircle(
                            color = SelectionBlue.copy(alpha = 0.7f),
                            radius = rotateRadiusPx,
                            center = handleCenter,
                            style = Stroke(width = 1.6f),
                        )
                        // Dashed nearly-circular refresh arc + solid arrowhead
                        val iconR = rotateRadiusPx * 0.54f
                        drawArc(
                            color = SelectionBlue,
                            startAngle = -55f,
                            sweepAngle = 275f,
                            useCenter = false,
                            topLeft = Offset(handleCenter.x - iconR, handleCenter.y - iconR),
                            size = Size(iconR * 2f, iconR * 2f),
                            style = Stroke(
                                width = 2.1f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 3.5f)),
                            ),
                        )
                        val tipAngle = Math.toRadians(-55.0)
                        val tipX = handleCenter.x + iconR * cos(tipAngle).toFloat()
                        val tipY = handleCenter.y + iconR * sin(tipAngle).toFloat()
                        val headLen = iconR * 0.75f
                        val arrowPath = Path().apply {
                            moveTo(tipX, tipY + headLen * 0.1f)
                            lineTo(tipX - headLen * 0.85f, tipY - headLen * 0.25f)
                            lineTo(tipX - headLen * 0.15f, tipY - headLen * 0.85f)
                            close()
                        }
                        drawPath(arrowPath, color = SelectionBlue)
                    }
                }

                if (selectedVertices.size == 1) {
                    // Screen-space offset ports stay compact visually with generous touch radius
                    AnchorPort.ALL.forEach { p ->
                        val offsetOut = portScreenCenter(v, p, vp, portOffsetPx)
                        drawCircle(Color.White, radius = portVisualHaloPx, center = offsetOut)
                        drawCircle(PortTeal, radius = portVisualRadiusPx, center = offsetOut)
                    }
                }
            }
        }

        // Selected single edge draggable endpoints + elbow/curve midpoint handles
        val selectedEdges = page.cells.filterIsInstance<EdgeCell>().filter { it.id in selectedCellIds }
        if (selectedEdges.size == 1 && selectedVertices.isEmpty()) {
            val edge = selectedEdges.first()
            val vMap = page.cells.filterIsInstance<VertexCell>().associateBy { it.id }
            val (sp, tp) = ShapeVectorRenderer.resolveEdgeEndpoints(edge, vMap)
            listOf(sp, tp).forEach { pt ->
                val center = worldToScreen(pt, vp)
                drawCircle(Color.White, radius = portVisualHaloPx, center = center)
                drawCircle(PortTeal, radius = portVisualRadiusPx, center = center, style = Stroke(width = 2.5f))
            }
            when (edge.style.routeMode) {
                RouteMode.ORTHOGONAL -> {
                    val pts = ShapeVectorRenderer.computeOrthoPolyline(edge, sp, tp)
                    for (i in 0 until pts.size - 1) {
                        val aS = worldToScreen(pts[i], vp)
                        val bS = worldToScreen(pts[i + 1], vp)
                        if (hypot(bS.x - aS.x, bS.y - aS.y) < 18f) continue
                        val mid = Offset((aS.x + bS.x) / 2f, (aS.y + bS.y) / 2f)
                        drawCircle(Color.White, radius = portVisualHaloPx * 0.85f, center = mid)
                        drawCircle(SelectionBlue, radius = portVisualRadiusPx * 0.78f, center = mid)
                    }
                }
                RouteMode.CURVED -> {
                    val mid = worldToScreen(ShapeVectorRenderer.edgeMidpoint(edge, sp, tp), vp)
                    drawCircle(Color.White, radius = portVisualHaloPx * 0.92f, center = mid)
                    drawCircle(SelectionBlue, radius = portVisualRadiusPx * 0.85f, center = mid)
                }
                RouteMode.STRAIGHT -> Unit
            }
        }

        // Highlight snapping target node during connector drag (draw.io behavior)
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
                center = worldToScreen(snapPt, vp),
            )
        }

        // Rubber-band connector draft
        val sp = connectStartPt
        val ep = connectEndPt
        if (sp != null && ep != null) {
            val snappedEnd = hoveredTargetVertex?.let { ShapeVectorRenderer.nearestPort(it, sp) } ?: ep
            drawLine(
                color = PortTeal,
                start = worldToScreen(sp, vp),
                end = worldToScreen(snappedEnd, vp),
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

private fun worldToScreen(pt: PointFData, vp: CanvasViewport): Offset =
    Offset(pt.x * vp.zoom + vp.offsetX, pt.y * vp.zoom + vp.offsetY)

private fun rotatePointAroundCenter(v: VertexCell, pt: PointFData, angleDeg: Float = v.rotation): PointFData {
    if (abs(angleDeg) < 0.01f) return pt
    val cx = v.x + v.width / 2f
    val cy = v.y + v.height / 2f
    val rad = angleDeg * PI / 180.0
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val dx = pt.x - cx
    val dy = pt.y - cy
    return PointFData(cx + dx * cosA - dy * sinA, cy + dx * sinA + dy * cosA)
}

private fun unrotatePointAroundCenter(v: VertexCell, pt: PointFData): PointFData =
    rotatePointAroundCenter(v, pt, -v.rotation)

private fun rotateHandleScreenCenter(v: VertexCell, vp: CanvasViewport, offsetPx: Float): Offset {
    val cx = (v.x + v.width / 2f) * vp.zoom + vp.offsetX
    val cy = (v.y + v.height / 2f) * vp.zoom + vp.offsetY
    val localOffsetY = -(v.height / 2f) * vp.zoom - offsetPx
    val rad = v.rotation * PI / 180.0
    val rx = -localOffsetY * sin(rad).toFloat()
    val ry = localOffsetY * cos(rad).toFloat()
    return Offset(cx + rx, cy + ry)
}

private fun portScreenCenter(v: VertexCell, port: AnchorPort, vp: CanvasViewport, offsetPx: Float): Offset {
    val localPort = PointFData(v.x + v.width * port.fx, v.y + v.height * port.fy)
    val rotatedWorld = rotatePointAroundCenter(v, localPort)
    val base = worldToScreen(rotatedWorld, vp)
    val nx = when (port.name) {
        "left" -> -offsetPx
        "right" -> offsetPx
        else -> 0f
    }
    val ny = when (port.name) {
        "top" -> -offsetPx
        "bottom" -> offsetPx
        else -> 0f
    }
    val rad = v.rotation * PI / 180.0
    val rdx = nx * cos(rad).toFloat() - ny * sin(rad).toFloat()
    val rdy = nx * sin(rad).toFloat() + ny * cos(rad).toFloat()
    return Offset(base.x + rdx, base.y + rdy)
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
    val map = listOf(
        DragMode.RESIZE_TL to worldToScreen(rotatePointAroundCenter(v, PointFData(v.x, v.y)), vp),
        DragMode.RESIZE_TR to worldToScreen(rotatePointAroundCenter(v, PointFData(v.x + v.width, v.y)), vp),
        DragMode.RESIZE_BL to worldToScreen(rotatePointAroundCenter(v, PointFData(v.x, v.y + v.height)), vp),
        DragMode.RESIZE_BR to worldToScreen(rotatePointAroundCenter(v, PointFData(v.x + v.width, v.y + v.height)), vp),
    )
    return map.map { it.first to hypot(it.second.x - screenPt.x, it.second.y - screenPt.y) }
        .minByOrNull { it.second }
        ?.takeIf { it.second <= hitRadiusPx }
        ?.first
}

private fun hitVertex(vertices: List<VertexCell>, pt: PointFData, tol1D: Float): VertexCell? {
    fun hits(v: VertexCell): Boolean {
        return if (ShapeVectorRenderer.is1DShape(v.style.shapeKey)) {
            val (p1, p2) = ShapeVectorRenderer.resolve1DEndpoints(v)
            pointToSegmentDistance(pt, p1, p2) <= max(tol1D, 12f)
        } else {
            val local = unrotatePointAroundCenter(v, pt)
            local.x >= v.x && local.x <= v.x + v.width && local.y >= v.y && local.y <= v.y + v.height
        }
    }
    val regulars = vertices.filterNot { it.style.isContainer }.asReversed()
    regulars.firstOrNull { hits(it) }?.let { return it }
    return vertices.filter { it.style.isContainer }.asReversed().firstOrNull { hits(it) }
}

private fun hitEdge(edges: List<EdgeCell>, vMap: Map<String, VertexCell>, pt: PointFData, tol: Float): EdgeCell? {
    return edges.asReversed().firstOrNull { edge ->
        val (s, t) = ShapeVectorRenderer.resolveEdgeEndpoints(edge, vMap)
        when (edge.style.routeMode) {
            RouteMode.ORTHOGONAL -> {
                val pts = ShapeVectorRenderer.computeOrthoPolyline(edge, s, t)
                (0 until pts.lastIndex).any { i -> pointToSegmentDistance(pt, pts[i], pts[i + 1]) <= tol }
            }
            RouteMode.CURVED -> {
                val steps = 16
                var prev = s
                var hit = false
                if (edge.waypoints.isNotEmpty()) {
                    val ctrl = ShapeVectorRenderer.computeCurveQuadControl(s, t, edge.waypoints.first())
                    for (i in 1..steps) {
                        val u = i.toFloat() / steps
                        val inv = 1f - u
                        val cur = PointFData(
                            inv * inv * s.x + 2 * inv * u * ctrl.x + u * u * t.x,
                            inv * inv * s.y + 2 * inv * u * ctrl.y + u * u * t.y,
                        )
                        if (pointToSegmentDistance(pt, prev, cur) <= tol) { hit = true; break }
                        prev = cur
                    }
                } else {
                    val (c1, c2) = ShapeVectorRenderer.defaultCubicControls(s, t)
                    for (i in 1..steps) {
                        val u = i.toFloat() / steps
                        val inv = 1f - u
                        val cur = PointFData(
                            inv * inv * inv * s.x + 3 * inv * inv * u * c1.x + 3 * inv * u * u * c2.x + u * u * u * t.x,
                            inv * inv * inv * s.y + 3 * inv * inv * u * c1.y + 3 * inv * u * u * c2.y + u * u * u * t.y,
                        )
                        if (pointToSegmentDistance(pt, prev, cur) <= tol) { hit = true; break }
                        prev = cur
                    }
                }
                hit
            }
            RouteMode.STRAIGHT -> {
                val pts = if (edge.waypoints.isNotEmpty()) listOf(s) + edge.waypoints + listOf(t) else listOf(s, t)
                (0 until pts.lastIndex).any { i -> pointToSegmentDistance(pt, pts[i], pts[i + 1]) <= tol }
            }
        }
    }
}

/**
 * Draw.io-style strictly orthogonal segment dragging:
 * - Horizontal segment: locks Y to targetWorld.y while preserving free X span (never diagonal).
 * - Vertical segment: locks X to targetWorld.x while preserving free Y span (never diagonal).
 * - Always emits axis-aligned waypoints so start -> w1 -> ... -> end stays strictly 90°.
 */
private fun shiftOrthoSegment(origPts: List<PointFData>, segIdx: Int, targetWorld: PointFData): List<PointFData> {
    if (origPts.size < 2 || segIdx !in 0 until origPts.lastIndex) return origPts.drop(1).dropLast(1)
    val start = origPts.first()
    val end = origPts.last()
    val a = origPts[segIdx]
    val b = origPts[segIdx + 1]
    val isHoriz = abs(b.x - a.x) >= abs(b.y - a.y)
    val pts = origPts.toMutableList()

    when {
        segIdx == 0 && segIdx + 1 == pts.lastIndex -> {
            return if (isHoriz) {
                val ny = targetWorld.y
                listOf(PointFData(start.x, ny), PointFData(end.x, ny))
            } else {
                val nx = targetWorld.x
                listOf(PointFData(nx, start.y), PointFData(nx, end.y))
            }
        }
        segIdx == 0 -> {
            // Split first segment with strict right-angle elbow while pinning `start`
            if (isHoriz) {
                val ny = targetWorld.y
                val midX = (a.x + b.x) / 2f
                val shiftedEnd = PointFData(b.x, ny)
                pts[1] = shiftedEnd
                // Route start -> (midX, start.y) -> (midX, ny) -> (b.x, ny)
                pts.add(1, PointFData(midX, ny))
                pts.add(1, PointFData(midX, start.y))
            } else {
                val nx = targetWorld.x
                val midY = (a.y + b.y) / 2f
                val shiftedEnd = PointFData(nx, b.y)
                pts[1] = shiftedEnd
                // Route start -> (start.x, midY) -> (nx, midY) -> (nx, b.y)
                pts.add(1, PointFData(nx, midY))
                pts.add(1, PointFData(start.x, midY))
            }
        }
        segIdx == pts.lastIndex - 1 -> {
            // Split last segment with strict right-angle elbow while pinning `end`
            if (isHoriz) {
                val ny = targetWorld.y
                val midX = (a.x + b.x) / 2f
                pts[segIdx] = PointFData(a.x, ny)
                // Route (a.x, ny) -> (midX, ny) -> (midX, end.y) -> end
                pts.add(segIdx + 1, PointFData(midX, end.y))
                pts.add(segIdx + 1, PointFData(midX, ny))
            } else {
                val nx = targetWorld.x
                val midY = (a.y + b.y) / 2f
                pts[segIdx] = PointFData(nx, a.y)
                // Route (nx, a.y) -> (nx, midY) -> (end.x, midY) -> end
                pts.add(segIdx + 1, PointFData(end.x, midY))
                pts.add(segIdx + 1, PointFData(nx, midY))
            }
        }
        else -> {
            // Interior segment: fix Y for horizontal or X for vertical, keeping adjacent segments orthogonal
            if (isHoriz) {
                val ny = targetWorld.y
                pts[segIdx] = PointFData(a.x, ny)
                pts[segIdx + 1] = PointFData(b.x, ny)
            } else {
                val nx = targetWorld.x
                pts[segIdx] = PointFData(nx, a.y)
                pts[segIdx + 1] = PointFData(nx, b.y)
            }
        }
    }
    return pts.drop(1).dropLast(1)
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
