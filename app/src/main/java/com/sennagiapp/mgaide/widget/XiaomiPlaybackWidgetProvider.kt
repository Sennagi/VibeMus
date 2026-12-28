package com.sennagiapp.mgaide.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.LruCache
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import com.sennagiapp.mgaide.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 小米桌面专属小组件（2×2 / 4×2 / 2×1 标题版 / 2×1 封面版）。
 *
 * 与原有安卓小组件（[MusicPlayerWidgetProvider] / [MusicPlayerPadWidgetProvider]）分开：
 * - manifest 标 `miuiWidget=true` / `miuiAutoScale=false`，系统/小米桌面把它当小米小部件；
 * - 4×2 直接复用原有安卓 4×2 小组件的布局（[MusicWidgetCore.layoutId]）、位图背景合成
 *   （模糊封面 / 取色流光 / 彩色流光）与深浅色板，支持同一套背景设计修改能力，
 *   字号随「字号」设置缩放，不套适应布局留白；
 * - 2×2 独立版式（左上小封面 + 右上圆形打开应用 + 歌名/艺术家 + 上一首/播放/下一首），
 *   比例对齐小米控制中心音乐卡（13dp 内边距、40dp 封面、28dp 圆钮、28/34/28dp 控制键），
 *   背景与深浅配色同样走 [WidgetStyleStore]（与 4×2 同一套背景合成与色板）；
 * - 2×1 标题版：参照小米 2×1 音乐小部件——左侧歌名 / 艺术家 + 右侧 36dp 圆形播放暂停钮；
 * - 2×1 封面版：左侧 40dp 圆角专辑封面 + 紧跟圆形播放暂停钮 + 最右侧下一首圆形钮；
 *   两个 2×1 同样走同一套背景合成、色板与字号倍率；
 * - 数据源复用现有 [MusicWidgetCore] 的落盘状态与封面缓存，控制按钮复用
 *   [MusicWidgetCore.servicePendingIntent] 发往 PlaybackService 的既有动作。
 */
open class XiaomiPlaybackWidgetProvider : AppWidgetProvider() {
    internal open val variant = XiaomiWidgetVariant.WIDE

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        confirmXiaomiWidgetPin(context, manager, variant, ids)
        XiaomiWidgetRenderer.renderSaved(context, manager, ids, variant)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) = onUpdate(context, manager, intArrayOf(appWidgetId))

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_WIDGET_PINNED) {
            showWidgetPinSuccess(context)
            return
        }
        if (intent.action == ACTION_MIUI_APPWIDGET_UPDATE) {
            val manager = AppWidgetManager.getInstance(context)
            val installedIds = manager.getAppWidgetIds(ComponentName(context, variant.provider))
            val requestedIds = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
            val ids = if (requestedIds == null) installedIds else installedIds.filter { it in requestedIds }.toIntArray()
            if (ids.isNotEmpty()) onUpdate(context, manager, ids)
            return
        }
        super.onReceive(context, intent)
    }
}

class XiaomiCompactPlaybackWidgetProvider : XiaomiPlaybackWidgetProvider() {
    override val variant = XiaomiWidgetVariant.COMPACT
}

class XiaomiWidePlaybackWidgetProvider : XiaomiPlaybackWidgetProvider() {
    override val variant = XiaomiWidgetVariant.WIDE
}

/** 2×1 标题版：歌名 / 艺术家 + 圆形播放暂停钮（参照小米 2×1 音乐小部件）。 */
class XiaomiBarTitlePlaybackWidgetProvider : XiaomiPlaybackWidgetProvider() {
    override val variant = XiaomiWidgetVariant.BAR_TITLE
}

/** 2×1 封面版：圆角专辑封面 + 播放暂停钮 + 下一首钮。 */
class XiaomiBarCoverPlaybackWidgetProvider : XiaomiPlaybackWidgetProvider() {
    override val variant = XiaomiWidgetVariant.BAR_COVER
}

