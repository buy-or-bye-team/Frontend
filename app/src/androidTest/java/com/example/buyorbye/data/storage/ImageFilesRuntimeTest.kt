package com.example.buyorbye.data.storage

import android.content.*
import android.database.Cursor
import android.net.Uri
import com.example.buyorbye.data.feed.write.wishImageObjectPathFor
import org.junit.Assert.*
import org.junit.Test

class ImageFilesRuntimeTest {
    private val provider = object : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = when(uri.host) {
            "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"
            "mixed" -> "ImAgE/PNG"; "other" -> "application/pdf"; "unknown" -> "image/x-fixture-unknown"
            "error" -> error("Resolver failed")
            else -> null
        }
        override fun query(uri:Uri, projection:Array<out String>?, selection:String?, args:Array<out String>?, sort:String?): Cursor? = null
        override fun insert(uri:Uri, values:ContentValues?):Uri? = null
        override fun delete(uri:Uri, selection:String?,args:Array<out String>?)=0
        override fun update(uri:Uri,values:ContentValues?,selection:String?,args:Array<out String>?)=0
    }
    private val resolver = ContentResolver.wrap(provider)
    @Test fun resolverMimeWinsAndImageCaseNormalizes() {
        assertEquals("image/png",imageMimeTypeOf(resolver,Uri.parse("content://png/wrong.jpg")))
        assertEquals("image/png",imageMimeTypeOf(resolver,Uri.parse("content://mixed/photo")))
        assertNull(imageMimeTypeOf(resolver,Uri.parse("content://other/misleading.jpg")))
    }
    @Test fun missingOrFailedMimeUsesExtensionButUnknownNonImageRejects() {
        assertEquals("image/png",imageMimeTypeOf(resolver,Uri.parse("content://missing/photo.PNG")))
        assertEquals("image/webp",imageMimeTypeOf(resolver,Uri.parse("content://error/photo.webp")))
        assertNull(imageMimeTypeOf(resolver,Uri.parse("content://missing/photo.pdf")))
        assertNull(imageMimeTypeOf(resolver,Uri.parse("content://missing/photo")))
    }
    @Test fun actualAndroidMimeMapAndOwnedWishPathMatchOriginalFormats() {
        val path="wish_images/uid/00000000-0000-0000-0000-000000000001.jpg"
        for ((host,mime,ext) in listOf(Triple("jpeg","image/jpeg","jpg"),Triple("png","image/png","png"),Triple("webp","image/webp","webp"),Triple("unknown","image/x-fixture-unknown","img"))) {
            assertEquals(ext,imageFileExtensionFor(mime))
            assertEquals(path.substringBeforeLast('.')+".$ext",wishImageObjectPathFor(resolver,"uid",path,Uri.parse("content://$host/photo")))
        }
    }
    @Test fun nonImageOrForeignPathCannotReachWishUpload() {
        val path="wish_images/uid/00000000-0000-0000-0000-000000000001.jpg"
        val error=runCatching { wishImageObjectPathFor(resolver,"uid",path,Uri.parse("content://other/photo.jpg")) }.exceptionOrNull()
        assertEquals("Please choose an image file.",error!!.message)
        assertTrue(runCatching { wishImageObjectPathFor(resolver,"other",path,Uri.parse("content://png/photo")) }.isFailure)
        assertTrue(runCatching { wishImageObjectPathFor(resolver,"uid",path,Uri.parse("https://png/photo")) }.isFailure)
    }
}
