package com.example.buyorbye.data.feed.write

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JpegInputPolicyTest {
    private fun jpeg(name: String): ByteArray =
        requireNotNull(javaClass.getResourceAsStream("/jpegs/$name")).use { it.readBytes() }

    private fun inspect(bytes: ByteArray) = JpegInputPolicy.inspect(ByteArrayInputStream(bytes))

    private fun le32(value: Int) = byteArrayOf(
        value.toByte(), (value ushr 8).toByte(), (value ushr 16).toByte(), (value ushr 24).toByte())

    /** One SEFH entry covers the complete payload before the length/SEFT footer. */
    private fun seftTrailer(payload: ByteArray): ByteArray {
        val type = byteArrayOf(0, 0, 0x51, 0x0c)
        val name = "QA_Field_1".toByteArray(Charsets.US_ASCII)
        val block = type + le32(name.size) + name + payload
        val directory = "SEFH".toByteArray(Charsets.US_ASCII) + le32(107) + le32(1) +
            type + le32(block.size) + le32(block.size)
        return block + directory + le32(directory.size) + "SEFT".toByteArray(Charsets.US_ASCII)
    }

    private fun assertDecodable(bytes: ByteArray) {
        val decoded = ImageIO.read(ByteArrayInputStream(bytes))
        assertNotNull(decoded)
        assertEquals(2, decoded.width)
        assertEquals(2, decoded.height)
    }

    @Test fun acceptsJpegMarkersUnderStorageLimit() {
        for (name in listOf("synthetic-baseline.jpg", "synthetic-progressive.jpg")) {
            val original = jpeg(name)
            assertDecodable(original)
            assertTrue(JpegInputPolicy.accepts(ByteArrayInputStream(original)))
            val inspection = inspect(original)
            assertEquals(WishJpegCheck.Accepted, inspection.check)
            assertEquals(original.size, inspection.bytesRead)
        }
    }

    @Test fun acceptsDecodableJpegWithStructuredTrailingData() {
        val original = jpeg("synthetic-baseline.jpg")
        assertEquals(70, seftTrailer(ByteArray(20)).size)
        for (payloadSize in listOf(20, 33)) {
            val withTrailer = original + seftTrailer(ByteArray(payloadSize) { (it % 251).toByte() })
            assertDecodable(withTrailer)
            assertEquals(WishJpegCheck.Accepted, inspect(withTrailer).check)
            assertEquals(withTrailer.size, inspect(withTrailer).bytesRead)
        }
        val progressive = jpeg("synthetic-progressive.jpg") + seftTrailer(ByteArray(17))
        assertDecodable(progressive)
        assertEquals(WishJpegCheck.Accepted, inspect(progressive).check)
    }

    @Test fun suppliedOriginalIsAcceptedByProductionPolicyWhenConfigured() {
        val generated = jpeg("synthetic-baseline.jpg") + seftTrailer(ByteArray(20))
        assertEquals(WishJpegCheck.Accepted, inspect(generated).check)
        System.getenv("BUYORBYE_QA_ORIGINAL_JPEG")?.let { path ->
            File(path).inputStream().use { stream ->
                val inspected = JpegInputPolicy.inspect(stream)
                assertEquals(WishJpegCheck.Accepted, inspected.check)
                assertEquals(451_518, inspected.bytesRead)
                println("QA original JPEG validated by production policy: bytesRead=${inspected.bytesRead}")
            }
        }
    }

    @Test fun rejectsOtherFormatAndTruncatedJpeg() {
        val original = jpeg("synthetic-baseline.jpg")
        assertEquals(WishJpegCheck.InvalidMarkers, inspect("not a jpeg".toByteArray()).check)
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(original.dropLast(2).toByteArray()).check)
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(original.copyOf(original.size / 2)).check)
        assertEquals(WishJpegCheck.TooShort, inspect(byteArrayOf(0xff.toByte(), 0xd8.toByte())).check)
        assertEquals(WishJpegCheck.TooShort, inspect(byteArrayOf()).check)
    }

    @Test fun rejectsBadStartAndMarkerStructureEvenWhenEoiBytesExistLater() {
        val original = jpeg("synthetic-baseline.jpg")
        val badStart = original.clone().apply { this[1] = 0 }
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(badStart).check)
        val invalidSegment = original.clone().apply {
            this[4] = 0x7f
            this[5] = 0x7f
        }
        assertTrue(invalidSegment.asList().windowed(2).any {
            it[0] == 0xff.toByte() && it[1] == 0xd9.toByte() })
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(invalidSegment).check)
        val fakeMinimal = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(),
            0x00, 0xff.toByte(), 0xd9.toByte())
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(fakeMinimal).check)
        val malformedScan = byteArrayOf(
            0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xc0.toByte(),
            0, 11, 8, 0, 1, 0, 1, 1, 1, 0x11, 0,
            0xff.toByte(), 0xda.toByte(), 0, 2, 0xff.toByte(), 0xd9.toByte())
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(malformedScan).check)
    }

    @Test fun rejectsArbitraryOrMalformedTrailingData() {
        val original = jpeg("synthetic-baseline.jpg")
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(original + byteArrayOf(1, 2, 3)).check)
        val valid = original + seftTrailer(ByteArray(20))
        val forgedLength = valid.clone().apply { this[size - 8] = 0x7f }
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(forgedLength).check)
        val forgedOffset = valid.clone().apply { this[size - 16] = 0x7f }
        assertEquals(WishJpegCheck.InvalidMarkers, inspect(forgedOffset).check)
    }

    @Test fun rejectsNonJpegMimeWithoutChangingTheExistingCaseInsensitiveContract() {
        assertTrue(JpegInputPolicy.acceptsMimeType("image/jpeg"))
        assertTrue(JpegInputPolicy.acceptsMimeType("IMAGE/JPEG"))
        assertFalse(JpegInputPolicy.acceptsMimeType("image/png"))
        assertFalse(JpegInputPolicy.acceptsMimeType(null))
    }

    @Test fun acceptsShortReadChunksFromOneStream() {
        val original = jpeg("synthetic-progressive.jpg") + seftTrailer(ByteArray(33))
        val delegate = ByteArrayInputStream(original)
        val chunked = object : InputStream() {
            override fun read(): Int = delegate.read()
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
                delegate.read(bytes, offset, minOf(length, 7))
        }
        val inspection = JpegInputPolicy.inspect(chunked)
        assertEquals(WishJpegCheck.Accepted, inspection.check)
        assertEquals(original.size, inspection.bytesRead)
    }

    @Test fun enforcesExclusiveFiveMibLimit() {
        val original = jpeg("synthetic-baseline.jpg")
        val trailerOverhead = seftTrailer(byteArrayOf()).size
        val payloadSize = JpegInputPolicy.MAX_BYTES_EXCLUSIVE - 1 - original.size - trailerOverhead
        val almost = original + seftTrailer(ByteArray(payloadSize))
        assertEquals(JpegInputPolicy.MAX_BYTES_EXCLUSIVE - 1, almost.size)
        assertEquals(WishJpegCheck.Accepted, inspect(almost).check)
        val rejected = inspect(almost + 0.toByte())
        assertEquals(WishJpegCheck.TooLarge, rejected.check)
        assertEquals(JpegInputPolicy.MAX_BYTES_EXCLUSIVE, rejected.bytesRead)
    }
}
