package com.example.buyorbye.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.buyorbye.ui.theme.Inter

private val Primary = Color(0xFF111827)
private val Secondary = Color(0xFF6B7280)
private val Border = Color(0xFFD1D5DB)

@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    cancelLabel: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    dialogTag: String,
    cancelTag: String,
    confirmTag: String,
    confirmEnabled: Boolean = true,
    additionalContent: (@Composable () -> Unit)? = null,
    cancelEnabled: Boolean = true,
) {
    Dialog(onDismissRequest = onCancel) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag(dialogTag),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(title, color = Primary, style = TextStyle(
                    fontFamily = Inter, fontWeight = FontWeight.Bold,
                    fontSize = 18.sp, lineHeight = 23.sp,
                ))
                Text(message, color = Secondary, style = TextStyle(
                    fontFamily = Inter, fontWeight = FontWeight.Normal,
                    fontSize = 14.sp, lineHeight = 20.sp,
                ))
                additionalContent?.invoke()
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onCancel,
                        enabled = cancelEnabled,
                        modifier = Modifier.weight(1f).height(48.dp).testTag(cancelTag),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Border),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF374151),
                        ),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 0.dp,
                            pressedElevation = 0.dp,
                        ),
                    ) {
                        Text(cancelLabel, style = TextStyle(
                            fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 14.sp,
                        ))
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        modifier = Modifier.weight(1f).height(48.dp).testTag(confirmTag),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary,
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(confirmLabel, style = TextStyle(
                            fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        ))
                    }
                }
            }
        }
    }
}
