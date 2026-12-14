package me.rerere.rikkahub.ui.components.message

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.tools.local.CHAT_IMAGE_REFERENCE_METADATA_KEY
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.ui.components.richtext.ZoomableAsyncImage
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.hooks.ChatInputState
import me.rerere.ui.toast.rememberToasterState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import java.io.File
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class ChatImageReferencePreviewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun previewAddsAnIndependentReferenceAttachment() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = GlobalContext.get().get<FilesManager>()
        val state = ChatInputState()
        val selected = AtomicReference<ManagedFileEntity>()
        val original = File.createTempFile("chat-reference-preview-", ".png", context.cacheDir)
        try {
            compose.activityRule.scenario.onActivity { activity ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    activity.setShowWhenLocked(true)
                    activity.setTurnScreenOn(true)
                }
            }
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            try {
                original.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally {
                bitmap.recycle()
            }
            val originalUrl = original.toUri().toString()
            compose.setContent {
                CompositionLocalProvider(LocalToaster provides rememberToasterState()) {
                    MaterialTheme {
                        ZoomableAsyncImage(
                            model = originalUrl,
                            contentDescription = "Test chat image",
                            modifier = Modifier.size(160.dp),
                            onUseAsReference = { url ->
                                assertEquals(originalUrl, url)
                                val copy = files.copyChatImageToUpload(url)
                                state.addReferenceImage(files.getFile(copy).toUri())
                                selected.set(copy)
                                true
                            },
                        )
                    }
                }
            }

            compose.onNodeWithContentDescription("Test chat image").performClick()
            val label = context.getString(R.string.media_creation_page_use_as_reference_image)
            compose.onNodeWithText(label).performClick()
            compose.waitUntil(timeoutMillis = 5_000) { selected.get() != null }

            val copy = checkNotNull(selected.get())
            val copiedFile = files.getFile(copy)
            compose.runOnIdle {
                val reference = state.getContents().single() as UIMessagePart.Image
                assertEquals(JsonPrimitive(true), reference.metadata?.get(CHAT_IMAGE_REFERENCE_METADATA_KEY))
                assertEquals(copiedFile.toUri().toString(), reference.url)
                assertNotEquals(originalUrl, reference.url)
                assertTrue(state.shouldDeleteFileOnRemove(reference))
            }
            runBlocking { files.delete(copy.id) }
            selected.set(null)
            assertFalse(copiedFile.exists())
            assertTrue(original.exists())
        } finally {
            selected.get()?.let { runBlocking { files.delete(it.id) } }
            original.delete()
        }
    }
}
