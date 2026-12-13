package me.rerere.rikkahub.data.datastore

import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import me.rerere.search.SearchServiceOptions

/** 读盘后和每次修改后都要过一遍，保证内存里的设置始终是规整的。 */
internal fun Settings.normalized(): Settings =
    withBuiltInDefaults().withoutInvalidReferences().withValuesInRange()

// 清理旧版内置但未填写个人 Key 的中转提供商，并补齐精简后保留的内置提供商
internal fun Settings.withBuiltInDefaults(): Settings {
    var providers = this.providers
        .mapNotNull { provider ->
            if (provider.id in LEGACY_REMOVED_BUILTIN_PROVIDER_IDS) {
                val isUnconfiguredOrTrial = provider is ProviderSetting.ApiKey && (
                    (provider.apiKey.isBlank() && provider.models.isEmpty()) ||
                        (provider.id == SEAN_AI_PROVIDER_ID && provider.apiKey == SEAN_AI_TRIAL_API_KEY)
                    )
                if (isUnconfiguredOrTrial) {
                    null
                } else {
                    provider.copyProvider(builtIn = false)
                }
            } else {
                provider
            }
        }
        .ifEmpty { DEFAULT_PROVIDERS }
        .toMutableList()
    DEFAULT_PROVIDERS.forEach { defaultProvider ->
        if (providers.none { it.id == defaultProvider.id }) {
            providers.add(defaultProvider.copyProvider())
        }
    }
    providers = providers.map { provider ->
        val defaultProvider = DEFAULT_PROVIDERS.find { it.id == provider.id }
        if (defaultProvider != null) {
            provider.copyProvider(
                builtIn = defaultProvider.builtIn,
                description = defaultProvider.description,
                shortDescription = defaultProvider.shortDescription,
            )
        } else {
            provider
        }
    }.toMutableList()
    // 内置助手可以删除，只在一个都不剩时补回，不按 id 逐个补齐
    val assistants = this.assistants.ifEmpty { DEFAULT_ASSISTANTS }
    return copy(
        providers = providers,
        assistants = assistants,
    )
}

// 去重并清理无效引用
internal fun Settings.withoutInvalidReferences(): Settings {
    val settings = this
    val validMcpServerIds = settings.mcpServers.map { it.id }.toSet()
    val validModelIds by lazy { settings.providers.flatMap { it.models }.mapTo(HashSet()) { it.id } }
    val validApiKeyProviderById by lazy {
        settings.providers.filterIsInstance<ProviderSetting.ApiKey>().associateBy { it.id }
    }
    return settings.copy(
        // 选中的助手被删除后改选第一个，避免直接读 assistantId 的地方拿到失效的 ID
        assistantId = settings.assistantId
            .takeIf { id -> settings.assistants.any { it.id == id } }
            ?: settings.assistants.firstOrNull()?.id
            ?: settings.assistantId,
        providers = settings.providers.distinctBy { it.id }.map { provider ->
            provider.copyProvider(models = provider.models.distinctBy { model -> model.id })
        },
        assistants = settings.assistants.distinctBy { it.id }.map { assistant ->
            val filteredMcpServers = assistant.mcpServers.filter { serverId ->
                serverId in validMcpServerIds
            }.toSet()

            @Suppress("DEPRECATION")
            val filteredLocalTools = assistant.localTools.filterNot { it == LocalToolOption.Tts }
            if (filteredMcpServers == assistant.mcpServers && filteredLocalTools == assistant.localTools) {
                assistant
            } else {
                assistant.copy(
                    mcpServers = filteredMcpServers,
                    localTools = filteredLocalTools,
                )
            }
        },
        favoriteModels = settings.favoriteModels.filter { it in validModelIds }.distinct(),
        searchServices = settings.searchServices
            .filterNot {
                @Suppress("DEPRECATION")
                it is SearchServiceOptions.RikkaHubOptions
            }
            .ifEmpty { listOf(SearchServiceOptions.DEFAULT) },
        mediaGenerationProviders = settings.mediaGenerationProviders
            .distinctBy { it.id }
            .mapNotNull { media ->
                val linkedId = media.linkedProviderId ?: return@mapNotNull media
                val source = validApiKeyProviderById[linkedId] ?: return@mapNotNull null
                val sourceModelIds = source.models.mapTo(HashSet()) { it.id }
                media.copyProvider(
                    models = media.models.filter { it.linkedModelId == null || it.linkedModelId in sourceModelIds }
                )
            },
    )
}

// 把取值收回合法范围，比如删掉搜索服务后选中的下标可能越界
private fun Settings.withValuesInRange(): Settings = copy(
    searchServiceSelected = searchServiceSelected.coerceIn(0, (searchServices.size - 1).coerceAtLeast(0)),
    autoCompressThreshold = autoCompressThreshold.coerceIn(AUTO_COMPRESS_THRESHOLD_RANGE),
)

/** 自动压缩触发比例的可选范围，设置页的滑块也用它 */
val AUTO_COMPRESS_THRESHOLD_RANGE = 0.5f..0.95f
