package com.example.buyorbye.data.storage

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap

/** PR8 metadata contract. This does not decode/transcode or fully validate image bytes. */
fun imageMimeTypeOf(contentResolver: ContentResolver, uri: Uri): String? {
    val type = runCatching { contentResolver.getType(uri) }.getOrNull()
        ?: MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            ?.takeIf { it.isNotBlank() }
            ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase()) }
    return type?.lowercase()?.takeIf { it.startsWith("image/") }
}

fun imageFileExtensionFor(mimeType: String): String =
    MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "img"
