package app.prompttake.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.AudioStorage
import app.prompttake.RecordingInfo
import app.prompttake.ScriptParser
import app.prompttake.ScriptSegment
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 项目分镜管理页：
 * - 顶部汇总卡集成动画完成度圆环与进度条；
 * - 分镜列表支持交错入场、增删 animateItem 位置重排与卡片按压回弹；
 * - 空分镜与未录状态提供柔和空态视觉与引导文案。
 */
@Composable
fun ProjectScreen(
    projectName: String,
    segments: List<ScriptSegment>,
    recordings: Map<String, RecordingInfo>,
    playingSegmentName: String?,
    isExporting: Boolean,
    onRequestRenameProject: () -> Unit,
    onRequestCloseProject: () -> Unit,
    onRequestExportZip: () -> Unit,
    onRequestAddSegment: () -> Unit,
    onOpenSegment: (ScriptSegment) -> Unit,
    onRequestEditSegment: (ScriptSegment) -> Unit,
    onRequestDeleteSegment: (ScriptSegment) -> Unit,
    onTogglePlay: (ScriptSegment) -> Unit,
    onRefreshRecordings: () -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val recordedCount = segments.count { recordings.containsKey(it.name) }
    val seenCardIds = remember(projectName) { mutableSetOf<String>() }

    val animatedRecorded by animateIntAsState(
        targetValue = recordedCount,
        animationSpec = tween(PromptMotion.STATE_MORPH_MS),
        label = "project_recorded_count"
    )
    val animatedTotal by animateIntAsState(
        targetValue = segments.size,
        animationSpec = tween(PromptMotion.STATE_MORPH_MS),
        label = "project_total_count"
    )
    val completionFraction by animateFloatAsState(
        targetValue = if (segments.isEmpty()) 0f else recordedCount.toFloat() / segments.size.toFloat(),
        animationSpec = PromptMotion.SpringGentle,
        label = "project_completion_bar"
    )
    val isAllRecorded = segments.isNotEmpty() && recordedCount >= segments.size
    val progressBarColor by animateColorAsState(
        targetValue = if (isAllRecorded) RecordedGreen else colors.primary,
        animationSpec = PromptMotion.SpringColor,
        label = "project_bar_color"
    )

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = projectName.ifBlank { ScriptParser.defaultProjectName() },
                actions = {
                    Row(
                        modifier = Modifier.padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        M3TextButton(
                            onClick = onRequestRenameProject,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            M3Text("改项目名", fontSize = 13.sp, color = colors.primary)
                        }
                        M3TextButton(
                            onClick = onRequestCloseProject,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            M3Text("关闭项目", fontSize = 13.sp, color = RecordRed)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "project_summary_card") {
                MiuixCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProjectProgressRing(
                                recordedCount = recordedCount,
                                totalCount = segments.size
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                M3Text(
                                    text = "已录 $animatedRecorded / 共 $animatedTotal 镜",
                                    color = colors.onSurfaceContainer,
                                    style = TextStyle(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                MiuixText(
                                    text = "目录：${AudioStorage.RELATIVE_DIR}",
                                    color = colors.onSurfaceVariantSummary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // 平滑过渡完成度胶囊进度条
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.dividerLine.copy(alpha = 0.55f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(completionFraction.coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(progressBarColor)
                                    )
                                }
                            }

                            M3TextButton(
                                onClick = onRefreshRecordings,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                M3Text("刷新状态", fontSize = 13.sp, color = colors.primary)
                            }
                        }

                        AnimatedVisibility(
                            visible = segments.isNotEmpty() && recordedCount == 0,
                            enter = expandVertically(PromptMotion.SpringIntSize) + fadeIn(tween(PromptMotion.MICRO_MS)),
                            exit = shrinkVertically(tween(PromptMotion.MICRO_MS)) + fadeOut(tween(PromptMotion.MICRO_MS))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.primary.copy(alpha = 0.08f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                MiuixText(
                                    text = "尚未开始录制，点击下方任意分镜即可进入暗色提词页开录。",
                                    color = colors.primary,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MiuixTextButton(
                                text = if (isExporting) "打包中..." else "打包分享",
                                onClick = onRequestExportZip,
                                enabled = segments.isNotEmpty() && !isExporting,
                                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .pressBounce(enabled = segments.isNotEmpty() && !isExporting)
                            )
                            MiuixTextButton(
                                text = "+ 新建分镜",
                                onClick = onRequestAddSegment,
                                enabled = !isExporting,
                                colors = MiuixButtonDefaults.textButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .pressBounce(enabled = !isExporting)
                            )
                        }
                    }
                }
            }

            if (segments.isEmpty()) {
                item(key = "empty_segments") {
                    MiuixCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(PromptMotion.STAGGER_ENTER_MS),
                                placementSpec = PromptMotion.SpringIntOffset,
                                fadeOutSpec = tween(PromptMotion.MICRO_MS)
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EmptyShotVisual(
                                accentColor = colors.primary,
                                mutedColor = colors.onSurfaceVariantSummary,
                                modifier = Modifier.size(76.dp)
                            )
                            MiuixText(
                                text = "当前项目还没有分镜",
                                color = colors.onSurfaceContainer,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            MiuixText(
                                text = "可以点击下方按钮手动添加单镜，或点击右上角「关闭项目」重新粘贴整篇稿件。",
                                color = colors.onSurfaceVariantSummary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            MiuixTextButton(
                                text = "+ 添加第一镜",
                                onClick = onRequestAddSegment,
                                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .pressBounce()
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = segments,
                    key = { _, seg -> seg.id }
                ) { index, segment ->
                    val recording = recordings[segment.name]
                    val isPlaying = playingSegmentName == segment.name
                    StaggeredEntrance(
                        index = index,
                        itemKey = segment.id,
                        seenIds = seenCardIds,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(PromptMotion.STAGGER_ENTER_MS),
                            placementSpec = PromptMotion.SpringIntOffset,
                            fadeOutSpec = tween(PromptMotion.MICRO_MS)
                        )
                    ) {
                        SegmentCard(
                            index = index,
                            segment = segment,
                            recording = recording,
                            isPlaying = isPlaying,
                            onOpen = { onOpenSegment(segment) },
                            onEdit = { onRequestEditSegment(segment) },
                            onDelete = { onRequestDeleteSegment(segment) },
                            onTogglePlay = { onTogglePlay(segment) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 单个分镜卡片：支持按压缩放与轻高亮反馈、状态胶囊动画以及快捷编辑/删除/回听。
 */
@Composable
private fun SegmentCard(
    index: Int,
    segment: ScriptSegment,
    recording: RecordingInfo?,
    isPlaying: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTogglePlay: () -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val cardInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }

    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScaleAndHighlight(
                interactionSource = cardInteraction,
                pressedScale = PromptMotion.PRESS_SCALE_CARD,
                highlightColor = colors.onSurfaceContainer,
                highlightShape = RoundedCornerShape(16.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = onOpen
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    MiuixText(
                        text = "${segment.name}.m4a",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                }

                MiuixText(
                    text = "#${index + 1}",
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariantSummary
                )

                Spacer(modifier = Modifier.weight(1f))

                StatusPill(recording = recording, isPlaying = isPlaying)
            }

            MiuixText(
                text = segment.firstSentence.ifEmpty { segment.text },
                fontSize = 16.sp,
                lineHeight = 22.sp,
                color = colors.onSurfaceContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            MiuixHorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                M3TextButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    M3Text("编辑", fontSize = 13.sp, color = colors.primary)
                }

                M3TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    M3Text("删除", fontSize = 13.sp, color = RecordRed)
                }

                if (recording != null) {
                    M3FilledTonalButton(
                        onClick = onTogglePlay,
                        interactionSource = playInteraction,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.pressScaleAndHighlight(
                            interactionSource = playInteraction,
                            pressedScale = PromptMotion.PRESS_SCALE_BUTTON,
                            highlightColor = colors.onSurfaceContainer,
                            highlightShape = RoundedCornerShape(999.dp)
                        )
                    ) {
                        if (isPlaying) {
                            StopGlyph(color = colors.onSurfaceContainer, sizeDp = 9f)
                            Spacer(modifier = Modifier.width(6.dp))
                            M3Text("停止", fontSize = 13.sp)
                        } else {
                            PlayGlyph(color = colors.onSurfaceContainer, sizeDp = 10f)
                            Spacer(modifier = Modifier.width(6.dp))
                            M3Text("回听", fontSize = 13.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                MiuixText(
                    text = "进入提词 →",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.primary
                )
            }
        }
    }
}
