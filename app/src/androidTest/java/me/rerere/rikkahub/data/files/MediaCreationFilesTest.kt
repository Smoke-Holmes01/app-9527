package me.rerere.rikkahub.data.files

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaCreationFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun compatibleReferenceReusesTheOriginalFile() {
        val source = folder.newFile("reference.png")
        source.writeBytes(transparentPng())
        val pendingDirectory = folder.root.resolve("prepared")

        val result = MediaCreationFiles.prepareReferenceImage(context, source) { pendingDirectory }

        assertEquals(source, result)
        assertFalse(pendingDirectory.exists())
    }

    @Test
    fun mislabeledImageIsNormalizedWithoutRewritingTheOriginal() {
        val original = transparentPng()
        val source = folder.newFile("reference.jpg")
        source.writeBytes(original)
        val pendingDirectory = folder.root.resolve("prepared")

        val result = checkNotNull(MediaCreationFiles.prepareReferenceImage(context, source) { pendingDirectory })

        assertEquals("png", result.extension)
        assertEquals("image/png", MediaCreationFiles.imageInfo(result)?.mimeType)
        assertEquals(pendingDirectory, result.parentFile)
        assertArrayEquals(original, source.readBytes())
    }

    @Test
    fun unreadableImageDoesNotCreateATemporaryFile() {
        val source = folder.newFile("reference.jpg")
        source.writeText("not an image")
        val pendingDirectory = folder.root.resolve("prepared")

        assertNull(MediaCreationFiles.prepareReferenceImage(context, source) { pendingDirectory })
        assertFalse(pendingDirectory.exists())
    }

    private fun transparentPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.TRANSPARENT)
            return FileUtils.compressBitmapToPng(bitmap)
        } finally {
            bitmap.recycle()
        }
    }
}
