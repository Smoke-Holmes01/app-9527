package me.rerere.rikkahub.data.datastore

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.mediagen.model.MediaGenerationModel
import me.rerere.mediagen.model.MediaKind
import me.rerere.mediagen.provider.MediaGenerationCustomHeader
import me.rerere.mediagen.provider.MediaGenerationProviderSetting
import me.rerere.mediagen.provider.capabilities
import kotlin.reflect.KClass
import kotlin.uuid.Uuid

private val VIDEO_MODEL_KEYWORDS = listOf(
    "video",
    "veo",
    "seedance",
    "sora",
    "kling",
    "wan2",
    "wan3",
    "happywan",
    "minimax-h",
    "hailuo",
    "runway",
    "luma",
    "pika",
    "vidu",
)

val MEDIA_PROVIDER_TYPES: List<KClass<out MediaGenerationProviderSetting>> = listOf(
    MediaGenerationProviderSetting.OpenAI::class,
    MediaGenerationProviderSetting.Aliyun::class,
    MediaGenerationProviderSetting.Volcengine::class,
    MediaGenerationProviderSetting.MiniMax::class,
    MediaGenerationProviderSetting.OpenRouter::class,
    MediaGenerationProviderSetting.ApiMart::class,
)

/**
 * 返回可被媒体配置动态关联的聊天提供商（支持 API Key 鉴权的 OpenAI / Claude 提供商），
 * 按「已配置 Key 且有模型 → 已配置 Key → 有模型 → 其余」排序。
 */
fun Settings.linkableChatProviders(): List<ProviderSetting.ApiKey> = providers
    .filter { it is ProviderSetting.OpenAI || it is ProviderSetting.Claude }
    .filterIsInstance<ProviderSetting.ApiKey>()
    .sortedBy { provider ->
        val hasKey = provider.apiKey.isNotBlank()
        val hasModels = provider.models.isNotEmpty()
        when {
            hasKey && hasModels -> 0
            hasKey -> 1
            hasModels -> 2
            else -> 3
        }
    }

/** 根据聊天提供商的 Base URL 与名称自动推断对应的媒体生成协议类型。 */
fun inferMediaProviderType(provider: ProviderSetting.ApiKey): KClass<out MediaGenerationProviderSetting> {
    val url = provider.baseUrl.lowercase()
    val name = provider.name.lowercase()
    return when {
        "openrouter.ai" in url -> MediaGenerationProviderSetting.OpenRouter::class
        "apimart.ai" in url -> MediaGenerationProviderSetting.ApiMart::class
        "volces.com" in url || "volcengine" in url -> MediaGenerationProviderSetting.Volcengine::class
        "aliyuncs.com" in url || "dashscope" in url -> MediaGenerationProviderSetting.Aliyun::class
        "minimaxi.com" in url || "minimax" in url -> MediaGenerationProviderSetting.MiniMax::class
        "openrouter" in name -> MediaGenerationProviderSetting.OpenRouter::class
        "apimart" in name -> MediaGenerationProviderSetting.ApiMart::class
        "volcengine" in name || "火山" in name -> MediaGenerationProviderSetting.Volcengine::class
        "aliyun" in name || "百炼" in name || "阿里" in name -> MediaGenerationProviderSetting.Aliyun::class
        "minimax" in name -> MediaGenerationProviderSetting.MiniMax::class
        else -> MediaGenerationProviderSetting.OpenAI::class
    }
}

/**
 * 判断关联模式下是否默认启用媒体端独立 Base URL。
 * 阿里云百炼和 MiniMax 的聊天端点（/compatible-mode、/anthropic）与媒体生成端点不同，需使用各自媒体 URL。
 */
fun shouldUseCustomMediaBaseUrl(
    type: KClass<out MediaGenerationProviderSetting>,
    chatBaseUrl: String,
): Boolean = when (type) {
    MediaGenerationProviderSetting.Aliyun::class ->
        chatBaseUrl.contains("/compatible-mode", ignoreCase = true) || chatBaseUrl.isBlank()

    MediaGenerationProviderSetting.MiniMax::class ->
        chatBaseUrl.contains("/anthropic", ignoreCase = true) || !chatBaseUrl.contains("/v2", ignoreCase = true)

    else -> false
}

/** 根据模型名称与协议支持的媒体类型推断默认媒体种类。 */
fun inferMediaKind(model: Model, supportedKinds: Set<MediaKind>): MediaKind {
    if (supportedKinds.size == 1) return supportedKinds.single()
    val text = "${model.modelId} ${model.displayName}".lowercase()
    if (MediaKind.VIDEO in supportedKinds && VIDEO_MODEL_KEYWORDS.any { it in text }) {
        return MediaKind.VIDEO
    }
    return if (MediaKind.IMAGE in supportedKinds) MediaKind.IMAGE else supportedKinds.first()
}

fun createDefaultMediaProvider(
    type: KClass<out MediaGenerationProviderSetting>,
): MediaGenerationProviderSetting = when (type) {
    MediaGenerationProviderSetting.OpenAI::class -> MediaGenerationProviderSetting.OpenAI()
    MediaGenerationProviderSetting.Aliyun::class -> MediaGenerationProviderSetting.Aliyun()
    MediaGenerationProviderSetting.Volcengine::class -> MediaGenerationProviderSetting.Volcengine()
    MediaGenerationProviderSetting.MiniMax::class -> MediaGenerationProviderSetting.MiniMax()
    MediaGenerationProviderSetting.OpenRouter::class -> MediaGenerationProviderSetting.OpenRouter()
    MediaGenerationProviderSetting.ApiMart::class -> MediaGenerationProviderSetting.ApiMart()
    else -> MediaGenerationProviderSetting.OpenAI()
}

