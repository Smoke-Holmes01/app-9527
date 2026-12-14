package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatImageReferencesTest {
    @Test
    fun `finds chat attachments and image-tool results in display order on the active branch`() {
        val uploaded = image("upload").copy(metadata = buildJsonObject {
            put(CHAT_IMAGE_REFERENCE_METADATA_KEY, true)
        })
        val user = UIMessage(role = MessageRole.USER, parts = listOf(uploaded))
        val generated = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                image("native"),
                toolResult(listOf(UIMessagePart.Text("{\"success\":true}"), image("first"), image("second"))),
                toolResult(listOf(image("other-tool"))).copy(toolName = "another_tool"),
            ),
        )
        val catalogue = ChatImageReferences(listOf(user, generated))
        val assistantImages = catalogue.latestAssistantImages

        assertTrue(catalogue.currentUserImages.single().isExplicitReference)
        assertEquals(listOf("native", "first", "second").map { image(it).url }, assistantImages.map { it.url })
        assertEquals(listOf(1, 2, 3), assistantImages.map { it.position })
        assertEquals(ChatImageSource.IMAGE_TOOL_OUTPUT, assistantImages.last().source)
        assertEquals(assistantImages.last(), catalogue.find(assistantImages.last().id))
        assertEquals(4, catalogue.recentImages.size)

        val afterReply = generated.copy(parts = generated.parts + UIMessagePart.Text("Ready"))
        assertEquals(assistantImages, ChatImageReferences(listOf(user, afterReply)).latestAssistantImages)
        assertNull(
            ChatImageReferences(listOf(user, UIMessage.assistant("Different branch"))).find(assistantImages.last().id)
        )

        val replaced = user.copy(parts = listOf(image("replacement")))
        assertNull(ChatImageReferences(listOf(replaced)).find(catalogue.currentUserImages.single().id))
    }

    @Test
    fun `retains every image from a current upload group`() {
        val photos = (1..16).map { image("photo-$it") }
        val current = UIMessage(role = MessageRole.USER, parts = photos)
        val catalogue = ChatImageReferences(listOf(current))

        assertEquals(photos.map { it.url }, catalogue.currentUserImages.map { it.url })
        assertEquals(catalogue.currentUserImages, catalogue.latestUserImages)
        assertEquals(catalogue.currentUserImages, catalogue.recentImages)
    }

    @Test
    fun `restores original edit and exact image order across a checkpoint and notice`() {
        val older = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(image("one"), image("two")))
        val newer = (1..5).map { UIMessage(role = MessageRole.ASSISTANT, parts = listOf(image("other-$it"))) }
        val candidates = ChatImageReferences(listOf(older)).latestAssistantImages
        val request = UIMessage.user("Make the background blue")
        val pending = PendingImageEdit("request-1", request.id, request.toText(), candidates.map { it.id })
        val question = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(toolResult(listOf(UIMessagePart.Text(pending.toJson().toString())))),
        )
        val checkpoint = UIMessage.assistant("Summary").copy(isContextCheckpoint = true)
        val notice =
            UIMessage(role = MessageRole.USER, parts = listOf(UIMessagePart.Notice("Notice", "An unrelated event")))
        val answer = UIMessage.user("第二张")
        val history = listOf(older) + newer + listOf(request, question, checkpoint, notice, answer)
        val catalogue = ChatImageReferences(history)

        assertEquals(pending, catalogue.pendingEdit)
        assertEquals(candidates, catalogue.recentImages.filter { it.messageId == older.id })
        assertFalse(pending.toJson().toString().contains("file:/"))
        val selected = checkNotNull(parseImageSelection(answer.toText()))
        assertEquals(candidates[1], catalogue.find(pending.candidateIds[selected - 1]))

        val completed = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(toolResult(listOf(image("edited"))).copy(input = "{\"clarification_id\":\"request-1\"}")),
        )
        assertNull(ChatImageReferences(history + completed).pendingEdit)
        val completedFromOrdinal = completed.copy(parts = listOf(toolResult(listOf(
            UIMessagePart.Text("{\"success\":true,\"clarification_id\":\"request-1\"}"),
            image("edited"),
        ))))
        assertNull(ChatImageReferences(history + completedFromOrdinal).pendingEdit)
        assertNull(ChatImageReferences(history + UIMessage.user("An unrelated new turn")).pendingEdit)
    }

    @Test
    fun `recovers the edit request when the next turn uploads the missing image`() {
        val request = UIMessage.user("Remove the background")
        val pending = PendingImageEdit("upload-next", request.id, request.toText(), emptyList())
        val question = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(toolResult(listOf(UIMessagePart.Text(pending.toJson().toString())))),
        )
        val attachment = UIMessage(role = MessageRole.USER, parts = listOf(image("reference")))

        val catalogue = ChatImageReferences(listOf(request, question, attachment))
        assertEquals(pending, catalogue.pendingEdit)
        assertEquals(image("reference").url, catalogue.currentUserImages.single().url)
    }

    @Test
    fun `parses short ordinal answers without matching another edit instruction`() {
        assertEquals(2, parseImageSelection("第二张"))
        assertEquals(2, parseImageSelection("選第２張。"))
        assertEquals(13, parseImageSelection("第十三张"))
        assertEquals(2, parseImageSelection("the 2nd image"))
        assertEquals(3, parseImageSelection("the third one"))
        assertNull(parseImageSelection("第二张还是第三张？"))
        assertNull(parseImageSelection("Make the second image blue"))
    }

    private fun image(name: String) = UIMessagePart.Image("file:///$name.png")

    private fun toolResult(output: List<UIMessagePart>) = UIMessagePart.Tool(
        toolCallId = "image-call",
        toolName = IMAGE_GENERATION_TOOL_NAME,
        input = "{}",
        output = output,
    )
}
