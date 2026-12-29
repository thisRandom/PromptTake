package app.prompttake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.PromptProject
import app.prompttake.ScriptParser
import app.prompttake.ScriptSegment
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * 编辑已有分镜或新建分镜弹窗（原生 Miuix WindowDialog + TextField）。
 */
@Composable
fun EditSegmentDialog(
    visible: Boolean,
    editingSegment: ScriptSegment?,
    suggestedName: String,
    existingNames: Set<String>,
    hasRecording: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, text: String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var retainedSegment by remember { mutableStateOf(editingSegment) }
    var retainedHasRecording by remember { mutableStateOf(hasRecording) }
    if (visible) {
        retainedSegment = editingSegment
        retainedHasRecording = hasRecording
    }

    val activeSegment = retainedSegment
    val isCreate = activeSegment == null
    var nameInput by remember { mutableStateOf(editingSegment?.name ?: suggestedName) }
    var textInput by remember { mutableStateOf(editingSegment?.text ?: "") }

    LaunchedEffect(visible, editingSegment?.id) {
        if (visible) {
            nameInput = editingSegment?.name ?: suggestedName
            textInput = editingSegment?.text ?: ""
        }
    }

    val sanitized = ScriptParser.sanitizeSegmentName(nameInput)
    val isDuplicate = sanitized.isNotEmpty() &&
        (activeSegment == null || !sanitized.equals(activeSegment.name, ignoreCase = true)) &&
        existingNames.any { it.equals(sanitized, ignoreCase = true) }
    val hasText = textInput.trim().isNotEmpty()
    val isValid = sanitized.isNotEmpty() && !isDuplicate && hasText
    val colors = MiuixTheme.colorScheme

    val nameNotice = when {
        sanitized.isEmpty() -> "镜名不能为空"
        isDuplicate -> "已存在同名分镜"
        !isCreate && retainedHasRecording && sanitized != activeSegment.name ->
            "将同步重命名为 $sanitized.m4a"
        else -> null
    }

    WindowDialog(
        show = visible,
        title = if (isCreate) "新建分镜" else "编辑分镜",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiuixTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = "镜名",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (nameNotice != null) {
                MiuixText(
                    text = nameNotice,
                    fontSize = 12.sp,
                    color = if (sanitized.isEmpty() || isDuplicate) RecordRed else colors.onSurfaceVariantSummary
                )
            }

            MiuixTextField(
                value = textInput,
                onValueChange = { textInput = it },
                label = "台词内容",
                minLines = 5,
                maxLines = 9,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MiuixTextButton(
                    text = "取消",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier
                        .weight(1f)
                        .pressBounce()
                )
                MiuixTextButton(
                    text = if (isCreate) "添加" else "保存",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onConfirm(sanitized, textInput.trim())
                    },
                    enabled = isValid,
                    colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier
                        .weight(1f)
                        .pressBounce(enabled = isValid)
                )
            }
        }
    }
}

/**
 * 重命名项目弹窗（原生 Miuix WindowDialog）。
 */
@Composable
fun RenameProjectDialog(
    visible: Boolean,
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var input by remember { mutableStateOf(currentName) }
    LaunchedEffect(visible, currentName) {
        if (visible) {
            input = currentName
        }
    }
    val sanitized = ScriptParser.sanitizeProjectName(input)

    WindowDialog(
        show = visible,
        title = "重命名项目",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiuixTextField(
                value = input,
                onValueChange = { input = it },
                label = "项目名称",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (sanitized.isEmpty()) {
                MiuixText(
                    text = "名称不能为空",
                    fontSize = 12.sp,
                    color = RecordRed
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MiuixTextButton(
                    text = "取消",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier
                        .weight(1f)
                        .pressBounce()
                )
                MiuixTextButton(
                    text = "确定",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onConfirm(sanitized)
                    },
                    enabled = sanitized.isNotEmpty(),
                    colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier
                        .weight(1f)
                        .pressBounce(enabled = sanitized.isNotEmpty())
                )
            }
        }
    }
}

/**
 * 打包分享弹窗（原生 Miuix WindowDialog）。
 */
