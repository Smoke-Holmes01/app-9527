package me.rerere.rikkahub.ui.components.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Puzzle
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.skills.SkillManager
import me.rerere.rikkahub.data.skills.SkillMetadata
import me.rerere.rikkahub.ui.components.ai.ExtensionEmptyState
import me.rerere.rikkahub.ui.components.ai.SkillsContent
import org.koin.compose.koinInject

@Composable
fun ExtensionSelector(
    modifier: Modifier = Modifier,
    assistant: Assistant,
    onUpdate: (Assistant) -> Unit,
    onNavigateToSkills: () -> Unit = {},
) {
    val skillManager: SkillManager = koinInject()
    var skills by remember { mutableStateOf<List<SkillMetadata>>(emptyList()) }

    LaunchedEffect(Unit) {
        // 打开扩展面板时清理运行时被删除的技能（残留的 enabledSkills 引用），
        // prune 顺带返回现存技能列表，避免重复读盘
        skills = skillManager.pruneOrphanedEnabledSkills()
    }

    Column(
        modifier = modifier,
    ) {
        if (skills.isNotEmpty()) {
            SkillsContent(
                modifier = Modifier.fillMaxSize(),
                skills = skills,
                enabledSkills = assistant.enabledSkills,
                onToggle = { name, checked ->
                    val newSkills = if (checked) {
                        assistant.enabledSkills + name
                    } else {
                        assistant.enabledSkills - name
                    }
                    onUpdate(assistant.copy(enabledSkills = newSkills))
                },
                onManage = onNavigateToSkills,
            )
        } else {
            ExtensionEmptyState(
                message = stringResource(R.string.extension_selector_skills_empty),
                buttonText = stringResource(R.string.extension_selector_go_to_skills),
                onAction = onNavigateToSkills,
                icon = HugeIcons.Puzzle,
            )
        }
    }
}
