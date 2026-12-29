package app.prompttake.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.PromptProject
import app.prompttake.ScriptParser
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.FloatingActionButton as MiuixFloatingActionButton
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle as MiuixSmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

/**
 * 首页：多项目列表 + 右下角 Miuix 新建项目悬浮按钮。
 */
@Composable
fun ProjectListScreen(
    projects: List<PromptProject>,
    recordedCounts: Map<String, Int>,
    onOpenProject: (PromptProject) -> Unit,
    onRequestCreateProject: () -> Unit,
    onRequestRenameProject: (PromptProject) -> Unit,
    onRequestDeleteProject: (PromptProject) -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()
    val seenIds = remember { mutableSetOf<String>() }
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = "PromptTake",
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            MiuixFloatingActionButton(
                onClick = onRequestCreateProject,
                containerColor = colors.primary,
                modifier = Modifier
                    .navigationBarsPadding()
                    .pressBounce()
            ) {
                PlusIcon(color = colors.onPrimary)
            }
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
                bottom = navBottomPadding + 92.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (projects.isEmpty()) {
                item(key = "empty_projects") {
                    MiuixCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BrandHeroVisual(
                                accentColor = colors.primary,
                                secondaryColor = colors.onPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                            )
                            MiuixText(
                                text = "暂无项目",
                                color = colors.onSurfaceContainer,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            MiuixTextButton(
                                text = "新建项目",
                                onClick = onRequestCreateProject,
                                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.pressBounce()
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = projects,
                    key = { _, project -> project.id }
                ) { index, project ->
                    val recorded = recordedCounts[project.id] ?: 0
                    StaggeredEntrance(
                        index = index,
                        itemKey = project.id,
                        seenIds = seenIds,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(PromptMotion.STAGGER_ENTER_MS),
                            placementSpec = PromptMotion.SpringIntOffset,
                            fadeOutSpec = tween(PromptMotion.MICRO_MS)
                        )
                    ) {
                        ProjectCard(
                            project = project,
                            recordedCount = recorded,
                            onOpen = { onOpenProject(project) },
                            onRename = { onRequestRenameProject(project) },
                            onDelete = { onRequestDeleteProject(project) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: PromptProject,
    recordedCount: Int,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val cardInteraction = remember { MutableInteractionSource() }
    val compactPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    val totalCount = project.segments.size
    val isComplete = totalCount > 0 && recordedCount >= totalCount
    val fraction by animateFloatAsState(
        targetValue = if (totalCount <= 0) 0f else (recordedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f),
        animationSpec = PromptMotion.SpringGentle,
        label = "project_card_progress"
    )
    val barColor by animateColorAsState(
        targetValue = if (isComplete) RecordedGreen else colors.primary,
        animationSpec = PromptMotion.SpringColor,
        label = "project_card_bar_color"
    )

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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiuixText(
                    text = project.name.ifBlank { ScriptParser.defaultProjectName() },
                    color = colors.onSurfaceContainer,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                MiuixText(
                    text = ScriptParser.formatDate(project.createdAtMs),
                    color = colors.onSurfaceVariantSummary,
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MiuixText(
                    text = "已录 $recordedCount / 共 $totalCount 镜",
                    color = if (isComplete) RecordedGreen else colors.onSurfaceVariantSummary,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = if (isComplete) FontWeight.Medium else FontWeight.Normal,
                        fontFeatureSettings = "tnum"
                    )
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.dividerLine.copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }

            MiuixHorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiuixButton(
                    onClick = onRename,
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
                        text = "重命名",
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

/**
 * 新建项目页：纯 Miuix 表单，创建后自动分配独立的「项目名_当天日期」文件夹。
 */
@Composable
fun CreateProjectScreen(
    draftProjectName: String,
    rawScript: String,
    onDraftProjectNameChange: (String) -> Unit,
    onRawScriptChange: (String) -> Unit,
    onBack: () -> Unit,
    onCreateProject: (projectName: String, rawText: String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val scrollState = rememberScrollState()
    val seenBlocks = remember { mutableSetOf<String>() }
    val estimatedShotCount = remember(rawScript) {
        if (rawScript.isBlank()) 0 else ScriptParser.splitByBlankLines(rawScript).size
    }
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            SmallTopAppBar(
                title = "新建项目",
                defaultWindowInsetsPadding = true,
                navigationIcon = {
                    MiuixIconButton(onClick = onBack) {
                        BackIcon(color = colors.onSurface)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .overScrollVertical()
                .scrollEndHaptic(hapticFeedbackType = HapticFeedbackType.TextHandleMove)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 项目名称
            StaggeredEntrance(
                index = 0,
                itemKey = "create_project_name",
                seenIds = seenBlocks,
                travelDp = 12.dp
            ) {
                Column {
                    MiuixSmallTitle(
                        text = "项目名称",
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    )
                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(12.dp)
                    ) {
                        MiuixTextField(
                            value = draftProjectName,
                            onValueChange = onDraftProjectNameChange,
                            label = "未命名项目",
                            useLabelAsPlaceholder = true,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 稿件内容
            StaggeredEntrance(
                index = 1,
                itemKey = "create_script_editor",
                seenIds = seenBlocks,
                travelDp = 16.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MiuixSmallTitle(
                            text = "稿件内容",
                            insideMargin = PaddingValues(0.dp)
                        )
                        AnimatedVisibility(
                            visible = estimatedShotCount > 0,
                            enter = fadeIn(tween(PromptMotion.MICRO_MS)),
                            exit = fadeOut(tween(PromptMotion.MICRO_MS))
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                MiuixText(
                                    text = "约 $estimatedShotCount 镜",
                                    color = colors.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MiuixTextField(
                                value = rawScript,
                                onValueChange = onRawScriptChange,
                                label = "空行自动分镜",
                                useLabelAsPlaceholder = true,
                                minLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MiuixTextButton(
                                    text = "粘贴",
                                    onClick = {
                                        val pasted = readClipboardText(context)
                                        if (!pasted.isNullOrBlank()) {
                                            onRawScriptChange(pasted)
                                        }
                                    },
                                    colors = MiuixButtonDefaults.textButtonColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .pressBounce()
                                )
                                MiuixTextButton(
                                    text = "清空",
                                    onClick = { onRawScriptChange("") },
                                    enabled = rawScript.isNotEmpty(),
                                    colors = MiuixButtonDefaults.textButtonColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .pressBounce(enabled = rawScript.isNotEmpty())
                                )
                            }

                            MiuixTextButton(
                                text = "创建项目",
                                onClick = { onCreateProject(draftProjectName, rawScript) },
                                enabled = rawScript.isNotBlank(),
                                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressBounce(enabled = rawScript.isNotBlank())
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(navBottomPadding + 20.dp))
        }
    }
}
