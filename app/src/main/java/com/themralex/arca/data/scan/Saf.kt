package com.themralex.arca.data.scan

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/** Acceso de solo lectura a un árbol del Storage Access Framework, sin DocumentFile (que es lento). */
object Saf {

    data class Doc(
        val id: String,
        val name: String,
        val mime: String,
        val size: Long,
        val lastModified: Long,
    ) {
        val isDir: Boolean get() = mime == Document.MIME_TYPE_DIR
    }

    private val PROJECTION = arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED,
    )

    fun rootDocId(tree: Uri): String = DocumentsContract.getTreeDocumentId(tree)

    fun docUri(tree: Uri, docId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)

    /** Hijos de un directorio. Lanza si el permiso se perdió. */
    fun children(cr: ContentResolver, tree: Uri, parentDocId: String): List<Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val out = ArrayList<Doc>()
        cr.query(uri, PROJECTION, null, null, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
            val iName = c.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
            val iMime = c.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
            val iSize = c.getColumnIndexOrThrow(Document.COLUMN_SIZE)
            val iMod = c.getColumnIndexOrThrow(Document.COLUMN_LAST_MODIFIED)
            while (c.moveToNext()) {
                out += Doc(
                    id = c.getString(iId),
                    name = c.getString(iName) ?: continue,
                    mime = c.getString(iMime) ?: "",
                    size = if (c.isNull(iSize)) 0 else c.getLong(iSize),
                    lastModified = if (c.isNull(iMod)) 0 else c.getLong(iMod),
                )
            }
        }
        return out
    }

    /** "primary:Movies/Series" → "Interno/Movies/Series"; "1A2B-3C4D:Descargas" → "Tarjeta SD/Descargas". */
    fun displayPath(tree: Uri): String {
        val id = runCatching { rootDocId(tree) }.getOrNull() ?: return tree.lastPathSegment ?: "Carpeta"
        val volume = id.substringBefore(':', "")
        val path = id.substringAfter(':', id).trim('/')
        val prefix = when {
            volume.equals("primary", true) -> "Interno"
            volume.equals("raw", true) -> return path.removePrefix("/storage/emulated/0/").let { "Interno/$it" }
            volume.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) -> "Tarjeta SD"
            volume.isEmpty() -> return path.ifEmpty { "Carpeta" }
            else -> volume
        }
        return if (path.isEmpty()) prefix else "$prefix/$path"
    }

    fun displayName(tree: Uri): String = displayPath(tree).substringAfterLast('/')

    /** Ruta de sistema de archivos cuando se puede deducir (para mostrarla o compartirla). */
    fun filePath(tree: Uri): String? {
        val id = runCatching { rootDocId(tree) }.getOrNull() ?: return null
        val volume = id.substringBefore(':', "")
        val path = id.substringAfter(':', "")
        return when {
            volume.equals("primary", true) -> "/storage/emulated/0/$path"
            volume.equals("raw", true) -> path
            volume.isNotEmpty() -> "/storage/$volume/$path"
            else -> null
        }
    }
}
