package me.rerere.rikkahub.ui.pages.setting.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import me.rerere.ai.provider.CustomHeader
import me.rerere.ai.provider.ProviderSetting
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Package01
import me.rerere.mediagen.model.MediaGenerationModel
import me.rerere.mediagen.model.MediaKind
import me.rerere.mediagen.provider.MediaGenerationCustomHeader
import me.rerere.mediagen.provider.MediaGenerationProviderSetting
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.createDefaultMediaProvider
import me.rerere.rikkahub.data.datastore.detachFromLinkedProvider
import me.rerere.rikkahub.data.datastore.shouldUseCustomMediaBaseUrl
import me.rerere.rikkahub.ui.components.ui.AutoAIIcon
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.CardGroupValue
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceButtons
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceLabel
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TagType
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.pages.assistant.detail.CustomHeaders
import me.rerere.ui.components.RikkaConfirmDialog
import kotlin.reflect.KClass

val MediaGenerationProviderSetting.typeName: String
    @Composable get() = mediaProviderTypeName(this::class)

@Composable
fun mediaProviderTypeName(type: KClass<out MediaGenerationProviderSetting>): String = when (type) {
    MediaGenerationProviderSetting.OpenAI::class -> "OpenAI"
    MediaGenerationProviderSetting.Aliyun::class -> stringResource(R.string.media_provider_type_aliyun)
    MediaGenerationProviderSetting.Volcengine::class -> stringResource(R.string.media_provider_type_volcengine)
    MediaGenerationProviderSetting.MiniMax::class -> "MiniMax"
    MediaGenerationProviderSetting.OpenRouter::class -> "OpenRouter"
    MediaGenerationProviderSetting.ApiMart::class -> "APIMart"
    else -> "OpenAI"
}

val MediaKind.label: String
    @Composable get() = when (this) {
        MediaKind.IMAGE -> stringResource(R.string.media_kind_image)
        MediaKind.VIDEO -> stringResource(R.string.video)
    }

// 各分页共用：可滚动，底部留出悬浮工具栏的位置
@Composable
private fun ConfigureColumn(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 128.dp),
        content = content,
    )
}

@Composable
fun MediaGenerationProviderAdvancedConfigure(
    setting: MediaGenerationProviderSetting,
    linkedSource: ProviderSetting.ApiKey? = null,
    modifier: Modifier = Modifier,
    onValueChange: (MediaGenerationProviderSetting) -> Unit
) {
    ConfigureColumn(modifier) {
        if (linkedSource != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = "已自动继承「${linkedSource.name}」的自定义请求头；下方添加的同名请求头将覆盖原配置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                )
            }
        }
        CustomHeaders(
            headers = setting.customHeaders.map { CustomHeader(it.name, it.value) },
            onUpdate = { headers ->
                onValueChange(
                    setting.copyProvider(
                        customHeaders = headers.map { MediaGenerationCustomHeader(it.name, it.value) }
                    )
                )
            },
        )
    }
}

