package com.example.buyorbye.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.buyorbye.R

val NotoSansKr = FontFamily(
    variableFont(R.font.noto_sans_kr_variable, FontWeight.Normal),
    variableFont(R.font.noto_sans_kr_variable, FontWeight.Medium),
    variableFont(R.font.noto_sans_kr_variable, FontWeight.SemiBold),
    variableFont(R.font.noto_sans_kr_variable, FontWeight.Bold),
)

val Inter = FontFamily(
    variableFont(R.font.inter_variable, FontWeight.Normal),
    variableFont(R.font.inter_variable, FontWeight.Medium),
    variableFont(R.font.inter_variable, FontWeight.SemiBold),
    variableFont(R.font.inter_variable, FontWeight.Bold),
)

@OptIn(ExperimentalTextApi::class)
private fun variableFont(resourceId: Int, weight: FontWeight) = Font(
    resId = resourceId,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
    ),
)

val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = NotoSansKr,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
)
