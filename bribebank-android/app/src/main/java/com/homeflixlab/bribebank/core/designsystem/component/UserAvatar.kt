package com.homeflixlab.bribebank.core.designsystem.component

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homeflixlab.bribebank.core.designsystem.theme.TailwindPalette

/**
 * Round avatar: the user's photo (base64 data URL from the API) when set, otherwise their
 * initial on their avatar colour (a Tailwind class such as `bg-pink-400`).
 */
@Composable
fun UserAvatar(
    name: String,
    avatarColor: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val bitmap = remember(avatarUrl) { avatarUrl?.let(::decodeDataUrl) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape),
        )
    } else {
        val background = TailwindPalette.fromClass(avatarColor) ?: MaterialTheme.colorScheme.primary
        Box(modifier.size(size).background(background, CircleShape), contentAlignment = Alignment.Center) {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "?",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}

/** Decodes `data:image/...;base64,...`; returns null for anything else or on failure. */
internal fun decodeDataUrl(dataUrl: String): ImageBitmap? = runCatching {
    if (!dataUrl.startsWith("data:image/")) return null
    val bytes = java.util.Base64.getMimeDecoder().decode(dataUrl.substringAfter("base64,"))
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()
