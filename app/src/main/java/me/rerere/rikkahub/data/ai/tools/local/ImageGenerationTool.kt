package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.service.ChatImageReferenceException
import kotlin.uuid.Uuid

internal const val IMAGE_GENERATION_TOOL_NAME = "generate_media_image"

/** References and execution state for one chat turn, never shared across conversations. */
internal class ImageGenerationContext {
    var references = ChatImageReferences(emptyList())
        private set
    var clarification: PendingImageEdit? = null
    val submittedClarifications = mutableSetOf<String>()
    var submittedClarifiedReferences: Pair<Uuid, List<String>>? = null
    var consumedSelectionReplyId: Uuid? = null

    val pendingEdit: PendingImageEdit? get() = clarification ?: references.pendingEdit

    fun update(messages: List<UIMessage>) {
        references = ChatImageReferences(messages)
        if (clarification?.userMessageId != references.currentUserMessage?.id) clarification = null
    }

    fun describeForModel(): String = buildString {
        val current = references.currentUserImages
        val generated = references.latestAssistantImages
        val previous = references.latestUserImages.takeUnless { it == current }.orEmpty()
        val other = references.recentImages.filter { it !in current && it !in generated && it !in previous }
        val pending = pendingEdit
        if (current.isEmpty() && generated.isEmpty() && other.isEmpty() && pending == null) return@buildString

        appendLine("Image references for $IMAGE_GENERATION_TOOL_NAME (use the identifiers, never file paths):")
        if (current.isNotEmpty()) {
            appendLine("Current message attachments in upload order: ${current.withNumbers()}")
        }
        if (generated.isNotEmpty()) {
            appendLine("Images from the most recent assistant reply containing images, in display order: ${generated.withNumbers()}")
        }
        if (previous.isNotEmpty()) {
            appendLine("Attachments from the most recent earlier user message containing images: ${previous.withNumbers()}")
        }
        if (other.isNotEmpty()) {
            appendLine("Earlier images (numbered within each message): ${other.withNumbers()}")
        }
        if (pending != null && pending.requestId !in submittedClarifications) {
            val candidates = pending.candidateIds.mapIndexed { index, id ->
                "${index + 1}: ${if (references.find(id) != null) id else "unavailable"}"
            }.joinToString()
            appendLine("Pending image edit ${pending.requestId}; original requested change: ${JsonPrimitive(pending.prompt)}.")
            appendLine("Keep these candidate numbers when asking or resolving the edit: ${candidates.ifEmpty { "no pictures attached yet" }}.")
            if (pending.userMessageId == references.currentUserMessage?.id) {
                appendLine("Ask in the chat and wait for a new user message before proceeding with this edit.")
            } else {
                appendLine("If the latest user message answers this question, pass clarification_id and only the confirmed references in the requested order. Use a standalone edit prompt written for that order.")
            }
        }
    }

    private fun List<ChatImageReference>.withNumbers(): String = joinToString { reference ->
        val selected = if (reference.isExplicitReference) " (selected by the user for reference)" else ""
        "${reference.position}: ${reference.id}$selected"
    }
}

internal fun buildImageGenerationTool(
    context: ImageGenerationContext = ImageGenerationContext(),
    generate: suspend (prompt: String, references: List<UIMessagePart.Image>) -> List<UIMessagePart.Image>,
): Tool = Tool(
    name = IMAGE_GENERATION_TOOL_NAME,
    description = "Create or edit images for the user in this chat. Use edit when the user requests changes to an " +
        "existing image or supplies reference images. Use the provided reference IDs in the user's requested order. " +
        "If the user has not identified which of several possible images to edit, call edit with an empty " +
        "reference_ids list so the tool can save the question, then ask which image(s) to use and wait. " +
        "If the user answers a pending question, use the clarification_id from the context and continue the original " +
        "edit, even if the answer is just a number. Do not generate a new image as a fallback for an unresolved edit. " +
        "For an image analysis or a request to write a prompt only, reply without calling this tool. " +
        "After success, finish any remaining work in the chat. The image is already visible; do not repeat it as a link. " +
        "Describe specific visual details only if you can see the result.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("operation", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray {
                        add("generate")
                        add("edit")
                    })
                    put("description", "Generate a new image from text, or edit/create an image using existing images.")
                })
                put("prompt", buildJsonObject {
                    put("type", "string")
                    put("description", "A standalone prompt that describes what to generate or change, and what to preserve.")
                })
                put("reference_ids", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Identifiers of selected images in the order the image model should receive them. Leave empty to request clarification if the selection is ambiguous.")
                })
                put("clarification_id", buildJsonObject {
                    put("type", "string")
                    put("description", "The pending edit identifier when this turn answers a reference question.")
                })
            },
            required = listOf("operation", "prompt"),
        )
    },
    systemPrompt = { _, _ -> context.describeForModel() },
    execute = { arguments -> executeImageGeneration(context, arguments as? JsonObject ?: JsonObject(emptyMap()), generate) },
)

