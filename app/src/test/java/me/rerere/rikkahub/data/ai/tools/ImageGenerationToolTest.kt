package me.rerere.rikkahub.data.ai.tools

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.agent.AgentEvent
import me.rerere.ai.agent.AgentFinishReason
import me.rerere.ai.agent.AgentHooks
import me.rerere.ai.agent.AgentRequest
import me.rerere.ai.agent.StepRequest
import me.rerere.ai.agent.runAgent
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.TextGenerationResult
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.tools.local.ImageGenerationContext
import me.rerere.rikkahub.data.ai.tools.local.PendingImageEdit
import me.rerere.rikkahub.data.ai.tools.local.buildImageGenerationTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageGenerationToolTest {
    @Test
    fun `agent publishes the image before the original model continues the reply`() = runTest {
        val model = Model(modelId = "chat-model")
        val setting = ProviderSetting.OpenAI()
        val image = UIMessagePart.Image("file:///generated.png")
        val tool = buildImageGenerationTool { prompt, references ->
            assertEquals("A spring reading club poster", prompt)
            assertTrue(references.isEmpty())
            listOf(image)
        }
        var publishedImage = false
        val provider = object : Provider<ProviderSetting> {
            override suspend fun listModels(providerSetting: ProviderSetting) = listOf(model)

            override suspend fun streamText(
                providerSetting: ProviderSetting,
                messages: List<UIMessage>,
                params: TextGenerationParams,
            ): Flow<StreamChunk> = error("This test uses non-streaming model replies")

            override suspend fun generateText(
                providerSetting: ProviderSetting,
                messages: List<UIMessage>,
                params: TextGenerationParams,
            ): TextGenerationResult {
                assertEquals(model, params.model)
                val lastMessage = messages.last()
                val reply = if (lastMessage.role == MessageRole.USER) {
                    val call = UIMessagePart.Tool(
                        toolCallId = "poster-request",
                        toolName = tool.name,
                        input = buildJsonObject { put("prompt", "  A spring reading club poster  ") }.toString(),
                    )
                    UIMessage(role = MessageRole.ASSISTANT, parts = listOf(call))
                } else {
                    assertTrue(publishedImage)
                    val output = lastMessage.getTools().single().output
                    val status = Json.parseToJsonElement((output.first() as UIMessagePart.Text).text).jsonObject
                    assertEquals("true", status["success"].toString())
                    assertEquals("1", status["image_count"].toString())
                    assertEquals(listOf(image), output.drop(1))
                    UIMessage.assistant("The poster is ready. Tagline: Turn a new page this spring.")
                }
                return TextGenerationResult(id = "response", model = model.modelId, message = reply)
            }
        }
        val request = AgentRequest(
            provider = provider,
            providerSetting = setting,
            messages = listOf(UIMessage.user("Make a spring reading club poster and write a tagline.")),
            tools = listOf(tool),
            stream = false,
            maxSteps = 2,
        )
        val hooks = object : AgentHooks {
            override suspend fun prepareStep(messages: List<UIMessage>) =
                StepRequest(messages, TextGenerationParams(model = model))
        }

        var finished: AgentEvent.Finished? = null
        runAgent(request, hooks).collect { event ->
            when (event) {
                is AgentEvent.MessageUpdated -> {
                    publishedImage = publishedImage || event.message.getTools().any { image in it.output }
                }

                is AgentEvent.Finished -> finished = event
                is AgentEvent.Retrying -> error("The fake model must not retry")
            }
        }

        val result = checkNotNull(finished)
        assertEquals(AgentFinishReason.Completed, result.reason)
        assertTrue(result.message.toText().contains("Turn a new page this spring"))
    }

    @Test
    fun `tool rejects empty prompts before contacting the image model`() = runTest {
        val tool = buildImageGenerationTool { _, _ -> error("The image provider should not be called") }
        val result = runCatching { tool.execute(buildJsonObject { put("prompt", " ") }) }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `provider failure is reported without forwarding private response details`() = runTest {
        val tool = buildImageGenerationTool { _, _ -> error("Private provider response") }

        val output = tool.execute(buildJsonObject { put("prompt", "A poster") })

        val text = (output.single() as UIMessagePart.Text).text
        assertFalse(text.contains("Private provider response"))
        assertEquals("false", Json.parseToJsonElement(text).jsonObject["success"].toString())
    }

    @Test
    fun `an edit passes uploaded and generated images in the precise requested order`() = runTest {
        val original = UIMessagePart.Image("file:///generated.png")
        val photo = UIMessagePart.Image("file:///uploaded.png")
        val earlier = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(original))
        val request = UIMessage.user("Use the attached photo and recreate the colors of the last image.")
        val context = ImageGenerationContext().apply {
            update(listOf(earlier, request.copy(parts = request.parts + photo)))
        }
        val result = UIMessagePart.Image("file:///edited.png")
        var calls = 0
        val tool = buildImageGenerationTool(context) { prompt, references ->
            calls++
            assertEquals("Use the first image with the colors of the second.", prompt)
            assertEquals(listOf(photo, original), references)
            listOf(result)
        }

        val output = tool.execute(imageEditArguments(
            prompt = "Use the first image with the colors of the second.",
            ids = listOf(
                context.references.currentUserImages.single().id,
                context.references.latestAssistantImages.single().id
            ),
        ))

        assertEquals(1, calls)
        assertEquals(listOf(result), output.filterIsInstance<UIMessagePart.Image>())
    }

    @Test
    fun `ambiguous reference waits and a later ordinal uses the stored edit across a context checkpoint`() = runTest {
        val first = UIMessagePart.Image("file:///first.png")
        val second = UIMessagePart.Image("file:///second.png")
        val original = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(first, second))
        val request = UIMessage.user("把它改成蓝色")
        val ambiguous = imageEditArguments("Change the image to blue.")
        val initialTurn = ImageGenerationContext().apply { update(listOf(original, request)) }
        var calls = 0
        val changed = UIMessagePart.Image("file:///changed.png")
        val imageProvider: suspend (
            String,
            List<UIMessagePart.Image>
        ) -> List<UIMessagePart.Image> = { prompt, references ->
            calls++
            assertEquals("Change the image to blue.", prompt)
            assertEquals(listOf(second), references)
            listOf(changed)
        }
        val askingTool = buildImageGenerationTool(initialTurn, imageProvider)

        val ask = UIMessagePart.Tool(
            "ask",
            askingTool.name,
            ambiguous.toString(),
            output = askingTool.execute(ambiguous)
        )
        assertEquals(0, calls)
        val pending = checkNotNull(PendingImageEdit.read(ask.output.statusJson()))
        assertEquals(initialTurn.references.latestAssistantImages.map { it.id }, pending.candidateIds)
        val question = UIMessage.assistant("要改第一张还是第二张？").let { it.copy(parts = listOf(ask) + it.parts) }
        val checkpoint = UIMessage.user("A summary").copy(isContextCheckpoint = true)
        val history = listOf(original, request, question, checkpoint, UIMessage.user("第二张"))
        val nextTurn = ImageGenerationContext().apply { update(history) }
        val editingTool = buildImageGenerationTool(nextTurn, imageProvider)

        // The app resolves the ordinal using the saved ordering, even if the assistant omits the clarification ID.
        val answer = imageEditArguments("Edit the requested image.")
        val output = editingTool.execute(answer)
        assertEquals(listOf(changed), output.filterIsInstance<UIMessagePart.Image>())
        assertEquals(1, calls)
        val updated = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(
            UIMessagePart.Tool("edit", editingTool.name, answer.toString(), output = output),
        ))
        nextTurn.update(history + updated)
        val repeat = editingTool.execute(
            imageEditArguments("Edit the requested image.", listOf(pending.candidateIds[1]))
        )
        assertEquals("false", repeat.statusJson()["success"].toString())
        assertEquals(1, calls)
    }

    @Test
    fun `an unknown reference produces no generation request or partial edit`() = runTest {
        val uploaded = UIMessage.user("Edit both.").let {
            it.copy(parts =
                it.parts + UIMessagePart.Image("file:///upload.png"))
        }
        val context = ImageGenerationContext().apply { update(listOf(uploaded)) }
        val tool = buildImageGenerationTool(context) { _, _ -> error("The image provider should not be called") }
        val input =
            imageEditArguments(
                "Combine the two images.",
                listOf(context.references.currentUserImages.single().id, "file:///other.jpg")
            )

        val output = tool.execute(input)

        val pending = PendingImageEdit.read(output.statusJson())
        assertEquals(context.references.currentUserImages.map { it.id }, pending?.candidateIds)
    }

    @Test
    fun `a clarified edit can choose multiple references in a different order`() = runTest {
        val first = UIMessagePart.Image("file:///first-upload.png")
        val second = UIMessagePart.Image("file:///second-upload.png")
        val original = UIMessage.user("把它改成夜景").let { it.copy(parts = it.parts + listOf(first, second)) }
        val askingContext = ImageGenerationContext().apply { update(listOf(original)) }
        val askingTool =
            buildImageGenerationTool(askingContext) { _, _ -> error("Wait for the user to select the images") }
        val initial = imageEditArguments("Change the scene to night.")
        val result = askingTool.execute(initial)
        val pending = checkNotNull(PendingImageEdit.read(result.statusJson()))
        val question = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(
            UIMessagePart.Tool("ask", askingTool.name, initial.toString(), output = result),
            UIMessagePart.Text("要改第一张还是第二张？"),
        ))
        val answer = UIMessage.user("第二张为底图，参考第一张的配色")
        val context = ImageGenerationContext().apply { update(listOf(original, question, answer)) }
        var calls = 0
        val tool = buildImageGenerationTool(context) { prompt, references ->
            calls++
            assertEquals(listOf(second, first), references)
            assertTrue(prompt.contains("Change the scene to night."))
            assertTrue(prompt.contains("the colors of the second input"))
            listOf(UIMessagePart.Image("file:///edited.png"))
        }

        val output = tool.execute(imageEditArguments(
            prompt = "Use the first input as the base and the colors of the second input.",
            ids = pending.candidateIds.reversed(),
            clarificationId = pending.requestId,
        ))

        assertEquals(1, calls)
        assertEquals("true", output.statusJson()["success"].toString())
    }

    private fun List<UIMessagePart>.statusJson() =
        Json.parseToJsonElement(filterIsInstance<UIMessagePart.Text>().first().text).jsonObject

    private fun imageEditArguments(
        prompt: String,
        ids: List<String> = emptyList(),
        clarificationId: String? = null,
    ) = buildJsonObject {
        put("operation", "edit")
        put("prompt", prompt)
        put("reference_ids", JsonArray(ids.map(::JsonPrimitive)))
        if (clarificationId != null) put("clarification_id", clarificationId)
    }
}
