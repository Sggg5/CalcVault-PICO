package com.pico.calcvault.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

@Composable
fun rememberAppIconBitmap(drawable: Drawable?, sizePx: Int = 112): ImageBitmap? {
    return remember(drawable, sizePx) {
        drawable?.toBitmapOrNull(sizePx)?.asImageBitmap()
    }
}

private fun Drawable.toBitmapOrNull(sizePx: Int): Bitmap? {
    return runCatching {
        val w = if (intrinsicWidth > 0) sizePx else sizePx
        val h = if (intrinsicHeight > 0) sizePx else sizePx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bitmap
    }.getOrNull()
}
