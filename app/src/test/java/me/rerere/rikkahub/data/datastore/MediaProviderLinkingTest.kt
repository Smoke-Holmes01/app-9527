package me.rerere.rikkahub.data.datastore

import me.rerere.ai.provider.CustomHeader
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.mediagen.model.MediaGenerationModel
import me.rerere.mediagen.model.MediaKind
import me.rerere.mediagen.provider.MediaGenerationCustomHeader
import me.rerere.mediagen.provider.MediaGenerationProviderSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class MediaProviderLinkingTest {
    @Test
    fun `inferMediaProviderType matches all 6 protocols and defaults relays to OpenAI`() {
        assertEquals(
            MediaGenerationProviderSetting.OpenRouter::class,
            inferMediaProviderType(ProviderSetting.OpenAI(name = "My Proxy", baseUrl = "https://openrouter.ai/api/v1")),
        )
        assertEquals(
            MediaGenerationProviderSetting.ApiMart::class,
            inferMediaProviderType(ProviderSetting.OpenAI(name = "APIMart", baseUrl = "https://api.apimart.ai/v1")),
        )
        assertEquals(
            MediaGenerationProviderSetting.Volcengine::class,
            inferMediaProviderType(
                ProviderSetting.OpenAI(name = "火山引擎", baseUrl = "https://ark.cn-beijing.volces.com/api/v3")
            ),
        )
        assertEquals(
            MediaGenerationProviderSetting.Aliyun::class,
            inferMediaProviderType(
                ProviderSetting.OpenAI(name = "阿里云百炼", baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1")
            ),
        )
        assertEquals(
            MediaGenerationProviderSetting.MiniMax::class,
            inferMediaProviderType(
                ProviderSetting.Claude(name = "MiniMax", baseUrl = "https://api.minimaxi.com/anthropic/v1")
            ),
        )
        assertEquals(
            MediaGenerationProviderSetting.OpenAI::class,
            inferMediaProviderType(
                ProviderSetting.OpenAI(name = "Custom Relay", baseUrl = "https://relay.example.com/v1")
            ),
        )
    }

    @Test
    fun `shouldUseCustomMediaBaseUrl handles Aliyun and MiniMax endpoint differences`() {
        assertTrue(
            shouldUseCustomMediaBaseUrl(
                MediaGenerationProviderSetting.Aliyun::class,
                "https://dashscope.aliyuncs.com/compatible-mode/v1",
            )
        )
        assertFalse(
            shouldUseCustomMediaBaseUrl(
                MediaGenerationProviderSetting.Aliyun::class,
                "https://dashscope.aliyuncs.com/api/v1",
            )
        )
        assertTrue(
            shouldUseCustomMediaBaseUrl(
                MediaGenerationProviderSetting.MiniMax::class,
                "https://api.minimaxi.com/anthropic/v1",
            )
        )
        assertFalse(
            shouldUseCustomMediaBaseUrl(
                MediaGenerationProviderSetting.MiniMax::class,
                "https://api.minimaxi.com/v2",
            )
        )
        assertFalse(
            shouldUseCustomMediaBaseUrl(
                MediaGenerationProviderSetting.OpenRouter::class,
                "https://openrouter.ai/api/v1",
            )
        )
    }

    @Test
    fun `inferMediaKind detects video keywords and respects single-kind providers`() {
        val videoModel = Model(modelId = "google/veo-3.1", displayName = "Veo 3.1")
        val imageModel = Model(modelId = "gpt-image-2.5", displayName = "GPT Image")
        val openRouterKinds = setOf(MediaKind.IMAGE, MediaKind.VIDEO)

        assertEquals(MediaKind.VIDEO, inferMediaKind(videoModel, openRouterKinds))
        assertEquals(MediaKind.IMAGE, inferMediaKind(imageModel, openRouterKinds))
        assertEquals(MediaKind.IMAGE, inferMediaKind(videoModel, setOf(MediaKind.IMAGE)))
        assertEquals(MediaKind.VIDEO, inferMediaKind(imageModel, setOf(MediaKind.VIDEO)))
    }

    @Test
    fun `linkableChatProviders excludes Google and OAuth accounts and sorts configured first`() {
        val emptyOpenAI = ProviderSetting.OpenAI(name = "Empty", apiKey = "", models = emptyList())
        val configuredOpenAI = ProviderSetting.OpenAI(
            name = "Ready",
            apiKey = "sk-123",
            models = listOf(Model(modelId = "gpt-image-1")),
        )
        val google = ProviderSetting.Google(name = "Gemini", apiKey = "g-123")
        val chatGpt = ProviderSetting.ChatGPT(name = "ChatGPT")

        val settings = Settings(providers = listOf(emptyOpenAI, google, chatGpt, configuredOpenAI))
        val linkable = settings.linkableChatProviders()

        assertEquals(listOf(configuredOpenAI.id, emptyOpenAI.id), linkable.map { it.id })
    }

    @Test
    fun `resolvedMediaGenerationProviders syncs credentials headers and models dynamically`() {
        val chatModel1 = Model(id = Uuid.random(), modelId = "gpt-image-v2", displayName = "Image V2")
        val chatModelDeleted = Model(id = Uuid.random(), modelId = "old-model", displayName = "Old")
        val chatProvider = ProviderSetting.OpenAI(
            id = Uuid.random(),
            name = "Relay",
            apiKey = "sk-live-updated",
            baseUrl = "https://new-relay.example.com/v1",
            customHeaders = listOf(
                CustomHeader("X-Chat-Only", "from-chat"),
                CustomHeader("X-Shared", "chat-value"),
            ),
            models = listOf(chatModel1),
        )
        val linkedMedia = createLinkedMediaProvider(
            source = chatProvider,
            targetType = MediaGenerationProviderSetting.OpenAI::class,
            selectedModels = listOf(
                chatModel1.copy(modelId = "gpt-image-v1", displayName = "Image V1") to MediaKind.IMAGE,
                chatModelDeleted to MediaKind.IMAGE,
            ),
        ).copyProvider(
            models = listOf(
                MediaGenerationModel(
                    modelId = "gpt-image-v1",
                    displayName = "Image V1",
                    kind = MediaKind.IMAGE,
                    linkedModelId = chatModel1.id,
                ),
                MediaGenerationModel(
                    modelId = "old-model",
                    displayName = "Old",
                    kind = MediaKind.IMAGE,
                    linkedModelId = chatModelDeleted.id,
                ),
                MediaGenerationModel(
                    modelId = "manual-extra",
                    kind = MediaKind.IMAGE,
                    linkedModelId = null,
                ),
            ),
            customHeaders = listOf(
                MediaGenerationCustomHeader("x-shared", "media-override"),
                MediaGenerationCustomHeader("X-Media-Only", "from-media"),
            ),
        )

        val settings = Settings(
            providers = listOf(chatProvider),
            mediaGenerationProviders = listOf(linkedMedia),
        )
        val resolved = settings.resolvedMediaGenerationProviders().single()

        assertEquals("sk-live-updated", resolved.apiKey)
        assertEquals("https://new-relay.example.com/v1", resolved.baseUrl)
        assertEquals(
            listOf(
                MediaGenerationCustomHeader("X-Chat-Only", "from-chat"),
                MediaGenerationCustomHeader("x-shared", "media-override"),
                MediaGenerationCustomHeader("X-Media-Only", "from-media"),
            ),
            resolved.customHeaders,
        )
        assertEquals(listOf("gpt-image-v2", "manual-extra"), resolved.models.map { it.modelId })
        assertEquals("Image V2", resolved.models.first().displayName)
    }

    @Test
    fun `resolvedMediaGenerationProviders respects useCustomBaseUrl`() {
        val aliyunChat = ProviderSetting.OpenAI(
            id = Uuid.random(),
            name = "阿里云百炼",
            apiKey = "sk-bailian",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            models = listOf(Model(modelId = "qwen-image-3.0")),
        )
        val linkedAliyun = createLinkedMediaProvider(
            source = aliyunChat,
            targetType = MediaGenerationProviderSetting.Aliyun::class,
            selectedModels = listOf(aliyunChat.models.single() to MediaKind.IMAGE),
            workspaceId = "ws-42",
        )

        val resolved = Settings(
            providers = listOf(aliyunChat),
            mediaGenerationProviders = listOf(linkedAliyun),
        ).resolvedMediaGenerationProviders().single() as MediaGenerationProviderSetting.Aliyun

        assertTrue(resolved.useCustomBaseUrl)
        assertEquals("sk-bailian", resolved.apiKey)
        assertEquals("https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/api/v1", resolved.baseUrl)
        assertEquals("ws-42", resolved.workspaceId)
    }

    @Test
    fun `normalized cascades deletion when linked chat provider is removed and prunes deleted models`() {
        val keptChatModel = Model(id = Uuid.random(), modelId = "seedream", displayName = "Seedream")
        val deletedChatModel = Model(id = Uuid.random(), modelId = "removed", displayName = "Removed")
        val keptProvider = ProviderSetting.OpenAI(
            id = Uuid.random(),
            name = "Kept",
            apiKey = "sk-kept",
            models = listOf(keptChatModel),
        )
        val deletedProviderId = Uuid.random()

        val linkedToKept = MediaGenerationProviderSetting.Volcengine(
            name = "Kept Media",
            linkedProviderId = keptProvider.id,
            models = listOf(
                MediaGenerationModel(modelId = "seedream", kind = MediaKind.IMAGE, linkedModelId = keptChatModel.id),
                MediaGenerationModel(modelId = "removed", kind = MediaKind.IMAGE, linkedModelId = deletedChatModel.id),
                MediaGenerationModel(modelId = "manual", kind = MediaKind.VIDEO, linkedModelId = null),
            ),
        )
        val linkedToDeleted = MediaGenerationProviderSetting.OpenAI(
            name = "Orphan Media",
            linkedProviderId = deletedProviderId,
        )
        val standalone = MediaGenerationProviderSetting.OpenAI(name = "Standalone")

        val normalized = Settings(
            providers = listOf(keptProvider),
            mediaGenerationProviders = listOf(linkedToKept, linkedToDeleted, standalone),
        ).normalized()

        assertEquals(listOf(linkedToKept.id, standalone.id), normalized.mediaGenerationProviders.map { it.id })
        val keptMedia = normalized.mediaGenerationProviders.first()
        assertEquals(listOf("seedream", "manual"), keptMedia.models.map { it.modelId })
    }

    @Test
    fun `detachFromLinkedProvider materializes credentials headers and models`() {
        val chatModel = Model(id = Uuid.random(), modelId = "gpt-image-2.5", displayName = "GPT Image")
        val source = ProviderSetting.OpenAI(
            id = Uuid.random(),
            name = "OpenAI",
            apiKey = "sk-real",
            baseUrl = "https://api.openai.com/v1",
            customHeaders = listOf(CustomHeader("X-Org", "org-1")),
            models = listOf(chatModel),
        )
        val linked = createLinkedMediaProvider(
            source = source,
            targetType = MediaGenerationProviderSetting.OpenAI::class,
            selectedModels = listOf(chatModel to MediaKind.IMAGE),
        )

        val detached = detachFromLinkedProvider(linked, source)

        assertNull(detached.linkedProviderId)
        assertFalse(detached.useCustomBaseUrl)
        assertEquals("sk-real", detached.apiKey)
        assertEquals("https://api.openai.com/v1", detached.baseUrl)
        assertEquals(listOf(MediaGenerationCustomHeader("X-Org", "org-1")), detached.customHeaders)
        assertNull(detached.models.single().linkedModelId)
        assertEquals("gpt-image-2.5", detached.models.single().modelId)
    }
}
