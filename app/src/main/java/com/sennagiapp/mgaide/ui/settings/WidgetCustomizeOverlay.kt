package com.sennagiapp.mgaide.ui.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sennagiapp.mgaide.ui.components.BackgroundStyleGrid
import com.sennagiapp.mgaide.ui.components.MgaideBlurBottomSheet
import com.sennagiapp.mgaide.ui.components.SheetGlassIconButton
import com.sennagiapp.mgaide.ui.components.sheetContentBottomInset
import com.sennagiapp.mgaide.ui.i18n.tr
import com.sennagiapp.mgaide.ui.theme.MgaideIcons
import com.sennagiapp.mgaide.ui.theme.rememberPredictiveBackEnabledState
import com.sennagiapp.mgaide.widget.WidgetStyleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ── 自定义浮层：1:1 照搬 Nexio 课程表 WidgetCustomizeOverlay.kt 的视觉与交互 ──

/** 进入自定义浮层需要的现场信息：页序号 + 该小部件此刻在屏幕（root）上的矩形 */
internal data class WidgetCustomizeRequest(
    val page: Int,
    val bounds: Rect,
)

/** 浮层底部工具栏的两个独立入口（Nexio：壁纸 + 自定义） */
private enum class CustomizeSheet { NONE, CUSTOMIZE, BACKGROUND }

/** 与 Nexio 同款：压屏深灰底 */
private val WidgetCustomizeScrim = Color(0xFF1A1A1A)

/** 底部工具钮底色（与 Nexio 同款） */
private val WidgetCustomizeToolColor = Color(0xFF363636)

/** 顶栏「取消」胶囊底色（与 Nexio 同款） */
private val WidgetCustomizeCancelColor = Color(0xFF5C5C5C)

private val WidgetCustomizeToolSize = 56.dp

/** 每颗工具钮外包的一圈，负责钮与钮之间的呼吸感 */
private val WidgetCustomizeToolPadding = 7.dp

/** 工具栏距底（导航栏之外）的固定距离。写死，不跟面板/小部件算 */
private val WidgetCustomizeToolBottom = 80.dp

private const val MOVE_IN_MILLIS = 460
private const val DIM_IN_MILLIS = 320
private const val TOOL_IN_MILLIS = 260
private const val MOVE_OUT_MILLIS = 360
private const val DIM_OUT_MILLIS = 260

/** 与 Nexio CustomizePageEasing 同类的强调减速曲线 */
private val CustomizePageEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** 解析小组件该用深色还是浅色（与桌面端 resolveDark 同口径）。 */
@Composable
internal fun rememberWidgetDark(
    context: Context,
    themeMode: WidgetStyleStore.ThemeMode,
    cover: ImageBitmap?,
): Boolean {
    val systemDark = isSystemInDarkTheme()
    return remember(themeMode, cover, systemDark) {
        when (themeMode) {
            WidgetStyleStore.ThemeMode.DARK -> true
            WidgetStyleStore.ThemeMode.LIGHT -> false
            WidgetStyleStore.ThemeMode.FOLLOW_PLAYER ->
                WidgetStyleStore.resolvePlayerThemeDark(context, systemDark)
            WidgetStyleStore.ThemeMode.FOLLOW_SYSTEM -> cover?.let { image ->
                runCatching {
                    WidgetStyleStore.measureLightness(image.asAndroidBitmap())
                        ?.let { light -> !light }
                }.getOrNull()
            } ?: systemDark
        }
    }
}

/**
 * 小部件自定义浮层。
 *
 * 照搬 Nexio 的交互：点「自定义」后小部件从页面原位连贯移到屏幕中央（只位移不缩放），
 * 其余区域压成深灰；顶栏「取消 / 应用」胶囊，底部圆形工具钮（Nexio 同款「背景 | 自定义」
 * 双钮 + 中间竖分隔条）：点「背景」打开与播放界面同款的背景档位网格面板（三张 16:9 预览卡、
 * 选中框缩放淡入、卡下样式名），点「自定义」打开外观面板（深浅模式 / 字号）；面板升起时
 * 小部件整体上移，落在面板之上那半屏的正中。
 * 编辑期间改的是本地草稿：[onApply] 才落盘，[onDismiss] 直接还原。
 * 系统返回（含预测性返回）：面板展开时先收面板；无面板时等同「取消」只退出编辑态，不退出设置页。
 *
 * @param widgetKey 当前编辑的小组件外观槽位（背景面板三档预览按它烘焙，与桌面端同一份 key）
 * @param customizeContent 自定义面板里的外观设置行（深浅模式 / 字号；接收草稿与更新回调）
 * @param preview 小部件预览本体（页面与浮层共用同一份，逐像素重合）
 */
