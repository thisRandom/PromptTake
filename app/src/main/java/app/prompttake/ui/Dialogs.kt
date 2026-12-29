package app.prompttake.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface as M3Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.prompttake.AudioStorage
import app.prompttake.ScriptParser
import app.prompttake.ScriptSegment
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 统一动效弹窗容器：入场 0.92→1 弹簧缩放 + 淡入，出场反向缩放淡出，
 * 确保编辑分镜、改项目名、打包分享、关闭项目、删除确认五类弹窗体感完全一致。
 */
@Composable
private fun AnimatedPromptDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
    dismissButton: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) {
        transitionState.targetState = visible
    }

    if (transitionState.currentState || transitionState.targetState) {
        val colors = MiuixTheme.colorScheme
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest
                    )
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visibleState = transitionState,
                    enter = scaleIn(
                        initialScale = PromptMotion.DIALOG_INITIAL_SCALE,
                        animationSpec = PromptMotion.SpringSnappy
                    ) + fadeIn(tween(PromptMotion.DIALOG_ENTER_MS)),
                    exit = scaleOut(
                        targetScale = PromptMotion.DIALOG_INITIAL_SCALE,
                        animationSpec = tween(
                            durationMillis = PromptMotion.DIALOG_EXIT_MS,
                            easing = FastOutSlowInEasing
                        )
                    ) + fadeOut(tween(PromptMotion.DIALOG_EXIT_MS))
                ) {
                    M3Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceContainer,
                        contentColor = colors.onSurfaceContainer,
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            MiuixText(
                                text = title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurfaceContainer
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                content = content
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                dismissButton()
                                confirmButton()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 编辑已有分镜（镜名 + 台词）或新建分镜弹窗。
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

    AnimatedPromptDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = if (isCreate) "新建分镜" else "编辑分镜",
        content = {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                label = { M3Text("镜名（如 S01、开场）") },
                modifier = Modifier.fillMaxWidth()
            )
            val nameHelper = when {
                sanitized.isEmpty() -> "镜名不能为空，且不能仅包含特殊字符"
                isDuplicate -> "已存在同名分镜，请换一个名称"
                !isCreate && retainedHasRecording && sanitized != activeSegment?.name ->
                    "保存后将同步重命名为 ${AudioStorage.RELATIVE_DIR}$sanitized.m4a"
                else -> "文件名：${AudioStorage.RELATIVE_DIR}$sanitized.m4a"
            }
            MiuixText(
                text = nameHelper,
                fontSize = 12.sp,
                color = if (sanitized.isEmpty() || isDuplicate) RecordRed else colors.onSurfaceVariantSummary
            )

            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                shape = RoundedCornerShape(12.dp),
                label = { M3Text("分镜台词") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            )
            if (!hasText) {
                MiuixText(
                    text = "请输入该镜的提词文本",
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariantSummary
                )
            }
        },
        dismissButton = {
            MiuixTextButton(
                text = "取消",
                onClick = onDismiss,
                colors = MiuixButtonDefaults.textButtonColors(),
                modifier = Modifier.pressBounce()
            )
        },
        confirmButton = {
            MiuixTextButton(
                text = if (isCreate) "添加" else "保存",
                onClick = { onConfirm(sanitized, textInput.trim()) },
                enabled = isValid,
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.pressBounce(enabled = isValid)
            )
        }
    )
}

/**
 * 修改项目名称弹窗。
 */
@Composable
fun RenameProjectDialog(
    visible: Boolean,
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember { mutableStateOf(currentName) }
    LaunchedEffect(visible, currentName) {
        if (visible) {
            input = currentName
        }
    }
    val sanitized = ScriptParser.sanitizeProjectName(input)
    val colors = MiuixTheme.colorScheme

    AnimatedPromptDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = "修改项目名称",
        content = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                label = { M3Text("项目名称") },
                modifier = Modifier.fillMaxWidth()
            )
            MiuixText(
                text = if (sanitized.isEmpty()) "项目名称不能为空" else "打包导出时将默认作为压缩包名称前缀",
                fontSize = 12.sp,
                color = if (sanitized.isEmpty()) RecordRed else colors.onSurfaceVariantSummary
            )
        },
        dismissButton = {
            MiuixTextButton(
                text = "取消",
                onClick = onDismiss,
                colors = MiuixButtonDefaults.textButtonColors(),
                modifier = Modifier.pressBounce()
            )
        },
        confirmButton = {
            MiuixTextButton(
                text = "确定",
                onClick = { onConfirm(sanitized) },
                enabled = sanitized.isNotEmpty(),
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.pressBounce(enabled = sanitized.isNotEmpty())
            )
        }
    )
}

