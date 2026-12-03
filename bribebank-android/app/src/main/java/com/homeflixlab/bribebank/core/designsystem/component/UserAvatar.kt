package com.homeflixlab.bribebank.core.designsystem.component

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.DisplayFontFamily
import com.homeflixlab.bribebank.core.network.MediaUrls
import coil3.compose.AsyncImage

/**
 * Round avatar: the user's photo (a `/media/` path from the API) when set, otherwise their
 * initial on [accent]. [ring] draws the v2 "gap + colored ring" around it.
 */
@Composable
fun UserAvatar(
    name: String,
    avatarUrl: String?,
    accent: Accent,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    ring: Color? = null,
) {
    // Data URLs only appear in an offline snapshot saved by an older version.
    val bitmap = remember(avatarUrl) { avatarUrl?.let(::decodeDataUrl) }
    val model = remember(avatarUrl) { MediaUrls.model(avatarUrl, thumb = true) }
    val ringModifier = if (ring != null) {
        Modifier
            .border(2.dp, ring, CircleShape)
            .padding(4.dp)
    } else {
        Modifier
    }
    Box(modifier.then(ringModifier), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        } else {
            // The initial shows until the photo loads, and stays if it can't.
            Box(Modifier.size(size).background(accent.container, CircleShape), contentAlignment = Alignment.Center) {
                Text(
                    text = name.trim().firstOrNull()?.uppercase() ?: "?",
                    color = accent.content,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.44f).sp,
                )
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(size).clip(CircleShape),
                    )
                }
            }
        }
    }
}

/** Default avatar accent when the caller doesn't know the family (e.g. Settings). */
@Composable
fun defaultAvatarAccent(isParent: Boolean): Accent =
    if (isParent) BribeBankTheme.colors.action else BribeBankTheme.colors.win

/** Decodes `data:image/...;base64,...`; returns null for anything else or on failure. */
internal fun decodeDataUrl(dataUrl: String): ImageBitmap? = runCatching {
    if (!dataUrl.startsWith("data:image/")) return null
    val bytes = java.util.Base64.getMimeDecoder().decode(dataUrl.substringAfter("base64,"))
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()

/** Avatar with the colored ring, as a 48 dp round button (opens Me / profile). */
@Composable
fun AvatarButton(
    name: String,
    avatarUrl: String?,
    accent: Accent,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        color = Color.Transparent,
    ) {
        UserAvatar(name, avatarUrl, accent, size = 34.dp, ring = accent.container, modifier = Modifier.padding(2.dp))
    }
}
