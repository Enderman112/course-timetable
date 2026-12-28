package com.enderman112.course.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.enderman112.course.core.zf.ZfAdapterConfig

/**
 * 教务直连入口先选择学校，而不是直接打开某个学校的页面。
 * 已适配学校来自随包配置；未适配学校收敛到适配帮助或 BYO API，不把学校差异写进页面。
 */
@Composable
fun SchoolPickerScreen(
    schools: List<ZfAdapterConfig>,
    onBack: () -> Unit,
    onSchool: (ZfAdapterConfig) -> Unit,
    onAdaptHelp: () -> Unit,
    onByo: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("选择学校", onBack = onBack) },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Text("教务直连", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "先选择你的学校。登录方式、入口地址与课表页字段由各自学校的适配器配置决定。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            if (schools.isNotEmpty()) {
                InfoBanner(
                    text = "在应用内登录并打开个人课表查询页面。读取课表后仍会进入校对页，只有确认后才会写入本地。",
                    icon = Icons.Rounded.Lock,
                )
                Spacer(Modifier.height(16.dp))
                ScreenSectionTitle("已适配学校")
                Spacer(Modifier.height(8.dp))
                schools.forEachIndexed { index, school ->
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    SchoolAdapterCard(school = school, onClick = { onSchool(school) })
                }
            } else {
                InfoBanner(
                    text = "当前没有加载到可用的内置学校适配。你仍可使用用户 API 识别、文件导入、粘贴文本或手动添加。",
                    container = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Spacer(Modifier.height(22.dp))
            ScreenSectionTitle("没有找到你的学校？")
            Spacer(Modifier.height(8.dp))
            SectionCard(onClick = onAdaptHelp, padding = PaddingValues(14.dp)) {
                SchoolOptionRow(
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    title = "其他学校（未适配）",
                    subtitle = "提交脱敏后的课表页 HTML 或截图，帮助我们补充适配。",
                )
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(onClick = onByo, padding = PaddingValues(14.dp)) {
                SchoolOptionRow(
                    icon = Icons.Rounded.Key,
                    title = "用户 API 识别",
                    subtitle = "作为教务直连失败或未适配时的回退路径，只发送脱敏表格文字或你选择的截图。",
                )
            }
            Spacer(Modifier.height(16.dp))
            InfoBanner(
                text = "也可以使用文件导入、粘贴文本或手动添加。所有导入结果都会先进入同一个校对页。",
                icon = Icons.Rounded.Lock,
                container = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun SchoolAdapterCard(
    school: ZfAdapterConfig,
    onClick: () -> Unit,
) {
    SectionCard(onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Rounded.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        school.schoolName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill("已适配")
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    school.systemLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "第 1 周起始 ${school.firstWeekStartDate} · 应用内登录后打开个人课表查询",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
private fun SchoolOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        )
    }
}
