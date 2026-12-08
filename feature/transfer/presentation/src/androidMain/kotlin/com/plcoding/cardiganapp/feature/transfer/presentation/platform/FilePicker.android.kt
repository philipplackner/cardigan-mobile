package com.plcoding.cardiganapp.feature.transfer.presentation.platform

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

private const val BUFFER_SIZE = 64 * 1024

@Composable
actual fun rememberFilePicker(
    onPicked: (PickedFile) -> Unit,
    onCancelled: () -> Unit,
): FilePicker {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentOnCancelled by rememberUpdatedState(onCancelled)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) {
                currentOnCancelled()
            } else {
                scope.launch {
                    val file = readPickedFileInBackground(resolver, uri)
                    currentOnPicked(file)
                }
            }
        }
    return remember(launcher) {
        object : FilePicker {
            override fun pickJson() = launcher.launch(arrayOf(JSON_MIME_TYPE))
        }
    }
}

private suspend fun readPickedFileInBackground(
    resolver: ContentResolver,
    uri: Uri,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
): PickedFile = withContext(ioDispatcher) { readPickedFile(resolver, uri) }

private fun readPickedFile(
    resolver: ContentResolver,
    uri: Uri,
): PickedFile {
    val info = queryFileInfo(resolver, uri)
    val name = info.name ?: uri.lastPathSegment.orEmpty()
    return try {
        resolver.openInputStream(uri)?.use { readCapped(it, name, info.size) }
            ?: unreadable(name)
    } catch (ignored: IOException) {
        unreadable(name)
    } catch (ignored: SecurityException) {
        unreadable(name)
    }
}

private class AndroidFileInfo(
    val name: String?,
    val size: Long?,
)

private fun queryFileInfo(
    resolver: ContentResolver,
    uri: Uri,
): AndroidFileInfo {
    val unknown = AndroidFileInfo(name = null, size = null)
    return try {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.fileInfo() else unknown
        } ?: unknown
    } catch (ignored: SecurityException) {
        // Name and size are optional, so the file is still read without them.
        unknown
    } catch (ignored: IllegalArgumentException) {
        unknown
    } catch (ignored: IllegalStateException) {
        unknown
    }
}

private fun Cursor.fileInfo(): AndroidFileInfo {
    val nameIndex = getColumnIndex(OpenableColumns.DISPLAY_NAME)
    val sizeIndex = getColumnIndex(OpenableColumns.SIZE)
    return AndroidFileInfo(
        name = if (nameIndex >= 0 && !isNull(nameIndex)) getString(nameIndex) else null,
        size = if (sizeIndex >= 0 && !isNull(sizeIndex)) getLong(sizeIndex) else null,
    )
}

// why: some providers report a size of 0 or a wrong one, so past the cap their size only counts when it is
// larger than the cap. Otherwise the rest of the stream is counted, so the error shows the real size.
private fun readCapped(
    input: InputStream,
    name: String,
    reportedSize: Long?,
): PickedFile {
    val kept = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        val keep = (PICKED_FILE_READ_CAP - total).coerceIn(0L, read.toLong()).toInt()
        if (keep > 0) kept.write(buffer, 0, keep)
        total += read
        if (total >= PICKED_FILE_READ_CAP && reportedSize != null && reportedSize > PICKED_FILE_READ_CAP) {
            return PickedFile(name, reportedSize, bytes = null)
        }
    }
    return if (total < PICKED_FILE_READ_CAP) {
        PickedFile(name, total, kept.toByteArray())
    } else {
        PickedFile(name, total, bytes = null)
    }
}

// An unreadable file has no content, so the device check reports it as an invalid file.
private fun unreadable(name: String) = PickedFile(name, sizeBytes = 0L, bytes = ByteArray(0))
