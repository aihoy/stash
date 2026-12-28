package com.stash.app.data.fetch

import android.graphics.BitmapFactory
import android.media.ExifInterface

object ImageInfo {
    /** Width / height of the image as displayed (EXIF rotation applied). Returns 0 when unknown. */
    fun aspectRatio(path: String?): Float {
        if (path.isNullOrBlank()) return 0f
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            var width = options.outWidth
            var height = options.outHeight
            if (width <= 0 || height <= 0) return 0f
            val orientation = try {
                ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (e: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90,
                ExifInterface.ORIENTATION_ROTATE_270,
                ExifInterface.ORIENTATION_TRANSPOSE,
                ExifInterface.ORIENTATION_TRANSVERSE,
                -> {
                    val temp = width
                    width = height
                    height = temp
                }
            }
            val ratio = width.toFloat() / height.toFloat()
            if (ratio.isFinite() && ratio > 0f) ratio else 0f
        } catch (e: Exception) {
            0f
        }
    }
}
