package me.rerere.mediagen.provider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import me.rerere.mediagen.model.MediaGenerationModel
import me.rerere.mediagen.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class MediaGenerationProviderSettingTest {
    @Test
    fun settingKeepsImageAndVideoModelsThroughSerialization() {
        val setting: MediaGenerationProviderSetting = MediaGenerationProviderSetting.Volcengine(
            apiKey = "key",
            models = listOf(
                MediaGenerationModel(modelId = "doubao-seedance-2-0-260128", kind = MediaKind.VIDEO),
                MediaGenerationModel(modelId = "doubao-seedream-5-0", kind = MediaKind.IMAGE, displayName = "Seedream"),
            ),
        )

        val encoded = Json.encodeToString(MediaGenerationProviderSetting.serializer(), setting)
        val decoded = Json.decodeFromString(MediaGenerationProviderSetting.serializer(), encoded)

        assertEquals(setting, decoded)
        assertEquals(listOf(MediaKind.VIDEO, MediaKind.IMAGE), decoded.models.map { it.kind })
        // supportedKinds 描述的是适配器，不随配置保存
        assertFalse("supportedKinds" in Json.parseToJsonElement(encoded).jsonObject)
    }

    @Test
    fun copyProviderReplacesModelsAndKeepsCredentials() {
        val setting = MediaGenerationProviderSetting.OpenAI(apiKey = "sk-test")
        val models = setting.models + MediaGenerationModel(modelId = "gpt-image-1", kind = MediaKind.IMAGE)

        val copy = setting.copyProvider(name = "中转", models = models)

        assertTrue(copy is MediaGenerationProviderSetting.OpenAI)
        assertEquals(setting.id, copy.id)
        assertEquals("sk-test", copy.apiKey)
        assertEquals("中转", copy.name)
        assertEquals(
            listOf("gpt-image-2.5-sunburst", "gpt-image-2.5-flare", "gpt-image-1"),
            copy.models.map { it.modelId }
        )
    }

    @Test
    fun copyProviderReplacesCredentialsAndKeepsVendorFields() {
        val setting = MediaGenerationProviderSetting.Aliyun(apiKey = "old", workspaceId = "ws-1")

        val copy = setting.copyProvider(apiKey = "new", baseUrl = "https://dashscope.aliyuncs.com/api/v1")

        assertEquals("new", copy.apiKey)
        assertEquals("https://dashscope.aliyuncs.com/api/v1", copy.baseUrl)
        assertEquals("ws-1", (copy as MediaGenerationProviderSetting.Aliyun).workspaceId)
        assertEquals(setting.models, copy.models)
    }

    @Test
    fun linkedFieldsRoundTripAndLegacyJsonDefaults() {
        val providerId = Uuid.parse("11111111-1111-1111-1111-111111111111")
        val modelId = Uuid.parse("22222222-2222-2222-2222-222222222222")
        val setting: MediaGenerationProviderSetting = MediaGenerationProviderSetting.OpenAI(
            name = "Linked OpenAI",
            linkedProviderId = providerId,
            useCustomBaseUrl = true,
            models = listOf(
                MediaGenerationModel(
                    modelId = "gpt-image-2.5",
                    kind = MediaKind.IMAGE,
                    linkedModelId = modelId,
                ),
            ),
        )

        val encoded = Json.encodeToString(MediaGenerationProviderSetting.serializer(), setting)
        val decoded = Json.decodeFromString(MediaGenerationProviderSetting.serializer(), encoded)
        assertEquals(setting, decoded)
        assertEquals(providerId, decoded.linkedProviderId)
        assertTrue(decoded.useCustomBaseUrl)
        assertEquals(modelId, decoded.models.single().linkedModelId)

        val legacyJson = """{"type":"openai","id":"33333333-3333-3333-3333-333333333333","name":"Legacy"}"""
        val legacyDecoded = Json.decodeFromString(MediaGenerationProviderSetting.serializer(), legacyJson)
        assertNull(legacyDecoded.linkedProviderId)
        assertFalse(legacyDecoded.useCustomBaseUrl)
    }
}