@Composable
internal fun WidgetCustomizeOverlay(
    request: WidgetCustomizeRequest,
    widgetKey: String,
    style: WidgetStyleStore.Style,
    cover: ImageBitmap?,
    onApply: (WidgetStyleStore.Style) -> Unit,
    onSettled: () -> Unit,
    onDismiss: () -> Unit,
    customizeContent: @Composable (WidgetStyleStore.Style, (WidgetStyleStore.Style) -> Unit) -> Unit,
    preview: @Composable (page: Int, style: WidgetStyleStore.Style, dark: Boolean, modifier: Modifier) -> Unit,
) {
    val context = LocalContext.current
    val densityObj = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // 面板顶距/底距与连底弹窗同口径：平板 56dp 顶距 + 16dp 底距，手机 58dp 顶距 + 状态栏 + 60dp 底距
    val isTabletSheet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val sheetTopInset = if (isTabletSheet) 56.dp else 58.dp

    // 进浮层那一刻的快照；取消时直接丢弃即可
    var draftStyle by remember(request.page) { mutableStateOf(style) }
    var activeSheet by remember { mutableStateOf(CustomizeSheet.NONE) }
    val sheetShift = remember { Animatable(0f) }
    // 两张面板各自量高：小部件上移量 = 当前升起那张面板高度的一半
    var customizeSheetHeightPx by remember { mutableFloatStateOf(0f) }
    var backgroundSheetHeightPx by remember { mutableFloatStateOf(0f) }

    val move = remember { Animatable(0f) }
    val scrim = remember { Animatable(0f) }
    val toolAlpha = remember { Animatable(0f) }
    val toolSlide = remember { Animatable(1f) }
    var closing by remember { mutableStateOf(false) }
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }

    // 退出统一走这里：先把小部件送回原位再摘浮层，直接消失会断掉「从哪来回哪去」
    fun close(after: () -> Unit) {
        if (closing) return
        closing = true
        activeSheet = CustomizeSheet.NONE
        scope.launch {
            coroutineScope {
                launch { toolAlpha.animateTo(0f, tween(150)) }
                launch { scrim.animateTo(0f, tween(DIM_OUT_MILLIS)) }
                launch {
                    move.animateTo(0f, tween(MOVE_OUT_MILLIS, easing = CustomizePageEasing))
                }
            }
            onSettled()
            withFrameNanos { }
            after()
        }
    }

    fun cancel() {
        close(onDismiss)
    }

    fun apply() {
        if (closing) return
        // 先把草稿写回落盘（页面预览随即换成新样式），再播退场动画
        onApply(draftStyle)
        close(onDismiss)
    }

    // ── 系统返回 / 预测性返回 ──
    // 2026-12-28 用户「进入编辑小组件状态时，系统触发的返回优化没做好，直接推出整个页面了，
    // 正常应该是只退编辑状态」：浮层在场时返回只能退出编辑态（等同「取消」，丢弃草稿），
    // 不能穿透到 NavDisplay 把整个小组件设置页 pop 掉。
    //  · 面板展开（背景 / 自定义）：返回由面板自己收（MgaideBlurBottomSheet 的返回门 / Nexio 跟手收起），
    //    这里不挂任何回调，避免抢在面板前面把编辑态整个退掉；
    //  · 无面板：预测性返回开关打开 → 手势逐帧倒放进入动画（小部件滑回页面原位、压屏淡出、
    //    工具钮淡出下滑），松手取消弹回编辑态、提交才走退场；开关关闭 → BackHandler 直接走退场动画。
    val predictiveBackEnabled = rememberPredictiveBackEnabledState().value
    val backEnabled = activeSheet == CustomizeSheet.NONE && !closing
    if (backEnabled) {
        if (predictiveBackEnabled) {
            PredictiveBackHandler(enabled = true) { events ->
                try {
                    events.collect { event ->
                        val remain = (1f - event.progress).coerceIn(0f, 1f)
                        move.snapTo(remain)
                        scrim.snapTo(remain)
                        toolAlpha.snapTo(remain)
                        toolSlide.snapTo(1f - remain)
                    }
                    // 手势提交：从当前跟手位置把退场动画收完，再摘浮层（与点「取消」同一出口）
                    close(onDismiss)
                } catch (cancellation: CancellationException) {
                    // 松手取消：弹回编辑态
                    scope.launch {
                        coroutineScope {
                            launch { move.animateTo(1f, tween(MOVE_OUT_MILLIS, easing = CustomizePageEasing)) }
                            launch { scrim.animateTo(1f, tween(DIM_OUT_MILLIS, easing = CustomizePageEasing)) }
                            launch { toolAlpha.animateTo(1f, tween(TOOL_IN_MILLIS, easing = CustomizePageEasing)) }
                            launch { toolSlide.animateTo(0f, tween(TOOL_IN_MILLIS, easing = CustomizePageEasing)) }
                        }
                    }
                    throw cancellation
                }
            }
        } else {
            BackHandler(enabled = true) { cancel() }
        }
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                move.animateTo(1f, tween(MOVE_IN_MILLIS, easing = CustomizePageEasing))
            }
            // 压屏比位移晚一点起步：先让「这块是小部件」读出来，再把它周围压暗
            launch {
                scrim.animateTo(1f, tween(DIM_IN_MILLIS, easing = CustomizePageEasing))
            }
            launch {
                coroutineScope {
                    launch {
                        toolAlpha.animateTo(1f, tween(TOOL_IN_MILLIS, easing = CustomizePageEasing))
                    }
                    launch {
                        toolSlide.animateTo(0f, tween(TOOL_IN_MILLIS, easing = CustomizePageEasing))
                    }
                }
            }
        }
    }

    // 面板升起时小部件整体上移，落在「面板之上那半屏」的正中
    LaunchedEffect(activeSheet, customizeSheetHeightPx, backgroundSheetHeightPx) {
        val target = when (activeSheet) {
            CustomizeSheet.CUSTOMIZE -> customizeSheetHeightPx / 2f
            CustomizeSheet.BACKGROUND -> backgroundSheetHeightPx / 2f
            CustomizeSheet.NONE -> 0f
        }
        sheetShift.animateTo(target, tween(320, easing = CustomizePageEasing))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(3f)
            .onGloballyPositioned { overlayOrigin = it.positionInRoot() }
    ) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()
        // 源矩形换到本层坐标
        val sourceRect = remember(request.bounds, overlayOrigin) {
            request.bounds.translate(-overlayOrigin.x, -overlayOrigin.y)
        }
        val sourceW = if (sourceRect.width > 0f) sourceRect.width else screenW
        val sourceH = if (sourceRect.height > 0f) sourceRect.height else screenW
        // 只位移不缩放：落位后仍是原尺寸
        val targetLeft = (screenW - sourceW) / 2f
        val targetTop = (screenH - sourceH) / 2f
        val draftDark = rememberWidgetDark(context, draftStyle.themeMode, cover)

        // 压屏：draw 阶段读 alpha，避免每帧重组整层
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(WidgetCustomizeScrim.copy(alpha = scrim.value))
                }
                .clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = { if (activeSheet != CustomizeSheet.NONE) activeSheet = CustomizeSheet.NONE },
                )
        )

        // 小部件本体：按源尺寸布局一次，只平移，内容不重排
        Box(
            modifier = Modifier
                .width(with(densityObj) { sourceW.toDp() })
                .height(with(densityObj) { sourceH.toDp() })
                .graphicsLayer {
                    val p = move.value
                    translationX = sourceRect.left + (targetLeft - sourceRect.left) * p
                    translationY = sourceRect.top + (targetTop - sourceRect.top) * p -
                        sheetShift.value * p
                }
        ) {
            preview(request.page, draftStyle, draftDark, Modifier.fillMaxSize())
        }

        // 顶栏：取消 / 应用（实色胶囊，与 Nexio 同尺寸 84×40dp）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .graphicsLayer { alpha = scrim.value },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetChromeCapsule(
                text = tr("取消", ja = "キャンセル", en = "Cancel", hk = "取消"),
                containerColor = WidgetCustomizeCancelColor,
                onClick = { cancel() },
            )
            WidgetChromeCapsule(
                text = tr("应用", ja = "適用", en = "Apply", hk = "套用"),
                containerColor = MiuixTheme.colorScheme.primary,
                onClick = { apply() },
            )
        }

        // 底部工具栏：Nexio 同款双钮 + 中间竖分隔条 —— 「背景」（独立面板，与播放界面同款背景网格）
        // 与「自定义」（深浅模式 / 字号）。VibeMus 没有壁纸自定义，所以左钮不是选图而是背景档位。
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = WidgetCustomizeToolBottom)
                .graphicsLayer {
                    alpha = toolAlpha.value
                    translationY = toolSlide.value * 40.dp.toPx()
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.padding(WidgetCustomizeToolPadding)) {
                WidgetToolButton(
                    // 图标与播放界面底部「背景」按钮同款（MgaideIcons.Photos）
                    icon = MgaideIcons.Photos,
                    contentDescription = tr("背景", ja = "背景", en = "Background", hk = "背景"),
                    iconSize = 24.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        activeSheet = CustomizeSheet.BACKGROUND
                    },
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Box(modifier = Modifier.padding(WidgetCustomizeToolPadding)) {
                Box(
                    modifier = Modifier
                        .size(width = 2.dp, height = 36.dp)
                        .clip(CircleShape)
                        .background(WidgetCustomizeToolColor)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Box(modifier = Modifier.padding(WidgetCustomizeToolPadding)) {
                WidgetToolButton(
                    icon = Icons.Rounded.GridView,
                    contentDescription = tr("自定义", ja = "カスタマイズ", en = "Customize", hk = "自訂"),
                    iconSize = 24.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        activeSheet = CustomizeSheet.CUSTOMIZE
                    },
                )
            }
        }

        // ① 背景面板：与播放界面「背景」弹窗同一套 BackgroundStyleGrid（16:9 三档实拍预览卡、
        //    选中框缩放淡入、卡下样式名），选档直接写草稿、浮层里的小部件实时跟着变。
        MgaideBlurBottomSheet(
            show = activeSheet == CustomizeSheet.BACKGROUND,
            title = tr("背景", ja = "背景", en = "Background", hk = "背景"),
            backdrop = null,
            startAction = {
                SheetGlassIconButton(
                    onClick = { activeSheet = CustomizeSheet.NONE },
                    icon = MgaideIcons.Close,
                    contentDescription = tr("关闭", ja = "閉じる", en = "Close", hk = "關閉"),
                )
            },
            onDismissRequest = {
                if (activeSheet == CustomizeSheet.BACKGROUND) activeSheet = CustomizeSheet.NONE
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    // 底距照参考项目 SheetBottomInset：手机 = 状态栏 + 60dp，平板 = 16dp
                    .sheetContentBottomInset(isTablet = isTabletSheet)
                    .onSizeChanged { backgroundSheetHeightPx = it.height.toFloat() },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(sheetTopInset))
                BackgroundStyleGrid(
                    styles = WidgetStyleStore.BackgroundMode.entries,
                    currentStyle = draftStyle.backgroundMode,
                    label = { backgroundModeLabel(it) },
                    onPick = { mode -> draftStyle = draftStyle.copy(backgroundMode = mode) },
                    preview = { mode, modifier ->
                        WidgetPreviewBackground(
                            widgetKey = widgetKey,
                            cover = cover,
                            dark = draftDark,
                            backgroundMode = mode,
                            modifier = modifier,
                        )
                    },
                )
            }
        }

        // ② 自定义面板（连底弹窗）：剩下的外观项（深浅模式 / 字号）放在一张卡里
        MgaideBlurBottomSheet(
            show = activeSheet == CustomizeSheet.CUSTOMIZE,
            title = tr("自定义", ja = "カスタマイズ", en = "Customize", hk = "自訂"),
            backdrop = null,
            startAction = {
                SheetGlassIconButton(
                    onClick = { activeSheet = CustomizeSheet.NONE },
                    icon = MgaideIcons.Close,
                    contentDescription = tr("关闭", ja = "閉じる", en = "Close", hk = "關閉"),
                )
            },
            onDismissRequest = {
                if (activeSheet == CustomizeSheet.CUSTOMIZE) activeSheet = CustomizeSheet.NONE
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    // 底距照参考项目 SheetBottomInset：手机 = 状态栏 + 60dp，平板 = 16dp
                    .sheetContentBottomInset(isTablet = isTabletSheet)
                    .onSizeChanged { customizeSheetHeightPx = it.height.toFloat() }
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(sheetTopInset))
                Card(
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(0.dp),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        customizeContent(draftStyle) { draftStyle = it }
                    }
                }
            }
        }
    }
}

/** 顶栏胶囊（取消 / 应用）：84×40dp 实色全胶囊 + 白字 16sp Medium */
@Composable
private fun WidgetChromeCapsule(
    text: String,
    containerColor: Color,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .width(84.dp)
            .height(40.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** 底部圆形工具钮：56dp 深灰圆 + 白色图标 */
@Composable
private fun WidgetToolButton(
    icon: ImageVector,
    contentDescription: String,
    iconSize: Dp,
    onClick: () -> Unit,
    containerColor: Color = WidgetCustomizeToolColor,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(WidgetCustomizeToolSize)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = Color.White,
        )
    }
}
