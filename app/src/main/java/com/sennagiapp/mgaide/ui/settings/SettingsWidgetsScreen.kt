package com.sennagiapp.mgaide.ui.settings

import android.content.ActivityNotFoundException
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sennagiapp.mgaide.ui.components.LocalSecondaryPageBackdrop
import com.sennagiapp.mgaide.ui.components.MgGlassDropdownPreference
import com.sennagiapp.mgaide.ui.i18n.tr
import com.sennagiapp.mgaide.widget.MusicWidgetCore
import com.sennagiapp.mgaide.widget.WidgetStyleStore
import com.sennagiapp.mgaide.widget.XiaomiWidgetPinResult
import com.sennagiapp.mgaide.widget.requestNativeWidgetPin
import com.sennagiapp.mgaide.widget.requestXiaomiWidget
import com.sennagiapp.mgaide.widget.widgetAppDetailsIntent
import com.sennagiapp.mgaide.widget.xiaomiWidgetPermissionIntent
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 预览卡固定物理宽度：与真机 4×2 组件同量级，平板也不跟着屏宽放大。 */
private val WidgetPreviewMaxWidth = 340.dp

/** 4×2 组件预览统一宽高比 */
private const val WidgetPreviewRatio4x2 = 2.15f

/** 翻转卡模糊出血：RenderEffect 会裁到图层边界 */
private val WidgetPreviewBlurBleed = 8.dp

/** 说明文字 / 适应布局选择器与预览卡共用一条列宽 */
private data class WidgetGalleryEntry(
    val key: String,
    val ratio: Float,
    val title: String,
    val stateKey: String,
    val compact: Boolean = false,
)

/**
 * 设置 → 小组件 → 桌面小组件（原有安卓小组件）。
 *
 * 上方是播放控制小部件的实拍预览（手机 4×2 / 平板 Pad 2×1，按设备只展示对应的那一个），
 * 中间是外观设置卡（深浅模式 / 字号 / 背景模式 / 小组件适应布局），
 * 下方是「添加到桌面」的一键添加行与说明。外观改动写到 [WidgetStyleStore] 并刷新桌面。
 */
