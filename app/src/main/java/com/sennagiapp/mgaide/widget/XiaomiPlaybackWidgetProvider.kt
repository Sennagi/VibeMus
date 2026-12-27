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
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.sennagiapp.mgaide.R
import kotlin.math.roundToInt

/**
 * 小米桌面专属小组件（2×2 / 4×2）。
 *
 * 与原有安卓小组件（[MusicPlayerWidgetProvider] / [MusicPlayerPadWidgetProvider]）分开：
 * - manifest 标 `miuiWidget=true` / `miuiAutoScale=false`，系统/小米桌面把它当小米小部件；
 * - 4×2 直接复用原有安卓 4×2 小组件的布局（[MusicWidgetCore.layoutId]）、位图背景合成
 *   （模糊封面 / 取色流光 / 彩色流光）与深浅色板，支持同一套背景设计修改能力，
 *   不套字号缩放与适应布局留白；
 * - 2×2 封面铺满 + 底部渐变遮罩，按封面主色动态上色；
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

internal enum class XiaomiWidgetVariant(
    val provider: Class<out XiaomiPlaybackWidgetProvider>,
    val layout: Int,
    val minWidthDp: Float,
    val minHeightDp: Float,
    val compact: Boolean,
) {
    COMPACT(XiaomiCompactPlaybackWidgetProvider::class.java, R.layout.widget_xiaomi_player_compact, 110f, 110f, true),
    WIDE(XiaomiWidePlaybackWidgetProvider::class.java, R.layout.widget_music_player, 300f, 110f, false),
}

private const val ACTION_MIUI_APPWIDGET_UPDATE = "miui.appwidget.action.APPWIDGET_UPDATE"
private const val TAG = "XiaomiWidget"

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
    private var colorSource: Bitmap? = null
    private var sourceColor: Color? = null
    private var containerColors: Pair<XiaomiWidgetContainerColors, XiaomiWidgetContainerColors>? = null

    /** App 内播放状态变化（[MusicWidgetCore.refreshAll]）→ 刷新两个小米小组件。 */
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
        if (!variant.compact) {
            renderWide(context, manager, ids, state, artwork)
            return
        }
        val launch = MusicWidgetCore.openAppPendingIntent(context)
        val accent = colorForArtwork(artwork)
        val palette = if (accent != null) {
            containerColors ?: (xiaomiWidgetContainerColors(accent, dark = false) to
                xiaomiWidgetContainerColors(accent, dark = true)).also { containerColors = it }
        } else null
        fun viewsForSize(width: Float, height: Float) = RemoteViews(context.packageName, variant.layout).apply {
            setTextViewText(
                R.id.widget_title,
                if (state.hasTrack) state.title?.takeIf(String::isNotBlank)
                    ?: context.getString(R.string.widget_xiaomi_unknown_title)
                else context.getString(R.string.app_name),
            )
            setTextViewText(
                R.id.widget_artist,
                if (state.hasTrack) state.artist?.takeIf(String::isNotBlank)
                    ?: context.getString(R.string.widget_xiaomi_unknown_artist)
                else context.getString(R.string.widget_xiaomi_empty),
            )
            // 背景保持封面铺满 + 底部渐变（沿用旧版 2×2 背景）
            val cover = coverForLayout(context, width, height, artwork)
            if (cover == null) setImageViewResource(R.id.widget_artwork, R.drawable.mg_ic_album_placeholder)
            else setImageViewBitmap(R.id.widget_artwork, cover)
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
            fun bindControl(id: Int, requestCode: Int, action: String) {
                setBoolean(id, "setEnabled", state.hasTrack)
                setInt(id, "setImageAlpha", if (state.hasTrack) 255 else 90)
                setOnClickPendingIntent(
                    id,
                    if (state.hasTrack) MusicWidgetCore.servicePendingIntent(context, requestCode, action) else null,
                )
            }
            bindControl(R.id.widget_previous, 102, "ACTION_PREVIOUS")
            bindControl(R.id.widget_play_pause, 100, "ACTION_PLAY_PAUSE")
            bindControl(R.id.widget_next, 101, "ACTION_NEXT")
            applyArtworkPalette(context, palette)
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

    /**
     * 4×2：直接复用原有安卓 4×2 小组件的版式与背景设计（[MusicWidgetCore.renderForId]）：
     * 背景位图走同一套模糊封面 / 取色流光 / 彩色流光合成与深浅色板，仅不套字号缩放与适应布局留白。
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
                        applyTextScale = false,
                        applyLayoutPadding = false,
                        fallback = fallback,
                    ),
                )
            } catch (exception: RuntimeException) {
                Log.w(TAG, "Could not deliver Xiaomi playback widget", exception)
            }
        }
    }

    private fun colorForArtwork(artwork: Bitmap?): Color? {
        if (colorSource !== artwork) {
            colorSource = artwork
            sourceColor = artwork?.extractXiaomiArtworkColor()
            containerColors = null
        }
        return sourceColor
    }

    private fun RemoteViews.applyArtworkPalette(
        context: Context,
        palette: Pair<XiaomiWidgetContainerColors, XiaomiWidgetContainerColors>?,
    ) {
        val background = palette?.let { it.first.background.toArgb() to it.second.background.toArgb() }
        val foreground = palette?.let { it.first.foreground.toArgb() to it.second.foreground.toArgb() }
        // SRC_ATOP recolors the existing gradient while preserving its alpha and shape.
        setArtworkColor(context, R.id.widget_artwork_fade, "setColorFilter", background, android.R.color.black)
        setArtworkColor(context, R.id.widget_title, "setTextColor", foreground, android.R.color.white)
        setArtworkColor(context, R.id.widget_artist, "setTextColor", foreground, R.color.widget_xiaomi_compact_fallback_artist)
        for (id in intArrayOf(
            R.id.widget_previous, R.id.widget_play_pause, R.id.widget_next, R.id.widget_open_app,
        )) {
            setArtworkColor(context, id, "setColorFilter", foreground, android.R.color.white)
        }
    }

    private fun RemoteViews.setArtworkColor(
        context: Context,
        id: Int,
        method: String,
        colors: Pair<Int, Int>?,
        fallback: Int,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (colors == null) setColor(id, method, fallback)
            else setColorInt(id, method, colors.first, colors.second)
        } else {
            val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val color = colors?.let { if (dark) it.second else it.first } ?: context.getColor(fallback)
            setInt(id, method, color)
        }
    }

    private fun coverForLayout(
        context: Context,
        width: Float,
        height: Float,
        artwork: Bitmap?,
    ): Bitmap? {
        // API 31+ 宿主按 ImageView 的圆角背景 + outline 原生裁切，封面位图原样传入。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return artwork
        // API 30 没有原生圆角裁剪，这里用 BitmapShader 自己烘圆角位图（整卡背景，圆角 16dp）。
        return roundedArtwork(context, width, height, 16f, artwork)
    }

    /** 2×2 左上角小封面：API 31+ 原图交给 ImageView 圆角背景 + outline；低版本烘圆角方图。 */
    private fun compactCoverThumb(context: Context, artwork: Bitmap?): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return artwork
        val resources = context.resources
        val density = resources.displayMetrics.density
        val sizeDp = resources.getDimension(R.dimen.widget_xiaomi_compact_cover_size) / density
        val cornerDp = resources.getDimension(R.dimen.widget_xiaomi_compact_cover_corner) / density
        return roundedArtwork(context, sizeDp, sizeDp, cornerDp, artwork)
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
