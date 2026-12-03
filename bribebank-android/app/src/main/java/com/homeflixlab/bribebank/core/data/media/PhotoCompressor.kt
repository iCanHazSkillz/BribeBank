package com.homeflixlab.bribebank.core.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.homeflixlab.bribebank.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shrinks a camera or gallery photo before upload: a 12 MP phone photo becomes a ~300 KB JPEG
 * at most [MAX_EDGE] px on its longest side. ImageDecoder applies the EXIF rotation; the server
 * re-encodes again and strips all metadata.
 */
@Singleton
class PhotoCompressor @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun compress(uri: Uri): ByteArray = withContext(io) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (w, h) = targetSize(info.size.width, info.size.height, MAX_EDGE)
            decoder.setTargetSize(w, h)
            // Software bitmap so it can be compressed; hardware bitmaps can't be read back.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    /** Deletes a camera capture we created (gallery picks belong to the user and are left alone). */
    suspend fun discardCapture(uri: Uri) = withContext(io) {
        if (uri.authority == "${context.packageName}.photos") {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }

    companion object {
        const val MAX_EDGE = 1600
        const val QUALITY = 85

        /** Scales (w, h) down so the longest edge is at most [maxEdge]; never scales up. */
        fun targetSize(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
            val longest = max(width, height)
            if (longest <= maxEdge || longest <= 0) return width to height
            val scale = maxEdge.toFloat() / longest
            return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
        }
    }
}
