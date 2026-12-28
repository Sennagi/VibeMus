package com.sennagiapp.mgaide.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 背景档位预览网格（2026-12-28 从播放界面「背景」弹窗抽出，播放界面与小组件「背景」面板共用）。
 *
 * 原始口径（2026-11-05 用户汇总）：
 * 「预览样式做成宽边矩形，缩小高度。然后他们之间的左右间距也缩小，根据 miuix 的规范来做」
 * 「选中框要做缩放和淡入淡出，让它看着像从预览卡片周围向外扩出来向内收起来一样」
 * 「优化那个框的图层，它要从样式预览卡片底部出现，而不是盖在顶上」
 * 「你还是改成两竖列吧，不要横向滚动了。形状不变」。
 *
 * - 固定两列网格（宽屏 ≥600dp 三列一行）：3 档排成 2 行（末行左列 + 等宽空位），一屏可见。
 * - 卡片是 16:9 宽边矩形（aspectRatio 固定比例），间距按 miuix 基础栅格 8.dp，左右留白 16.dp。
 * - 选中框在**卡片下层**（Box 中先组合即先绘制），缩放淡入时从卡片背后/底部向外扩出，
 *   收起时缩回卡片底下淡出，不会盖在卡片内容上。
 * - 卡内是宿主传入的 [preview] 实机运行预览（播放界面 = 正在流动的整屏背景同源帧；
 *   小组件 = 桌面端同一份烘焙背景）。
 * - 2026-12-04 用户「为每个背景下面补充回文字描述」：每张卡下方补一行样式名（[label]），
 *   单元格因此从「单个定高 Box」改成「卡片 + 6dp + 居中文字」的 Column；选中框仍只框住卡片区。
 * - 内容区不铺卡片底；编辑页整体静默，不给 ripple。
 */
@Composable
internal fun <T> BackgroundStyleGrid(
    styles: List<T>,
    currentStyle: T,
    label: (T) -> String,
    onPick: (T) -> Unit,
    preview: @Composable (T, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 2026-12-03 用户「背景弹窗现在太高了，对齐功能弹窗」：
    // 原来是 `BoxWithConstraints(fillMaxSize)` —— 内容**强制吃满**弹窗高度上限，
    // 所以三张卡再小，弹窗也永远是满高（功能弹窗是内容驱动，自然矮一截）。
    // 现在改成内容驱动：宽度铺满、高度由卡片自己决定（16:9 × 行数），
    // 弹窗跟着变矮；高度上限仍由外壳的 sheetMaxHeight 兜住（内容再多也只是滚动）。
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val gap = 8.dp
        // 窄屏（手机）两列；宽屏（平板）三列一行。
        val columns = if (maxWidth >= 600.dp) 3 else 2
        val cellWidth = (maxWidth - gap * (columns - 1)) / columns.toFloat()
        // 16:9 宽边矩形。不再拿「每行可用高度」去压它 —— 那正是之前被 fillMaxSize
        // 拖成满高的路径；现在高度反过来由卡片推着弹窗长。
        val cardHeight = cellWidth * 9f / 16f
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            styles.chunked(columns).forEach { rowStyles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    rowStyles.forEach { style ->
                        BackgroundStylePreviewItem(
                            style = style,
                            selected = currentStyle == style,
                            onPick = { if (currentStyle != style) onPick(style) },
                            label = label,
                            preview = preview,
                            cardHeight = cardHeight,
                            // 只给宽度：高度 = 卡片 + 间距 + 样式名，由单元格自己推
                            modifier = Modifier.weight(1f),
                        )
                    }
                    // 补齐到 columns，保持网格规整
                    repeat(columns - rowStyles.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * 单张 16:9 预览卡 + 卡下样式名（2026-12-04「为每个背景下面补充回文字描述」）。
 * 选中框单独一层绘制在卡片下方，从卡片背后缩放淡入淡出地扩出/收回 —— 它只框卡片区，
 * 不吃下面那行文字。
 */
@Composable
private fun <T> BackgroundStylePreviewItem(
    style: T,
    selected: Boolean,
    onPick: () -> Unit,
    label: (T) -> String,
    preview: @Composable (T, Modifier) -> Unit,
    cardHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight),
        ) {
            // 先组合 = 先绘制 = 压在卡片下层：框从卡片底部（背后）扩出来，不盖在卡片内容上。
            // 卡片比框内缩 4dp，所以扩到稳态时描边仍完整露在卡片四周。
            // 全限定名：单元格改成 Column 后 ColumnScope.AnimatedVisibility 会挤进候选，
            // 与顶层那个撞解析（BoxScope 没有自己的 AnimatedVisibility）。
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(animationSpec = tween(220)) +
                    scaleIn(initialScale = 0.88f, animationSpec = tween(220)),
                exit = fadeOut(animationSpec = tween(180)) +
                    scaleOut(targetScale = 0.88f, animationSpec = tween(180)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 3.dp, vertical = 4.dp)
                        .border(
                            width = 2.dp,
                            color = MiuixTheme.colorScheme.primary,
                            shape = RoundedCornerShape(22.dp),
                        ),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // 外框与卡片之间留一圈空隙（参考图的框是"套"在卡片外的）
                    .padding(horizontal = 3.dp, vertical = 4.dp)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onPick,
                    ),
            ) {
                preview(style, Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label(style),
            modifier = Modifier.fillMaxWidth(),
            fontSize = 12.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            // 选中档名跟选中框同走主色，未选中压成次级灰，扫一眼就知道当前档
            color = if (selected) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
        )
    }
}
