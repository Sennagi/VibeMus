package com.sennagiapp.mgaide.ui.settings

import android.content.ActivityNotFoundException
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sennagiapp.mgaide.ui.components.LocalSecondaryPageBackdrop
import com.sennagiapp.mgaide.ui.components.MgGlassDropdownPreference
import com.sennagiapp.mgaide.ui.home.MineWidgetAddButtonCorner
import com.sennagiapp.mgaide.ui.i18n.tr
import com.sennagiapp.mgaide.ui.theme.MgaideIcons
import com.sennagiapp.mgaide.widget.MusicWidgetCore
import com.sennagiapp.mgaide.widget.WidgetStyleStore
import com.sennagiapp.mgaide.widget.XiaomiWidgetPinResult
import com.sennagiapp.mgaide.widget.XiaomiWidgetVariant
import com.sennagiapp.mgaide.widget.requestNativeWidgetPin
import com.sennagiapp.mgaide.widget.requestXiaomiWidget
import com.sennagiapp.mgaide.widget.widgetAppDetailsIntent
import com.sennagiapp.mgaide.widget.xiaomiWidgetPermissionIntent
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixIndication
import top.yukonga.miuix.kmp.utils.pressable

// ── 页面几何：1:1 对齐 Nexio 课程表小组件引导页（WidgetIntroScreen.kt） ──

/** 预览卡固定物理宽度：与真机 4×2 组件同量级，平板也不跟着屏宽放大。 */
private val WidgetPreviewMaxWidth = 340.dp

/** 4×2 组件预览统一宽高比 */
private const val WidgetPreviewRatio4x2 = 2.15f

/** 预览卡上下的内边距（dp） */
private val WidgetPreviewVerticalPadding = 12.dp

/** 翻转卡最大模糊半径（dp），翻转进度越过起始阈值后 0 → 此值线性渐入 */
private val WidgetPreviewFlipBlurRadius = 8.dp

/** 模糊起始阈值：翻转进度（0–1）小于此值完全清晰，越过后才开始加模糊 */
private const val WidgetPreviewBlurStartProgress = 0.12f

/** 模糊出血（dp）：RenderEffect 会把图层强制裁到自身边界 */
private val WidgetPreviewBlurBleed = 8.dp

/** 说明文字相对页边距再内缩的一点余量 */
private val WidgetIntroFeatureInset = 18.dp

/** 列表底部留白：给固定底部的「添加到桌面」按钮让位（Nexio 同款 120dp） */
private val WidgetIntroBottomSpacer = 120.dp

/** 首次进入的自动切页提示：等页面入场落定后开始 / 单程时长 / 在下一页停留时长 */
private const val WidgetIntroSwipeHintStartDelayMillis = 500L
private const val WidgetIntroSwipeHintMillis = 520
private const val WidgetIntroSwipeHintHoldMillis = 700L

/** 预览种类：决定尺寸与内容版式（安卓手机 4×2 / 大屏 Pad 2×1 / 小米 2×2 / 小米 4×2 / 小米 2×1 标题版 / 小米 2×1 封面版） */
private enum class WidgetPreviewKind { WIDE_4X2, PAD_2X1, XIAOMI_2X2, XIAOMI_4X2, XIAOMI_BAR_TITLE, XIAOMI_BAR_COVER }

/** 小组件字号档位（80%–140%，步进 5%）：安卓页与小米页共用同一套档位 */
private val WidgetTextScaleLabels = listOf("80%", "85%", "90%", "95%", "100%", "105%", "110%", "115%", "120%", "125%", "130%", "135%", "140%")

