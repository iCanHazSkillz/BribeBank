package com.homeflixlab.bribebank.feature.teen

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

/** A photo the kid just took or picked for [taskId], waiting for "send it". */
data class PhotoPreview(val taskId: String, val uri: Uri, val fromCamera: Boolean) {
    companion object {
        val Saver: Saver<PhotoPreview?, Any> = Saver(
            save = { p -> p?.let { listOf(it.taskId, it.uri.toString(), it.fromCamera) } ?: emptyList<Any>() },
            restore = { v ->
                (v as List<*>).takeIf { it.size == 3 }?.let {
                    PhotoPreview(it[0] as String, Uri.parse(it[1] as String), it[2] as Boolean)
                }
            },
        )
    }
}

/**
 * Full screen: the photo as it will be sent, with "Send it" and "Retake" (or "Pick another" for
 * a gallery photo). Nothing is uploaded until "Send it"; closing drops the photo.
 */
@Composable
fun PhotoConfirm(
    photo: Uri,
    title: String,
    fromCamera: Boolean,
    onSend: () -> Unit,
    onRetake: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = BribeBankTheme.colors
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TileIconButton(Icons.Rounded.Close, "Don't send", onClick = onCancel)
                Column(Modifier.weight(1f)) {
                    Text("send this photo?", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.semantics { heading() })
                    Text("for $title", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = photo,
                    contentDescription = "Your photo for $title",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)),
                )
            }
            BrandButton("Send it", onSend, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.Send, accent = colors.win)
            BrandButton(
                if (fromCamera) "Retake" else "Pick another",
                onRetake,
                Modifier.fillMaxWidth(),
                style = BrandButtonStyle.Secondary,
                icon = if (fromCamera) Icons.Rounded.PhotoCamera else Icons.Rounded.PhotoLibrary,
            )
        }
    }
}
