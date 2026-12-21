package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.example.core.model.DiagramPage
import com.example.core.model.MxFileCodec
import com.example.core.shapes.ShapeDef
import com.example.core.shapes.ShapeVectorRenderer
import kotlin.math.min

@Composable
fun DiagramThumbnail(
    xmlContent: String,
    modifier: Modifier = Modifier,
) {
    val firstPage: DiagramPage? = remember(xmlContent) {
        runCatching { MxFileCodec.decode(xmlContent).pages.firstOrNull() }.getOrNull()
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        if (firstPage == null || firstPage.cells.isEmpty()) return@Canvas
        val bounds = ShapeVectorRenderer.computePageBounds(firstPage, margin = 24f)
        val scale = min(size.width / bounds.width, size.height / bounds.height).coerceAtMost(1.4f)
        val tx = (size.width - bounds.width * scale) / 2f - bounds.left * scale
        val ty = (size.height - bounds.height * scale) / 2f - bounds.top * scale
        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            nc.save()
            nc.translate(tx, ty)
            nc.scale(scale, scale)
            ShapeVectorRenderer.renderPage(nc, firstPage, drawLabels = true)
            nc.restore()
        }
    }
}

@Composable
fun ShapePreviewIcon(
    shapeDef: ShapeDef,
    darkCanvas: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        drawIntoCanvas { canvas ->
            ShapeVectorRenderer.drawShapePreview(canvas.nativeCanvas, shapeDef, size.width, size.height, darkCanvas = darkCanvas)
        }
    }
}
