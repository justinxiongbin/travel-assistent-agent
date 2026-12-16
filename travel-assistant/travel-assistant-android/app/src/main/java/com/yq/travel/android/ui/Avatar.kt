package com.yq.travel.android.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.yq.travel.android.R
import java.util.Base64

private const val MAX_AVATAR_BYTES = 2 * 1024 * 1024

/** 仅兼容旧账号的缩略图。没有头像或图片损坏时显示默认图标。 */
internal fun decodeAvatar(encoded: String?): ImageBitmap? {
    if (encoded.isNullOrBlank() || encoded.length > (MAX_AVATAR_BYTES + 2) / 3 * 4) return null
    return try {
        val bytes = Base64.getDecoder().decode(encoded)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth !in 1..65536 || options.outHeight !in 1..65536) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        val edge = maxOf(options.outWidth, options.outHeight)
        while (edge / options.inSampleSize > 384) options.inSampleSize *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    } catch (_: RuntimeException) {
        null
    }
}

@Composable
internal fun AccountAvatar(image: ImageBitmap?, description: String) {
    Box(Modifier.size(54.dp).clip(CircleShape).background(Mist), contentAlignment = Alignment.Center) {
        if (image == null) Glyph(R.drawable.ta_user_round, 28, Pine, description)
        else Image(image, description, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}
