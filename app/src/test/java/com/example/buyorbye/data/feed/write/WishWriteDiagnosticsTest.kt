package com.example.buyorbye.data.feed.write

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WishWriteDiagnosticsTest {
    @Test fun disabledLoggerEmitsNothing() {
        val lines = mutableListOf<String>()
        val diagnostics = WishWriteDiagnostics(false, lines::add)
        diagnostics.begin(1)
        diagnostics.record(WishDiagnosticEvent.UploadStarted)
        assertTrue(lines.isEmpty())
        // A non-debuggable app must never invoke android.util.Log in a local JVM test.
        val productionGate = WishWriteDiagnostics.forDebuggableApp(false)
        productionGate.begin(1)
        productionGate.record(WishDiagnosticEvent.UploadStarted)
    }

    @Test fun enabledLoggerUsesEphemeralSequenceAndOmitsSensitiveInput() {
        val lines = mutableListOf<String>()
        val diagnostics = WishWriteDiagnostics(true, lines::add)
        diagnostics.begin(1)
        diagnostics.record(WishDiagnosticEvent.UriChecked, WishDiagnosticFields(
            uriScheme = "content://private/path?token=hidden",
            mimeType = "image/jpeg?token=hidden",
            projectId = "project/token-secret",
            bucket = "bucket?token=hidden",
            error = IllegalArgumentException("content://private/path?token=hidden")))
        diagnostics.begin(2)
        assertEquals(3, lines.size)
        assertTrue(lines[0].contains("attempt=1 event=AttemptStarted imageCount=1"))
        assertTrue(lines[1].contains("uriScheme=other mimeType=other_image"))
        assertTrue(lines[2].contains("attempt=2 event=AttemptStarted imageCount=2"))
        val combined = lines.joinToString("\n")
        assertFalse(combined.contains("token=hidden"))
        assertFalse(combined.contains("private/path"))
        assertFalse(combined.contains("project/token-secret"))
        assertFalse(combined.contains("bucket?"))
    }

    @Test fun ordinaryExceptionDoesNotInventStorageCodesOrLeakCauseMessages() {
        val lines = mutableListOf<String>()
        val diagnostics = WishWriteDiagnostics(true, lines::add)
        val error = IllegalStateException("https://secret.example/?token=hidden",
            IllegalArgumentException("content://private/path"))
        diagnostics.begin(1)
        diagnostics.record(WishDiagnosticEvent.UploadFailed, WishDiagnosticFields(error = error))
        val line = lines.last()
        assertTrue(line.contains("errorClass=IllegalStateException"))
        assertTrue(line.contains("causeClasses=IllegalArgumentException"))
        assertFalse(line.contains("storageCode="))
        assertFalse(line.contains("httpCode="))
        assertFalse(line.contains("https://"))
        assertFalse(line.contains("token=hidden"))
        assertFalse(line.contains("content://"))
    }
}