/**
 * 打包压缩包并调起系统分享的确认弹窗。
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
    var nameInput by remember { mutableStateOf(ScriptParser.defaultZipBaseName(projectName)) }
    LaunchedEffect(visible, projectName) {
        if (visible) {
            nameInput = ScriptParser.defaultZipBaseName(projectName)
        }
    }
    val sanitized = ScriptParser.sanitizeZipName(nameInput)
    val unrecordedCount = (totalSegments - recordedCount).coerceAtLeast(0)
    val colors = MiuixTheme.colorScheme

    AnimatedPromptDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = "打包并分享",
        content = {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                label = { M3Text("压缩包名称（自动补 .zip）") },
                modifier = Modifier.fillMaxWidth()
            )

            val filePreview = if (sanitized.isEmpty()) {
                "压缩包名称不能为空，且不能仅包含非法文件名字符"
            } else {
                "输出文件：$sanitized.zip（写入共享目录，完成后自动打开系统分享）"
            }
            MiuixText(
                text = filePreview,
                fontSize = 12.sp,
                color = if (sanitized.isEmpty()) RecordRed else colors.onSurfaceVariantSummary
            )

            MiuixHorizontalDivider()

            MiuixText(
                text = "包内内容：全文稿件.txt（UTF-8）+ 已录制的 $recordedCount 个 .m4a 音频文件。",
                fontSize = 13.sp,
                color = colors.onSurfaceContainer
            )

            if (recordedCount == 0) {
                MiuixText(
                    text = "提示：当前尚无已录制的分镜。仍可继续导出，仅包含「全文稿件.txt」（全部标注【未录】）。",
                    fontSize = 12.sp,
                    color = WarnAmber,
                    lineHeight = 17.sp
                )
            } else if (unrecordedCount > 0) {
                MiuixText(
                    text = "提示：有 $unrecordedCount 镜尚未录制，将在「全文稿件.txt」中标注【未录】。",
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariantSummary,
                    lineHeight = 17.sp
                )
            }
        },
        dismissButton = {
            MiuixTextButton(
                text = "取消",
                onClick = onDismiss,
                colors = MiuixButtonDefaults.textButtonColors(),
                modifier = Modifier.pressBounce()
            )
        },
        confirmButton = {
            MiuixTextButton(
                text = if (recordedCount == 0) "仅打包稿件" else "打包并分享",
                onClick = { onConfirm(sanitized) },
                enabled = sanitized.isNotEmpty(),
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.pressBounce(enabled = sanitized.isNotEmpty())
            )
        }
    )
}

/**
 * 关闭项目确认弹窗（提示已录音频完整保留）。
 */
@Composable
fun CloseProjectDialog(
    visible: Boolean,
    projectName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = MiuixTheme.colorScheme
    var retainedProjectName by remember { mutableStateOf(projectName) }
    if (visible) {
        retainedProjectName = projectName
    }

    AnimatedPromptDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = "关闭当前项目？",
        content = {
            MiuixText(
                text = "关闭「${retainedProjectName.ifBlank { ScriptParser.defaultProjectName() }}」将清空当前稿件与分镜列表，回到初始粘贴页面。\n\n已录制的音频文件会完整保留在 ${AudioStorage.RELATIVE_DIR} 目录中，不会被删除。",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.onSurfaceContainer
            )
        },
        dismissButton = {
            MiuixTextButton(
                text = "取消",
                onClick = onDismiss,
                colors = MiuixButtonDefaults.textButtonColors(),
                modifier = Modifier.pressBounce()
            )
        },
        confirmButton = {
            MiuixTextButton(
                text = "确认关闭",
                onClick = onConfirm,
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.pressBounce()
            )
        }
    )
}

/**
 * 删除单条分镜确认弹窗（在退出动效期间保留目标信息）。
 */
@Composable
fun DeleteSegmentDialog(
    segment: ScriptSegment?,
    hasRecording: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (ScriptSegment) -> Unit
) {
    var retainedSegment by remember { mutableStateOf(segment) }
    var retainedHasRecording by remember { mutableStateOf(hasRecording) }
    if (segment != null) {
        retainedSegment = segment
        retainedHasRecording = hasRecording
    }

    val display = retainedSegment
    val colors = MiuixTheme.colorScheme

    AnimatedPromptDialog(
        visible = segment != null,
        onDismissRequest = onDismiss,
        title = "删除分镜「${display?.name.orEmpty()}」？",
        content = {
            val extra = if (retainedHasRecording && display != null) {
                "\n\n已录制的 ${display.name}.m4a 会继续保留在 ${AudioStorage.RELATIVE_DIR} 中，不会被删除。"
            } else {
                ""
            }
            MiuixText(
                text = "确定要从当前项目中移除该分镜吗？$extra",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.onSurfaceContainer
            )
        },
        dismissButton = {
            MiuixTextButton(
                text = "取消",
                onClick = onDismiss,
                colors = MiuixButtonDefaults.textButtonColors(),
                modifier = Modifier.pressBounce()
            )
        },
        confirmButton = {
            MiuixTextButton(
                text = "删除分镜",
                onClick = { display?.let(onConfirm) },
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.pressBounce()
            )
        }
    )
}
