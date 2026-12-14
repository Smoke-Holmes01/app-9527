package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import java.text.Normalizer
import java.util.UUID
import kotlin.uuid.Uuid

private const val RECENT_IMAGE_MESSAGE_COUNT = 4
internal const val CHAT_IMAGE_REFERENCE_METADATA_KEY = "chat_image_reference"

internal enum class ChatImageSource {
    USER_ATTACHMENT,
    ASSISTANT_IMAGE,
    IMAGE_TOOL_OUTPUT,
}

internal data class ChatImageReference(
    val id: String,
    val url: String,
    val messageId: Uuid,
    val role: MessageRole,
    val position: Int,
    val source: ChatImageSource,
    val isExplicitReference: Boolean = false,
)

/** Indexes the raw messages supplied to this run, before image filtering, OCR, and context truncation. */
internal class ChatImageReferences(private val messages: List<UIMessage>) {
    private val currentUserIndex = messages.indexOfLast(UIMessage::isActiveUserMessage)

    val currentUserMessage: UIMessage? = messages.getOrNull(currentUserIndex)

    val currentUserImages: List<ChatImageReference> = currentUserMessage?.imageReferences()?.toList().orEmpty()

    val latestUserImages: List<ChatImageReference> = latestImagesOf(MessageRole.USER)

    val latestAssistantImages: List<ChatImageReference> = latestImagesOf(MessageRole.ASSISTANT)

    val pendingEdit: PendingImageEdit? = findPendingEdit()

    val recentImages: List<ChatImageReference> by lazy {
        val requiredMessages = (currentUserImages + latestUserImages + latestAssistantImages)
            .mapTo(mutableSetOf(), ChatImageReference::messageId)
        pendingEdit?.candidateIds?.mapNotNullTo(requiredMessages) { parseUuid(it.substringBefore(':')) }

        var recentGroups = 0
        messages.asReversed().mapNotNull { message ->
            if (recentGroups >= RECENT_IMAGE_MESSAGE_COUNT && message.id !in requiredMessages) return@mapNotNull null
            val images = message.imageReferences().toList().ifEmpty { return@mapNotNull null }
            recentGroups++
            images
        }.asReversed().flatten()
    }

    fun find(id: String): ChatImageReference? {
        val messageId = parseUuid(id.substringBefore(':')) ?: return null
        val message = messages.lastOrNull { it.id == messageId } ?: return null
        return message.imageReferences().firstOrNull { it.id == id }
    }

    private fun latestImagesOf(role: MessageRole): List<ChatImageReference> = messages.asReversed()
        .asSequence()
        .filter { it.role == role }
        .map { it.imageReferences().toList() }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()

    private fun findPendingEdit(): PendingImageEdit? {
        if (currentUserIndex < 0) return null
        val previousUserIndex = messages.subList(0, currentUserIndex).indexOfLast(UIMessage::isActiveUserMessage)
        val consumedRequests = mutableSetOf<String>()
        for (index in messages.lastIndex downTo previousUserIndex + 1) {
            val message = messages[index]
            if (message.role != MessageRole.ASSISTANT || message.isSynthetic || message.isContextCheckpoint) continue
            val sourceUserIndex = if (index > currentUserIndex) currentUserIndex else previousUserIndex
            for (tool in message.getTools().asReversed()) {
                if (tool.toolName != IMAGE_GENERATION_TOOL_NAME || !tool.isExecuted) continue
                val result = tool.imageResult()
                val pending = PendingImageEdit.read(result)
                if (pending == null) {
                    val clarificationId = result?.string("clarification_id")
                        ?: (tool.inputAsJson() as? JsonObject)?.string("clarification_id")
                    clarificationId?.let(consumedRequests::add)
                } else if (
                    pending.requestId !in consumedRequests &&
                    pending.userMessageId == messages.getOrNull(sourceUserIndex)?.id
                ) {
                    return pending
                }
            }
        }
        return null
    }
}

/** A tool result records the exact candidate order the user is being asked to choose from. */
internal data class PendingImageEdit(
    val requestId: String,
    val userMessageId: Uuid,
    val prompt: String,
    val candidateIds: List<String>,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("status", "needs_reference")
        put("request_id", requestId)
        put("user_message_id", userMessageId.toString())
        put("prompt", prompt)
        put("candidate_ids", JsonArray(candidateIds.map(::JsonPrimitive)))
    }

    companion object {
        fun read(record: JsonObject?): PendingImageEdit? {
            if (record == null || record.string("status") != "needs_reference") return null
            val requestId = record.string("request_id") ?: return null
            val userMessageId = record.string("user_message_id")?.let(::parseUuid) ?: return null
            val prompt = record.string("prompt") ?: return null
            val candidates = record["candidate_ids"] as? JsonArray ?: return null
            val candidateIds = candidates.map { entry ->
                (entry as? JsonPrimitive)?.takeIf { it.isString && it.content.isNotBlank() }?.content ?: return null
            }
            if (candidateIds.distinct().size != candidateIds.size) return null
            return PendingImageEdit(requestId, userMessageId, prompt, candidateIds)
        }
    }
}

