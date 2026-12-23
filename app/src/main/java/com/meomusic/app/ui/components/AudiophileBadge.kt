package com.meomusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meomusic.app.ui.theme.XperiaGoldHiRes
import com.meomusic.app.ui.theme.XperiaPurpleLight

@Composable
fun AudiophileBadge(
    text: String,
    modifier: Modifier = Modifier,
    isHiRes: Boolean = true
) {
    val borderColor = if (isHiRes) Color(0x33DFB15B) else Color(0x26B89CFF)
    val bgColor = if (isHiRes) Color(0x1ADFB15B) else Color(0x1AB89CFF)
    val textColor = if (isHiRes) XperiaGoldHiRes else XperiaPurpleLight

    Row(
        modifier = modifier
            .background(bgColor, RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
    }
}
