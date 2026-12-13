package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.Code
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.GlobalSearch
import me.rerere.hugeicons.stroke.ImageToVideo
import me.rerere.hugeicons.stroke.SmartPhone01
import me.rerere.rikkahub.BuildConfig
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.drawAppLogo
import me.rerere.rikkahub.ui.components.ui.rememberAppLogoLayers
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus

@Composable
fun SettingAboutPage() {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val navController = LocalNavController.current
    val logoLayers = rememberAppLogoLayers()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.about_page_title))
                },
                navigationIcon = {
                    BackButton()
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val appName = stringResource(R.string.app_name)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .semantics { contentDescription = appName }
                            .clip(MaterialShapes.Cookie12Sided.toShape())
                            .drawAppLogo(logoLayers)
                    )

                    Text(
                        text = appName,
                        style = MaterialTheme.typography.headlineLargeEmphasized.copy(
                            fontWeight = FontWeight.Black,
                        ),
                    )
                    Text(
                        text = "轻量专注的 AI 对话与创作助手",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                val containerColor = MaterialTheme.colorScheme.primaryContainer
                val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                CardGroup {
                    item(
                        modifier = Modifier.combinedClickable(
                            onClick = {},
                            onLongClick = { navController.navigate(Screen.Debug) },
                        ),
                        leadingContent = {
                            CardGroupIcon(HugeIcons.Code, containerColor = containerColor, contentColor = contentColor)
                        },
                        supportingContent = {
                            Text("${BuildConfig.VERSION_NAME} / ${BuildConfig.VERSION_CODE}")
                        },
                        headlineContent = { Text(stringResource(R.string.about_page_version)) },
                    )
                    item(
                        leadingContent = {
                            CardGroupIcon(HugeIcons.SmartPhone01, containerColor = containerColor, contentColor = contentColor)
                        },
                        supportingContent = {
                            Text("${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} / Android ${android.os.Build.VERSION.RELEASE} / SDK ${android.os.Build.VERSION.SDK_INT}")
                        },
                        headlineContent = { Text(stringResource(R.string.about_page_system)) },
                    )
                }
            }

            item {
                val containerColor = MaterialTheme.colorScheme.tertiaryContainer
                val contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                CardGroup(
                    title = { Text("核心功能") },
                ) {
                    item(
                        leadingContent = {
                            CardGroupIcon(HugeIcons.BubbleChat, containerColor = containerColor, contentColor = contentColor)
                        },
                        headlineContent = { Text("多模型对话与记忆") },
                        supportingContent = {
                            Text("支持 OpenAI、Google、Claude、DeepSeek 及自定义/订阅接入，支持助手隔离与记忆整理")
                        },
                    )
                    item(
                        leadingContent = {
                            CardGroupIcon(HugeIcons.GlobalSearch, containerColor = containerColor, contentColor = contentColor)
                        },
                        headlineContent = { Text("联网搜索与工具扩展") },
                        supportingContent = {
                            Text("支持多引擎联网搜索、MCP 服务器、Agent Skills 与本地工作区/终端")
                        },
                    )
                    item(
                        leadingContent = {
                            CardGroupIcon(HugeIcons.ImageToVideo, containerColor = containerColor, contentColor = contentColor)
                        },
                        headlineContent = { Text("媒体创作") },
                        supportingContent = {
                            Text("支持图片与视频生成，并可直接关联已有模型提供商配置")
                        },
                    )
                    item(
                        leadingContent = {
                            CardGroupIcon(HugeIcons.Database02, containerColor = containerColor, contentColor = contentColor)
                        },
                        headlineContent = { Text("文档解析与本地备份") },
                        supportingContent = {
                            Text("支持 PDF/Word/PPT/EPUB 解析，以及本地 ZIP 完整备份恢复与第三方记录导入")
                        },
                    )
                }
            }
        }
    }
}
