package com.example.core.shapes

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.core.model.DiagramPage
import com.example.core.model.MxDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.math.min

object ExportManager {

    suspend fun renderPngBytes(
        page: DiagramPage,
        scale: Int = 2,
        transparentBg: Boolean = false,
    ): ByteArray = withContext(Dispatchers.Default) {
        val bounds = ShapeVectorRenderer.computePageBounds(page, margin = 40f)
        val clampedScale = scale.coerceIn(1, 3).toFloat()
        val widthPx = (bounds.width * clampedScale).toInt().coerceIn(200, 4096)
        val heightPx = (bounds.height * clampedScale).toInt().coerceIn(150, 4096)
        val actualScale = min(widthPx / bounds.width, heightPx / bounds.height)

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (!transparentBg) {
            val bg = ShapeVectorRenderer.parseColorSafe(page.backgroundHex, Color.WHITE)
            canvas.drawColor(if (bg == Color.TRANSPARENT) Color.WHITE else bg)
        }
        canvas.scale(actualScale, actualScale)
        canvas.translate(-bounds.left, -bounds.top)
        ShapeVectorRenderer.renderPage(canvas, page, drawLabels = true)

        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    suspend fun writePdf(
        document: MxDocument,
        allPages: Boolean,
        outputStream: OutputStream,
    ) = withContext(Dispatchers.IO) {
        val pages = if (allPages) document.pages else listOf(document.activePage)
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { idx, page ->
                val bounds = ShapeVectorRenderer.computePageBounds(page, margin = 36f)
                val pw = bounds.width.toInt().coerceIn(300, 2400)
                val ph = bounds.height.toInt().coerceIn(240, 2400)
                val info = PdfDocument.PageInfo.Builder(pw, ph, idx + 1).create()
                val pdfPage = pdf.startPage(info)
                val c = pdfPage.canvas
                c.drawColor(Color.WHITE)
                c.translate(-bounds.left, -bounds.top)
                ShapeVectorRenderer.renderPage(c, page, drawLabels = true)
                pdf.finishPage(pdfPage)
            }
            pdf.writeTo(outputStream)
        } finally {
            pdf.close()
        }
    }

    suspend fun shareBytes(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, sanitizeFileName(fileName))
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(intent, "Share $fileName").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun sanitizeFileName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifEmpty { "diagram" }
}