internal enum class XiaomiWidgetVariant(
    val provider: Class<out XiaomiPlaybackWidgetProvider>,
    val layout: Int,
    val minWidthDp: Float,
    val minHeightDp: Float,
    /** 非 4×2 的紧凑规格：圆角走 compact 档、背景按实际尺寸现烘；4×2 复用安卓 4×2 布局。 */
    val compact: Boolean,
) {
    COMPACT(XiaomiCompactPlaybackWidgetProvider::class.java, R.layout.widget_xiaomi_player_compact, 110f, 110f, true),
    WIDE(XiaomiWidePlaybackWidgetProvider::class.java, R.layout.widget_music_player, 300f, 110f, false),
    BAR_TITLE(XiaomiBarTitlePlaybackWidgetProvider::class.java, R.layout.widget_xiaomi_player_bar_title, 110f, 55f, true),
    BAR_COVER(XiaomiBarCoverPlaybackWidgetProvider::class.java, R.layout.widget_xiaomi_player_bar_cover, 110f, 55f, true),
}

private const val ACTION_MIUI_APPWIDGET_UPDATE = "miui.appwidget.action.APPWIDGET_UPDATE"
private const val TAG = "XiaomiWidget"
private const val XIAOMI_WIDGET_ARTWORK_SAMPLE_PX = 512

@Volatile
private var trimmedArtworkSource: Pair<Bitmap, Bitmap>? = null

/**
 * 2×1 封面版专用：部分歌曲的封面是「16:9 清晰插画 + 上下模糊填充」拼成的 1:1 图，
 * 直接铺进小方形封面时会在上下出现两条水平切割线。这里用低分辨率行梯度检测模糊带，
 * 只裁掉上下明显比中间平滑的模糊边（返回全宽的中间清晰区域，交给 roundedArtwork 居中裁切铺满）；
 * 正常 1:1 封面上下边缘同样有细节，判定不通过时原样返回，不会误裁。
 */
internal fun trimBlurredBars(source: Bitmap): Bitmap {
    trimmedArtworkSource?.takeIf { it.first === source }?.let { return it.second }
    val result = runCatching {
        val w = 48
        val h = (w.toFloat() * source.height / source.width).roundToInt().coerceIn(24, 96)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val gray = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = small.getPixel(x, y)
                gray[y * w + x] = (p shr 16 and 0xFF) * 30 + (p shr 8 and 0xFF) * 59 + (p and 0xFF) * 11
            }
        }
        val energy = FloatArray(h - 1)
        for (y in 0 until h - 1) {
            var sum = 0
            for (x in 0 until w - 1) sum += abs(gray[y * w + x] - gray[(y + 1) * w + x])
            energy[y] = sum / (w - 1).toFloat()
        }
        fun avg(from: Int, until: Int): Float {
            if (until <= from) return 0f
            var sum = 0f
            for (i in from until until) sum += energy[i]
            return sum / (until - from)
        }
        val q1 = h / 4
        val q3 = h * 3 / 4
        val mid = avg(q1, q3)
        val top = avg(0, q1)
        val bottom = avg(q3, h - 1)
        if (mid > 6f && top < mid * 0.55f && bottom < mid * 0.55f) {
            val threshold = mid * 0.7f
            var clearTop = -1
            for (y in q1 downTo 1) {
                if (energy[y] > threshold) { clearTop = y; break }
            }
            var clearBottom = -1
            for (y in q3 until h - 1) {
                if (energy[y] > threshold) { clearBottom = y; break }
            }
            if (clearTop in (h * 0.05f).toInt()..(h * 0.4f).toInt() &&
                clearBottom in (h * 0.6f).toInt()..(h * 0.95f).toInt() &&
                clearBottom - clearTop > h * 0.45f
            ) {
                val topPx = (clearTop.toFloat() / h * source.height).roundToInt()
                val bottomPx = (clearBottom.toFloat() / h * source.height).roundToInt()
                Bitmap.createBitmap(source, 0, topPx, source.width, (bottomPx - topPx).coerceAtLeast(1))
            } else source
        } else source
    }.getOrDefault(source)
    trimmedArtworkSource = source to result
    return result
}

