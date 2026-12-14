package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/**
 * A picture shown whole, never cropped, whatever the box's shape: the image fits inside the
 * box and a blurred, zoomed copy of it fills the space around it. Used for store pictures,
 * which parents upload in any shape (a square product shot, a wide banner) and which appear
 * in boxes whose shape changes with the screen width.
 *
 * Size the box with [modifier] (e.g. `aspectRatio`, `height`); [model] is a Coil model, as
 * returned by `MediaUrls.model`.
 */
@Composable
fun WholePicture(
    model: Any,
    shape: Shape,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(modifier.clip(shape)) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.55f,
            modifier = Modifier.fillMaxSize().blur(24.dp),
        )
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