private fun UIMessage.isActiveUserMessage(): Boolean =
    role == MessageRole.USER && !isSynthetic && !isContextCheckpoint && !isNoticeOnly

private fun UIMessage.imageReferences(): Sequence<ChatImageReference> = sequence {
    if (isSynthetic || isContextCheckpoint || (role != MessageRole.USER && role != MessageRole.ASSISTANT)) {
        return@sequence
    }
    var position = 0
    for ((partIndex, part) in parts.withIndex()) {
        when {
            part is UIMessagePart.Image && part.url.isNotBlank() -> {
                position++
                if (part.url.startsWith("file:/")) {
                    val isUserImage = role == MessageRole.USER
                    val explicit = isUserImage && part.metadata?.get(CHAT_IMAGE_REFERENCE_METADATA_KEY) == JsonPrimitive(true)
                    yield(
                        ChatImageReference(
                            id = "$id:$partIndex:${part.url.identityDigest()}",
                            url = part.url,
                            messageId = id,
                            role = role,
                            position = position,
                            source = if (isUserImage) ChatImageSource.USER_ATTACHMENT else ChatImageSource.ASSISTANT_IMAGE,
                            isExplicitReference = explicit,
                        )
                    )
                }
            }

            role == MessageRole.ASSISTANT && part is UIMessagePart.Tool &&
                part.toolName == IMAGE_GENERATION_TOOL_NAME -> {
                val callId = part.toolCallId.identityDigest()
                for ((outputIndex, output) in part.output.withIndex()) {
                    if (output !is UIMessagePart.Image || output.url.isBlank()) continue
                    position++
                    if (output.url.startsWith("file:/")) {
                        val referenceId = "$id:$partIndex:$callId:$outputIndex:${output.url.identityDigest()}"
                        yield(ChatImageReference(referenceId, output.url, id, role, position, ChatImageSource.IMAGE_TOOL_OUTPUT))
                    }
                }
            }
        }
    }
}

private fun String.identityDigest(): UUID = UUID.nameUUIDFromBytes(toByteArray())

private fun UIMessagePart.Tool.imageResult(): JsonObject? {
    val text = output.filterIsInstance<UIMessagePart.Text>().firstOrNull()?.text ?: return null
    return runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject
}

private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)
    ?.takeIf { it.isString && it.content.isNotBlank() }
    ?.content

private fun parseUuid(value: String): Uuid? = runCatching { Uuid.parse(value) }.getOrNull()

private const val CHINESE_ONE_TO_NINE = "一二三四五六七八九"
private val chineseImageOrdinal = Regex(
    "(?:[选選]\\s*)?第\\s*([0-9]+|[$CHINESE_ONE_TO_NINE]?十[$CHINESE_ONE_TO_NINE]?|[${CHINESE_ONE_TO_NINE}两兩])" +
        "\\s*[张張幅个個]?(?:\\s*吧)?",
)
private val englishImageOrdinal = Regex(
    "(?:the\\s+)?(?:image\\s+|#)?(\\d+|[a-z]+)(?:(?<=\\d)(?:st|nd|rd|th))?(?:\\s+(?:image|one))?",
)
private val englishOrdinals = listOf(
    "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth",
    "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth", "twentieth",
)

/** Resolves only a standalone ordinal; apply it only when an edit is waiting for an image choice. */
internal fun parseImageSelection(text: String): Int? {
    val answer = Normalizer.normalize(text.trim(), Normalizer.Form.NFKC).trimEnd('.', '。', '!').lowercase()
    val chinese = chineseImageOrdinal.matchEntire(answer)?.groupValues?.get(1)
    if (chinese != null) {
        val number = chinese.toIntOrNull() ?: chineseOrdinalNumber(chinese)
        return number.takeIf { it > 0 }
    }
    val english = englishImageOrdinal.matchEntire(answer)?.groupValues?.get(1) ?: return null
    return (english.toIntOrNull() ?: englishOrdinals.indexOf(english) + 1).takeIf { it > 0 }
}

private fun chineseOrdinalNumber(value: String): Int {
    val normalized = value.replace('两', '二').replace('兩', '二')
    if ('十' !in normalized) return CHINESE_ONE_TO_NINE.indexOf(normalized) + 1
    val tensText = normalized.substringBefore('十')
    val tens = if (tensText.isEmpty()) 1 else CHINESE_ONE_TO_NINE.indexOf(tensText) + 1
    val onesText = normalized.substringAfter('十')
    val ones = CHINESE_ONE_TO_NINE.indexOf(onesText.firstOrNull() ?: '零') + 1
    return tens * 10 + ones
}
