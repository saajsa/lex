package com.legumlex.client.data.api

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Read a content Uri (from ActivityResultContracts.OpenDocument / GetContent
 * / camera scanner output) into an in-memory MultipartBody.Part suitable for
 * the customers_api multipart endpoints.
 *
 * Reads bytes on the IO dispatcher. Returns null only if the resolver cannot
 * open a stream for the Uri — call sites should surface that as a user-facing
 * "couldn't read file" toast.
 */
suspend fun uriToFilePart(
    context: Context,
    uri: Uri,
    fieldName: String = "file",
    maxBytes: Int = MAX_UPLOAD_BYTES,
): MultipartBody.Part? = withContext(Dispatchers.IO) {
    val resolver: ContentResolver = context.contentResolver
    val bytes = resolver.openInputStream(uri)?.use { readCapped(it, maxBytes) } ?: return@withContext null
    val name  = queryDisplayName(resolver, uri) ?: "upload.bin"
    val mime  = resolver.getType(uri) ?: "application/octet-stream"
    val body  = bytes.toRequestBody(mime.toMediaTypeOrNull())
    MultipartBody.Part.createFormData(fieldName, name, body)
}

/** The whole file is held in memory to be sent: above this it is refused rather than run out of memory. */
private const val MAX_UPLOAD_BYTES = 32 * 1024 * 1024

/** The stream's bytes, or null when there are more than [max]; never holds much more than [max]. */
internal fun readCapped(input: java.io.InputStream, max: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > max) return null
        out.write(buf, 0, n)
    }
}

private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? =
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) c.getString(idx) else null
        } else null
    }