@Composable
internal fun SettingsWidgetsScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    fun addWidget(compact: Boolean) {
        if (!requestNativeWidgetPin(context, compact)) {
            Toast.makeText(
                context,
                tr(
                    "当前桌面不支持一键添加，请在桌面空白处长按，进入小部件列表添加",
                    ja = "このホーム画面はワンタップ追加に対応していません。ホーム画面の空白を長押ししてウィジェット一覧から追加してください",
                    en = "This launcher doesn't support one-tap add. Long-press an empty area on the home screen and add it from the widget list.",
                    hk = "目前桌面不支援一鍵添加，請在桌面空白處長按，進入小部件列表添加",
                ),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    // 小部件只保留手机 4×2（播放控制）与平板 2×1（播放控制(Pad)），按当前设备只展示对应的那一个。
    // 判据与播放界面「平板横屏」同源：短边 ≥ 600dp 即大屏。
    val isLargeScreen = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val pages = remember(isLargeScreen) {
        if (isLargeScreen) {
            listOf(
                WidgetGalleryEntry(
                    WidgetStyleStore.KEY_PLAYER,
                    2f,
                    tr("播放控制(Pad)", ja = "再生コントロール(Pad)", en = "Playback control (Pad)", hk = "播放控制(Pad)"),
                    "player_pad",
                    compact = true,
                ),
            )
        } else {
            listOf(
                WidgetGalleryEntry(
                    WidgetStyleStore.KEY_PLAYER,
                    WidgetPreviewRatio4x2,
                    tr("播放控制", ja = "再生コントロール", en = "Playback control", hk = "播放控制"),
                    "player",
                ),
            )
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    // 外观变更计数：融合列表改档后自增，逼预览重读（key 不变只靠 remember 刷不出来）
    var appearanceRevision by remember { mutableIntStateOf(0) }

    var layoutMode by remember { mutableIntStateOf(WidgetStyleStore.loadLayoutMode(context)) }
    val layoutLabels = listOf(
        tr("标准", ja = "標準", en = "Standard", hk = "標準"),
        "4×6",
        "4×7",
        tr("4×6 无字", ja = "4×6 文字なし", en = "4×6 no text", hk = "4×6 無字"),
        tr("4×7 无字", ja = "4×7 文字なし", en = "4×7 no text", hk = "4×7 無字"),
    )

    // 外观当前值以 player 槽位为准（saveAppearanceToAll 保证各槽位一致）
    val baseStyle = remember(appearanceRevision) {
        WidgetStyleStore.loadStyle(context, WidgetStyleStore.KEY_PLAYER)
    }
    var themeMode by remember(appearanceRevision) { mutableStateOf(baseStyle.themeMode) }
    var textScale by remember(appearanceRevision) { mutableStateOf(baseStyle.textScale) }
    var backgroundMode by remember(appearanceRevision) { mutableStateOf(baseStyle.backgroundMode) }
    val textScaleLabels = listOf("80%", "85%", "90%", "95%", "100%", "105%", "110%", "115%", "120%", "125%", "130%", "135%", "140%")

    // 外观落到磁盘并刷新桌面：改字号/深浅/背景/布局都走这里
    fun applyAppearance(
        mode: Int = layoutMode,
        theme: WidgetStyleStore.ThemeMode = themeMode,
        scale: Float = textScale,
        bg: WidgetStyleStore.BackgroundMode = backgroundMode,
    ) {
        layoutMode = mode
        themeMode = theme
        textScale = scale
        backgroundMode = bg
        WidgetStyleStore.saveLayoutMode(context, mode)
        WidgetStyleStore.saveAppearanceToAll(context, theme, scale, bg)
        appearanceRevision++
        // 合成多尺寸背景是重活，别占主线程；桌面刷新自己吞异常
        CoroutineScope(Dispatchers.IO).launch {
            MusicWidgetCore.refreshAll(context)
        }
    }

    val title = remember(appearanceRevision) { MusicWidgetCore.stateTitle(context) }
    val cover by produceState<ImageBitmap?>(null, appearanceRevision) {
        value = withContext(Dispatchers.IO) {
            MusicWidgetCore.cachedCover(context)?.asImageBitmap()
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsSecondaryPage(
            title = tr("桌面小组件", ja = "ホーム画面ウィジェット", en = "Home screen widgets", hk = "桌面小組件"),
            onBack = onBack,
            showLargeTitle = true,
        ) {
            item {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    // 预览卡与说明列共用同一条 340dp 限宽；只有可用宽度不足时才收敛
                    val availableWidth = maxWidth - 32.dp
                    val previewWidth = if (availableWidth < WidgetPreviewMaxWidth) {
                        availableWidth.coerceAtLeast(160.dp)
                    } else {
                        WidgetPreviewMaxWidth
                    }
                    val previewHeight = previewWidth / WidgetPreviewRatio4x2
                    val slotWidth = previewWidth + WidgetPreviewBlurBleed * 2
                    val slotHeight = previewHeight + WidgetPreviewBlurBleed * 2

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(slotHeight + 24.dp),
                        contentPadding = PaddingValues(
                            horizontal = ((maxWidth - slotWidth) / 2).coerceAtLeast(0.dp)
                        ),
                        pageSpacing = 8.dp,
                        beyondViewportPageCount = 1,
                        verticalAlignment = Alignment.CenterVertically,
                    ) { page ->
                        val spec = pages[page]
                        // 紧凑规格按真实落点给预览：2×1 是横条
                        val pagePreviewWidth = if (spec.compact) previewWidth * 0.58f else previewWidth
                        val pagePreviewHeight = when {
                            spec.compact && spec.ratio <= 1f -> pagePreviewWidth
                            spec.compact -> pagePreviewWidth / 2f
                            else -> pagePreviewWidth / WidgetPreviewRatio4x2
                        }
                        val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
                        val offset = (position - page).coerceIn(-1f, 1f)
                        val absOffset = abs(offset)
                        val blurProgress = ((absOffset - 0.12f) / 0.88f).coerceIn(0f, 1f)

                        val pageStyle = remember(spec.stateKey, appearanceRevision) {
                            WidgetStyleStore.loadStyle(context, spec.key)
                        }
                        val systemDark = isSystemInDarkTheme()
                        val pageDark = remember(pageStyle.themeMode, cover) {
                            when (pageStyle.themeMode) {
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

                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(slotWidth)
                                    .height(slotHeight)
                                    .graphicsLayer {
                                        cameraDistance = 48f * density
                                        rotationY = -offset * 56f
                                        val scale = 1f - 0.2f * absOffset
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .then(
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurProgress > 0.01f) {
                                            Modifier.blur((blurProgress * 8f).dp)
                                        } else Modifier
                                    )
                                    .padding(WidgetPreviewBlurBleed),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier.size(pagePreviewWidth, pagePreviewHeight)
                                ) {
                                    WidgetPreview(
                                        widgetKey = spec.key,
                                        style = pageStyle,
                                        dark = pageDark,
                                        title = title ?: tr("歌曲名", ja = "曲名", en = "Song title", hk = "歌曲名"),
                                        isPlaying = true,
                                        cover = cover,
                                        layoutMode = layoutMode,
                                        compact = spec.compact,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(4.dp))
                    WidgetPagerIndicator(pagerState = pagerState, pageCount = pages.size)
                    Spacer(Modifier.height(24.dp))
                }
            }

            // 融合型列表：深浅模式 / 字号 / 背景模式 / 适应布局
            item {
                Card(
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    insideMargin = PaddingValues(0.dp),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        WidgetSettingDropdownRow(
                            title = tr("深浅模式", ja = "ダーク／ライト", en = "Color mode", hk = "深淺模式"),
                            summary = tr("组件界面的深浅色，跟随 = 使用系统设置", ja = "ウィジェットの配色。 Follow = システム設定に従う", en = "Widget color scheme. Follow = use system setting", hk = "組件介面的深淺色，跟隨 = 使用系統設定"),
                            valueText = themeModeLabel(themeMode),
                            options = WidgetStyleStore.ThemeMode.entries.map { it to themeModeLabel(it) },
                            onPick = { applyAppearance(theme = it) },
                        )
                        // 平板那张 2×1 紧凑小部件不做字号/留白调节，这两项只在手机显示。
                        if (!isLargeScreen) {
                            WidgetSettingDropdownRow(
                                title = tr("字号", ja = "文字サイズ", en = "Text size", hk = "字號"),
                                summary = tr("组件文字大小，与播放界面独立", ja = "ウィジェットの文字サイズ。再生画面とは独立", en = "Widget text size, independent of the player", hk = "組件文字大小，與播放介面獨立"),
                                valueText = textScaleLabels[
                                    (((textScale - 0.8f) / 0.05f).roundToInt()).coerceIn(0, textScaleLabels.lastIndex)
                                ],
                                options = textScaleLabels.indices.map { i -> i to textScaleLabels[i] },
                                onPick = { applyAppearance(scale = 0.8f + it * 0.05f) },
                            )
                        }
                        WidgetSettingDropdownRow(
                            title = tr("背景模式", ja = "背景モード", en = "Background", hk = "背景模式"),
                            summary = tr("前三档与播放界面同款，另有仿系统日历的磨砂玻璃", ja = "上三つは再生画面と同じ、ほかにシステムカレンダー風のすりガラス", en = "First three match the player; plus frosted glass like the system calendar", hk = "前三檔與播放介面同款，另有仿系統日曆的磨砂玻璃"),
                            valueText = backgroundModeLabel(backgroundMode),
                            options = WidgetStyleStore.BackgroundMode.entries.map { it to backgroundModeLabel(it) },
                            onPick = { applyAppearance(bg = it) },
                        )
                        if (!isLargeScreen) {
                            WidgetSettingDropdownRow(
                                title = tr("小组件适应布局", ja = "レイアウトに合わせる", en = "Fit layout", hk = "小組件適應佈局"),
                                summary = tr("按桌面格子调整卡片上下留白", ja = "ホーム画面のグリッドに合わせて余白を調整", en = "Adjust card padding to fit the home grid", hk = "按桌面格子調整卡片上下留白"),
                                valueText = layoutLabels[layoutMode.coerceIn(0, layoutLabels.lastIndex)],
                                options = layoutLabels.indices.map { it to layoutLabels[it] },
                                onPick = { applyAppearance(mode = it) },
                            )
                        }
                    }
                }
            }

            // 添加到桌面：一键添加行 + 手动添加说明
            item {
                SmallTitle(
                    text = tr("添加到桌面", ja = "ホーム画面に追加", en = "Add to home screen", hk = "添加到桌面"),
                    modifier = Modifier.padding(start = 16.dp).offset(x = (-16).dp),
                )
                Card(
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    insideMargin = PaddingValues(0.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = tr("播放控制（4×2）", ja = "再生コントロール（4×2）", en = "Playback control (4×2)", hk = "播放控制（4×2）"),
                            summary = tr(
                                "原有安卓小组件：封面、歌名与播放控制",
                                ja = "従来の Android ウィジェット：ジャケット・曲名・再生コントロール",
                                en = "Original Android widget: artwork, title and playback controls",
                                hk = "原有安卓小組件：封面、歌名與播放控制",
                            ),
                            onClick = { addWidget(compact = false) },
                        )
                        ArrowPreference(
                            title = tr("播放控制（Pad 2×1）", ja = "再生コントロール（Pad 2×1）", en = "Playback control (Pad 2×1)", hk = "播放控制（Pad 2×1）"),
                            summary = tr(
                                "原有紧凑安卓小组件：小封面、歌名与播放控制",
                                ja = "従来のコンパクト Android ウィジェット：小さなジャケット・曲名・再生コントロール",
                                en = "Original compact Android widget: small artwork, title and playback controls",
                                hk = "原有緊湊安卓小組件：小封面、歌名與播放控制",
                            ),
                            onClick = { addWidget(compact = true) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = tr(
                        "长按桌面空白处 → 小部件 → 找到「VibeMus」，拖到桌面即可。",
                        ja = "ホーム画面の空き場所を長押し → ウィジェット → 「VibeMus」を見つけてドラッグしてください。",
                        en = "Long-press an empty spot → Widgets → find VibeMus and drag it to the home screen.",
                        hk = "長按桌面空白處 → 小部件 → 找到「VibeMus」，拖到桌面即可。",
                    ),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * 设置 → 小组件 → 小米小组件。
 *
 * 上方是小米 4×2 小组件实拍预览（与安卓 4×2 同一套版式，复用 [WidgetPreview]），
 * 中间是外观设置卡（深浅模式 / 背景模式，不含字号与适应布局），下方是小米桌面专属
 * 2×2 / 4×2 的一键添加行；权限不足时先跳 MIUI
 * 权限编辑页（或应用详情页），回来后自动重试一次。
 */
@Composable
internal fun SettingsXiaomiWidgetsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var pendingCompact by rememberSaveable { mutableStateOf<Boolean?>(null) }
    fun showRequestResult(result: XiaomiWidgetPinResult) {
        val message = when (result) {
            XiaomiWidgetPinResult.REQUESTED -> return
            XiaomiWidgetPinResult.SHORTCUT_PERMISSION_REQUIRED -> tr(
                "请在系统设置中允许 VibeMus 创建桌面快捷方式",
                ja = "システム設定で VibeMus のホーム画面ショートカット作成を許可してください",
                en = "Allow VibeMus to create home screen shortcuts in system settings.",
                hk = "請在系統設定中允許 VibeMus 建立桌面捷徑",
            )
            XiaomiWidgetPinResult.UNAVAILABLE -> tr(
                "无法添加小米小组件，请在桌面安卓小部件列表中添加",
                ja = "Xiaomi ウィジェットを追加できません。ホーム画面の Android ウィジェット一覧から追加してください",
                en = "Couldn’t add the Xiaomi widget. Add it from the Android widget list on your home screen.",
                hk = "無法添加小米小組件，請在桌面安卓小部件列表中添加",
            )
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
    val permissionEditor = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // 权限编辑页改完不一定返回 RESULT_OK，回来后直接重试一次。
        val compact = pendingCompact ?: return@rememberLauncherForActivityResult
        pendingCompact = null
        showRequestResult(requestXiaomiWidget(context, compact))
    }
    fun addWidget(compact: Boolean) {
        val result = requestXiaomiWidget(context, compact)
        if (result != XiaomiWidgetPinResult.SHORTCUT_PERMISSION_REQUIRED) {
            showRequestResult(result)
            return
        }
        pendingCompact = compact
        for (intent in listOf(xiaomiWidgetPermissionIntent(context), widgetAppDetailsIntent(context))) {
            try {
                permissionEditor.launch(intent)
                Toast.makeText(
                    context,
                    tr(
                        "请在系统设置中允许 VibeMus 创建桌面快捷方式",
                        ja = "システム設定で VibeMus のホーム画面ショートカット作成を許可してください",
                        en = "Allow VibeMus to create home screen shortcuts in system settings.",
                        hk = "請在系統設定中允許 VibeMus 建立桌面捷徑",
                    ),
                    Toast.LENGTH_LONG,
                ).show()
                return
            } catch (_: ActivityNotFoundException) {
                // 继续尝试下一个权限页
            } catch (_: SecurityException) {
                // 部分小米版本限制访问权限编辑页
            }
        }
        pendingCompact = null
        showRequestResult(result)
    }

    // 外观变更计数：改档后自增，逼预览重读
    var appearanceRevision by remember { mutableIntStateOf(0) }
    val baseStyle = remember(appearanceRevision) {
        WidgetStyleStore.loadStyle(context, WidgetStyleStore.KEY_PLAYER)
    }
    var themeMode by remember(appearanceRevision) { mutableStateOf(baseStyle.themeMode) }
    var backgroundMode by remember(appearanceRevision) { mutableStateOf(baseStyle.backgroundMode) }

    // 外观落到磁盘并刷新桌面（与桌面小组件共享同一份外观设置）
    fun applyAppearance(
        theme: WidgetStyleStore.ThemeMode = themeMode,
        bg: WidgetStyleStore.BackgroundMode = backgroundMode,
    ) {
        themeMode = theme
        backgroundMode = bg
        WidgetStyleStore.saveAppearanceToAll(context, theme, baseStyle.textScale, bg)
        appearanceRevision++
        CoroutineScope(Dispatchers.IO).launch {
            MusicWidgetCore.refreshAll(context)
        }
    }

    val title = remember(appearanceRevision) { MusicWidgetCore.stateTitle(context) }
    val cover by produceState<ImageBitmap?>(null, appearanceRevision) {
        value = withContext(Dispatchers.IO) {
            MusicWidgetCore.cachedCover(context)?.asImageBitmap()
        }
    }
    val systemDark = isSystemInDarkTheme()
    val pageDark = remember(themeMode, cover) {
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

    SettingsSecondaryPage(
        title = tr("小米小组件", ja = "Xiaomi ウィジェット", en = "Xiaomi widgets", hk = "小米小組件"),
        onBack = onBack,
        showLargeTitle = true,
    ) {
        item {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                val availableWidth = maxWidth - 32.dp
                val previewWidth = if (availableWidth < WidgetPreviewMaxWidth) {
                    availableWidth.coerceAtLeast(160.dp)
                } else {
                    WidgetPreviewMaxWidth
                }
                val previewHeight = previewWidth / WidgetPreviewRatio4x2
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // 小米 4×2 与安卓 4×2 共用同一套版式与背景合成，预览直接复用 WidgetPreview；
                    // 小米 4×2 固定基准字号、不套适应布局留白，所以 textScale 固定 1f、layoutMode 固定 0。
                    WidgetPreview(
                        widgetKey = WidgetStyleStore.KEY_PLAYER,
                        style = baseStyle.copy(textScale = 1f, layoutMode = 0),
                        dark = pageDark,
                        title = title ?: tr("歌曲名", ja = "曲名", en = "Song title", hk = "歌曲名"),
                        isPlaying = true,
                        cover = cover,
                        layoutMode = 0,
                        compact = false,
                        modifier = Modifier.size(previewWidth, previewHeight),
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }

        // 外观设置：深浅模式 / 背景模式（不含字号与适应布局）
        item {
            Card(
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    WidgetSettingDropdownRow(
                        title = tr("深浅模式", ja = "ダーク／ライト", en = "Color mode", hk = "深淺模式"),
                        summary = tr("组件界面的深浅色，跟随 = 使用系统设置", ja = "ウィジェットの配色。 Follow = システム設定に従う", en = "Widget color scheme. Follow = use system setting", hk = "組件介面的深淺色，跟隨 = 使用系統設定"),
                        valueText = themeModeLabel(themeMode),
                        options = WidgetStyleStore.ThemeMode.entries.map { it to themeModeLabel(it) },
                        onPick = { applyAppearance(theme = it) },
                    )
                    WidgetSettingDropdownRow(
                        title = tr("背景模式", ja = "背景モード", en = "Background", hk = "背景模式"),
                        summary = tr("前三档与播放界面同款，另有仿系统日历的磨砂玻璃", ja = "上三つは再生画面と同じ、ほかにシステムカレンダー風のすりガラス", en = "First three match the player; plus frosted glass like the system calendar", hk = "前三檔與播放介面同款，另有仿系統日曆的磨砂玻璃"),
                        valueText = backgroundModeLabel(backgroundMode),
                        options = WidgetStyleStore.BackgroundMode.entries.map { it to backgroundModeLabel(it) },
                        onPick = { applyAppearance(bg = it) },
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            SmallTitle(
                text = tr("添加到小米桌面", ja = "Xiaomi ホームに追加", en = "Add to Xiaomi Home", hk = "添加到小米桌面"),
                modifier = Modifier.padding(start = 16.dp).offset(x = (-16).dp),
            )
            Card(
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                insideMargin = PaddingValues(0.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = tr("播放控件（2×2）", ja = "再生コントロール（2×2）", en = "Player (2×2)", hk = "播放控件（2×2）"),
                        summary = tr(
                            "左上小封面 + 歌名 / 艺术家 + 播放控制，背景与 4×2 同源",
                            ja = "左上に小さなジャケット＋曲名・アーティスト＋再生コントロール、背景は 4×2 と共通",
                            en = "Small artwork, title / artist and controls, with the same backgrounds as 4×2",
                            hk = "左上小封面 + 歌名 / 藝術家 + 播放控制，背景與 4×2 同源",
                        ),
                        onClick = { addWidget(compact = true) },
                    )
                    ArrowPreference(
                        title = tr("播放控件（4×2）", ja = "再生コントロール（4×2）", en = "Player (4×2)", hk = "播放控件（4×2）"),
                        summary = tr(
                            "沿用 4×2 版式，支持深浅模式与背景模式",
                            ja = "4×2 レイアウト、ダーク／ライトと背景モードに対応",
                            en = "Same 4×2 layout, with color mode and background options",
                            hk = "沿用 4×2 版式，支援深淺模式與背景模式",
                        ),
                        onClick = { addWidget(compact = false) },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 跑动胶囊指示器：当前页拉长，滑动时连续收放，点一下跳页。 */
@Composable
private fun WidgetPagerIndicator(pagerState: androidx.compose.foundation.pager.PagerState, pageCount: Int) {
    val scope = rememberCoroutineScope()
    val activeColor = MiuixTheme.colorScheme.primary
    val inactiveColor = MiuixTheme.colorScheme.onSurfaceVariantActions.copy(alpha = 0.12f)
    val dot = 6.dp
    val gap = 6.dp
    val stretch = 12.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(pageCount) {
                detectTapGestures { offset ->
                    val dotPx = dot.toPx()
                    val gapPx = gap.toPx()
                    val stretchPx = stretch.toPx()
                    val position = pagerPosition(pagerState, pageCount)
                    var left = (size.width - indicatorWidth(pageCount, position, dotPx, gapPx, stretchPx)) / 2f
                    for (index in 0 until pageCount) {
                        val width = dotPx + stretchPx * indicatorWeight(index, position)
                        if (offset.x >= left && offset.x <= left + width) {
                            if (index != pagerState.currentPage) {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                            break
                        }
                        left += width + gapPx
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val dotPx = dot.toPx()
            val gapPx = gap.toPx()
            val stretchPx = stretch.toPx()
            val position = pagerPosition(pagerState, pageCount)
            var left = (size.width - indicatorWidth(pageCount, position, dotPx, gapPx, stretchPx)) / 2f
            val centerY = size.height / 2f
            for (index in 0 until pageCount) {
                val weight = indicatorWeight(index, position)
                val width = dotPx + stretchPx * weight
                drawRoundRect(
                    color = lerp(inactiveColor, activeColor, weight),
                    topLeft = Offset(left, centerY - dotPx / 2f),
                    size = Size(width, dotPx),
                    cornerRadius = CornerRadius(dotPx / 2f),
                )
                left += width + gapPx
            }
        }
    }
}

private fun pagerPosition(
    pagerState: androidx.compose.foundation.pager.PagerState,
    pageCount: Int,
): Float = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
    .coerceIn(0f, (pageCount - 1).coerceAtLeast(0).toFloat())

private fun indicatorWeight(index: Int, position: Float): Float =
    (1f - abs(position - index)).coerceIn(0f, 1f)

private fun indicatorWidth(
    pageCount: Int,
    position: Float,
    dotPx: Float,
    gapPx: Float,
    stretchPx: Float,
): Float {
    if (pageCount <= 0) return 0f
    var total = gapPx * (pageCount - 1)
    for (index in 0 until pageCount) {
        total += dotPx + stretchPx * indicatorWeight(index, position)
    }
    return total
}

/** 小部件状态档位文案：按当前应用语言取，避免 enum label 缓存导致切语言不刷新。 */
private fun widgetLabel(zh: String, ja: String, en: String, hk: String): String = tr(zh, ja = ja, en = en, hk = hk)

private fun themeModeLabel(mode: WidgetStyleStore.ThemeMode): String = when (mode) {
    WidgetStyleStore.ThemeMode.FOLLOW_SYSTEM -> widgetLabel("跟随", "フォロー", "Follow", "跟隨")
    WidgetStyleStore.ThemeMode.FOLLOW_PLAYER -> widgetLabel("跟随播放界面", "再生画面に従う", "Follow player", "跟隨播放介面")
    WidgetStyleStore.ThemeMode.DARK -> widgetLabel("深色", "ダーク", "Dark", "深色")
    WidgetStyleStore.ThemeMode.LIGHT -> widgetLabel("浅色", "ライト", "Light", "淺色")
}

private fun backgroundModeLabel(mode: WidgetStyleStore.BackgroundMode): String = when (mode) {
    WidgetStyleStore.BackgroundMode.FOLLOW_COVER -> widgetLabel("模糊封面", "ぼかしカバー", "Blurred cover", "模糊封面")
    WidgetStyleStore.BackgroundMode.TONE_FLOW -> widgetLabel("取色流光", "取色流光", "Tone glow", "取色流光")
    WidgetStyleStore.BackgroundMode.COLOR_FLOW -> widgetLabel("彩色流光", "カラフル流光", "Colorful glow", "彩色流光")
    WidgetStyleStore.BackgroundMode.GLASS -> widgetLabel("磨砂玻璃", "すりガラス", "Frosted glass", "磨砂玻璃")
}

/**
 * 外观下拉行：title + summary，右侧当前值 + 箭头，点击弹玻璃下拉菜单。
 * 行样式、玻璃浮层、锚点跟随、展开/收起动画全部由 [MgGlassDropdownPreference] 负责。
 */
@Composable
private fun <T> WidgetSettingDropdownRow(
    title: String,
    summary: String,
    valueText: String,
    options: List<Pair<T, String>>,
    onPick: (T) -> Unit,
) {
    val selectedIndex = options.indexOfFirst { it.second == valueText }.coerceAtLeast(0)
    MgGlassDropdownPreference(
        title = title,
        summary = summary,
        items = options.map { it.second },
        selectedIndex = selectedIndex,
        onSelectedIndexChange = { index ->
            options.getOrNull(index)?.let { (value, _) -> onPick(value) }
        },
        // 页面背板由 MgListPage 经 LocalSecondaryPageBackdrop 透出；未开模糊时为 null，
        // miuix 会回落不透明填充。
        backdrop = LocalSecondaryPageBackdrop.current,
    )
}
