package com.homeflixlab.bribebank.feature.teen

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

/** Camera-first photo proof: the system camera (no CAMERA permission) or the photo picker. */
class PhotoCapture internal constructor(
    val takePhoto: () -> Unit,
    val chooseFromGallery: () -> Unit,
)

/**
 * [onPicked] gets a readable image Uri, and whether it came from the camera. Camera shots go to
 * `cache/photos/` through our FileProvider; [PhotoCompressor.discardCapture] removes them once
 * uploaded or dropped.
 */
@Composable
fun rememberPhotoCapture(onPicked: (Uri, Boolean) -> Unit): PhotoCapture {
    val context = LocalContext.current
    // Survives the camera app taking over (and our process possibly being recreated).
    var pending by rememberSaveable { mutableStateOf<String?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pending?.let(Uri::parse)
        pending = null
        if (saved && uri != null) onPicked(uri, true)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(uri, false)
    }
    return remember(camera, gallery) {
        PhotoCapture(
            takePhoto = {
                val uri = newCaptureUri(context)
                pending = uri.toString()
                camera.launch(uri)
            },
            chooseFromGallery = {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    }
}

private fun newCaptureUri(context: Context): Uri {
    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
    val file = File(dir, "proof-${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
}
