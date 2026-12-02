package com.example.buyorbye.data.feed.write

import android.content.ContentResolver
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Preserves original image MIME/extension and the existing bounded input/ownership diagnostics. */
class FirebaseWishImageUploadGateway(
    private val resolver: ContentResolver,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val diagnostics: WishWriteDiagnostics = WishWriteDiagnostics(),
) : WishImageUploadGateway {
    override fun prepareObjectPath(userId: String, objectPath: String, uriString: String): Result<String> = runCatching {
        require(auth.currentUser?.uid == userId && WishImageObjectPolicy.isOwnedPath(userId, objectPath))
        wishImageObjectPathFor(resolver, userId, objectPath, Uri.parse(uriString))
    }

    override suspend fun upload(userId: String, objectPath: String, uriString: String): WishImageUploadResult {
        val authUser = auth.currentUser
        val uidMatches = authUser?.uid == userId
        val pathMatches = WishImageObjectPolicy.isOwnedPath(userId, objectPath)
        diagnostics.record(WishDiagnosticEvent.AuthPathChecked, WishDiagnosticFields(
            authPresent = authUser != null, uidMatches = uidMatches, pathMatches = pathMatches))
        if (!uidMatches || !pathMatches)
            return WishImageUploadResult.InputRejected("Authentication or image path changed.")
        val uri = try {
            Uri.parse(uriString)
        } catch (error: Exception) {
            diagnostics.record(WishDiagnosticEvent.UriChecked, WishDiagnosticFields(
                accepted = false, error = error))
            return WishImageUploadResult.InputRejected("Please choose an image file.")
        }
        diagnostics.record(WishDiagnosticEvent.UriChecked, WishDiagnosticFields(
            uriScheme = uri.scheme ?: "", accepted = uri.scheme == ContentResolver.SCHEME_CONTENT))
        var imageType: String? = null
        val imageContent = try {
            if (uri.scheme != ContentResolver.SCHEME_CONTENT) false
            else {
                val mime = com.example.buyorbye.data.storage.imageMimeTypeOf(resolver, uri)
                imageType = mime
                val matches = mime != null && objectPath.endsWith("." + com.example.buyorbye.data.storage.imageFileExtensionFor(mime))
                diagnostics.record(WishDiagnosticEvent.MimeChecked, WishDiagnosticFields(
                    mimeType = mime ?: "", accepted = matches))
                matches
            }
        } catch (cancelled: CancellationException) {
            diagnostics.record(WishDiagnosticEvent.AttemptCancelled, WishDiagnosticFields(
                outcome = WishDiagnosticOutcome.Cancellation))
            throw cancelled
        } catch (error: Exception) {
            diagnostics.record(WishDiagnosticEvent.MimeChecked, WishDiagnosticFields(
                accepted = false, error = error))
            false
        }
        if (!imageContent) {
            return WishImageUploadResult.InputRejected("Please choose an image file.")
        }
        diagnostics.record(WishDiagnosticEvent.StreamStarted)
        val validImage = try {
            val stream = resolver.openInputStream(uri)
            if (stream == null) {
                diagnostics.record(WishDiagnosticEvent.StreamUnavailable)
                false
            } else stream.use {
                val inspection = if (imageType == "image/jpeg") JpegInputPolicy.inspect(it) else inspectOriginalImage(it)
                diagnostics.record(WishDiagnosticEvent.JpegChecked, WishDiagnosticFields(
                    bytesRead = inspection.bytesRead, accepted = inspection.accepted,
                    jpegCheck = inspection.check,
                    outcome = if (inspection.accepted) WishDiagnosticOutcome.Success
                        else WishDiagnosticOutcome.InputRejected))
                inspection.accepted
            }
        } catch (cancelled: CancellationException) {
            diagnostics.record(WishDiagnosticEvent.AttemptCancelled, WishDiagnosticFields(
                outcome = WishDiagnosticOutcome.Cancellation))
            throw cancelled
        } catch (error: Exception) {
            diagnostics.record(WishDiagnosticEvent.StreamFailed, WishDiagnosticFields(error = error))
            false
        }
        if (!validImage) return WishImageUploadResult.InputRejected("Image is unreadable or exceeds the 5 MiB limit.")
        if (auth.currentUser?.uid != userId) {
            diagnostics.record(WishDiagnosticEvent.AuthPathChecked, WishDiagnosticFields(
                authPresent = auth.currentUser != null, uidMatches = false, pathMatches = pathMatches))
            return WishImageUploadResult.InputRejected("Authentication changed before upload.")
        }

        val ref = try {
            storage.reference.child(objectPath)
        } catch (cancelled: CancellationException) {
            diagnostics.record(WishDiagnosticEvent.AttemptCancelled, WishDiagnosticFields(
                outcome = WishDiagnosticOutcome.Cancellation))
            throw cancelled
        } catch (error: Exception) {
            diagnostics.record(WishDiagnosticEvent.StorageReferenceFailed, WishDiagnosticFields(error = error))
            throw error
        }
        diagnostics.record(WishDiagnosticEvent.StorageContext, WishDiagnosticFields(
            projectId = runCatching { storage.app.options.projectId }.getOrNull() ?: "",
            bucket = runCatching { ref.bucket }.getOrNull() ?: "",
            authPresent = runCatching { auth.currentUser != null }.getOrNull(),
            uidMatches = runCatching { auth.currentUser?.uid == userId }.getOrNull(),
            pathMatches = pathMatches, contentType = requireNotNull(imageType)))
        try {
            diagnostics.record(WishDiagnosticEvent.UploadStarted)
            ref.putFile(uri, StorageMetadata.Builder().setContentType(requireNotNull(imageType)).build()).await()
            diagnostics.record(WishDiagnosticEvent.UploadSucceeded)
        } catch (cancelled: CancellationException) {
            diagnostics.record(WishDiagnosticEvent.UploadCancelled, WishDiagnosticFields(
                outcome = WishDiagnosticOutcome.Cancellation))
            throw cancelled
        } catch (error: Exception) {
            diagnostics.record(WishDiagnosticEvent.UploadFailed, WishDiagnosticFields(error = error,
                outcome = WishDiagnosticOutcome.UploadFailure))
            return WishImageUploadResult.UploadFailed("Image upload failed; the object may exist.")
        }
        return try {
            diagnostics.record(WishDiagnosticEvent.DownloadStarted)
            val url = ref.downloadUrl.await().toString()
            diagnostics.record(WishDiagnosticEvent.DownloadSucceeded)
            WishImageUploadResult.Success(url)
        } catch (cancelled: CancellationException) {
            diagnostics.record(WishDiagnosticEvent.DownloadCancelled, WishDiagnosticFields(
                outcome = WishDiagnosticOutcome.Cancellation))
            throw cancelled
        } catch (error: Exception) {
            diagnostics.record(WishDiagnosticEvent.DownloadFailed, WishDiagnosticFields(error = error,
                outcome = WishDiagnosticOutcome.DownloadFailure))
            WishImageUploadResult.DownloadUrlFailed("Image uploaded, but its download URL is unavailable.")
        }
    }

    private fun inspectOriginalImage(stream: InputStream): JpegInputPolicy.Inspection {
        var size = 0
        val buffer = ByteArray(8192)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            size += count
            if (size >= JpegInputPolicy.MAX_BYTES_EXCLUSIVE)
                return JpegInputPolicy.Inspection(WishJpegCheck.TooLarge, JpegInputPolicy.MAX_BYTES_EXCLUSIVE)
        }
        return JpegInputPolicy.Inspection(if (size > 0) WishJpegCheck.Accepted else WishJpegCheck.TooShort, size)
    }

}

