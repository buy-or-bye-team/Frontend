package com.example.buyorbye.data.feed.write

import android.content.ContentResolver
import android.net.Uri
import com.example.buyorbye.data.storage.imageMimeTypeOf
import com.example.buyorbye.data.storage.imageFileExtensionFor

/** Resolve before recording the upload path, so cleanup tracks the actual format. */
internal fun wishImageObjectPathFor(resolver: ContentResolver, uid: String, proposed: String, uri: Uri): String {
    require(WishImageObjectPolicy.isOwnedPath(uid, proposed))
    require(uri.scheme == ContentResolver.SCHEME_CONTENT) { "Please choose an image file." }
    val mime = imageMimeTypeOf(resolver, uri) ?: throw IllegalArgumentException("Please choose an image file.")
    return proposed.substringBeforeLast('.') + "." + imageFileExtensionFor(mime)
}
