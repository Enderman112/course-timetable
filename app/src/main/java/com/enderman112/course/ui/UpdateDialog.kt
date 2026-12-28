package com.enderman112.course.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enderman112.course.update.UpdateUiState
import com.enderman112.course.update.UpdateViewModel
import java.util.Locale

@Composable
fun UpdateDialogHost(viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onHostResume()
    }
    when (val current = state) {
        UpdateUiState.Idle -> Unit
        UpdateUiState.Checking -> AlertDialog(
            onDismissRequest = {},
            title = { Text("正在检查更新") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text("正在连接 GitHub Release…", Modifier.padding(start = 12.dp))
                }
            },
            confirmButton = {},
        )
        is UpdateUiState.Available -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("发现新版本 ${current.update.versionName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "当前 ${com.enderman112.course.BuildConfig.VERSION_NAME} → 新版本 ${current.update.versionName}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (current.update.notes.isNotBlank()) {
                        Text(
                            current.update.notes,
                            modifier = Modifier
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState()),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        "将从 GitHub Release 下载 APK（${formatBytes(current.update.apkSizeBytes)}），校验 SHA-256 与应用签名后交给系统安装。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(onClick = viewModel::startDownload) { Text("立即更新") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismiss) { Text("稍后") }
            },
        )
        is UpdateUiState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("正在下载 ${current.update.versionName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val percent = current.percent
                    if (percent == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("正在连接下载地址…", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("已完成 $percent% · ${formatBytes(current.update.apkSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "请保持网络连接；下载完成后会自动校验，然后打开系统安装界面让你确认。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::cancelDownload) { Text("取消下载") }
            },
        )
        is UpdateUiState.PermissionRequired -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("需要允许安装未知应用") },
            text = {
                Text("请在系统设置中允许“课表”安装应用，返回后会自动继续安装 ${current.update.versionName}。")
            },
            confirmButton = {
                Button(onClick = viewModel::openPermissionSettings) { Text("去授权") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismiss) { Text("稍后") }
            },
        )
        is UpdateUiState.UpToDate -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("检查更新") },
            text = { Text(current.message) },
            confirmButton = {
                TextButton(onClick = viewModel::dismiss) { Text("好的") }
            },
        )
        is UpdateUiState.Error -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("更新失败") },
            text = { Text(current.message) },
            confirmButton = {
                TextButton(onClick = viewModel::dismiss) { Text("知道了") }
            },
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "大小未知"
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