/**
 * 设置 → 小组件 → 桌面小组件（原有安卓小组件）。
 *
 * 版式 1:1 照搬 Nexio 课程表小组件引导页：居中预览卡（翻页 3D 翻转 + 边缘模糊）→ 指示器 →
 * 「自定义」胶囊（全屏自定义浮层）→ 「–」前缀特性列表 → 底部白色「小组件适应布局」选择卡 →
 * 固定底部实色「添加到桌面」按钮。预览按机型只展示对应的那一个（手机 4×2 / 大屏 Pad 2×1）。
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
    val kinds = remember(isLargeScreen) {
        if (isLargeScreen) listOf(WidgetPreviewKind.PAD_2X1)
        else listOf(WidgetPreviewKind.WIDE_4X2)
    }
    // 本页只展示当前设备对应的那一种小组件；编辑只读写它自己的外观槽位，
    // 不影响小米小组件等其他规格（2026-12-30 用户「每个小组件的编辑要独立，不要影响所有生效」）。
    val styleKey = kinds.first().styleKey
    val pagerState = rememberPagerState(pageCount = { kinds.size })

    // 外观变更计数：改档后自增，逼预览重读（key 不变只靠 remember 刷不出来）
    var appearanceRevision by remember { mutableIntStateOf(0) }

    var layoutMode by remember(styleKey) {
        mutableIntStateOf(WidgetStyleStore.loadLayoutMode(context, styleKey))
    }
    val layoutLabels = listOf(
        tr("标准", ja = "標準", en = "Standard", hk = "標準"),
        "4×6",
        "4×7",
        tr("4×6 无字", ja = "4×6 文字なし", en = "4×6 no text", hk = "4×6 無字"),
        tr("4×7 无字", ja = "4×7 文字なし", en = "4×7 no text", hk = "4×7 無字"),
    )

    // 外观当前值取本页小组件自己的槽位（各规格独立保存，互不覆盖）
    val baseStyle = remember(styleKey, appearanceRevision) {
        WidgetStyleStore.loadStyle(context, styleKey)
    }
    var themeMode by remember(appearanceRevision) { mutableStateOf(baseStyle.themeMode) }
    var textScale by remember(appearanceRevision) { mutableStateOf(baseStyle.textScale) }
    var backgroundMode by remember(appearanceRevision) { mutableStateOf(baseStyle.backgroundMode) }

    // 外观落到磁盘并刷新桌面：改字号/深浅/背景/布局都走这里，只写当前小组件的槽位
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
        WidgetStyleStore.saveLayoutMode(context, styleKey, mode)
        WidgetStyleStore.saveAppearance(context, styleKey, theme, scale, bg)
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
    val previewTitle = title ?: tr("歌曲名", ja = "曲名", en = "Song title", hk = "歌曲名")

    val features = remember(isLargeScreen) {
        if (isLargeScreen) {
            listOf(
                tr(
                    "Pad 2×1 桌面小组件",
                    ja = "Pad 2×1 ホーム画面ウィジェット",
                    en = "Pad 2×1 home screen widget",
                    hk = "Pad 2×1 桌面小組件",
                ) to tr(
                    "占用桌面 2 列 × 1 行，紧凑横条，适合平板桌面",
                    ja = "ホーム画面の 2 列 × 1 行を使うコンパクトな横長バー。タブレットのホーム画面に最適",
                    en = "Takes 2 columns × 1 row — a compact bar made for tablet home screens",
                    hk = "佔用桌面 2 列 × 1 行，緊湊橫條，適合平板桌面",
                ),
                tr(
                    "紧凑的播放控制",
                    ja = "コンパクトな再生コントロール",
                    en = "Compact playback controls",
                    hk = "緊湊嘅播放控制",
                ) to tr(
                    "小封面、歌名与播放状态，支持上一首、播放 / 暂停、下一首",
                    ja = "小さなジャケット・曲名・再生状態を表示し、前へ・再生／一時停止・次へを操作できます",
                    en = "Small artwork, title and playback state, with previous, play / pause and next controls",
                    hk = "小封面、歌名與播放狀態，支援上一首、播放 / 暫停、下一首",
                ),
                tr(
                    "外观随心调整",
                    ja = "外観を自由に調整",
                    en = "Make it yours",
                    hk = "外觀隨心調整",
                ) to tr(
                    "支持深浅模式与三档背景（模糊封面 / 取色流光 / 彩色流光），点下方「背景」「自定义」即可调整",
                    ja = "ダーク／ライトと 3 種類の背景（ぼかしカバー／取色流光／カラフル流光）に対応。下の「背景」「カスタマイズ」から変更できます",
                    en = "Supports color mode and three backgrounds (blurred cover / tone glow / colorful glow) — tap Background or Customize below to adjust",
                    hk = "支援深淺模式與三檔背景（模糊封面 / 取色流光 / 彩色流光），點下方「背景」「自訂」即可調整",
                ),
            )
        } else {
            listOf(
                tr(
                    "4×2 桌面小组件",
                    ja = "4×2 ホーム画面ウィジェット",
                    en = "4×2 home screen widget",
                    hk = "4×2 桌面小組件",
                ) to tr(
                    "占用桌面 4 列 × 2 行，横向大卡片，信息一目了然",
                    ja = "ホーム画面の 4 列 × 2 行を使う横長カード。情報がひと目でわかります",
                    en = "Takes 4 columns × 2 rows on the home screen — a wide card with everything at a glance",
                    hk = "佔用桌面 4 列 × 2 行，橫向大卡片，資訊一目了然",
                ),
                tr(
                    "完整的播放控制",
                    ja = "充実の再生コントロール",
                    en = "Full playback controls",
                    hk = "完整嘅播放控制",
                ) to tr(
                    "显示封面、歌名与播放状态，支持上一首、播放 / 暂停、下一首",
                    ja = "ジャケット・曲名・再生状態を表示し、前へ・再生／一時停止・次へを操作できます",
                    en = "Shows artwork, title and playback state, with previous, play / pause and next controls",
                    hk = "顯示封面、歌名與播放狀態，支援上一首、播放 / 暫停、下一首",
                ),
                tr(
                    "右上角妙播按钮",
                    ja = "右上のキャストボタン",
                    en = "Top-right cast button",
                    hk = "右上角妙播按鈕",
                ) to tr(
                    "点击打开 VibeMus；连接耳机、音箱等设备时自动显示对应设备图标",
                    ja = "タップで VibeMus を開きます。イヤホンやスピーカーなどを接続しているときは、その機器のアイコンに切り替わります",
                    en = "Tap to open VibeMus. When headphones, speakers or other devices are connected, it shows the matching device icon",
                    hk = "點擊開啟 VibeMus；連接耳機、喇叭等裝置時自動顯示對應裝置圖示",
                ),
                tr(
                    "外观随心调整",
                    ja = "外観を自由に調整",
                    en = "Make it yours",
                    hk = "外觀隨心調整",
                ) to tr(
                    "支持深浅模式、字号缩放与三档背景（模糊封面 / 取色流光 / 彩色流光），点下方「背景」「自定义」即可调整",
                    ja = "ダーク／ライト、文字サイズ、3 種類の背景（ぼかしカバー／取色流光／カラフル流光）に対応。下の「背景」「カスタマイズ」から変更できます",
                    en = "Supports color mode, text size and three backgrounds (blurred cover / tone glow / colorful glow) — tap Background or Customize below to adjust",
                    hk = "支援深淺模式、字號縮放與三檔背景（模糊封面 / 取色流光 / 彩色流光），點下方「背景」「自訂」即可調整",
                ),
                tr(
                    "适配桌面网格",
                    ja = "ホーム画面のグリッドに合わせる",
                    en = "Fits your home grid",
                    hk = "適配桌面網格",
                ) to tr(
                    "在页面底部选择标准、4×6、4×7 等布局，按桌面格子微调卡片上下留白",
                    ja = "ページ下部で標準・4×6・4×7 などのレイアウトを選び、ホーム画面のグリッドに合わせて上下の余白を微調整できます",
                    en = "Pick Standard, 4×6, 4×7 and more at the bottom to fine-tune the card's vertical padding for your grid",
                    hk = "在頁面底部選擇標準、4×6、4×7 等佈局，按桌面格子微調卡片上下留白",
                ),
            )
        }
    }

    WidgetIntroPage(
        title = tr("桌面小组件", ja = "ホーム画面ウィジェット", en = "Home screen widgets", hk = "桌面小組件"),
        onBack = onBack,
        pagerState = pagerState,
        kinds = kinds,
        style = baseStyle,
        cover = cover,
        onAddToHome = { addWidget(compact = isLargeScreen) },
        features = features,
        onApplyStyle = { applied ->
            applyAppearance(
                mode = applied.layoutMode,
                theme = applied.themeMode,
                scale = applied.textScale,
                bg = applied.backgroundMode,
            )
        },
        paddingSelector = if (!isLargeScreen) {
            {
                Card(
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(0.dp),
                ) {
                    WidgetSettingDropdownRow(
                        title = tr("小组件适应布局", ja = "レイアウトに合わせる", en = "Fit layout", hk = "小組件適應佈局"),
                        valueText = layoutLabels[layoutMode.coerceIn(0, layoutLabels.lastIndex)],
                        options = layoutLabels.indices.map { it to layoutLabels[it] },
                        onPick = { applyAppearance(mode = it) },
                    )
                }
            }
        } else null,
        customizeContent = { draft, update ->
            WidgetSettingDropdownRow(
                title = tr("深浅模式", ja = "ダーク／ライト", en = "Color mode", hk = "深淺模式"),
                summary = tr("组件界面的深浅色，跟随 = 使用系统设置", ja = "ウィジェットの配色。 Follow = システム設定に従う", en = "Widget color scheme. Follow = use system setting", hk = "組件介面的深淺色，跟隨 = 使用系統設定"),
                valueText = themeModeLabel(draft.themeMode),
                options = WidgetStyleStore.ThemeMode.entries.map { it to themeModeLabel(it) },
                onPick = { update(draft.copy(themeMode = it)) },
            )
            // 平板那张 2×1 紧凑小部件不做字号/留白调节，这两项只在手机显示。
            if (!isLargeScreen) {
                WidgetSettingDropdownRow(
                    title = tr("字号", ja = "文字サイズ", en = "Text size", hk = "字號"),
                    summary = tr("组件文字大小，与播放界面独立", ja = "ウィジェットの文字サイズ。再生画面とは独立", en = "Widget text size, independent of the player", hk = "組件文字大小，與播放介面獨立"),
                    valueText = WidgetTextScaleLabels[
                        (((draft.textScale - 0.8f) / 0.05f).roundToInt()).coerceIn(0, WidgetTextScaleLabels.lastIndex)
                    ],
                    options = WidgetTextScaleLabels.indices.map { i -> i to WidgetTextScaleLabels[i] },
                    onPick = { update(draft.copy(textScale = 0.8f + it * 0.05f)) },
                )
            }
        },
    ) { page, pageStyle, dark, modifier ->
        WidgetPreviewForKind(
            kind = kinds[page],
            style = pageStyle,
            dark = dark,
            title = previewTitle,
            artist = "",
            cover = cover,
            modifier = modifier,
        )
    }
}

/**
 * 设置 → 小组件 → 小米小组件（瀑布流卡片页）。
 *
 * 四个样式（2×2 / 4×2 / 2×1 标题版 / 2×1 封面版）以瀑布流卡片平铺展示：
 * 白色大卡片上方是小组件预览，下方左侧为名字 + 尺寸副标题，右侧为「自定义」胶囊与 miuix 加号圆钮
 * （加号替代原底部固定「添加到桌面」按钮）。点「自定义」把该卡片预览的原位矩形交给
 * [WidgetCustomizeOverlay]，沿用从原位飞入屏幕中央的编辑态动画；加号按对应变体一键添加。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsXiaomiWidgetsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var pendingVariantName by rememberSaveable { mutableStateOf<String?>(null) }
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
        val variant = pendingVariantName
            ?.let { name -> XiaomiWidgetVariant.entries.firstOrNull { it.name == name } }
            ?: return@rememberLauncherForActivityResult
        pendingVariantName = null
        showRequestResult(requestXiaomiWidget(context, variant))
    }
    fun addWidget(variant: XiaomiWidgetVariant) {
        val result = requestXiaomiWidget(context, variant)
        if (result != XiaomiWidgetPinResult.SHORTCUT_PERMISSION_REQUIRED) {
            showRequestResult(result)
            return
        }
        pendingVariantName = variant.name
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
        pendingVariantName = null
        showRequestResult(result)
    }

    val cards = remember {
        listOf(
            XiaomiWidgetCardInfo(
                kind = WidgetPreviewKind.XIAOMI_2X2,
                title = tr("2×2 播放控件", ja = "2×2 再生コントロール", en = "2×2 player", hk = "2×2 播放控件"),
                sizeLabel = tr("2 列 × 2 行", ja = "2 列 × 2 行", en = "2 columns × 2 rows", hk = "2 欄 × 2 行"),
            ),
            XiaomiWidgetCardInfo(
                kind = WidgetPreviewKind.XIAOMI_4X2,
                title = tr("4×2 播放控件", ja = "4×2 再生コントロール", en = "4×2 player", hk = "4×2 播放控件"),
                sizeLabel = tr("4 列 × 2 行", ja = "4 列 × 2 行", en = "4 columns × 2 rows", hk = "4 欄 × 2 行"),
            ),
            XiaomiWidgetCardInfo(
                kind = WidgetPreviewKind.XIAOMI_BAR_TITLE,
                title = tr("2×1 播放控件", ja = "2×1 再生コントロール", en = "2×1 player", hk = "2×1 播放控件"),
                sizeLabel = tr("2 列 × 1 行", ja = "2 列 × 1 行", en = "2 columns × 1 row", hk = "2 欄 × 1 行"),
            ),
            XiaomiWidgetCardInfo(
                kind = WidgetPreviewKind.XIAOMI_BAR_COVER,
                title = tr("2×1 封面播放控件", ja = "2×1 ジャケット付き再生コントロール", en = "2×1 cover player", hk = "2×1 封面播放控件"),
                sizeLabel = tr("2 列 × 1 行", ja = "2 列 × 1 行", en = "2 columns × 1 row", hk = "2 欄 × 1 行"),
            ),
        )
    }

    // 外观变更计数：改档后自增，逼预览重读
    var appearanceRevision by remember { mutableIntStateOf(0) }
    // 四种小米小组件各读自己的外观槽位（深浅 / 字号 / 背景），互不影响：
    // 编辑 2×2 不会改到 4×2 或两个 2×1，也不会波及安卓小组件。
    // 小米小组件不套适应布局留白（layoutMode 固定 0）。
    val previewStyles = remember(appearanceRevision) {
        cards.associate { card ->
            card.kind to WidgetStyleStore.loadStyle(context, card.kind.styleKey).copy(layoutMode = 0)
        }
    }

    // 外观落到当前编辑的那一种小米小组件自己的槽位并刷新桌面：只写它一个，其他规格保持原样
    fun applyAppearance(
        key: String,
        theme: WidgetStyleStore.ThemeMode,
        scale: Float,
        bg: WidgetStyleStore.BackgroundMode,
    ) {
        WidgetStyleStore.saveAppearance(context, key, theme, scale, bg)
        appearanceRevision++
        CoroutineScope(Dispatchers.IO).launch {
            MusicWidgetCore.refreshAll(context)
        }
    }

    val title = remember(appearanceRevision) { MusicWidgetCore.stateTitle(context) }
    val artist = remember(appearanceRevision) { MusicWidgetCore.stateArtist(context) }
    val cover by produceState<ImageBitmap?>(null, appearanceRevision) {
        value = withContext(Dispatchers.IO) {
            MusicWidgetCore.cachedCover(context)?.asImageBitmap()
        }
    }
    val previewTitle = title ?: tr("歌曲名", ja = "曲名", en = "Song title", hk = "歌曲名")
    val previewArtist = artist ?: tr("未知艺术家", ja = "不明なアーティスト", en = "Unknown artist", hk = "未知藝術家")

    val widgetBounds = remember { mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    var customizeRequest by remember { mutableStateOf<WidgetCustomizeRequest?>(null) }
    var customizeSettled by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        SettingsSecondaryPage(
            title = tr("小米小组件", ja = "Xiaomi ウィジェット", en = "Xiaomi widgets", hk = "小米小組件"),
            onBack = onBack,
            showLargeTitle = true,
        ) {
            item {
                val horizontalPadding = if (LocalConfiguration.current.screenWidthDp >= 600) 20.dp else 16.dp
                val cardHaptic = LocalHapticFeedback.current
                // 手动分列瀑布流：外层 SettingsSecondaryPage 已是 LazyColumn，内部再放 LazyVerticalStaggeredGrid
                // 会在无限高度约束下抛 IllegalStateException；用普通 Row + 每列 Column 按序交替分配卡片，
                // 既能由外层统一滚动，又能让各列高度按预览比例自然错落。
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding),
                ) {
                    val gap = 12.dp
                    val columnCount = if (maxWidth >= 532.dp) 2 else 1
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            repeat(columnCount) { col ->
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(gap),
                                ) {
                                    cards.forEachIndexed { index, card ->
                                        if (index % columnCount == col) {
                                            XiaomiWidgetStaggerCard(
                                                kind = card.kind,
                                                title = card.title,
                                                sizeLabel = card.sizeLabel,
                                                style = previewStyles.getValue(card.kind),
                                                cover = cover,
                                                titleText = previewTitle,
                                                artistText = previewArtist,
                                                hidePreview = customizeRequest?.page == index && !customizeSettled,
                                                onBounds = { widgetBounds[index] = it },
                                                onCustomize = {
                                                    val bounds = widgetBounds[index]
                                                    if (bounds != null) {
                                                        cardHaptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                        customizeSettled = false
                                                        customizeRequest = WidgetCustomizeRequest(page = index, bounds = bounds)
                                                    }
                                                },
                                                onAdd = { addWidget(card.kind.toXiaomiVariant()) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }

        customizeRequest?.let { request ->
            // 浮层只绑定当前编辑的那一张卡：样式取它自己的槽位，应用只写它自己的槽位
            val kind = cards[request.page].kind
            WidgetCustomizeOverlay(
                request = request,
                widgetKey = kind.styleKey,
                style = previewStyles.getValue(kind),
                cover = cover,
                onApply = { applied ->
                    applyAppearance(
                        key = kind.styleKey,
                        theme = applied.themeMode,
                        scale = applied.textScale,
                        bg = applied.backgroundMode,
                    )
                },
                onSettled = { customizeSettled = true },
                onDismiss = {
                    customizeRequest = null
                    customizeSettled = false
                },
                customizeContent = { draft, update ->
                    WidgetSettingDropdownRow(
                        title = tr("深浅模式", ja = "ダーク／ライト", en = "Color mode", hk = "深淺模式"),
                        summary = tr("组件界面的深浅色，跟随 = 使用系统设置", ja = "ウィジェットの配色。 Follow = システム設定に従う", en = "Widget color scheme. Follow = use system setting", hk = "組件介面的深淺色，跟隨 = 使用系統設定"),
                        valueText = themeModeLabel(draft.themeMode),
                        options = WidgetStyleStore.ThemeMode.entries.map { it to themeModeLabel(it) },
                        onPick = { update(draft.copy(themeMode = it)) },
                    )
                    WidgetSettingDropdownRow(
                        title = tr("字号", ja = "文字サイズ", en = "Text size", hk = "字號"),
                        summary = tr("组件文字大小，与播放界面独立", ja = "ウィジェットの文字サイズ。再生画面とは独立", en = "Widget text size, independent of the player", hk = "組件文字大小，與播放介面獨立"),
                        valueText = WidgetTextScaleLabels[
                            (((draft.textScale - 0.8f) / 0.05f).roundToInt()).coerceIn(0, WidgetTextScaleLabels.lastIndex)
                        ],
                        options = WidgetTextScaleLabels.indices.map { i -> i to WidgetTextScaleLabels[i] },
                        onPick = { update(draft.copy(textScale = 0.8f + it * 0.05f)) },
                    )
                },
            ) { page, pageStyle, dark, modifier ->
                WidgetPreviewForKind(
                    kind = cards[page].kind,
                    style = pageStyle,
                    dark = dark,
                    title = previewTitle,
                    artist = previewArtist,
                    cover = cover,
                    modifier = modifier,
                )
            }
        }
    }
}

/** 瀑布流单张小组件卡片信息：预览种类 + 标题 + 尺寸副标题。 */
private data class XiaomiWidgetCardInfo(
    val kind: WidgetPreviewKind,
    val title: String,
    val sizeLabel: String,
)

