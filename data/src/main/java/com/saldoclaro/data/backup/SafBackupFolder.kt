package com.saldoclaro.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.saldoclaro.domain.repository.AutoBackupError
import com.saldoclaro.domain.repository.AutoBackupException
import com.saldoclaro.domain.repository.BackupFolder
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A folder granted through the Storage Access Framework; [folder] is its persisted tree URI. */
class SafBackupFolder(context: Context, folder: String) : BackupFolder {
    private val resolver = context.applicationContext.contentResolver
    private val tree = Uri.parse(folder)

    override suspend fun list(): List<String> = access { children().map { it.second } }

    override suspend fun write(name: String, content: String) = access {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val file = DocumentsContract.createDocument(resolver, parent, "application/json", name)
            ?: throw AutoBackupException(AutoBackupError.WRITE_FAILED)
        try {
            val bytes = content.toByteArray(Charsets.UTF_8)
            (resolver.openOutputStream(file, "wt") ?: throw AutoBackupException(AutoBackupError.WRITE_FAILED))
                .use { it.write(bytes) }
            // Read back: some providers accept a write and keep only part of it.
            val stored = resolver.openInputStream(file)?.use { it.readBytes() }
            if (stored == null || !stored.contentEquals(bytes)) {
                throw AutoBackupException(AutoBackupError.WRITE_FAILED)
            }
        } catch (failure: Exception) {
            // Only the file created above is removed.
            runCatching { DocumentsContract.deleteDocument(resolver, file) }
            throw failure
        }
    }

    override suspend fun delete(name: String) = access {
        children().filter { it.second == name }.forEach { (id, _) ->
            DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id))
        }
    }

    /** Ids and names of the files in the folder. Empty files, left by an interrupted write, are not copies. */
    private fun children(): List<Pair<String, String>> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE,
        )
        val cursor = resolver.query(uri, columns, null, null, null)
            ?: throw AutoBackupException(AutoBackupError.FOLDER_UNAVAILABLE)
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val empty = !it.isNull(3) && it.getLong(3) == 0L
                    if (it.getString(2) != Document.MIME_TYPE_DIR && !empty) add(it.getString(0) to it.getString(1))
                }
            }
        }
    }

    private suspend fun <T> access(block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: AutoBackupException) {
            throw failure
        } catch (failure: Exception) {
            val lost = failure is SecurityException || failure is FileNotFoundException ||
                failure is IllegalArgumentException
            throw AutoBackupException(
                if (lost) AutoBackupError.FOLDER_UNAVAILABLE else AutoBackupError.WRITE_FAILED, failure,
            )
        }
    }
}