/** Bounded marker inspection; it does not transcode or fully decode the JPEG. */
internal object JpegInputPolicy {
    const val MAX_BYTES_EXCLUSIVE = 5 * 1024 * 1024

    fun acceptsMimeType(mime: String?): Boolean = mime.equals("image/jpeg", ignoreCase = true)

    data class Inspection(val check: WishJpegCheck, val bytesRead: Int) {
        val accepted: Boolean get() = check == WishJpegCheck.Accepted
    }

    fun accepts(input: InputStream): Boolean = inspect(input).accepted

    /** Read once, bounded below 5 MiB, then validate the codestream and any known trailer. */
    fun inspect(input: InputStream): Inspection {
        val buffer = ByteArray(8192)
        var bytes = ByteArray(buffer.size)
        var size = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            if (size + read >= MAX_BYTES_EXCLUSIVE)
                return Inspection(WishJpegCheck.TooLarge, MAX_BYTES_EXCLUSIVE)
            val needed = size + read
            if (needed > bytes.size)
                bytes = bytes.copyOf(minOf(MAX_BYTES_EXCLUSIVE - 1, maxOf(needed, bytes.size * 2)))
            System.arraycopy(buffer, 0, bytes, size, read)
            size = needed
        }
        val check = when {
            size < 5 -> WishJpegCheck.TooShort
            !hasValidCodestreamAndTrailer(bytes, size) -> WishJpegCheck.InvalidMarkers
            else -> WishJpegCheck.Accepted
        }
        return Inspection(check, size)
    }

    private fun unsigned(bytes: ByteArray, index: Int): Int = bytes[index].toInt() and 0xff

    private fun hasValidCodestreamAndTrailer(bytes: ByteArray, size: Int): Boolean {
        if (unsigned(bytes, 0) != 0xff || unsigned(bytes, 1) != 0xd8 || unsigned(bytes, 2) != 0xff)
            return false
        var position = 2
        var sawFrame = false
        var sawScan = false
        while (position < size) {
            if (unsigned(bytes, position) != 0xff) return false
            while (position < size && unsigned(bytes, position) == 0xff) position++
            if (position == size) return false
            val marker = unsigned(bytes, position++)
            when (marker) {
                0xd9 -> return sawFrame && sawScan && validTrailer(bytes, position, size)
                0x00, 0xd8 -> return false
                0x01 -> continue // TEM has no length.
                in 0xd0..0xd7 -> return false // Restart markers belong inside scans.
            }
            if (position + 2 > size) return false
            val segmentLength = (unsigned(bytes, position) shl 8) or unsigned(bytes, position + 1)
            if (segmentLength < 2 || position + segmentLength > size) return false
            if (marker in 0xc0..0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc) {
                if (segmentLength < 8) return false
                val components = unsigned(bytes, position + 7)
                if (components == 0 || segmentLength != 8 + 3 * components) return false
                if (unsigned(bytes, position + 5) == 0 && unsigned(bytes, position + 6) == 0)
                    return false
                sawFrame = true
            }
            if (marker == 0xda) {
                if (segmentLength < 8) return false
                val components = unsigned(bytes, position + 2)
                if (components == 0 || segmentLength != 6 + 2 * components) return false
            }
            position += segmentLength
            if (marker != 0xda) continue
            if (!sawFrame) return false
            sawScan = true
            var foundNextMarker = false
            var sawEntropyByte = false
            while (position < size) {
                if (unsigned(bytes, position) != 0xff) {
                    sawEntropyByte = true
                    position++
                    continue
                }
                val markerStart = position
                while (position < size && unsigned(bytes, position) == 0xff) position++
                if (position == size) return false
                val escaped = unsigned(bytes, position)
                if (escaped == 0x00 || escaped in 0xd0..0xd7) {
                    if (escaped == 0x00) sawEntropyByte = true
                    position++ // Stuffed FF or a restart marker inside entropy data.
                    continue
                }
                if (!sawEntropyByte) return false
                position = markerStart
                foundNextMarker = true
                break
            }
            if (!foundNextMarker) return false
        }
        return false
    }

    /** Accept only a self-contained SEFH directory and SEFT footer after EOI. */
    private fun validTrailer(bytes: ByteArray, start: Int, size: Int): Boolean {
        if (start == size) return true
        if (size - start < 32 || !matches(bytes, size - 4, "SEFT")) return false
        val directoryLength = littleEndian32(bytes, size - 8)
        if (directoryLength < 24 || directoryLength > size - start - 8) return false
        val directoryStart = size - 8 - directoryLength.toInt()
        if (!matches(bytes, directoryStart, "SEFH")) return false
        val count = littleEndian32(bytes, directoryStart + 8)
        if (count < 1 || 12L + 12L * count != directoryLength) return false
        val ranges = ArrayList<Pair<Int, Int>>(count.toInt())
        repeat(count.toInt()) { index ->
            val entry = directoryStart + 12 + 12 * index
            if (unsigned(bytes, entry) != 0 || unsigned(bytes, entry + 1) != 0) return false
            val offset = littleEndian32(bytes, entry + 4)
            val blockLength = littleEndian32(bytes, entry + 8)
            if (blockLength < 9 || offset < blockLength || offset > directoryStart - start)
                return false
            val blockStart = directoryStart - offset.toInt()
            val blockEnd = blockStart + blockLength.toInt()
            if (blockEnd > directoryStart) return false
            for (byteIndex in 0..3)
                if (bytes[blockStart + byteIndex] != bytes[entry + byteIndex]) return false
            val nameLength = littleEndian32(bytes, blockStart + 4)
            if (nameLength < 1 || nameLength > blockLength - 8) return false
            for (byteIndex in blockStart + 8 until blockStart + 8 + nameLength.toInt())
                if (unsigned(bytes, byteIndex) !in 0x20..0x7e) return false
            ranges += blockStart to blockEnd
        }
        var cursor = start
        for ((blockStart, blockEnd) in ranges.sortedBy { it.first }) {
            if (blockStart != cursor) return false // No gaps, overlap, or unlisted bytes.
            cursor = blockEnd
        }
        return cursor == directoryStart
    }

    private fun littleEndian32(bytes: ByteArray, index: Int): Long =
        unsigned(bytes, index).toLong() or
            (unsigned(bytes, index + 1).toLong() shl 8) or
            (unsigned(bytes, index + 2).toLong() shl 16) or
            (unsigned(bytes, index + 3).toLong() shl 24)

    private fun matches(bytes: ByteArray, start: Int, text: String): Boolean =
        text.indices.all { bytes[start + it].toInt() == text[it].code }
}