fun createLinkedMediaProvider(
    source: ProviderSetting.ApiKey,
    targetType: KClass<out MediaGenerationProviderSetting>,
    selectedModels: List<Pair<Model, MediaKind>>,
    workspaceId: String = "",
): MediaGenerationProviderSetting {
    val template = createDefaultMediaProvider(targetType)
    val useCustom = shouldUseCustomMediaBaseUrl(targetType, source.baseUrl)
    val mediaModels = selectedModels.map { (model, kind) ->
        val safeKind = if (kind in template.supportedKinds) kind else template.supportedKinds.first()
        MediaGenerationModel(
            modelId = model.modelId,
            kind = safeKind,
            displayName = model.displayName,
            linkedModelId = model.id,
        )
    }
    val base = template.copyProvider(
        id = Uuid.random(),
        name = source.name,
        apiKey = "",
        baseUrl = if (useCustom) template.baseUrl else "",
        models = mediaModels,
        customHeaders = emptyList(),
        linkedProviderId = source.id,
        useCustomBaseUrl = useCustom,
    )
    return if (base is MediaGenerationProviderSetting.Aliyun) {
        base.copy(workspaceId = workspaceId.trim())
    } else {
        base
    }
}

/** 将单个媒体供应商配置与最新的聊天提供商列表合并，输出运行时实际使用的配置。 */
fun resolveMediaProvider(
    media: MediaGenerationProviderSetting,
    chatProviders: List<ProviderSetting>,
): MediaGenerationProviderSetting {
    val linkedId = media.linkedProviderId ?: return media
    val source = chatProviders.find { it.id == linkedId } as? ProviderSetting.ApiKey ?: return media

    val mediaHeaders = media.customHeaders.filter { it.name.isNotBlank() }
    val inheritedHeaders = source.customHeaders
        .filter { it.name.isNotBlank() }
        .filterNot { src -> mediaHeaders.any { it.name.equals(src.name, ignoreCase = true) } }
        .map { MediaGenerationCustomHeader(it.name, it.value) }

    val sourceModelsById = source.models.associateBy { it.id }
    val resolvedModels = media.models.mapNotNull { model ->
        val modelLinkedId = model.linkedModelId ?: return@mapNotNull model
        val chatModel = sourceModelsById[modelLinkedId] ?: return@mapNotNull null
        model.copy(modelId = chatModel.modelId, displayName = chatModel.displayName)
    }

    return media.copyProvider(
        name = media.name.ifBlank { source.name },
        apiKey = source.apiKey,
        baseUrl = if (media.useCustomBaseUrl) media.baseUrl else source.baseUrl,
        models = resolvedModels,
        customHeaders = inheritedHeaders + mediaHeaders,
    )
}

fun Settings.resolvedMediaGenerationProviders(): List<MediaGenerationProviderSetting> =
    mediaGenerationProviders.map { resolveMediaProvider(it, providers) }

fun Settings.resolvedImageGenerationProviders(): List<MediaGenerationProviderSetting> =
    resolvedMediaGenerationProviders().mapNotNull { provider ->
        if (provider.capabilities(MediaKind.IMAGE) == null) return@mapNotNull null
        val models = provider.models.filter { it.kind == MediaKind.IMAGE && it.modelId.isNotBlank() }
        if (models.isEmpty()) null else provider.copyProvider(models = models)
    }

fun Settings.findLinkedChatProvider(media: MediaGenerationProviderSetting): ProviderSetting.ApiKey? =
    media.linkedProviderId?.let { id -> providers.find { it.id == id } as? ProviderSetting.ApiKey }

/** 解除关联并把当前同步的凭据、请求头与模型固化为独立媒体配置。 */
fun detachFromLinkedProvider(
    media: MediaGenerationProviderSetting,
    source: ProviderSetting.ApiKey?,
): MediaGenerationProviderSetting {
    val resolved = if (source != null) resolveMediaProvider(media, listOf(source)) else media
    return resolved.copyProvider(
        models = resolved.models.map { it.copy(linkedModelId = null) },
        linkedProviderId = null,
        useCustomBaseUrl = false,
    )
}

/** 切换媒体供应商协议类型，尽量保留名称、关联关系、自定义请求头与已选模型。 */
fun switchMediaProviderType(
    media: MediaGenerationProviderSetting,
    newType: KClass<out MediaGenerationProviderSetting>,
    source: ProviderSetting.ApiKey? = null,
): MediaGenerationProviderSetting {
    val template = createDefaultMediaProvider(newType)
    val useCustom = if (media.linkedProviderId != null && source != null) {
        shouldUseCustomMediaBaseUrl(newType, source.baseUrl)
    } else {
        false
    }
    val baseUrl = when {
        media.linkedProviderId != null -> if (useCustom) template.baseUrl else ""
        else -> template.baseUrl
    }
    val adjustedModels = media.models.map { model ->
        if (model.kind in template.supportedKinds) model else model.copy(kind = template.supportedKinds.first())
    }
    return template.copyProvider(
        id = media.id,
        name = media.name,
        apiKey = media.apiKey,
        baseUrl = baseUrl,
        models = adjustedModels,
        customHeaders = media.customHeaders,
        linkedProviderId = media.linkedProviderId,
        useCustomBaseUrl = useCustom,
    )
}
