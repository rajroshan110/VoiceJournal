package dev.voicejournal.ui.notedetail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.InputStream

internal interface ImageDecoder {
    fun openStream(context: Context, uriString: String): InputStream?
    fun decodeBounds(stream: InputStream): Pair<Int, Int>
    fun decodeSampled(stream: InputStream, inSampleSize: Int): Bitmap?
}

internal object AndroidImageDecoder : ImageDecoder {
    override fun openStream(context: Context, uriString: String): InputStream? {
        return if (uriString.startsWith("/")) {
            val file = File(uriString)
            if (file.exists() && file.length() > 0L) file.inputStream() else null
        } else {
            context.contentResolver.openInputStream(Uri.parse(uriString))
        }
    }

    override fun decodeBounds(stream: InputStream): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(stream, null, options)
        return options.outWidth to options.outHeight
    }

    override fun decodeSampled(stream: InputStream, inSampleSize: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        return BitmapFactory.decodeStream(stream, null, options)
    }
}
