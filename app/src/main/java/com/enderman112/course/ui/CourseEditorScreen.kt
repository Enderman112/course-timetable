package com.enderman112.course.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enderman112.course.AppViewModel
import com.enderman112.course.core.model.Course

/**
 * 手动新增/编辑课程的页面。保存和删除都会更新 Room，并由 AppViewModel 刷新桌面小组件快照。
 */
@Composable
fun CourseEditorScreen(
    viewModel: AppViewModel,
    courseId: Long,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    val editing = if (courseId > 0L) courses.firstOrNull { it.id == courseId } else null
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (courseId > 0L && editing == null) {
        Scaffold(
            topBar = { PageTopBar(title = "编辑课程", onBack = onBack) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { inner ->
            Column(
                modifier = Modifier
                    .padding(inner)
                    .padding(24.dp),
            ) {
                Text(
                    "正在读取课程… 如果课程已被删除，请返回课表。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val initial = editing ?: remember { Course() }
    Scaffold(
        topBar = {
            PageTopBar(
                title = if (editing != null) "编辑课程" else "添加课程",
                onBack = onBack,
                actions = {
                    if (editing != null) {
                        TextButton(onClick = { showDeleteConfirm = true }) {
                            Text("删除", color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        CourseEditorForm(
            initial = initial,
            settings = settings,
            submitLabel = if (editing != null) "保存修改" else "保存课程",
            conflictsFor = { candidate, excludeDraftId ->
                viewModel.findConflicts(candidate, excludeDraftId)
            },
            onCancel = onBack,
            onSubmit = { updated ->
                viewModel.saveManualCourse(updated) { onBack() }
            },
            modifier = Modifier
                .padding(inner)
                .fillMaxSize(),
        )
    }

    if (showDeleteConfirm && editing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除这门课程？") },
            text = {
                Text("《${editing.name.ifBlank { "未命名课程" }}》将从当前课表中移除，桌面小组件也会同步更新。此操作无法撤销。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteCourse(editing.id) { onBack() }
                }) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            },
        )
    }
}