private data class XiaomiWidgetState(
    val title: String? = null,
    val artist: String? = null,
    val hasTrack: Boolean = false,
    val playing: Boolean = false,
)

private data class ArtworkGeometry(val width: Int, val height: Int, val radius: Float)

internal object XiaomiWidgetRenderer {

    private var preparedArtworkSource: Bitmap? = null
    private val preparedArtwork = LruCache<ArtworkGeometry, Bitmap>(8)
    private var placeholder: Pair<Int, Bitmap>? = null

    /** App 内播放状态变化（[MusicWidgetCore.refreshAll]）→ 刷新全部小米小组件（2×2 / 4×2 / 两个 2×1）。 */
    @Synchronized
    fun refreshAll(context: Context, title: String?, artist: String?, isPlaying: Boolean, cover: Bitmap?) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val state = XiaomiWidgetState(
            title = title,
            artist = artist,
            hasTrack = title != null || artist != null,
            playing = isPlaying,
        )
        for (variant in XiaomiWidgetVariant.entries) {
            val ids = manager.getAppWidgetIds(ComponentName(context, variant.provider))
            if (ids.isEmpty()) continue
            render(context, manager, ids, variant, state, cover)
        }
    }

    /** 系统/小米桌面触发 onUpdate：用落盘状态与封面缓存渲染。 */
    @Synchronized
    fun renderSaved(context: Context, manager: AppWidgetManager, ids: IntArray, variant: XiaomiWidgetVariant) {
        val title = MusicWidgetCore.stateTitle(context)
        val artist = MusicWidgetCore.stateArtist(context)
        val state = XiaomiWidgetState(
            title = title,
            artist = artist,
            hasTrack = title != null || artist != null,
            playing = MusicWidgetCore.stateIsPlaying(context),
        )
        render(context, manager, ids, variant, state, MusicWidgetCore.cachedCover(context))
    }

    private fun render(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        variant: XiaomiWidgetVariant,
        state: XiaomiWidgetState,
        artwork: Bitmap?,
    ) {
        if (ids.isEmpty()) return
        if (variant == XiaomiWidgetVariant.WIDE) {
            renderWide(context, manager, ids, state, artwork)
            return
        }
        val launch = MusicWidgetCore.openAppPendingIntent(context)
        // 2×2 与两个 2×1 共用同一套外观口径：深浅模式 + 三档背景模式（模糊封面 / 取色流光 / 彩色流光）。
        val dark = WidgetStyleStore.resolveDark(context, WidgetStyleStore.KEY_PLAYER, artwork)
        val palette = widgetPalette(dark)
        // 字号随「字号」设置缩放（与 4×2 同口径：标题 15dp / 副标题 12dp × textScale）
        val textScale = WidgetStyleStore.loadStyle(context, WidgetStyleStore.KEY_PLAYER).textScale
        // 右上角「妙播」按钮（仅 2×2 有）：外接音频输出设备识别与图标映射见 WidgetAudioDevice.kt
        val audioDevice = WidgetAudioDeviceDetector.current(context)
        fun viewsForSize(width: Float, height: Float): RemoteViews = when (variant) {
            XiaomiWidgetVariant.COMPACT ->
                compactViews(context, state, artwork, palette, textScale, audioDevice, launch, width, height)
            XiaomiWidgetVariant.BAR_TITLE ->
                barTitleViews(context, state, artwork, palette, textScale, launch, width, height)
            XiaomiWidgetVariant.BAR_COVER ->
                barCoverViews(context, state, artwork, palette, launch, width, height)
            XiaomiWidgetVariant.WIDE -> error("WIDE is rendered by renderWide")
        }
        for (id in ids) {
            val options = manager.getAppWidgetOptions(id)
            try {
                val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    .takeIf { it > 0 }?.toFloat() ?: variant.minWidthDp
                val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                    .takeIf { it > 0 }?.toFloat() ?: variant.minHeightDp
                val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    @Suppress("DEPRECATION")
                    val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                    val valid = sizes.orEmpty().filter { it.height > 0f && it.width > 0f }.distinct().take(16)
                    if (valid.isNotEmpty()) RemoteViews(valid.associateWith { viewsForSize(it.width, it.height) })
                    else viewsForSize(minWidth, minHeight)
                } else {
                    val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
                        .takeIf { it > 0 }?.toFloat() ?: minWidth
                    val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                        .takeIf { it > 0 }?.toFloat() ?: minHeight
                    if (minWidth == maxWidth && minHeight == maxHeight) viewsForSize(minWidth, minHeight)
                    else RemoteViews(viewsForSize(maxWidth, minHeight), viewsForSize(minWidth, maxHeight))
                }
                manager.updateAppWidget(id, views)
            } catch (exception: RuntimeException) {
                Log.w(TAG, "Could not deliver Xiaomi playback widget", exception)
            }
        }
    }

    /** 2×2：左上小封面 + 右上妙播按钮 + 歌名 / 艺术家 + 上一首 / 播放暂停 / 下一首。 */
    private fun compactViews(
        context: Context,
        state: XiaomiWidgetState,
        artwork: Bitmap?,
        palette: WidgetPalette,
        textScale: Float,
        audioDevice: WidgetAudioDeviceKind?,
        launch: PendingIntent,
        width: Float,
        height: Float,
    ): RemoteViews = RemoteViews(context.packageName, XiaomiWidgetVariant.COMPACT.layout).apply {
        applyXiaomiBackground(context, artwork, width, height, palette.isDark)
        setTextViewText(R.id.widget_title, widgetTitleText(context, state))
        setTextViewText(R.id.widget_artist, widgetArtistText(context, state))
        // DIP 单位 = 不吃系统字体缩放；字号倍率跟随「字号」设置（与 4×2 同口径）
        setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_DIP, 15f * textScale)
        setTextViewTextSize(R.id.widget_artist, TypedValue.COMPLEX_UNIT_DIP, 12f * textScale)
        // 左上角小封面：API 31+ 原图交给 ImageView 圆角背景 + outline；低版本烘圆角方图
        val thumb = compactCoverThumb(context, artwork)
        if (thumb == null) setImageViewResource(R.id.widget_cover, R.drawable.mg_ic_album_placeholder)
        else setImageViewBitmap(R.id.widget_cover, thumb)

        setOnClickPendingIntent(R.id.widget_cover, launch)
        setOnClickPendingIntent(R.id.widget_title, launch)
        setOnClickPendingIntent(R.id.widget_artist, launch)
        setOnClickPendingIntent(R.id.widget_open_app, launch)
        setImageViewResource(
            R.id.widget_play_pause,
            if (state.playing) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
        )
        setContentDescription(R.id.widget_play_pause, context.getString(R.string.widget_play_pause_desc))
        bindWidgetControl(context, R.id.widget_previous, 102, "ACTION_PREVIOUS", state.hasTrack)
        bindWidgetControl(context, R.id.widget_play_pause, 100, "ACTION_PLAY_PAUSE", state.hasTrack)
        bindWidgetControl(context, R.id.widget_next, 101, "ACTION_NEXT", state.hasTrack)
        // 文字与图标颜色跟 widgetPalette（与背景位图的深浅薄膜同一口径）
        setTextColor(R.id.widget_title, palette.title)
        setTextColor(R.id.widget_artist, palette.state)
        for (id in intArrayOf(R.id.widget_previous, R.id.widget_play_pause, R.id.widget_next)) {
            setInt(id, "setColorFilter", palette.iconTint)
        }
        // 右上角「妙播」按钮：有外接音频设备 → 套圆片底并显示设备图标；没设备 → 不套圈（投屏图标）。
        bindOpenAppButton(context, palette, audioDevice)
    }

    /** 2×1 标题版：左侧歌名 / 艺术家 + 右侧圆形播放暂停钮（参照小米 2×1 音乐小部件）。 */
    private fun barTitleViews(
        context: Context,
        state: XiaomiWidgetState,
        artwork: Bitmap?,
        palette: WidgetPalette,
        textScale: Float,
        launch: PendingIntent,
        width: Float,
        height: Float,
    ): RemoteViews = RemoteViews(context.packageName, XiaomiWidgetVariant.BAR_TITLE.layout).apply {
        applyXiaomiBackground(context, artwork, width, height, palette.isDark)
        setTextViewText(R.id.widget_title, widgetTitleText(context, state))
        setTextViewText(R.id.widget_artist, widgetArtistText(context, state))
        setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_DIP, 15f * textScale)
        setTextViewTextSize(R.id.widget_artist, TypedValue.COMPLEX_UNIT_DIP, 12f * textScale)
        setTextColor(R.id.widget_title, palette.title)
        setTextColor(R.id.widget_artist, palette.state)
        setOnClickPendingIntent(R.id.widget_background, launch)
        setOnClickPendingIntent(R.id.widget_title, launch)
        setOnClickPendingIntent(R.id.widget_artist, launch)
        bindBarCircleButton(
            R.id.widget_play_pause,
            palette,
            if (state.playing) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
        )
        setContentDescription(R.id.widget_play_pause, context.getString(R.string.widget_play_pause_desc))
        bindWidgetControl(context, R.id.widget_play_pause, 100, "ACTION_PLAY_PAUSE", state.hasTrack)
    }

    /** 2×1 封面版：圆角专辑封面 + 播放暂停钮 + 最右侧下一首钮。 */
    private fun barCoverViews(
        context: Context,
        state: XiaomiWidgetState,
        artwork: Bitmap?,
        palette: WidgetPalette,
        launch: PendingIntent,
        width: Float,
        height: Float,
    ): RemoteViews = RemoteViews(context.packageName, XiaomiWidgetVariant.BAR_COVER.layout).apply {
        applyXiaomiBackground(context, artwork, width, height, palette.isDark)
        // 2×1 卡片的宽高由桌面网格决定，按实际高度自适应：封面固定 40dp 正方形（XML 尺寸不动，
        // 避免动态改 ImageView 尺寸触发桌面端缩放异常），四边统一内边距 inset = (高 - 40dp)/2，
        // 保证封面距左 = 距上 = 距下严格相等；播放键间距随 inset 联动，保持距卡左 63dp。
        val res = context.resources
        val density = res.displayMetrics.density
        val minInsetPx = 6f * density
        val heightPx = height * density
        val coverSizeDp = res.getDimension(R.dimen.widget_xiaomi_compact_cover_size) / density
        val coverPx = coverSizeDp * density
        val insetPx = ((heightPx - coverPx) / 2f).roundToInt().coerceAtLeast(minInsetPx.roundToInt())
        val contentId = R.id.widget_bar_cover_content
        val coverId = R.id.widget_cover
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setViewPadding(contentId, insetPx, insetPx, insetPx, insetPx)
            val playScreenPx = 63f * density
            val gapPx = (playScreenPx - insetPx - coverPx).roundToInt()
            setViewLayoutMargin(
                R.id.widget_play_pause,
                RemoteViews.MARGIN_START,
                gapPx.toFloat(),
                TypedValue.COMPLEX_UNIT_PX,
            )
        }
        // 左侧圆角矩形专辑封面：先裁掉「中间清晰 + 上下模糊填充」封面图的模糊条（仅 2×1 生效），
        // 再由 roundedArtwork 居中裁切并烘成 1:1 圆角方图，确保清晰画面铺满封面、无上下切割线。
        val cornerDp = res.getDimension(R.dimen.widget_xiaomi_compact_cover_corner) / density
        val thumb = roundedArtwork(context, coverSizeDp, coverSizeDp, cornerDp, artwork?.let { trimBlurredBars(it) })
        if (thumb == null) setImageViewResource(coverId, R.drawable.mg_ic_album_placeholder)
        else setImageViewBitmap(coverId, thumb)
        setOnClickPendingIntent(R.id.widget_background, launch)
        setOnClickPendingIntent(coverId, launch)
        // 按钮不套圆底：与 2×2 播放控制行同款图标，播放 / 暂停与下一首同为 34dp，色板着色
        setImageViewResource(
            R.id.widget_play_pause,
            if (state.playing) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
        )
        setContentDescription(R.id.widget_play_pause, context.getString(R.string.widget_play_pause_desc))
        bindWidgetControl(context, R.id.widget_play_pause, 100, "ACTION_PLAY_PAUSE", state.hasTrack)
        setImageViewResource(R.id.widget_next, R.drawable.mg_ic_widget_skip_next)
        setContentDescription(R.id.widget_next, context.getString(R.string.widget_next_desc))
        bindWidgetControl(context, R.id.widget_next, 101, "ACTION_NEXT", state.hasTrack)
        for (id in intArrayOf(R.id.widget_play_pause, R.id.widget_next)) {
            setInt(id, "setColorFilter", palette.iconTint)
        }
    }

    private fun RemoteViews.applyXiaomiBackground(
        context: Context,
        artwork: Bitmap?,
        width: Float,
        height: Float,
        dark: Boolean,
    ) {
        setImageViewBitmap(
            R.id.widget_background,
            composeWidgetBackground(
                context = context,
                key = WidgetStyleStore.KEY_PLAYER,
                cover = artwork,
                wDp = width.roundToInt().coerceAtLeast(64),
                hDp = height.roundToInt().coerceAtLeast(64),
                dark = dark,
            ),
        )
        // 圆角不烘进位图：与 4×2 同口径，交给宿主按真实尺寸裁（小米紧凑档 18dp）
        applyWidgetBackgroundOutline(this, R.id.widget_background, compact = true)
    }

    private fun RemoteViews.bindWidgetControl(
        context: Context,
        id: Int,
        requestCode: Int,
        action: String,
        enabled: Boolean,
    ) {
        setBoolean(id, "setEnabled", enabled)
        setInt(id, "setImageAlpha", if (enabled) 255 else 90)
        setOnClickPendingIntent(
            id,
            if (enabled) MusicWidgetCore.servicePendingIntent(context, requestCode, action) else null,
        )
    }

    /** 2×1 圆形按钮：深浅圆片底（12% 白 / 8% 墨）+ 图标 + 色板着色，与 2×2 右上妙播圆钮同款底。 */
    private fun RemoteViews.bindBarCircleButton(id: Int, palette: WidgetPalette, iconRes: Int) {
        setInt(
            id,
            "setBackgroundResource",
            if (palette.isDark) R.drawable.widget_xiaomi_compact_circle_button_dark
            else R.drawable.widget_xiaomi_compact_circle_button,
        )
        setImageViewResource(id, iconRes)
        setInt(id, "setColorFilter", palette.iconTint)
    }

    private fun widgetTitleText(context: Context, state: XiaomiWidgetState): String =
        if (state.hasTrack) {
            state.title?.takeIf(String::isNotBlank) ?: context.getString(R.string.widget_xiaomi_unknown_title)
        } else {
            context.getString(R.string.app_name)
        }

    private fun widgetArtistText(context: Context, state: XiaomiWidgetState): String =
        if (state.hasTrack) {
            state.artist?.takeIf(String::isNotBlank) ?: context.getString(R.string.widget_xiaomi_unknown_artist)
        } else {
            context.getString(R.string.widget_xiaomi_empty)
        }

    /**
     * 4×2：直接复用原有安卓 4×2 小组件的版式与背景设计（[MusicWidgetCore.renderForId]）：
     * 背景位图走同一套模糊封面 / 取色流光 / 彩色流光合成与深浅色板，字号随「字号」设置缩放，
     * 不套适应布局留白。
     */
    private fun renderWide(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        state: XiaomiWidgetState,
        artwork: Bitmap?,
    ) {
        val fallback = WidgetSize(
            XiaomiWidgetVariant.WIDE.minWidthDp.roundToInt(),
            XiaomiWidgetVariant.WIDE.minHeightDp.roundToInt(),
        )
        for (id in ids) {
            try {
                manager.updateAppWidget(
                    id,
                    MusicWidgetCore.renderForId(
                        context = context,
                        manager = manager,
                        appWidgetId = id,
                        title = state.title,
                        isPlaying = state.playing,
                        cover = artwork,
                        applyTextScale = true,
                        applyLayoutPadding = false,
                        fallback = fallback,
                    ),
                )
            } catch (exception: RuntimeException) {
                Log.w(TAG, "Could not deliver Xiaomi playback widget", exception)
            }
        }
    }

    /** 2×2 左上角小封面：API 31+ 原图交给 ImageView 圆角背景 + outline；低版本烘圆角方图。 */
    private fun compactCoverThumb(
        context: Context,
        artwork: Bitmap?,
        coverSizeDp: Float = context.resources.getDimension(R.dimen.widget_xiaomi_compact_cover_size) /
            context.resources.displayMetrics.density,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return artwork
        val resources = context.resources
        val density = resources.displayMetrics.density
        val cornerDp = resources.getDimension(R.dimen.widget_xiaomi_compact_cover_corner) / density
        return roundedArtwork(context, coverSizeDp, coverSizeDp, cornerDp, artwork)
    }

    private fun roundedArtwork(
        context: Context,
        width: Float,
        height: Float,
        radiusDp: Float,
        artwork: Bitmap?,
    ): Bitmap? {
        val source = artwork ?: run {
            val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            placeholder?.takeIf { it.first == nightMode }?.second
                ?: renderPlaceholderArtwork(context, XIAOMI_WIDGET_ARTWORK_SAMPLE_PX)
                    ?.also { placeholder = nightMode to it }
        } ?: return null
        if (preparedArtworkSource !== source) {
            preparedArtworkSource = source
            preparedArtwork.evictAll()
        }
        val outputEdge = minOf(XIAOMI_WIDGET_ARTWORK_SAMPLE_PX, maxOf(source.width, source.height))
        val outputScale = outputEdge / maxOf(width, height)
        val bitmapWidth = (width * outputScale).roundToInt().coerceAtLeast(1)
        val bitmapHeight = (height * outputScale).roundToInt().coerceAtLeast(1)
        val radius = radiusDp * outputScale
        val geometry = ArtworkGeometry(bitmapWidth, bitmapHeight, radius)
        preparedArtwork.get(geometry)?.let { return it }
        val scale = maxOf(bitmapWidth.toFloat() / source.width, bitmapHeight.toFloat() / source.height)
        val transform = Matrix().apply {
            setScale(scale, scale)
            postTranslate((bitmapWidth - source.width * scale) / 2f, (bitmapHeight - source.height * scale) / 2f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply { setLocalMatrix(transform) }
        }
        return createBitmap(bitmapWidth, bitmapHeight).also {
            Canvas(it).drawRoundRect(0f, 0f, bitmapWidth.toFloat(), bitmapHeight.toFloat(), radius, radius, paint)
            preparedArtwork.put(geometry, it)
        }
    }

    private fun renderPlaceholderArtwork(context: Context, sizePx: Int): Bitmap? {
        val drawable = context.getDrawable(R.drawable.mg_ic_album_placeholder)?.mutate() ?: return null
        return createBitmap(sizePx, sizePx).also { bitmap ->
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(Canvas(bitmap))
        }
    }
}
