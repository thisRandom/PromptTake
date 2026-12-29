package app.prompttake.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.RecordingInfo
import app.prompttake.ScriptParser
import app.prompttake.ScriptSegment
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * 项目分镜管理页：
 * - 可折叠大标题 TopAppBar + 右上角 OverlayListPopup 更多菜单；
 * - LazyColumn 绑定 overScrollVertical + scrollEndHaptic + 透明底部小白条留白；
 * - 纯 Miuix 卡片与按钮，精简文案。
 */
@Composable
fun ProjectScreen(
    projectName: String,
    segments: List<ScriptSegment>,
    recordings: Map<String, RecordingInfo>,
    playingSegmentName: String?,
    isExporting: Boolean,
    onBack: () -> Unit,
    onRequestRenameProject: () -> Unit,
    onRequestDeleteProject: () -> Unit,
    onRequestExportZip: () -> Unit,
    onRequestAddSegment: () -> Unit,
    onOpenSegment: (ScriptSegment) -> Unit,
    onRequestEditSegment: (ScriptSegment) -> Unit,
    onRequestDeleteSegment: (ScriptSegment) -> Unit,
    onTogglePlay: (ScriptSegment) -> Unit,
    onRefreshRecordings: () -> Unit
) {
    BackHandler(onBack = onBack)

    val colors = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()
    var showMoreMenu by remember { mutableStateOf(false) }

    val recordedCount = segments.count { recordings.containsKey(it.name) }
    val seenCardIds = remember(projectName) { mutableSetOf<String>() }
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = projectName.ifBlank { ScriptParser.defaultProjectName() },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    MiuixIconButton(onClick = onBack) {
                        BackIcon(color = colors.onSurface)
                    }
                },
                actions = {
                    Box {
                        MiuixIconButton(
                            onClick = { showMoreMenu = true },
                            holdDownState = showMoreMenu
                        ) {
                            MoreIcon(color = colors.onSurface)
                        }
                        OverlayListPopup(
                            show = showMoreMenu,
                            alignment = PopupPositionProvider.Align.TopEnd,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            ListPopupColumn {
                                PopupMenuItem(
                                    label = "重命名项目",
                                    color = colors.onSurfaceContainer,
                                    onClick = {
                                        showMoreMenu = false
                                        onRequestRenameProject()
                                    }
                                )
                                PopupMenuItem(
                                    label = "刷新状态",
                                    color = colors.onSurfaceContainer,
                                    onClick = {
                                        showMoreMenu = false
                                        onRefreshRecordings()
                                    }
                                )
                                PopupMenuItem(
                                    label = "删除项目",
                                    color = RecordRed,
                                    onClick = {
                                        showMoreMenu = false
                                        onRequestDeleteProject()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .overScrollVertical()
                .scrollEndHaptic(hapticFeedbackType = HapticFeedbackType.TextHandleMove),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = navBottomPadding + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "project_summary_card") {
                MiuixCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MiuixText(
                                    text = "已录 $animatedRecorded / 共 $animatedTotal 镜",
                                    color = colors.onSurfaceContainer,
                                    style = TextStyle(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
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
                                    .weight(1.15f)
                                    .pressBounce(enabled = segments.isNotEmpty() && !isExporting)
                            )
                            MiuixTextButton(
                                text = "新建分镜",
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
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            EmptyShotVisual(
                                accentColor = colors.primary,
                                mutedColor = colors.onSurfaceVariantSummary,
                                modifier = Modifier.size(72.dp)
                            )
                            MiuixText(
                                text = "暂无分镜",
                                color = colors.onSurfaceContainer,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            MiuixTextButton(
                                text = "添加分镜",
                                onClick = onRequestAddSegment,
                                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.pressBounce()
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

@Composable
private fun PopupMenuItem(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        MiuixText(
            text = label,
            color = color,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 单个分镜卡片：纯 Miuix 按钮与箭头指示，按压弹簧反馈。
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
    val compactPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiuixButton(
                    onClick = onEdit,
                    cornerRadius = 10.dp,
                    minWidth = 0.dp,
                    minHeight = 32.dp,
                    insideMargin = compactPadding,
                    colors = MiuixButtonDefaults.buttonColors(
                        color = colors.secondaryVariant,
                        contentColor = colors.onSurfaceContainer
                    ),
                    modifier = Modifier.pressBounce()
                ) {
                    MiuixText(
                        text = "编辑",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurfaceContainer
                    )
                }

                MiuixButton(
                    onClick = onDelete,
                    cornerRadius = 10.dp,
                    minWidth = 0.dp,
                    minHeight = 32.dp,
                    insideMargin = compactPadding,
                    colors = MiuixButtonDefaults.buttonColors(
                        color = RecordRed.copy(alpha = 0.10f),
                        contentColor = RecordRed
                    ),
                    modifier = Modifier.pressBounce()
                ) {
                    MiuixText(
                        text = "删除",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = RecordRed
                    )
                }

                if (recording != null) {
                    val playBg = if (isPlaying) colors.primary else colors.primary.copy(alpha = 0.12f)
                    val playFg = if (isPlaying) colors.onPrimary else colors.primary
                    MiuixButton(
                        onClick = onTogglePlay,
                        cornerRadius = 10.dp,
                        minWidth = 0.dp,
                        minHeight = 32.dp,
                        insideMargin = compactPadding,
                        colors = MiuixButtonDefaults.buttonColors(
                            color = playBg,
                            contentColor = playFg
                        ),
                        modifier = Modifier.pressBounce()
                    ) {
                        if (isPlaying) {
                            StopGlyph(color = playFg, sizeDp = 9f)
                            Spacer(modifier = Modifier.width(6.dp))
                            MiuixText(
                                text = "停止",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = playFg
                            )
                        } else {
                            PlayGlyph(color = playFg, sizeDp = 10f)
                            Spacer(modifier = Modifier.width(6.dp))
                            MiuixText(
                                text = "回听",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = playFg
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                MiuixIcon(
                    imageVector = MiuixIcons.Basic.ArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariantActions,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
