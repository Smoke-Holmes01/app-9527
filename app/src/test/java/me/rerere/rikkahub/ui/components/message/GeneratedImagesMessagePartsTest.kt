package me.rerere.rikkahub.ui.components.message

import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.tools.local.IMAGE_GENERATION_TOOL_NAME
import org.junit.Assert.assertEquals
import org.junit.Test

class GeneratedImagesMessagePartsTest {
    @Test
    fun `generated images appear once before the original model summary`() {
        val reasoning = UIMessagePart.Reasoning("Preparing a poster prompt")
        val images = listOf(UIMessagePart.Image("file:///poster.png"), UIMessagePart.Image("file:///cover.png"))
        val tool = generationTool.copy(output = listOf(UIMessagePart.Text("{\"success\":true}")) + images)
        val summary = UIMessagePart.Text("The poster and cover are ready.")

        assertEquals(
            listOf(
                MessagePartBlock.ThinkingBlock(listOf(ThinkingStep.ReasoningStep(reasoning))),
                MessagePartBlock.GeneratedImagesBlock(images, index = 1),
                MessagePartBlock.ContentBlock(summary, index = 2),
            ),
            listOf(reasoning, tool, summary).groupMessageParts(),
        )
    }

    @Test
    fun `image tool stays in the thinking block without a usable image`() {
        val running = generationTool
        val failed = generationTool.copy(output = listOf(UIMessagePart.Text("{\"error\":\"Generation failed\"}")))
        val blank = generationTool.copy(output = listOf(UIMessagePart.Image("")))

        listOf(running, failed, blank).forEach { tool ->
            assertEquals(
                listOf(MessagePartBlock.ThinkingBlock(listOf(ThinkingStep.ToolStep(tool)))),
                listOf(tool).groupMessageParts(),
            )
        }
    }

    private val generationTool = UIMessagePart.Tool(
        toolName = IMAGE_GENERATION_TOOL_NAME,
        toolCallId = "image-1",
        input = "{}",
    )
}
