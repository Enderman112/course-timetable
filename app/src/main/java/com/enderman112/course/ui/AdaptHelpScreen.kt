package com.enderman112.course.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.enderman112.course.AppViewModel
import kotlinx.coroutines.launch

/**
 * 未适配学校的帮助入口：只在本机生成脱敏后的反馈文本（可选附带用户自行检查过的截图）。
 * App 不自动上传任何内容；由用户在系统分享面板中选择接收方。
 */
@Composable
fun AdaptHelpScreen(viewModel: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var systemType by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var html by remember { mutableStateOf<String?>(null) }
    var htmlError by remember { mutableStateOf<String?>(null) }
    var screenshotUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var includeScreenshot by rememberSaveable { mutableStateOf(true) }
    var screenshotChecked by rememberSaveable { mutableStateOf(false) }
    var report by remember { mutableStateOf<String?>(null) }
    var generating by remember { mutableStateOf(false) }

    val screenshotUri = screenshotUriString?.let { Uri.parse(it) }
    val htmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            htmlError = null
            viewModel.readAdapterHelpHtml(uri) { loaded, error ->
                if (loaded != null) {
                    html = loaded
                    report = null
                } else {
                    htmlError = error ?: "HTML 读取失败"
                }
            }
        }
    }
    val screenshotLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            screenshotUriString = uri.toString()
            includeScreenshot = true
            screenshotChecked = false
            report = null
        }
    }
    val hasMaterial = html != null
    val attachScreenshot = screenshotUri != null && includeScreenshot && screenshotChecked
    val canGenerate = systemType.isNotBlank() && (hasMaterial || attachScreenshot) && !generating

    fun share(reportText: String, withScreenshot: Uri?) {
        val shareIntent = if (withScreenshot != null) {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_SUBJECT, "课表适配反馈")
                putExtra(Intent.EXTRA_TEXT, reportText)
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(withScreenshot))
                clipData = ClipData.newUri(context.contentResolver, "课表页截图", withScreenshot)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "课表适配反馈")
                putExtra(Intent.EXTRA_TEXT, reportText)
            }
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "分享课表适配反馈"))
        }.onFailure {
            Toast.makeText(context, "没有可用分享应用，请先复制报告文本", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = { PageTopBar(title = "适配帮助", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        Column(
            modifier = Modifier
                .padding(inner)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            InfoBanner(
                text = "只内置了当前学校的教务适配。其他学校可以在这里生成脱敏材料，由你选择方式分享给适配维护者。App 不会自动上传；请不要提交 Cookie、密码或完整敏感 URL。",
            )

            SectionCard {
                Text("1. 学校教务系统", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = systemType,
                    onValueChange = {
                        systemType = it.take(80)
                        report = null
                    },
                    label = { Text("系统类型") },
                    placeholder = { Text("如：正方教务新版、强智教务、URP、未知") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        description = it.take(1200)
                        report = null
                    },
                    label = { Text("页面说明（可选）") },
                    placeholder = { Text("例如：登录后从哪个菜单进入课表、表格里的周次格式、哪里需要调课信息…") },
                    supportingText = { Text("只描述页面结构和异常；不要写账号、密码、Cookie 或完整网址。") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SectionCard {
                Text("2. 课表页材料：HTML 或截图", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "HTML 会在本机自动移除脚本、表单、链接、页面地址和课表标题中的姓名/学号；截图无法自动脱敏，需要你自行打码。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { htmlLauncher.launch(arrayOf("*/*")) }) {
                        Text(if (html == null) "选择课表 HTML 文件" else "更换 HTML 文件")
                    }
                    if (html != null) {
                        TextButton(onClick = {
                            html = null
                            htmlError = null
                            report = null
                        }) { Text("清除") }
                    }
                }
                html?.let {
                    Spacer(Modifier.height(4.dp))
                    StatusPill("已载入 HTML · ${it.length} 字符")
                }
                htmlError?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = {
                        screenshotLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                ) { Text(if (screenshotUri == null) "选择课表页截图" else "更换课表页截图") }
                if (screenshotUri != null) {
                    Spacer(Modifier.height(10.dp))
                    UriImagePreview(
                        uri = screenshotUri,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                        placeholder = "无法预览这张截图；仍可在打码确认后分享原图",
                        contentDescription = "待提交的课表页截图",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = includeScreenshot,
                            onCheckedChange = {
                                includeScreenshot = it
                                report = null
                            },
                        )
                        Text(
                            "反馈中包含这张截图",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            screenshotUriString = null
                            includeScreenshot = true
                            screenshotChecked = false
                            report = null
                        }) { Text("移除截图") }
                    }
                    if (includeScreenshot) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = screenshotChecked,
                                onCheckedChange = {
                                    screenshotChecked = it
                                    report = null
                                },
                            )
                            Text(
                                "我已检查截图，并遮挡/裁掉了姓名、学号、头像、完整网址等个人信息",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    generating = true
                    viewModel.buildAdapterHelpReport(
                        systemType = systemType,
                        description = description,
                        html = html,
                        screenshotIncluded = attachScreenshot,
                    ) { generated ->
                        generating = false
                        report = generated
                    }
                },
                enabled = canGenerate,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (generating) "正在生成…" else "生成脱敏报告") }
            if (!canGenerate && !generating) {
                Text(
                    text = "请填写系统类型，并提供 HTML 文件或已确认打码的截图。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            report?.let { reportText ->
                SectionCard {
                    Text("3. 报告预览", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "请发送前再检查一次。HTML 已自动脱敏；截图由你负责打码。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp),
                    ) {
                        SelectionContainer(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                        ) {
                            Text(
                                text = reportText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("课表适配报告", reportText)))
                                    Toast.makeText(context, "已复制完整报告", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("复制报告") }
                        Button(
                            onClick = {
                                share(reportText, screenshotUri?.takeIf { attachScreenshot })
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(if (attachScreenshot) "分享报告与截图" else "分享报告") }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "报告只包含脱敏文本；截图只有在已勾选打码确认时才会一并交给系统分享面板中的接收方。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