@Composable
fun MediaGenerationProviderBasicConfigure(
    setting: MediaGenerationProviderSetting,
    linkedSource: ProviderSetting.ApiKey? = null,
    modifier: Modifier = Modifier,
    onValueChange: (MediaGenerationProviderSetting) -> Unit
) {
    var showDetachDialog by remember { mutableStateOf(false) }

    ConfigureColumn(modifier) {
        if (linkedSource != null) {
            CardGroup {
                item(
                    leadingContent = {
                        AutoAIIcon(linkedSource.name, modifier = Modifier.size(40.dp))
                    },
                    headlineContent = {
                        Text(
                            text = "关联自「${linkedSource.name}」",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        Text("API Key 与自定义请求头实时同步，删除原提供商将联动删除此项")
                    },
                    trailingContent = {
                        TextButton(onClick = { showDetachDialog = true }) {
                            Text("解除关联")
                        }
                    },
                )
            }
        }

        CardGroup {
            // 类型在新建时选定，之后不能改
            item(
                headlineContent = { Text(stringResource(R.string.setting_media_page_provider_type)) },
                trailingContent = { CardGroupValue(setting.typeName) },
            )

            formItem(
                headlineContent = { Text(stringResource(R.string.setting_media_page_provider_name)) },
            ) {
                OutlinedTextField(
                    value = setting.name,
                    onValueChange = { onValueChange(setting.copyProvider(name = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }

            if (linkedSource != null) {
                item(
                    headlineContent = { Text("API Key") },
                    supportingContent = { Text("实时同步自「${linkedSource.name}」") },
                    trailingContent = {
                        Tag(type = if (linkedSource.apiKey.isNotBlank()) TagType.SUCCESS else TagType.WARNING) {
                            Text(if (linkedSource.apiKey.isNotBlank()) "已配置" else "未配置")
                        }
                    },
                )

                switchItem(
                    checked = setting.useCustomBaseUrl,
                    onCheckedChange = { checked ->
                        if (checked) {
                            val prefill = setting.baseUrl.ifBlank {
                                if (shouldUseCustomMediaBaseUrl(setting::class, linkedSource.baseUrl)) {
                                    createDefaultMediaProvider(setting::class).baseUrl
                                } else {
                                    linkedSource.baseUrl
                                }
                            }
                            onValueChange(setting.copyProvider(useCustomBaseUrl = true, baseUrl = prefill))
                        } else {
                            onValueChange(setting.copyProvider(useCustomBaseUrl = false))
                        }
                    },
                    supportingContent = {
                        Text(
                            if (setting.useCustomBaseUrl) {
                                "使用下方独立的媒体接口地址"
                            } else {
                                "实时同步自「${linkedSource.name}」"
                            }
                        )
                    },
                ) {
                    Text("自定义 Base URL")
                }

                if (setting.useCustomBaseUrl) {
                    formItem(headlineContent = { Text("Base URL") }) {
                        OutlinedTextField(
                            value = setting.baseUrl,
                            onValueChange = { onValueChange(setting.copyProvider(baseUrl = it.trim())) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                } else {
                    item(
                        headlineContent = { Text("Base URL") },
                        supportingContent = {
                            Text(
                                text = linkedSource.baseUrl.ifBlank { "未设置" },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            } else {
                formItem(headlineContent = { Text("API Key") }) {
                    OutlinedTextField(
                        value = setting.apiKey,
                        onValueChange = { onValueChange(setting.copyProvider(apiKey = it.trim())) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }

                formItem(headlineContent = { Text("Base URL") }) {
                    OutlinedTextField(
                        value = setting.baseUrl,
                        onValueChange = { onValueChange(setting.copyProvider(baseUrl = it.trim())) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }

            if (setting is MediaGenerationProviderSetting.Aliyun) {
                formItem(
                    headlineContent = { Text(stringResource(R.string.setting_media_page_workspace_id)) },
                    supportingContent = {
                        Text(
                            stringResource(
                                R.string.setting_media_page_workspace_id_desc,
                                MediaGenerationProviderSetting.Aliyun.WORKSPACE_PLACEHOLDER,
                            )
                        )
                    }
                ) {
                    OutlinedTextField(
                        value = setting.workspaceId,
                        onValueChange = { onValueChange(setting.copy(workspaceId = it.trim())) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }
    }

    if (linkedSource != null) {
        RikkaConfirmDialog(
            show = showDetachDialog,
            title = "解除关联",
            confirmText = stringResource(R.string.confirm),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                showDetachDialog = false
                onValueChange(detachFromLinkedProvider(setting, linkedSource))
            },
            onDismiss = { showDetachDialog = false },
        ) {
            Text("解除后将脱离「${linkedSource.name}」的同步，并保留当前 API Key、地址、请求头与模型作为独立媒体配置。")
        }
    }
}

@Composable
fun MediaGenerationProviderModelsConfigure(
    setting: MediaGenerationProviderSetting,
    linkedSource: ProviderSetting.ApiKey? = null,
    modifier: Modifier = Modifier,
    onValueChange: (MediaGenerationProviderSetting) -> Unit
) {
    val models = setting.models
    // 按枚举顺序排列，保证按钮组的顺序稳定
    val kinds = MediaKind.entries.filter { it in setting.supportedKinds }
    val sourceModelsById = remember(linkedSource) {
        linkedSource?.models?.associateBy { it.id }.orEmpty()
    }
    var showLinkedModelsPicker by remember { mutableStateOf(false) }

    fun updateModels(models: List<MediaGenerationModel>) {
        onValueChange(setting.copyProvider(models = models))
    }

    ConfigureColumn(modifier) {
        CardGroup {
            models.forEach { model ->
                val linkedSourceModel = model.linkedModelId?.let { sourceModelsById[it] }
                formItem {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (model.linkedModelId != null) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Tag(type = TagType.INFO) {
                                        Text("同步")
                                    }
                                    Text(
                                        text = linkedSourceModel?.displayName?.ifBlank { linkedSourceModel.modelId }
                                            ?: model.displayName.ifBlank { model.modelId },
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = linkedSourceModel?.modelId ?: model.modelId,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = model.modelId,
                                onValueChange = { value ->
                                    updateModels(
                                        models.map {
                                            if (it.id == model.id) model.copy(modelId = value.trim()) else it
                                        }
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text(stringResource(R.string.setting_media_page_model_id)) },
                                singleLine = true
                            )
                        }
                        IconButton(onClick = { updateModels(models.filter { it.id != model.id }) }) {
                            Icon(HugeIcons.Delete01, stringResource(R.string.delete))
                        }
                    }
                    // 只支持一种类型的厂商不需要选择
                    if (kinds.size > 1) {
                        ConnectedChoiceButtons(
                            options = kinds,
                            selected = model.kind,
                            onSelect = { kind ->
                                updateModels(models.map { if (it.id == model.id) model.copy(kind = kind) else it })
                            },
                        ) { kind, selected ->
                            ConnectedChoiceLabel(text = kind.label, selected = selected)
                        }
                    }
                }
            }

            if (linkedSource != null) {
                item(
                    onClick = { showLinkedModelsPicker = true },
                    headlineContent = { Text("从「${linkedSource.name}」选择模型") },
                    supportingContent = { Text("勾选已配置的模型，名称和 ID 保持同步") },
                    leadingContent = { CardGroupIcon(HugeIcons.Package01) },
                )
            }

            item(
                onClick = if (kinds.isNotEmpty()) {
                    { updateModels(models + MediaGenerationModel(modelId = "", kind = kinds.first())) }
                } else null,
                headlineContent = { Text(stringResource(R.string.setting_media_page_add_model)) },
                supportingContent = { Text(stringResource(R.string.setting_media_page_models_desc)) },
                leadingContent = { CardGroupIcon(HugeIcons.Add01) },
            )
        }
    }

    if (showLinkedModelsPicker && linkedSource != null) {
        LinkedProviderModelsPickerSheet(
            source = linkedSource,
            setting = setting,
            onConfirm = { updateModels(it) },
            onDismiss = { showLinkedModelsPicker = false },
        )
    }
}
