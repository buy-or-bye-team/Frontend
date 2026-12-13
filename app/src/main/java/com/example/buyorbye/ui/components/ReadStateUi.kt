package com.example.buyorbye.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.ui.theme.Inter

internal val EmptyMessageStyle = TextStyle(fontFamily = Inter, fontSize = 14.sp,
    fontWeight = FontWeight.Normal, lineHeight = 20.sp)

@Composable
internal fun RecoveryButton(label: String, onClick: () -> Unit, enabled: Boolean = true,
    modifier: Modifier = Modifier) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 32.dp),
        shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6), contentColor = Color(0xFF374151))) {
        Text(label, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium,
            fontSize = 12.sp, lineHeight = 16.sp))
    }
}

@Composable
internal fun ReadStateFrame(title: String, message: String, loading: Boolean = false,
    onBack: (() -> Unit)? = null, onRetry: (() -> Unit)? = null, retryLabel: String = "Retry",
    modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" },
                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF1F2937))) {
                Text("←", fontFamily = Inter, fontSize = 22.sp)
            } else Spacer(Modifier.width(16.dp))
            Text(title, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                color = Color(0xFF111827))
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (loading) CircularProgressIndicator(color = Color(0xFF111827),
                modifier = Modifier.size(24.dp).testTag("read_loading"))
            Text(message, color = Color(0xFF6B7280), style = EmptyMessageStyle,
                modifier = Modifier.testTag("read_state_message"))
            if (!loading && onRetry != null) RecoveryButton(retryLabel, onRetry,
                modifier = Modifier.testTag("read_retry"))
        }
    }
}