private suspend fun executeImageGeneration(
    context: ImageGenerationContext,
    arguments: JsonObject,
    generate: suspend (String, List<UIMessagePart.Image>) -> List<UIMessagePart.Image>,
): List<UIMessagePart> {
    val prompt = arguments.string("prompt").orEmpty()
    require(prompt.isNotEmpty()) { "The image generation prompt must be a non-empty string." }
    val operation = arguments.string("operation") ?: "generate"
    require(operation == "generate" || operation == "edit") { "Use operation 'generate' or 'edit'." }
    val referenceIds = when (val ids = arguments["reference_ids"]) {
        null -> emptyList()
        is JsonArray -> ids.map { id ->
            (id as? JsonPrimitive)?.takeIf { it.isString && it.content.isNotBlank() }?.content
                ?: return failedImageGeneration("Each image reference must be an identifier from the chat.")
        }
        else -> return failedImageGeneration("Image references must be an ordered list of identifiers.")
    }

    val references = context.references
    val user = references.currentUserMessage
    val pending = context.pendingEdit
    if (user != null && context.consumedSelectionReplyId == user.id) {
        return failedImageGeneration("The edit for this selection was already submitted. Explain its result.")
    }
    if (pending != null && pending.userMessageId == user?.id) {
        return pending.asToolResult()
    }
    val clarificationId = arguments.string("clarification_id")
    val ordinal = pending?.let { user?.toText()?.let(::parseImageSelection) }
    val selectedInPreview = references.currentUserImages.filter { it.isExplicitReference }
    val uploadedMissingReference = pending?.candidateIds?.isEmpty() == true && references.currentUserImages.size == 1
    val attachmentSelection = pending != null && user?.toText().isNullOrBlank() &&
        (selectedInPreview.isNotEmpty() || uploadedMissingReference)
    if (clarificationId != null && clarificationId != pending?.requestId) {
        return failedImageGeneration("That image question is no longer active. Ask the user to select the images again.")
    }
    val resumed = pending?.takeIf { clarificationId == it.requestId || ordinal != null || attachmentSelection }
    if (resumed != null && resumed.requestId in context.submittedClarifications) {
        return failedImageGeneration("This edit was already submitted. Explain its result before doing anything else.")
    }

    val isEdit = operation == "edit" || referenceIds.isNotEmpty() || resumed != null
    if (!isEdit) return runImageGeneration(prompt, emptyList(), generate = generate)
    if (user == null) return failedImageGeneration("Ask the user for an image to edit.")

    val nearby = references.currentUserImages.ifEmpty {
        references.latestAssistantImages.ifEmpty { references.latestUserImages }
    }
    val candidates = resumed?.candidateIds ?: nearby.map { it.id }
    val selectedIds = when {
        ordinal != null -> listOfNotNull(resumed?.candidateIds?.getOrNull(ordinal - 1))
        attachmentSelection -> selectedInPreview.ifEmpty { references.currentUserImages }.map { it.id }
        referenceIds.isNotEmpty() -> referenceIds
        selectedInPreview.size == 1 -> selectedInPreview.map { it.id }
        resumed != null && references.currentUserImages.size == 1 -> references.currentUserImages.map { it.id }
        else -> emptyList()
    }
    val selected = selectedIds.mapNotNull(references::find)
    val validResumedSelection = resumed == null || selected.all { reference ->
        reference.id in resumed.candidateIds || reference.messageId == user.id
    }
    if (selectedIds.isEmpty() || selectedIds.size != selected.size || !validResumedSelection) {
        val next = PendingImageEdit(
            requestId = Uuid.random().toString(),
            userMessageId = user.id,
            prompt = resumed?.prompt ?: prompt,
            candidateIds = candidates,
        )
        context.clarification = next
        return next.asToolResult()
    }

    val editPrompt = when {
        resumed == null -> prompt
        ordinal != null || attachmentSelection || prompt == resumed.prompt -> resumed.prompt
        else -> "${resumed.prompt}\n\nClarified instructions for the reference images in the order supplied:\n$prompt"
    }
    val selection = user.id to selectedIds
    if (context.submittedClarifiedReferences == selection) {
        return failedImageGeneration("The edit for these references was already submitted. Explain its result.")
    }
    if (resumed != null) {
        context.submittedClarifications.add(resumed.requestId)
        context.submittedClarifiedReferences = selection
        if (ordinal != null || attachmentSelection) context.consumedSelectionReplyId = user.id
    }
    return runImageGeneration(
        prompt = editPrompt,
        references = selected.map { UIMessagePart.Image(it.url) },
        clarificationId = resumed?.requestId,
        generate = generate,
    )
}

private suspend fun runImageGeneration(
    prompt: String,
    references: List<UIMessagePart.Image>,
    clarificationId: String? = null,
    generate: suspend (String, List<UIMessagePart.Image>) -> List<UIMessagePart.Image>,
): List<UIMessagePart> {
    val images = try {
        generate(prompt, references)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ChatImageReferenceException) {
        return failedImageGeneration(e.message ?: "The reference images could not be used.", clarificationId)
    } catch (_: Exception) {
        // Provider responses can contain private URLs or credentials.
        val action = if (references.isEmpty()) "generate" else "edit"
        return failedImageGeneration("The image provider could not $action the image.", clarificationId)
    }
    if (images.isEmpty()) return failedImageGeneration("The image provider returned no usable images.", clarificationId)
    val status = buildJsonObject {
        put("success", true)
        put("image_count", images.size)
        put("message", "The resulting images are visible in the chat.")
        if (clarificationId != null) put("clarification_id", clarificationId)
    }
    return listOf(UIMessagePart.Text(status.toString())) + images
}

private fun PendingImageEdit.asToolResult(): List<UIMessagePart> {
    val message = if (candidateIds.isEmpty()) {
        "Ask the user to attach or select the image before editing."
    } else {
        "Ask the user which reference images to use before editing. Keep the candidate order."
    }
    return listOf(UIMessagePart.Text(JsonObject(toJson() + ("message" to JsonPrimitive(message))).toString()))
}

private fun failedImageGeneration(message: String, clarificationId: String? = null): List<UIMessagePart> = listOf(
    UIMessagePart.Text(buildJsonObject {
        put("success", false)
        put("error", message)
        if (clarificationId != null) put("clarification_id", clarificationId)
    }.toString()),
)

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
