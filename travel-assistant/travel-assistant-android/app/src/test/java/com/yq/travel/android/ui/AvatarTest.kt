package com.yq.travel.android.ui

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AvatarTest {
    @Test fun existingProfileThumbnailIsStillReadable() {
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val buffer = ByteArrayOutputStream()
        assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 90, buffer))
        val profile = checkNotNull(decodeAvatar(Base64.getEncoder().encodeToString(buffer.toByteArray())))
        assertEquals(128, profile.width)
        assertEquals(128, profile.height)
    }

    @Test fun missingOrInvalidProfileAvatarFallsBackToDefault() {
        assertNull(decodeAvatar(Base64.getEncoder().encodeToString("invalid image".toByteArray())))
        assertNull(decodeAvatar("not-base64!"))
        assertNull(decodeAvatar(null))
    }
}
