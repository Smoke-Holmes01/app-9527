package me.rerere.rikkahub.ui.pages.setting.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.filterByKeywords
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.mediagen.model.MediaGenerationModel
import me.rerere.mediagen.model.MediaKind
import me.rerere.mediagen.provider.MediaGenerationProviderSetting
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.MEDIA_PROVIDER_TYPES
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.createDefaultMediaProvider
import me.rerere.rikkahub.data.datastore.createLinkedMediaProvider
import me.rerere.rikkahub.data.datastore.inferMediaKind
import me.rerere.rikkahub.data.datastore.inferMediaProviderType
import me.rerere.rikkahub.data.datastore.linkableChatProviders
import me.rerere.rikkahub.data.datastore.shouldUseCustomMediaBaseUrl
import me.rerere.rikkahub.ui.components.ui.AutoAIIcon
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceButtons
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceLabel
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TagType
import me.rerere.rikkahub.ui.components.ui.cardGroupItemShape
import kotlin.reflect.KClass
import kotlin.uuid.Uuid

/**
 * 从已有聊天「提供商」一步创建动态联动媒体供应商的底部弹窗：
 * 1. 选择可联动的 API Key 提供商；
 * 2. 确认/微调媒体协议并勾选要同步的模型及其图像/视频类型。
 */