/** 瀑布流白色大卡片：上预览、下左名字与尺寸、下右「自定义」胶囊 + miuix 加号圆钮。 */
@Composable
private fun XiaomiWidgetStaggerCard(
    kind: WidgetPreviewKind,
    title: String,
    sizeLabel: String,
    style: WidgetStyleStore.Style,
    cover: ImageBitmap?,
    titleText: String,
    artistText: String,
    hidePreview: Boolean,
    onBounds: (androidx.compose.ui.geometry.Rect) -> Unit,
    onCustomize: () -> Unit,
    onAdd: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Card(
        cornerRadius = 20.dp,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(20.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val previewWidth = minOf(maxWidth, WidgetPreviewMaxWidth)
            val previewHeight = previewWidth / WidgetPreviewRatio4x2
            // 预览区不加额外上下留白：卡片四边统一 20dp 内边距，预览向内缩、留足呼吸，
            // 预览上边距 = 左右边距 = 底部文字下边距 = 预览与文字行间距；错落仅来自各组件自身预览比例。
            Column(Modifier.fillMaxWidth()) {
                val previewSize = widgetPreviewSize(kind, previewWidth, previewHeight)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewSize.height),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(previewSize)
                            .onGloballyPositioned { onBounds(it.boundsInRoot()) }
                            .graphicsLayer { alpha = if (hidePreview) 0f else 1f },
                    ) {
                        WidgetPreviewForKind(
                            kind = kind,
                            style = style,
                            dark = rememberWidgetDark(LocalContext.current, style.themeMode, cover),
                            title = titleText,
                            artist = artistText,
                            cover = cover,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = sizeLabel,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))

                    // 「自定义」胶囊：进入编辑态，从本卡预览原位飞入屏幕中央
                    val customizeInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 13.dp)
                            .pressable(
                                interactionSource = customizeInteraction,
                                indication = MiuixIndication(MiuixTheme.colorScheme.onSurface),
                            )
                            .clickable(
                                interactionSource = customizeInteraction,
                                indication = null,
                                role = Role.Button,
                            ) { onCustomize() },
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = tr("自定义", ja = "カスタマイズ", en = "Customize", hk = "自訂"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.width(8.dp))

                    // miuix 加号圆钮：替代原底部「添加到桌面」按钮，与自定义胶囊等高
                    val addInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary)
                            .pressable(
                                interactionSource = addInteraction,
                                indication = MiuixIndication(MiuixTheme.colorScheme.onPrimary),
                            )
                            .clickable(
                                interactionSource = addInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                    onAdd()
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MgaideIcons.Add,
                            contentDescription = tr("添加到桌面", ja = "ホーム画面に追加", en = "Add to home screen", hk = "添加到桌面"),
                            modifier = Modifier.size(20.dp),
                            tint = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 每种预览对应的独立外观槽位（2026-12-30 用户「每个小组件的编辑要独立，不要影响所有生效」）：
 * 设置页读写样式、预览烘焙背景、桌面端渲染都按这个 key 走同一槽位。
 */
private val WidgetPreviewKind.styleKey: String
    get() = when (this) {
        WidgetPreviewKind.WIDE_4X2 -> WidgetStyleStore.KEY_WIDE
        WidgetPreviewKind.PAD_2X1 -> WidgetStyleStore.KEY_PAD
        WidgetPreviewKind.XIAOMI_2X2 -> WidgetStyleStore.KEY_XIAOMI_COMPACT
        WidgetPreviewKind.XIAOMI_4X2 -> WidgetStyleStore.KEY_XIAOMI_WIDE
        WidgetPreviewKind.XIAOMI_BAR_TITLE -> WidgetStyleStore.KEY_XIAOMI_BAR_TITLE
        WidgetPreviewKind.XIAOMI_BAR_COVER -> WidgetStyleStore.KEY_XIAOMI_BAR_COVER
    }

/** 按预览种类分发到对应的小部件预览（页面与自定义浮层共用同一份，逐像素重合）。 */
@Composable
private fun WidgetPreviewForKind(
    kind: WidgetPreviewKind,
    style: WidgetStyleStore.Style,
    dark: Boolean,
    title: String,
    artist: String,
    cover: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    // 各规格用自己槽位的 key 烘背景：编辑 A 小组件的背景档位不会让 B 的预览跟着变
    val widgetKey = kind.styleKey
    when (kind) {
        WidgetPreviewKind.WIDE_4X2 -> WidgetPreview(
            widgetKey = widgetKey,
            style = style,
            dark = dark,
            title = title,
            isPlaying = true,
            cover = cover,
            layoutMode = style.layoutMode,
            compact = false,
            modifier = modifier,
        )
        WidgetPreviewKind.PAD_2X1 -> WidgetPreview(
            widgetKey = widgetKey,
            style = style,
            dark = dark,
            title = title,
            isPlaying = true,
            cover = cover,
            layoutMode = style.layoutMode,
            compact = true,
            modifier = modifier,
        )
        WidgetPreviewKind.XIAOMI_4X2 -> WidgetPreview(
            widgetKey = widgetKey,
            style = style,
            dark = dark,
            title = title,
            isPlaying = true,
            cover = cover,
            layoutMode = 0,
            compact = false,
            modifier = modifier,
        )
        WidgetPreviewKind.XIAOMI_2X2 -> XiaomiCompactWidgetPreview(
            widgetKey = widgetKey,
            style = style,
            dark = dark,
            title = title,
            artist = artist,
            isPlaying = true,
            cover = cover,
            modifier = modifier,
        )
        WidgetPreviewKind.XIAOMI_BAR_TITLE -> XiaomiBarTitleWidgetPreview(
            widgetKey = widgetKey,
            style = style,
            dark = dark,
            title = title,
            artist = artist,
            isPlaying = true,
            cover = cover,
            modifier = modifier,
        )
        WidgetPreviewKind.XIAOMI_BAR_COVER -> XiaomiBarCoverWidgetPreview(
            widgetKey = widgetKey,
            style = style,
            dark = dark,
            isPlaying = true,
            cover = cover,
            modifier = modifier,
        )
    }
}

/** 预览尺寸：4×2 用槽位宽高；Pad 2×1 是 0.58 倍宽的横条；小米 2×2 正方形边长 = 4×2 槽位高度；小米 2×1 按桌面实测尺寸（约 145×57dp，宽取 4×2 的 0.43 倍、高按 2.54 比例换算），保证预览内版式与桌面逐像素一致。 */
private fun widgetPreviewSize(kind: WidgetPreviewKind, previewWidth: Dp, previewHeight: Dp): DpSize = when (kind) {
    WidgetPreviewKind.WIDE_4X2, WidgetPreviewKind.XIAOMI_4X2 -> DpSize(previewWidth, previewHeight)
    WidgetPreviewKind.PAD_2X1 -> DpSize(previewWidth * 0.58f, previewWidth * 0.58f / 2f)
    WidgetPreviewKind.XIAOMI_2X2 -> DpSize(previewHeight, previewHeight)
    WidgetPreviewKind.XIAOMI_BAR_TITLE, WidgetPreviewKind.XIAOMI_BAR_COVER ->
        DpSize(previewWidth * 0.43f, previewWidth * 0.43f / 2.54f)
}

/** 小米小组件页的预览种类 → 对应的桌面 provider 变体。 */
private fun WidgetPreviewKind.toXiaomiVariant(): XiaomiWidgetVariant = when (this) {
    WidgetPreviewKind.XIAOMI_2X2 -> XiaomiWidgetVariant.COMPACT
    WidgetPreviewKind.XIAOMI_4X2 -> XiaomiWidgetVariant.WIDE
    WidgetPreviewKind.XIAOMI_BAR_TITLE -> XiaomiWidgetVariant.BAR_TITLE
    WidgetPreviewKind.XIAOMI_BAR_COVER -> XiaomiWidgetVariant.BAR_COVER
    else -> error("Not a Xiaomi widget preview: $this")
}

/**
 * 小组件引导页通用骨架：1:1 复刻 Nexio `WidgetIntroRoute` + `WidgetIntroScreen` 的整体结构。
 *
 * 自上而下：居中预览卡（横向翻页 + 3D 翻转 + 边缘模糊）→ 跑动胶囊指示器 → 「自定义」胶囊 →
 * 「–」前缀特性列表 →（可选）底部白色选择卡 → 列表底部 120dp 留白；
 * 页面最底部固定「添加到桌面」按钮（与小组件弹窗的「添加到组件」同款：squircle 实色 + 柔性反馈）。
 * 多页时首次进入会自动来回切一次页，暗示可以左右滑动（只提示一次，标记持久化在 [WidgetStyleStore]）。
 * 点「自定义」进入 Nexio 同款全屏自定义浮层（小部件移到屏幕中央 + 压屏 + 取消/应用）。
 */
@Composable
private fun WidgetIntroPage(
    title: String,
    onBack: () -> Unit,
    pagerState: PagerState,
    kinds: List<WidgetPreviewKind>,
    style: WidgetStyleStore.Style,
    cover: ImageBitmap?,
    onAddToHome: () -> Unit,
    features: List<Pair<String, String>>,
    onApplyStyle: (WidgetStyleStore.Style) -> Unit,
    customizeContent: @Composable (WidgetStyleStore.Style, (WidgetStyleStore.Style) -> Unit) -> Unit,
    paddingSelector: (@Composable () -> Unit)? = null,
    preview: @Composable (page: Int, style: WidgetStyleStore.Style, dark: Boolean, modifier: Modifier) -> Unit,
) {
    val pageCount = kinds.size
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    // 页边距口径与 Nexio 一致：平板（宽 ≥ 600dp）20dp，手机 16dp
    val horizontalPadding = if (LocalConfiguration.current.screenWidthDp >= 600) 20.dp else 16.dp
    val pageDark = rememberWidgetDark(context, style.themeMode, cover)
    // 各页小部件此刻在屏幕（root）上的矩形：自定义浮层从这里起步，首帧与页面预览逐像素重合
    val widgetBounds = remember { mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    var customizeRequest by remember { mutableStateOf<WidgetCustomizeRequest?>(null) }
    // 浮层已将小部件送回原位但尚未移除，此时放行页面内的预览
    var customizeSettled by remember { mutableStateOf(false) }

    // 首次进入（仅多页时）：预览自动切到下一页再切回来，暗示可以左右滑动；只提示一次
    LaunchedEffect(pageCount) {
        if (pageCount <= 1) return@LaunchedEffect
        if (WidgetStyleStore.isIntroSwipeHintShown(context)) return@LaunchedEffect
        delay(WidgetIntroSwipeHintStartDelayMillis)
        // 等页面落定期间用户已经自己滑走了，就不再打扰
        if (pagerState.currentPage != 0 || pagerState.isScrollInProgress) return@LaunchedEffect
        WidgetStyleStore.markIntroSwipeHintShown(context)
        pagerState.animateScrollToPage(
            page = 1,
            animationSpec = tween(WidgetIntroSwipeHintMillis, easing = FastOutSlowInEasing),
        )
        delay(WidgetIntroSwipeHintHoldMillis)
        pagerState.animateScrollToPage(
            page = 0,
            animationSpec = tween(WidgetIntroSwipeHintMillis, easing = FastOutSlowInEasing),
        )
    }

    Box(Modifier.fillMaxSize()) {
        SettingsSecondaryPage(
            title = title,
            onBack = onBack,
            showLargeTitle = true,
            floatingBottomContent = { _, _ ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                ) {
                    // 设计对齐小组件弹窗的「添加到组件」：56dp 高、squircle 16dp 圆角实色底 + 柔性反馈
                    val addInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .squircleClip(MineWidgetAddButtonCorner)
                            .squircleBackground(
                                color = MiuixTheme.colorScheme.primary,
                                cornerRadius = MineWidgetAddButtonCorner,
                            )
                            .pressable(
                                interactionSource = addInteraction,
                                indication = MiuixIndication(MiuixTheme.colorScheme.onPrimary),
                            )
                            .clickable(
                                interactionSource = addInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onAddToHome,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tr("添加到桌面", ja = "ホーム画面に追加", en = "Add to home screen", hk = "添加到桌面"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            },
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        // 一列内容 = 小部件预览宽度。用父容器实测宽度而不是屏幕宽度
                        val availableWidth = maxWidth - horizontalPadding * 2
                        val previewWidth = if (availableWidth < WidgetPreviewMaxWidth) {
                            availableWidth.coerceAtLeast(160.dp)
                        } else {
                            WidgetPreviewMaxWidth
                        }
                        val previewHeight = previewWidth / WidgetPreviewRatio4x2
                        val slotWidth = previewWidth + WidgetPreviewBlurBleed * 2
                        val slotHeight = previewHeight + WidgetPreviewBlurBleed * 2
                        // 槽位高（含出血）+ 上下各 4dp（12dp 预览留白 − 8dp 出血）
                        val pagerHeight = slotHeight + (WidgetPreviewVerticalPadding - WidgetPreviewBlurBleed) * 2

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(pagerHeight),
                            beyondViewportPageCount = 1,
                            userScrollEnabled = pageCount > 1,
                        ) { page ->
                            val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
                            val offset = (position - page).coerceIn(-1f, 1f)
                            val absOffset = abs(offset)
                            val blurProgress = ((absOffset - WidgetPreviewBlurStartProgress) /
                                (1f - WidgetPreviewBlurStartProgress)).coerceIn(0f, 1f)

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(
                                        horizontal = horizontalPadding - WidgetPreviewBlurBleed,
                                        vertical = WidgetPreviewVerticalPadding - WidgetPreviewBlurBleed,
                                    ),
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
                                                Modifier.blur((blurProgress * WidgetPreviewFlipBlurRadius.value).dp)
                                            } else Modifier
                                        )
                                        .padding(WidgetPreviewBlurBleed),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(widgetPreviewSize(kinds[page], previewWidth, previewHeight))
                                            .onGloballyPositioned { coords ->
                                                widgetBounds[page] = coords.boundsInRoot()
                                            }
                                            .graphicsLayer {
                                                alpha = if (page == customizeRequest?.page && !customizeSettled) 0f else 1f
                                            },
                                    ) {
                                        preview(page, style, pageDark, Modifier.fillMaxSize())
                                    }
                                }
                            }
                        }
                    }

                    if (pageCount > 1) {
                        Spacer(Modifier.height(4.dp))
                        WidgetPagerIndicator(pagerState = pagerState, pageCount = pageCount)
                        Spacer(Modifier.height(16.dp))
                    } else {
                        Spacer(Modifier.height(16.dp))
                    }

                    // 「自定义」入口：与 Nexio 同款 36dp 胶囊，点开全屏自定义浮层
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .clickable(role = Role.Button) {
                                val page = pagerState.currentPage
                                val bounds = widgetBounds[page]
                                if (bounds != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                    customizeSettled = false
                                    customizeRequest = WidgetCustomizeRequest(page = page, bounds = bounds)
                                }
                            }
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = tr("自定义", ja = "カスタマイズ", en = "Customize", hk = "自訂"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    // 特性列表：短横线前缀 + 标题 + 说明（Nexio FeatureItem 同款）
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPadding + WidgetIntroFeatureInset),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        features.forEach { (featureTitle, featureDesc) ->
                            WidgetFeatureItem(featureTitle, featureDesc)
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    // 底部白色选择卡（仅安卓原生页：小组件适应布局）
                    if (paddingSelector != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPadding)
                        ) {
                            paddingSelector()
                        }
                    }

                    Spacer(Modifier.height(WidgetIntroBottomSpacer))
                }
            }
        }

        // 自定义浮层：铺满整屏（含状态栏），挂在页面外侧、盖住固定底部按钮
        customizeRequest?.let { request ->
            WidgetCustomizeOverlay(
                request = request,
                widgetKey = kinds[request.page].styleKey,
                style = style,
                cover = cover,
                onApply = onApplyStyle,
                onSettled = { customizeSettled = true },
                onDismiss = {
                    customizeRequest = null
                    customizeSettled = false
                },
                customizeContent = customizeContent,
                preview = preview,
            )
        }
    }
}

