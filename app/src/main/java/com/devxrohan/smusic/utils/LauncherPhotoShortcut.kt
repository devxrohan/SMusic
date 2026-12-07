package com.devxrohan.smusic.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.devxrohan.smusic.MainActivity
import com.devxrohan.smusic.R

internal object LauncherPhotoShortcut {
    private const val photoSize = 192
    private const val decodeLimit = 1024

    fun isSupported(context: Context) =
        Build.VERSION.SDK_INT >= 26 && ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun request(context: Context, photo: Bitmap): Boolean {
        val shortcut = ShortcutInfoCompat.Builder(context, "smusic-photo")
            .setShortLabel(context.getString(R.string.app_name))
            .setIcon(IconCompat.createWithBitmap(photo))
            .setIntent(Intent(Intent.ACTION_VIEW, null, context, MainActivity::class.java))
            .build()
        val existing = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
        return if (existing.any { it.id == shortcut.id }) {
            ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut))
        } else {
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }
    }

    fun readPhoto(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val source = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val largest = maxOf(info.size.width, info.size.height)
                if (largest > decodeLimit) {
                    decoder.setTargetSampleSize((largest + decodeLimit - 1) / decodeLimit)
                }
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            val largest = maxOf(options.outWidth, options.outHeight)
            if (largest <= 0) return null
            if (largest > decodeLimit) {
                options.inSampleSize = Integer.highestOneBit((largest - 1) / decodeLimit) * 2
            }
            options.inJustDecodeBounds = false
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        }
        try {
            val side = minOf(source.width, source.height)
            val left = (source.width - side) / 2
            val top = (source.height - side) / 2
            return Bitmap.createBitmap(photoSize, photoSize, Bitmap.Config.ARGB_8888).also { icon ->
                val crop = Rect(left, top, left + side, top + side)
                Canvas(icon).drawBitmap(source, crop, Rect(0, 0, photoSize, photoSize), Paint(Paint.FILTER_BITMAP_FLAG))
            }
        } finally {
            source.recycle()
        }
    }
}
