package com.example.buyorbye.ui.components

import androidx.compose.runtime.Composable

// Existing report API accepts any nonblank reason; no allegation is inferred.
internal const val USER_REPORT_REASON = "Reported by user"

@Composable
internal fun ReportConfirmation(onCancel: () -> Unit, onConfirm: () -> Unit, mock: Boolean = false) {
    ConfirmationDialog(title = "Report this wish?",
        message = "This author’s wishes will be hidden from your lists. Reports cannot be undone." +
            if (mock) " Nothing is sent to a server." else "",
        cancelLabel = "Cancel", confirmLabel = "Report", onCancel = onCancel, onConfirm = onConfirm,
        dialogTag = "report_dialog", cancelTag = "report_cancel", confirmTag = "report_confirm")
}
