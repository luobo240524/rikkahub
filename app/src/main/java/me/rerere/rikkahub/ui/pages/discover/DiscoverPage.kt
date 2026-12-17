package me.rerere.rikkahub.ui.pages.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Earth
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * 「发现」聚合页：二期新功能的统一入口，后续功能都往这里加，顶栏收纳菜单不膨胀。
 * 条目与顶栏地球下拉共用 [discoverEntries]（同一份条目/显示条件/红点）。
 */
@Composable
fun DiscoverPage() {
    val navController = LocalNavController.current
    val badgeVm: SocialBadgeVM = koinViewModel()
    val settingsStore = koinInject<SettingsStore>()
    val setting by settingsStore.settingsFlow.collectAsStateWithLifecycle()
    val unreadCounts by badgeVm.unreadCounts.collectAsStateWithLifecycle()
    val timelineUnread by badgeVm.timelineUnread.collectAsStateWithLifecycle()

    fun unreadOf(type: String?): Int = when (type) {
        null -> 0
        "timeline" -> timelineUnread
        else -> unreadCounts.firstOrNull { it.targetType == type }?.cnt ?: 0
    }

    val entries = discoverEntries(setting.getCurrentAssistant())

    Scaffold(
        modifier = Modifier
            .fillMaxSize(),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding + PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 顶栏头随内容滚走(r278验收)
            item(key = "header") {
                SocialScrollHeader(
                    title = stringResource(R.string.discovery_title),
                    theme = null,
                    actions = { DiscoverThemeMenuButton() },
                )
            }
            item {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    entries.forEach { entry ->
                        item(
                            onClick = { navController.navigate(entry.screen) },
                            leadingContent = {
                                Icon(entry.icon, null, tint = MaterialTheme.colorScheme.primary)
                            },
                            headlineContent = { Text(entry.title) },
                            supportingContent = { Text(entry.description) },
                            trailingContent = {
                                if (entry.isNew) {
                                    NewTag()
                                } else {
                                    RedDot(unreadOf(entry.unreadType))
                                }
                            },
                        )
                    }
                }
            }
            item {
                // 预留位：后续功能(主题包/热力图等三期候选)往 CardGroup 里加
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(R.string.discovery_more_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    leadingContent = {
                        Icon(HugeIcons.Earth, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                )
            }
        }
    }
}

/** 8dp 红点(count>0 时显示) */
@Composable
private fun RedDot(count: Int) {
    if (count > 0) {
        Box(
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .size(8.dp)
                .background(MaterialTheme.colorScheme.error, CircleShape),
        )
    }
}

@Composable
private fun NewTag() {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
    ) {
        Text(
            text = "新",
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}