@Composable
internal fun LinkMediaProviderSheet(
    settings: Settings,
    onConfirm: (MediaGenerationProviderSetting) -> Unit,
    onDismiss: () -> Unit,
) {
    val linkableProviders = remember(settings.providers) { settings.linkableChatProviders() }
    var selectedProvider by remember { mutableStateOf<ProviderSetting.ApiKey?>(null) }
    var providerQuery by remember { mutableStateOf("") }

    var targetType by remember {
        mutableStateOf<KClass<out MediaGenerationProviderSetting>>(MediaGenerationProviderSetting.OpenAI::class)
    }
    var workspaceId by remember { mutableStateOf("") }
    var modelQuery by remember { mutableStateOf("") }
    var checkedKinds by remember { mutableStateOf<Map<Uuid, MediaKind>>(emptyMap()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val source = selectedProvider
            if (source == null) {
                SelectSourceProviderStep(
                    providers = linkableProviders,
                    query = providerQuery,
                    onQueryChange = { providerQuery = it },
                    onSelect = { provider ->
                        val inferred = inferMediaProviderType(provider)
                        val supported = createDefaultMediaProvider(inferred).supportedKinds
                        selectedProvider = provider
                        targetType = inferred
                        workspaceId = ""
                        modelQuery = ""
                        checkedKinds = provider.models
                            .filter { it.type == ModelType.IMAGE }
                            .associate { it.id to inferMediaKind(it, supported) }
                    },
                    onDismiss = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            } else {
                val supportedKinds = remember(targetType) {
                    MediaKind.entries.filter { it in createDefaultMediaProvider(targetType).supportedKinds }
                }
                ConfigureLinkedProviderStep(
                    source = source,
                    targetType = targetType,
                    supportedKinds = supportedKinds,
                    workspaceId = workspaceId,
                    modelQuery = modelQuery,
                    checkedKinds = checkedKinds,
                    onBackToSource = { selectedProvider = null },
                    onTypeChange = { newType ->
                        val newSupported = createDefaultMediaProvider(newType).supportedKinds
                        targetType = newType
                        checkedKinds = checkedKinds.mapValues { (modelId, oldKind) ->
                            if (oldKind in newSupported) {
                                oldKind
                            } else {
                                val model = source.models.find { it.id == modelId }
                                if (model != null) inferMediaKind(model, newSupported) else newSupported.first()
                            }
                        }
                    },
                    onWorkspaceIdChange = { workspaceId = it },
                    onModelQueryChange = { modelQuery = it },
                    onCheckedKindsChange = { checkedKinds = it },
                    onDismiss = onDismiss,
                    onConfirm = {
                        val selectedModels = source.models.mapNotNull { model ->
                            checkedKinds[model.id]?.let { kind -> model to kind }
                        }
                        onConfirm(createLinkedMediaProvider(source, targetType, selectedModels, workspaceId))
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 详情页「模型」Tab 使用：从已关联的聊天提供商中勾选并同步模型。 */
@Composable
internal fun LinkedProviderModelsPickerSheet(
    source: ProviderSetting.ApiKey,
    setting: MediaGenerationProviderSetting,
    onConfirm: (List<MediaGenerationModel>) -> Unit,
    onDismiss: () -> Unit,
) {
    val supportedKinds = remember(setting) {
        MediaKind.entries.filter { it in setting.supportedKinds }
    }
    var query by remember { mutableStateOf("") }
    var checkedKinds by remember(setting) {
        mutableStateOf(
            setting.models
                .mapNotNull { model -> model.linkedModelId?.let { it to model.kind } }
                .toMap()
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "从「${source.name}」选择模型",
                style = MaterialTheme.typography.titleLarge,
            )

            LinkedModelsPickerContent(
                models = source.models,
                supportedKinds = supportedKinds,
                query = query,
                onQueryChange = { query = it },
                checkedKinds = checkedKinds,
                onCheckedKindsChange = { checkedKinds = it },
                modifier = Modifier.weight(1f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = {
                        val existingByLinkedId = setting.models
                            .filter { it.linkedModelId != null }
                            .associateBy { it.linkedModelId!! }
                        val syncedModels = source.models.mapNotNull { chatModel ->
                            val kind = checkedKinds[chatModel.id] ?: return@mapNotNull null
                            val existing = existingByLinkedId[chatModel.id]
                            existing?.copy(
                                modelId = chatModel.modelId,
                                displayName = chatModel.displayName,
                                kind = kind,
                            ) ?: MediaGenerationModel(
                                modelId = chatModel.modelId,
                                kind = kind,
                                displayName = chatModel.displayName,
                                linkedModelId = chatModel.id,
                            )
                        }
                        val manualModels = setting.models.filter { it.linkedModelId == null }
                        onConfirm(syncedModels + manualModels)
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.confirm))
                }
            }
        }
    }
}

@Composable
private fun SelectSourceProviderStep(
    providers: List<ProviderSetting.ApiKey>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelect: (ProviderSetting.ApiKey) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = remember(providers, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            providers
        } else {
            providers.filter {
                it.name.contains(keyword, ignoreCase = true) ||
                    it.baseUrl.contains(keyword, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "从已有提供商关联",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "选择支持 API Key 的提供商，动态同步密钥、请求头与模型",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (providers.size > 4 || query.isNotEmpty()) {
            SearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "搜索提供商名称或地址",
            )
        }

        if (filtered.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (providers.isEmpty()) {
                            "暂无可关联的提供商（支持 OpenAI / Claude 类型）"
                        } else {
                            "没有匹配的提供商"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                itemsIndexed(filtered, key = { _, item -> item.id }) { index, provider ->
                    val inferredType = remember(provider.baseUrl, provider.name) {
                        inferMediaProviderType(provider)
                    }
                    Surface(
                        onClick = { onSelect(provider) },
                        shape = cardGroupItemShape(index, filtered.size),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AutoAIIcon(
                                name = provider.name,
                                modifier = Modifier.size(40.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = provider.name,
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = provider.baseUrl.ifBlank { "未设置 Base URL" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Tag(type = if (provider.apiKey.isNotBlank()) TagType.SUCCESS else TagType.WARNING) {
                                        Text(if (provider.apiKey.isNotBlank()) "已配置 Key" else "未配置 Key")
                                    }
                                    Tag(type = TagType.DEFAULT) {
                                        Text("${provider.models.size} 模型")
                                    }
                                    Tag(type = TagType.INFO) {
                                        Text(mediaProviderTypeName(inferredType))
                                    }
                                }
                            }
                            Icon(HugeIcons.ArrowRight01, contentDescription = null)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

@Composable
private fun ConfigureLinkedProviderStep(
    source: ProviderSetting.ApiKey,
    targetType: KClass<out MediaGenerationProviderSetting>,
    supportedKinds: List<MediaKind>,
    workspaceId: String,
    modelQuery: String,
    checkedKinds: Map<Uuid, MediaKind>,
    onBackToSource: () -> Unit,
    onTypeChange: (KClass<out MediaGenerationProviderSetting>) -> Unit,
    onWorkspaceIdChange: (String) -> Unit,
    onModelQueryChange: (String) -> Unit,
    onCheckedKindsChange: (Map<Uuid, MediaKind>) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val usesCustomBaseUrl = remember(targetType, source.baseUrl) {
        shouldUseCustomMediaBaseUrl(targetType, source.baseUrl)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBackToSource) {
                Icon(HugeIcons.ArrowLeft01, contentDescription = stringResource(R.string.back))
            }
            Text(
                text = "配置关联媒体供应商",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "source_summary") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AutoAIIcon(name = source.name, modifier = Modifier.size(36.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = source.baseUrl.ifBlank { "未设置 Base URL" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = onBackToSource) {
                            Text("更换")
                        }
                    }
                }
            }

            item(key = "protocol") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.setting_media_page_provider_type),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MEDIA_PROVIDER_TYPES.forEach { type ->
                            FilterChip(
                                selected = targetType == type,
                                onClick = { onTypeChange(type) },
                                label = { Text(mediaProviderTypeName(type)) },
                            )
                        }
                    }
                }
            }

            if (usesCustomBaseUrl) {
                item(key = "endpoint_hint") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "API Key 与请求头将实时同步自「${source.name}」；媒体接口地址将使用${mediaProviderTypeName(targetType)}专用地址（可在详情页调整）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                        )
                    }
                }
            }

            if (targetType == MediaGenerationProviderSetting.Aliyun::class) {
                item(key = "workspace_id") {
                    OutlinedTextField(
                        value = workspaceId,
                        onValueChange = { onWorkspaceIdChange(it.trim()) },
                        label = { Text(stringResource(R.string.setting_media_page_workspace_id)) },
                        supportingText = {
                            Text(
                                stringResource(
                                    R.string.setting_media_page_workspace_id_desc,
                                    MediaGenerationProviderSetting.Aliyun.WORKSPACE_PLACEHOLDER,
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            }

            item(key = "models_picker") {
                LinkedModelsPickerHeader(
                    models = source.models,
                    supportedKinds = supportedKinds,
                    query = modelQuery,
                    onQueryChange = onModelQueryChange,
                    checkedKinds = checkedKinds,
                    onCheckedKindsChange = onCheckedKindsChange,
                )
            }

            val filteredModels = source.models.filterByKeywords(modelQuery)
            if (source.models.isEmpty()) {
                item(key = "models_empty") {
                    Text(
                        text = "该提供商暂无模型，创建后可在详情页手动添加模型。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (filteredModels.isEmpty()) {
                item(key = "models_no_match") {
                    Text(
                        text = "没有匹配的模型",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                itemsIndexed(filteredModels, key = { _, model -> model.id }) { index, model ->
                    SelectableLinkedModelRow(
                        model = model,
                        supportedKinds = supportedKinds,
                        selectedKind = checkedKinds[model.id],
                        shape = cardGroupItemShape(index, filteredModels.size),
                        onToggle = { checked ->
                            onCheckedKindsChange(
                                if (checked) {
                                    checkedKinds + (model.id to inferMediaKind(model, supportedKinds.toSet()))
                                } else {
                                    checkedKinds - model.id
                                }
                            )
                        },
                        onKindChange = { kind ->
                            onCheckedKindsChange(checkedKinds + (model.id to kind))
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
            Button(onClick = onConfirm) {
                Text("完成创建")
            }
        }
    }
}

@Composable
private fun LinkedModelsPickerContent(
    models: List<Model>,
    supportedKinds: List<MediaKind>,
    query: String,
    onQueryChange: (String) -> Unit,
    checkedKinds: Map<Uuid, MediaKind>,
    onCheckedKindsChange: (Map<Uuid, MediaKind>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = remember(models, query) { models.filterByKeywords(query) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LinkedModelsPickerHeader(
            models = models,
            supportedKinds = supportedKinds,
            query = query,
            onQueryChange = onQueryChange,
            checkedKinds = checkedKinds,
            onCheckedKindsChange = onCheckedKindsChange,
        )

        if (filtered.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (models.isEmpty()) "原提供商暂无模型" else "没有匹配的模型",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                itemsIndexed(filtered, key = { _, model -> model.id }) { index, model ->
                    SelectableLinkedModelRow(
                        model = model,
                        supportedKinds = supportedKinds,
                        selectedKind = checkedKinds[model.id],
                        shape = cardGroupItemShape(index, filtered.size),
                        onToggle = { checked ->
                            onCheckedKindsChange(
                                if (checked) {
                                    checkedKinds + (model.id to inferMediaKind(model, supportedKinds.toSet()))
                                } else {
                                    checkedKinds - model.id
                                }
                            )
                        },
                        onKindChange = { kind ->
                            onCheckedKindsChange(checkedKinds + (model.id to kind))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkedModelsPickerHeader(
    models: List<Model>,
    supportedKinds: List<MediaKind>,
    query: String,
    onQueryChange: (String) -> Unit,
    checkedKinds: Map<Uuid, MediaKind>,
    onCheckedKindsChange: (Map<Uuid, MediaKind>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "选择已有模型 (${checkedKinds.size}/${models.size})",
                style = MaterialTheme.typography.titleSmall,
            )
            if (models.isNotEmpty()) {
                val allChecked = models.all { it.id in checkedKinds }
                TextButton(
                    onClick = {
                        onCheckedKindsChange(
                            if (allChecked) {
                                emptyMap()
                            } else {
                                models.associate { model ->
                                    model.id to (checkedKinds[model.id] ?: inferMediaKind(model, supportedKinds.toSet()))
                                }
                            }
                        )
                    }
                ) {
                    Text(if (allChecked) "清空" else "全选")
                }
            }
        }
        if (models.size > 4 || query.isNotEmpty()) {
            SearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "搜索模型 ID 或名称",
            )
        }
    }
}

@Composable
private fun SelectableLinkedModelRow(
    model: Model,
    supportedKinds: List<MediaKind>,
    selectedKind: MediaKind?,
    shape: androidx.compose.ui.graphics.Shape,
    onToggle: (Boolean) -> Unit,
    onKindChange: (MediaKind) -> Unit,
) {
    val checked = selectedKind != null
    Surface(
        onClick = { onToggle(!checked) },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = onToggle,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = model.displayName.ifBlank { model.modelId },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (model.displayName.isNotBlank() && model.displayName != model.modelId) {
                        Text(
                            text = model.modelId,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (checked && supportedKinds.size == 1) {
                    Tag(type = TagType.INFO) {
                        Text(supportedKinds.single().label)
                    }
                }
            }

            if (checked && supportedKinds.size > 1 && selectedKind != null) {
                ConnectedChoiceButtons(
                    options = supportedKinds,
                    selected = selectedKind,
                    onSelect = onKindChange,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    minHeight = 36.dp,
                ) { kind, isSelected ->
                    ConnectedChoiceLabel(text = kind.label, selected = isSelected)
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(HugeIcons.Search01, contentDescription = null) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(HugeIcons.Cancel01, contentDescription = null)
                }
            }
        } else {
            null
        },
        singleLine = true,
    )
}
