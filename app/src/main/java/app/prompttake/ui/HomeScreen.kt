package app.prompttake.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prompttake.AudioStorage
import app.prompttake.ScriptParser
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

/**
 * 初始项目创建与稿件粘贴页：
 * 包含纯 Canvas 绘制的品牌声波视觉区、轻柔交错入场、剪贴板一键粘贴与按空行自动分镜预览。
 */
@Composable
fun StartScreen(
    draftProjectName: String,
    rawScript: String,
    onDraftProjectNameChange: (String) -> Unit,
    onRawScriptChange: (String) -> Unit,
    onCreateProject: (projectName: String, rawText: String) -> Unit
) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val scrollState = rememberScrollState()
    val seenBlocks = remember { mutableSetOf<String>() }
    val estimatedShotCount = remember(rawScript) {
        if (rawScript.isBlank()) 0 else ScriptParser.splitByBlankLines(rawScript).size
    }

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "PromptTake"
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 品牌视觉区：纯 Canvas 抽象麦克风与呼吸声波 + 标题入场
            StaggeredEntrance(
                index = 0,
                itemKey = "start_brand_hero",
                seenIds = seenBlocks,
                travelDp = 12.dp
            ) {
                MiuixCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrandHeroVisual(
                            accentColor = colors.primary,
                            secondaryColor = colors.onPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                        )
                        MiuixText(
                            text = "分镜提词 · 逐镜口播录音",
                            color = colors.onSurfaceContainer,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        MiuixText(
                            text = "填好项目名并粘贴稿件，按空行自动拆分为分镜，逐镜录制后一键打包分享。",
                            color = colors.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            // 稿件与项目名输入卡片
            StaggeredEntrance(
                index = 1,
                itemKey = "start_editor_card",
                seenIds = seenBlocks,
                travelDp = 16.dp
            ) {
                MiuixCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MiuixText(
                            text = "项目名称",
                            color = colors.onSurfaceContainer,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = draftProjectName,
                            onValueChange = onDraftProjectNameChange,
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            placeholder = {
                                M3Text(
                                    text = "例如：NAS视频口播（留空默认「未命名项目」）",
                                    fontSize = 14.sp
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        MiuixHorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiuixText(
                                text = "粘贴稿件（空行自动分段为镜）",
                                color = colors.onSurfaceContainer,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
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

                        OutlinedTextField(
                            value = rawScript,
                            onValueChange = onRawScriptChange,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp),
                            placeholder = {
                                M3Text(
                                    text = "第一镜台词写在这里...\n\n空一行后自动成为第二镜（S02）...",
                                    fontSize = 14.sp
                                )
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MiuixTextButton(
                                text = "粘贴剪贴板",
                                onClick = {
                                    val pasted = readClipboardText(context)
                                    if (!pasted.isNullOrBlank()) {
                                        onRawScriptChange(pasted)
                                    }
                                },
                                colors = MiuixButtonDefaults.textButtonColors(),
                                modifier = Modifier.pressBounce()
                            )
                            MiuixTextButton(
                                text = "清空",
                                onClick = { onRawScriptChange("") },
                                enabled = rawScript.isNotEmpty(),
                                colors = MiuixButtonDefaults.textButtonColors(),
                                modifier = Modifier.pressBounce(enabled = rawScript.isNotEmpty())
                            )
                        }

                        MiuixTextButton(
                            text = "创建项目并分镜",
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

            // 离线隐私与存储说明卡片
            StaggeredEntrance(
                index = 2,
                itemKey = "start_offline_card",
                seenIds = seenBlocks,
                travelDp = 16.dp
            ) {
                MiuixCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MiuixText(
                            text = "离线存储说明",
                            color = colors.onSurfaceContainer,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        MiuixText(
                            text = "纯离线运行，无联网权限与账号。所有录音均按镜名保存在共享目录 ${AudioStorage.RELATIVE_DIR}<镜名>.m4a（AAC 44.1kHz 单声道），完成后可一键打包分享。",
                            color = colors.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}