@Composable
fun ExportZipDialog(
    visible: Boolean,
    projectName: String,
    totalSegments: Int,
    recordedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (zipBaseName: String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var nameInput by remember { mutableStateOf(ScriptParser.defaultZipBaseName(projectName)) }
    LaunchedEffect(visible, projectName) {
        if (visible) {
            nameInput = ScriptParser.defaultZipBaseName(projectName)
        }
    }
    val sanitized = ScriptParser.sanitizeZipName(nameInput)
    val summary = if (recordedCount == 0) {
        "暂无录音，仅导出稿件"
    } else {
        "含全文稿件与 $recordedCount 个录音"
    }

    WindowDialog(
        show = visible,
        title = "打包分享",
        summary = summary,
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiuixTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = "压缩包名称",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (sanitized.isEmpty()) {
                MiuixText(
                    text = "名称不能为空或含非法字符",
                    fontSize = 12.sp,
                    color = RecordRed
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MiuixTextButton(
                    text = "取消",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier
                        .weight(1f)
                        .pressBounce()
                )
                MiuixTextButton(
                    text = if (recordedCount == 0) "导出稿件" else "打包分享",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onConfirm(sanitized)
                    },
                    enabled = sanitized.isNotEmpty(),
                    colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier
                        .weight(1f)
                        .pressBounce(enabled = sanitized.isNotEmpty())
                )
            }
        }
    }
}

/**
 * 删除项目确认弹窗（明确警告会同时删除项目下全部录音文件）。
 */
@Composable
fun DeleteProjectDialog(
    project: PromptProject?,
    recordedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (PromptProject) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var retainedProject by remember { mutableStateOf(project) }
    var retainedRecordedCount by remember { mutableStateOf(recordedCount) }
    if (project != null) {
        retainedProject = project
        retainedRecordedCount = recordedCount
    }

    val display = retainedProject
    val summary = if (retainedRecordedCount > 0) {
        "将删除「${display?.name.orEmpty()}」及该项目下的全部 $retainedRecordedCount 个录音文件，删除后无法恢复。"
    } else {
        "将删除「${display?.name.orEmpty()}」及该项目文件夹中的全部录音文件，删除后无法恢复。"
    }

    WindowDialog(
        show = project != null,
        title = "删除项目",
        summary = summary,
        onDismissRequest = onDismiss
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MiuixTextButton(
                text = "取消",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDismiss()
                },
                colors = MiuixButtonDefaults.textButtonColors(),
                modifier = Modifier
                    .weight(1f)
                    .pressBounce()
            )
            MiuixTextButton(
                text = "删除项目",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    display?.let(onConfirm)
                },
                colors = MiuixButtonDefaults.textButtonColors(
                    color = RecordRed,
                    textColor = Color.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .pressBounce()
            )
        }
    }
}

/**
 * 删除单条分镜确认弹窗（原生 Miuix WindowDialog）。
 */
@Composable
fun DeleteSegmentDialog(
    segment: ScriptSegment?,
    hasRecording: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (ScriptSegment) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var retainedSegment by remember { mutableStateOf(segment) }
    var retainedHasRecording by remember { mutableStateOf(hasRecording) }
    if (segment != null) {
        retainedSegment = segment
        retainedHasRecording = hasRecording
    }

    val display = retainedSegment
    val summary = if (retainedHasRecording && display != null) {
        "将移除「${display.name}」，录音文件会保留在本地。"
    } else {
        "确定移除「${display?.name.orEmpty()}」吗？"
    }

    WindowDialog(
        show = segment != null,
        title = "删除分镜",
        summary = summary,
        onDismissRequest = onDismiss
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MiuixTextButton(
                text = "取消",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDismiss()
                },
                colors = MiuixButtonDefaults.textButtonColors(),
                modifier = Modifier
                    .weight(1f)
                    .pressBounce()
            )
            MiuixTextButton(
                text = "删除",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    display?.let(onConfirm)
                },
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier
                    .weight(1f)
                    .pressBounce()
            )
        }
    }
}
