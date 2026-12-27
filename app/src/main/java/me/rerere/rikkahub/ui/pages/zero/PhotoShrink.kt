package me.rerere.rikkahub.ui.pages.zero

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.net.toFile
import java.io.File

private const val LONG_EDGE = 1280
private const val SMALL_ENOUGH = 400_000L

/** Makes an imported photo quick to upload. Keeps the original when it is small, animated or unreadable. */
internal fun shrinkPhoto(uri: Uri) {
    if (uri.scheme != "file") return
    val file = uri.toFile()
    if (file.length() <= SMALL_ENOUGH) return
    runCatching {
        var animated = false
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            animated = info.isAnimated
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = LONG_EDGE.toFloat() / maxOf(info.size.width, info.size.height)
            if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
        if (animated) return
        val smaller = File(file.parentFile, file.name + ".tmp")
        smaller.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        bitmap.recycle()
        if (smaller.length() >= file.length() || !smaller.renameTo(file)) smaller.delete()
    }
}
