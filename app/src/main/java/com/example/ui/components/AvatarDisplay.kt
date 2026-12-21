package com.example.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.R

private object AvatarBitmapCache {
    private const val ROWS = 4
    private const val COLS = 5
    private const val TOTAL_AVATARS = ROWS * COLS

    @Volatile
    private var cachedSlices: Array<ImageBitmap>? = null

    fun getAvatarSlice(resources: Resources, avatarId: Int): ImageBitmap {
        val safeId = avatarId.coerceIn(0, TOTAL_AVATARS - 1)
        cachedSlices?.let { return it[safeId] }

        synchronized(this) {
            cachedSlices?.let { return it[safeId] }

            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val gridBitmap = BitmapFactory.decodeResource(resources, R.drawable.avatar_grid, options)
            val cellWidth = (gridBitmap.width / COLS).coerceAtLeast(1)
            val cellHeight = (gridBitmap.height / ROWS).coerceAtLeast(1)

            val slices = Array(TOTAL_AVATARS) { index ->
                val row = index / COLS
                val col = index % COLS
                val x = (col * cellWidth).coerceAtMost(gridBitmap.width - cellWidth)
                val y = (row * cellHeight).coerceAtMost(gridBitmap.height - cellHeight)
                // Crop and scale each cell to a clean 160x160 hardware-friendly bitmap
                val cropped = Bitmap.createBitmap(gridBitmap, x, y, cellWidth, cellHeight)
                val scaled = if (cellWidth != 160 || cellHeight != 160) {
                    Bitmap.createScaledBitmap(cropped, 160, 160, true).also {
                        if (it !== cropped) cropped.recycle()
                    }
                } else {
                    cropped
                }
                scaled.asImageBitmap()
            }
            gridBitmap.recycle()
            cachedSlices = slices
            return slices[safeId]
        }
    }
}

@Composable
fun AvatarDisplay(avatarId: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imageBitmap = remember(avatarId) {
        AvatarBitmapCache.getAvatarSlice(context.resources, avatarId)
    }

    Image(
        bitmap = imageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}
