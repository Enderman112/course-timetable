package com.enderman112.course.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enderman112.course.AppViewModel
import com.enderman112.course.core.imports.ImportReview
import com.enderman112.course.core.imports.ImportSession
import com.enderman112.course.core.imports.ReviewEntry
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.ScheduleType
import com.enderman112.course.core.model.WeekSpec
import com.enderman112.course.core.model.weekdayLabel
import com.enderman112.course.core.settings.ApiPreset

@Composable
fun ImportScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onDirect: () -> Unit,
    onPaste: () -> Unit,
    onByo: () -> Unit,
    onManual: () -> Unit,
    onReview: () -> Unit,
) {
    val busy by viewModel.importBusy.collectAsStateWithLifecycle()
    val schools = viewModel.adapterConfigs
    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importFromFile(uri) {
                if (viewModel.importSession.value != null) onReview()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("导入课表", onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            Text(
                "从哪里开始？",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "所有来源都走同一条路：解析为草稿，然后进入校对页。只有你确认后，课程才会写入本地。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            InfoBanner(
                text = "预览阶段不会改动已有课程。无效项、重复项和时间冲突都会在校对页标出。",
                icon = Icons.Rounded.CheckCircle,
            )
            Spacer(Modifier.height(16.dp))
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
            }
            ImportOptionCard(
                icon = Icons.Rounded.Language,
                title = "教务直连",
                subtitle = when {
                    schools.isEmpty() -> "未加载教务适配配置；可使用文件、用户 API 或手动添加。"
                    schools.size == 1 -> "${schools.first().schoolName} · ${schools.first().systemLabel}。先选择学校，再进入应用内登录。"
                    else -> "已适配 ${schools.size} 所学校。先选择学校，再进入应用内登录。"
                },
                onClick = onDirect,
            )
            Spacer(Modifier.height(10.dp))
            ImportOptionCard(
                icon = Icons.Rounded.FileOpen,
                title = "文件导入",
                subtitle = "选择课表页 HTML、文本课表，或本 App 导出的 JSON 备份。",
                onClick = { fileLauncher.launch(arrayOf("*/*")) },
            )
            Spacer(Modifier.height(10.dp))
            ImportOptionCard(
                icon = Icons.Rounded.ContentPaste,
                title = "粘贴文本",
                subtitle = "粘贴可见课表文字或课程行；也可粘贴正方课表 HTML 在本机解析。",
                onClick = onPaste,
            )
            Spacer(Modifier.height(10.dp))
            ImportOptionCard(
                icon = Icons.Rounded.Key,
                title = "用户 API 识别",
                subtitle = "DeepSeek 或你配置的 OpenAI 兼容服务。只发送脱敏后的可见表格文本或所选截图。",
                onClick = onByo,
            )
            Spacer(Modifier.height(10.dp))
            ImportOptionCard(
                icon = Icons.Rounded.Add,
                title = "手动添加",
                subtitle = "直接录入一门课程，不经过解析，也不需要确认预览。",
                onClick = onManual,
            )
            Spacer(Modifier.height(16.dp))
            InfoBanner(
                text = "隐私：HTML 与文件解析都在本机完成。用户 API 路径不会发送 Cookie、密码、完整 HTML 或网址。",
                icon = Icons.Rounded.Lock,
                container = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun ImportOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    SectionCard(onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
fun PasteImportScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onReview: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("粘贴文本", onBack = onBack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 2.dp) {
                Button(
                    onClick = { viewModel.importPastedText(text) { onReview() } },
                    enabled = text.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .height(50.dp),
                ) { Text("生成校对预览") }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            InfoBanner(
                text = "支持纯文本课程行，也支持粘贴正方课表页 HTML（只在本机解析）。不会在这里调用任何外部 API。",
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("课表内容") },
                placeholder = {
                    Text(
                        "示例（课程行）：\n" +
                            "高等数学 周一 第1-2节 1-16周 张老师 教1-201\n\n" +
                            "也可以直接粘贴正方课表页 HTML 源码。",
                    )
                },
                minLines = 12,
                maxLines = 20,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "生成预览不会保存课程。请勿粘贴账号、密码或 Cookie。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun ByoImportScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onReview: () -> Unit,
    onManual: () -> Unit,
    onConfig: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val busy by viewModel.byoBusy.collectAsStateWithLifecycle()
    val failure by viewModel.byoError.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf("text") }
    var text by rememberSaveable { mutableStateOf("") }
    var imageUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val imageUri = imageUriString?.let { Uri.parse(it) }
    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            imageUriString = uri.toString()
            viewModel.clearByoError()
        }
    }
    val hasInput = if (mode == "text") text.isNotBlank() else imageUri != null
    val canSubmit = hasInput && hasKey && !busy
    val submit = {
        if (canSubmit) {
            if (mode == "text") {
                viewModel.recognizeByoText(text) { onReview() }
            } else {
                imageUri?.let { viewModel.recognizeByoImage(it) { onReview() } }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("用户 API 识别", onBack = onBack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onManual,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).height(50.dp),
                    ) { Text("手动编辑") }
                    Button(
                        onClick = submit,
                        enabled = canSubmit,
                        modifier = Modifier.weight(1.3f).height(50.dp),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(7.dp))
                        }
                        Text(if (busy) "识别中…" else "开始识别")
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoBanner(
                text = "这是教务直连失败或学校未适配时的回退路径。只发送课表页可见表格文本或你选择的一张截图；不发送 Cookie、密码、完整 HTML 或网址。",
                modifier = Modifier.padding(top = 2.dp),
            )

            SectionCard(
                container = MaterialTheme.colorScheme.surfaceContainerLow,
                padding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${if (settings.apiPreset == ApiPreset.DEEPSEEK) "DeepSeek" else "自定义兼容服务"} · ${settings.apiModel}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            if (hasKey) "API Key 已加密保存" else "尚未配置 API Key",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasKey) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (!hasKey) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onConfig, modifier = Modifier.fillMaxWidth()) {
                        Text("去配置 API Key")
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlineChip(
                    text = "可见表格文本",
                    selected = mode == "text",
                    onClick = {
                        mode = "text"
                        viewModel.clearByoError()
                    },
                )
                OutlineChip(
                    text = "课表截图",
                    selected = mode == "image",
                    onClick = {
                        mode = "image"
                        viewModel.clearByoError()
                    },
                )
            }

            if (mode == "text") {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        viewModel.clearByoError()
                    },
                    label = { Text("课表可见文本") },
                    placeholder = {
                        Text(
                            "例如：\n周一 第1-2节 1-16周 高等数学 张老师 教1-201\n周二 第3-4节 1-8,10-16双 大学英语 王老师 教2-105",
                        )
                    },
                    minLines = 9,
                    maxLines = 14,
                    supportingText = { Text("只粘贴页面中可见的表格文字；不要粘贴 HTML 源码、Cookie 或账号信息。") },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                UriImagePreview(
                    uri = imageUri,
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    placeholder = "尚未选择课表截图",
                    contentDescription = "待识别的课表截图预览",
                )
                OutlinedButton(
                    onClick = {
                        imageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (imageUri == null) "选择课表截图" else "更换截图")
                }
                Text(
                    "仅把这一张图片发送到你配置的识别服务。请先自行裁剪或打码学号、姓名、头像等敏感信息。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            failure?.let { problem ->
                SectionCard(
                    container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "识别未完成",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                problem.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                if (problem.canRetry) {
                                    "可以检查配置或网络后重试，也可以直接用下方“手动编辑”回退。"
                                } else {
                                    "可直接用下方“手动编辑”回退，不会丢失已填写内容。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun ImportReviewScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val session by viewModel.importSession.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val busy by viewModel.importBusy.collectAsStateWithLifecycle()
    var excludedIds by remember { mutableStateOf(emptySet<String>()) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showReplaceConfirm by remember { mutableStateOf(false) }

    val current = session
    if (current == null) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { PageTopBar("校对导入", onBack = onBack) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("没有待校对的导入", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    "草稿可能已确认、放弃或因进程被回收而丢失。请重新选择导入方式。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text("返回") }
            }
        }
        return
    }

    val review = current.review
    val selectedIds = review.validEntries
        .map { it.draftId }
        .filterNot { it in excludedIds }
        .toSet()
    val editingEntry = editingId?.let { id -> review.entries.firstOrNull { it.draftId == id } }
    val requestBack: () -> Unit = {
        if (busy) Unit else showDiscardDialog = true
    }

    BackHandler(enabled = !busy) { showDiscardDialog = true }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTopBar("校对导入", onBack = requestBack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    var replaceChoice by remember { mutableStateOf(false) }
                    BottomReviewBar(
                        selectedCount = selectedIds.size,
                        existingCount = current.existing.size,
                        busy = busy,
                        replaceChoice = replaceChoice,
                        onReplaceChoice = { replaceChoice = it },
                        onConfirm = {
                            if (replaceChoice && current.existing.isNotEmpty()) {
                                showReplaceConfirm = true
                            } else {
                                viewModel.confirmImport(
                                    selectedDraftIds = selectedIds,
                                    replaceExisting = false,
                                ) { onDone() }
                            }
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            InfoBanner(
                text = "以下只是预览，尚未写入本地。请检查课程、无效项、重复项和时间冲突；只有你确认后才会保存。",
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                icon = Icons.Rounded.CheckCircle,
            )
            Text(
                current.draft.sourceLabel.ifBlank { "导入草稿" },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(
                    text = "有效 ${review.validEntries.size}",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                StatusPill(
                    text = "无效 ${review.errorCount}",
                    container = if (review.errorCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (review.errorCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(
                    text = "重复 ${review.duplicateCount}",
                    container = if (review.duplicateCount > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (review.duplicateCount > 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(
                    text = "冲突 ${review.conflictCount}",
                    container = if (review.conflictCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (review.conflictCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(
                    text = "已选 ${selectedIds.size}",
                    container = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            if (review.entries.isNotEmpty()) {
                ScreenSectionTitle(
                    text = "解析出的课程",
                    trailing = "点选方框决定是否导入",
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            review.entries.forEachIndexed { index, entry ->
                ReviewEntryCard(
                    index = index,
                    entry = entry,
                    settings = settings,
                    checked = entry.valid && entry.draftId !in excludedIds,
                    onCheckedChange = { checked ->
                        excludedIds = if (checked) excludedIds - entry.draftId else excludedIds + entry.draftId
                    },
                    onEdit = { editingId = entry.draftId },
                    onDelete = {
                        if (editingId == entry.draftId) editingId = null
                        viewModel.removeImportCourse(entry.draftId)
                    },
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }

            if (review.issues.isNotEmpty()) {
                ScreenSectionTitle(
                    text = "无法解析的内容",
                    trailing = "${review.issues.size} 项 · 不会导入",
                    modifier = Modifier.padding(top = 4.dp),
                )
                SectionCard(
                    container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.3f),
                    padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    review.issues.forEachIndexed { index, issue ->
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    issue.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                if (issue.rawText.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        issue.rawText.take(260),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 16.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            TextButton(onClick = { viewModel.removeImportIssue(index) }) { Text("忽略") }
                        }
                        if (index != review.issues.lastIndex) {
                            Spacer(Modifier.height(6.dp))
                            HairlineDivider(Modifier.padding(0.dp))
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (review.entries.isEmpty() && review.issues.isEmpty()) {
                SectionCard(container = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)) {
                    Text(
                        "这次没有解析出任何课程或问题项。请返回并检查源文件/文本是否符合课表格式。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(18.dp))
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("放弃本次导入？") },
            text = { Text("这份草稿不会写入本地，已有课程不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        viewModel.discardImport()
                        onBack()
                    },
                ) { Text("放弃草稿", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("继续校对") }
            },
        )
    }

    if (showReplaceConfirm) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            title = { Text("替换现有课表？") },
            text = {
                Text(
                    "确认后将删除现有 ${current.existing.size} 门课程，只保留本次勾选的 ${selectedIds.size} 门。此操作不可撤销。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReplaceConfirm = false
                        viewModel.confirmImport(
                            selectedDraftIds = selectedIds,
                            replaceExisting = true,
                        ) { onDone() }
                    },
                ) { Text("确认替换", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirm = false }) { Text("取消") }
            },
        )
    }

    if (editingEntry != null) {
        Dialog(
            onDismissRequest = { if (!busy) editingId = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.95f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("修改导入项", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "只修改草稿，确认前不会写入本地",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { if (!busy) editingId = null },
                            enabled = !busy,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "关闭")
                        }
                    }
                    CourseEditorForm(
                        initial = editingEntry.original,
                        settings = settings,
                        submitLabel = "保存修改",
                        excludeDraftId = editingEntry.draftId,
                        conflictsFor = { candidate, excluded -> viewModel.findConflicts(candidate, excluded) },
                        onCancel = { if (!busy) editingId = null },
                        onSubmit = { updated ->
                            viewModel.updateImportCourse(editingEntry.draftId, updated)
                            editingId = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomReviewBar(
    selectedCount: Int,
    existingCount: Int,
    busy: Boolean,
    replaceChoice: Boolean,
    onReplaceChoice: (Boolean) -> Unit,
    onConfirm: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = replaceChoice,
            onCheckedChange = onReplaceChoice,
            enabled = existingCount > 0 && !busy,
        )
        Text(
            if (existingCount > 0) "导入前清空现有 $existingCount 门课程" else "当前没有已有课程，无需替换",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(2.dp))
    Button(
        onClick = onConfirm,
        enabled = selectedCount > 0 && !busy,
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(if (busy) "正在写入…" else "确认导入 $selectedCount 门课程")
    }
}

@Composable
private fun ReviewEntryCard(
    index: Int,
    entry: ReviewEntry,
    settings: com.enderman112.course.core.settings.AppSettings,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val course = entry.normalized ?: entry.original
    val title = course.name.trim().ifBlank { "第 ${index + 1} 项（未命名）" }
    val weeks = runCatching { WeekSpec.parse(course.weeks).canonical() }.getOrElse { course.weeks }
    val meta = buildString {
        append(weekdayLabel(course.dayOfWeek))
        append(" · 第${course.startPeriod}-${course.endPeriod}节")
        append(" · 第${weeks}周")
    }
    val time = periodTimeLabel(settings.periods, course.startPeriod, course.endPeriod)
    val people = listOfNotNull(
        course.teacher.takeIf { it.isNotBlank() }?.let { "教师 $it" },
        course.room.takeIf { it.isNotBlank() }?.let { "教室 $it" },
    ).joinToString(" · ")
    val hasError = !entry.valid
    val borderColor = when {
        hasError -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        entry.conflicts.isNotEmpty() -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        entry.duplicates.isNotEmpty() -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
    }

    SectionCard(
        modifier = modifier,
        container = if (hasError) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
        borderColor = borderColor,
        padding = PaddingValues(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (entry.valid) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.padding(top = 2.dp),
                )
            } else {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = "无效项",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (course.scheduleType != ScheduleType.REGULAR) {
                            Spacer(Modifier.height(4.dp))
                            StatusPill(
                                text = scheduleTypeLabel(course.scheduleType),
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        if (time.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                time,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (people.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                people,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (course.note.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "备注：${course.note}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Rounded.Edit, contentDescription = "编辑第 ${index + 1} 项")
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除第 ${index + 1} 项")
                        }
                    }
                }
                if (!entry.valid) {
                    Spacer(Modifier.height(8.dp))
                    entry.errors.forEach { error ->
                        Text(
                            "• $error",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    Text(
                        "点编辑修正后再导入，或删除这一项。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (entry.duplicates.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    entry.duplicates.forEach { text ->
                        Text(
                            "重复：$text",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                }
                if (entry.conflicts.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    entry.conflicts.forEach { text ->
                        Text(
                            "冲突：$text",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
