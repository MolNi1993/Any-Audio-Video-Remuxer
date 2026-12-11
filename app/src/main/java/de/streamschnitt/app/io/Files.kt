package de.streamschnitt.app.io

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import de.streamschnitt.app.R
import de.streamschnitt.app.core.LocalizedException
import de.streamschnitt.app.core.Source

class Files(private val context: Context) {
    private val mediaExtensions = setOf("mp4", "m4a", "mkv", "webm", "mov", "3gp", "avi", "ts", "m2ts", "ogg", "wav", "flac", "mp3", "aac", "asf", "wmv", "apv")
    fun children(tree: Uri, recursive: Boolean): List<Source> {
        val root = DocumentFile.fromTreeUri(context, tree) ?: throw LocalizedException(R.string.err_folder_unreadable)
        val result = mutableListOf<Source>()
        fun visit(dir: DocumentFile) {
            for (doc in dir.listFiles()) {
                if (doc.isDirectory && recursive) visit(doc)
                else if (doc.isFile && (doc.name ?: "").substringAfterLast('.', "").lowercase() in mediaExtensions)
                    result += Source(doc.uri.toString(), doc.name ?: "file", dir.uri.toString())
            }
        }
        visit(root)
        return result
    }

    fun displayName(uri: Uri): String = runCatching { DocumentFile.fromSingleUri(context, uri)?.name }
        .getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

    fun canWrite(parentString: String): Boolean = runCatching {
        val uri = Uri.parse(parentString)
        val doc = if (uri.toString().contains("/document/")) DocumentFile.fromSingleUri(context, uri)
                  else DocumentFile.fromTreeUri(context, uri)
        doc?.canWrite() == true
    }.getOrDefault(false)

    private fun outputParent(uri: Uri): Uri = if (DocumentsContract.isTreeUri(uri) && !uri.toString().contains("/document/"))
        DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)) else uri

    private fun existingNames(parent: Uri): Set<String> {
        val id = DocumentsContract.getDocumentId(parent)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, id)
        val names = mutableSetOf<String>()
        context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) names += cursor.getString(0)
        }
        return names
    }

    fun create(parentString: String, wantedName: String): Uri {
        val parent = outputParent(Uri.parse(parentString))
        val dot = wantedName.lastIndexOf('.')
        val stem = if (dot > 0) wantedName.substring(0, dot) else wantedName
        val ext = if (dot > 0) wantedName.substring(dot) else ""
        val existing = existingNames(parent)
        var name = wantedName
        var number = 2
        while (name in existing) { name = "${stem}_$number$ext"; number++ }
        val mime = when (ext.lowercase()) {
            ".mp4", ".mov", ".3gp" -> "video/mp4"
            ".m4a" -> "audio/mp4"
            ".mkv" -> "video/x-matroska"
            ".webm" -> "video/webm"
            ".mp3" -> "audio/mpeg"
            ".wav" -> "audio/wav"
            ".flac" -> "audio/flac"
            ".aac" -> "audio/aac"
            ".ogg" -> "audio/ogg"
            else -> "application/octet-stream"
        }
        return DocumentsContract.createDocument(context.contentResolver, parent, mime, name)
            ?: throw LocalizedException(R.string.err_output_lost)
    }

    fun delete(uri: Uri) { runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) } }
}