/** 特性条目：短横线（primary，8×1dp 胶囊）+ 标题 16sp Medium + 说明 14sp（Nexio FeatureItem 同款）。 */
@Composable
private fun WidgetFeatureItem(title: String, description: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .padding(top = 7.dp)
                .background(MiuixTheme.colorScheme.primary, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                fontSize = 14.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        }
    }
}

/** 跑动胶囊指示器：当前页拉长，滑动时连续收放，点一下跳页（带触感）。只有一页时不显示。 */
@Composable
private fun WidgetPagerIndicator(pagerState: PagerState, pageCount: Int) {
    if (pageCount <= 1) return
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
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
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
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

private fun pagerPosition(pagerState: PagerState, pageCount: Int): Float =
    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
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

/** 背景档位名（背景面板网格卡下文字；文案与播放界面「背景」弹窗一致）。 */
internal fun backgroundModeLabel(mode: WidgetStyleStore.BackgroundMode): String = when (mode) {
    WidgetStyleStore.BackgroundMode.FOLLOW_COVER -> widgetLabel("模糊封面", "ぼかしカバー", "Blurred cover", "模糊封面")
    WidgetStyleStore.BackgroundMode.TONE_FLOW -> widgetLabel("取色流光", "取色流光", "Tone glow", "取色流光")
    WidgetStyleStore.BackgroundMode.COLOR_FLOW -> widgetLabel("彩色流光", "カラフル流光", "Colorful glow", "彩色流光")
}

/**
 * 外观下拉行：title + summary（可空），右侧当前值 + 箭头，点击弹玻璃下拉菜单。
 * 行样式、玻璃浮层、锚点跟随、展开/收起动画全部由 [MgGlassDropdownPreference] 负责。
 */
@Composable
private fun <T> WidgetSettingDropdownRow(
    title: String,
    summary: String? = null,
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
