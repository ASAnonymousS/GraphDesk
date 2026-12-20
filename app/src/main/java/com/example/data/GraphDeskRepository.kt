package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.model.DiagramPage
import com.example.core.model.MxDocument
import com.example.core.model.MxFileCodec
import com.example.core.model.SyncState
import com.example.core.model.VertexCell
import com.example.core.model.newCellId
import com.example.core.shapes.StarterTemplates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class GraphDeskRepository(
    private val context: Context,
    private val db: GraphDeskDatabase,
) {
    private val diagramDao = db.diagramDao()
    private val libraryDao = db.customLibraryDao()
    private val folderDao = db.folderDao()

    val diagramsFlow: Flow<List<DiagramRecord>> = diagramDao.observeAll()
    val customLibrariesFlow: Flow<List<CustomLibraryRecord>> = libraryDao.observeAll()
    val foldersFlow: Flow<List<FolderRecord>> = folderDao.observeAll()

    suspend fun seedTemplatesIfNeeded() = withContext(Dispatchers.IO) {
        if (diagramDao.countTemplates() > 0) return@withContext
        val now = System.currentTimeMillis()
        StarterTemplates.all.forEachIndexed { idx, spec ->
            val doc = spec.builder()
            val xml = MxFileCodec.encode(doc, compressed = false)
            val nodes = doc.pages.sumOf { p -> p.cells.count { it is VertexCell } }
            diagramDao.upsert(
                DiagramRecord(
                    id = spec.id,
                    title = spec.title,
                    category = spec.category,
                    pageCount = doc.pages.size,
                    nodeCount = nodes,
                    isTemplate = true,
                    modifiedAt = now - idx * 1000L,
                    autosaveXml = xml,
                )
            )
        }
    }

    suspend fun getRecord(id: String): DiagramRecord? = diagramDao.getById(id)

    suspend fun createBlankDiagram(title: String = "Untitled Diagram"): Pair<DiagramRecord, MxDocument> {
        val doc = MxDocument(
            title = title,
            pages = listOf(DiagramPage(id = newCellId("page"), name = "Page-1")),
        )
        val xml = MxFileCodec.encode(doc, compressed = false)
        val record = DiagramRecord(
            id = newCellId("doc"),
            title = title,
            category = "Diagram",
            pageCount = 1,
            nodeCount = 0,
            isTemplate = false,
            modifiedAt = System.currentTimeMillis(),
            autosaveXml = xml,
        )
        diagramDao.upsert(record)
        return record to doc
    }

    suspend fun duplicateFromTemplate(templateRecord: DiagramRecord): Pair<DiagramRecord, MxDocument> = withContext(Dispatchers.IO) {
        val doc = MxFileCodec.decode(templateRecord.autosaveXml, fallbackTitle = templateRecord.title)
        val xml = MxFileCodec.encode(doc, compressed = false)
        val nodes = doc.pages.sumOf { p -> p.cells.count { it is VertexCell } }
        val copy = DiagramRecord(
            id = newCellId("doc"),
            title = templateRecord.title,
            category = templateRecord.category,
            pageCount = doc.pages.size,
            nodeCount = nodes,
            isTemplate = false,
            modifiedAt = System.currentTimeMillis(),
            autosaveXml = xml,
        )
        diagramDao.upsert(copy)
        copy to doc
    }

    suspend fun saveAutosave(
        record: DiagramRecord,
        document: MxDocument,
        compressed: Boolean = false,
        markPendingDrive: Boolean = false,
    ): DiagramRecord = withContext(Dispatchers.IO) {
        val xml = MxFileCodec.encode(document, compressed = compressed)
        val nodes = document.pages.sumOf { p -> p.cells.count { it is VertexCell } }
        val nextSync = when {
            markPendingDrive && record.driveFileId != null -> SyncState.PENDING_UPLOAD.name
            record.driveFileId != null -> SyncState.PENDING_UPLOAD.name
            else -> record.syncState
        }
        val updated = record.copy(
            title = document.title,
            pageCount = document.pages.size,
            nodeCount = nodes,
            modifiedAt = System.currentTimeMillis(),
            syncState = nextSync,
            autosaveXml = xml,
        )
        diagramDao.upsert(updated)
        updated
    }

    suspend fun upsertRecord(record: DiagramRecord) = diagramDao.upsert(record)

    suspend fun toggleFavorite(record: DiagramRecord) {
        diagramDao.setFavorite(record.id, !record.isFavorite)
    }

    suspend fun moveDiagramToFolder(diagramId: String, folderId: String?) {
        diagramDao.setFolder(diagramId, folderId)
    }

    suspend fun createFolder(name: String): FolderRecord {
        val folder = FolderRecord(id = newCellId("fld"), name = name.trim().ifEmpty { "Folder" })
        folderDao.upsert(folder)
        return folder
    }

    suspend fun renameFolder(id: String, name: String) {
        folderDao.rename(id, name.trim().ifEmpty { return })
    }

    suspend fun deleteFolder(id: String) {
        diagramDao.clearFolder(id)
        folderDao.deleteById(id)
    }

    suspend fun deleteRecord(id: String) = diagramDao.deleteById(id)

    suspend fun findByDriveFileId(driveId: String): DiagramRecord? = diagramDao.getByDriveId(driveId)

    suspend fun openFromSafUri(uri: Uri): Pair<DiagramRecord, MxDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val rawXml = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("Unable to read selected file.")
        val rawName = queryDisplayName(uri) ?: "Imported Diagram"
        val cleanTitle = rawName
            .removeSuffix(".drawio")
            .removeSuffix(".xml")
            .trim()
            .ifEmpty { "Imported Diagram" }
        val doc = MxFileCodec.decode(rawXml, fallbackTitle = cleanTitle)
        val nodes = doc.pages.sumOf { p -> p.cells.count { it is VertexCell } }
        val record = DiagramRecord(
            id = newCellId("doc"),
            title = cleanTitle,
            category = "Imported",
            safUri = uri.toString(),
            pageCount = doc.pages.size,
            nodeCount = nodes,
            isTemplate = false,
            modifiedAt = System.currentTimeMillis(),
            autosaveXml = MxFileCodec.encode(doc, compressed = doc.compressed),
        )
        diagramDao.upsert(record)
        record to doc
    }

    suspend fun writeToSafUri(uri: Uri, content: ByteArray) = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open output stream for selected location.")
        stream.use { it.write(content) }
    }

    suspend fun importCustomLibraryFromUri(uri: Uri): CustomLibraryRecord = withContext(Dispatchers.IO) {
        val rawXml = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("Unable to read library file.")
        val items = MxFileCodec.parseCustomLibrary(rawXml)
        if (items.isEmpty()) {
            throw IllegalArgumentException("No shapes found. Expected a valid draw.io <mxlibrary> XML file.")
        }
        val name = (queryDisplayName(uri) ?: "Custom Library").removeSuffix(".xml").removeSuffix(".drawio")
        val rec = CustomLibraryRecord(
            id = newCellId("lib"),
            name = name,
            itemCount = items.size,
            rawXml = rawXml,
        )
        libraryDao.upsert(rec)
        rec
    }

    suspend fun deleteCustomLibrary(id: String) = libraryDao.deleteById(id)

    suspend fun clearLocalCache() = withContext(Dispatchers.IO) {
        java.io.File(context.cacheDir, "exports").deleteRecursively()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
