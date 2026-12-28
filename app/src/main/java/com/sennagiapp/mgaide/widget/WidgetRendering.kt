package com.sennagiapp.mgaide.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.sennagiapp.mgaide.R
import com.sennagiapp.mgaide.ui.components.AlbumTones
import com.sennagiapp.mgaide.ui.components.bg.generateDynamicFlowStaticFrame
import com.sennagiapp.mgaide.ui.components.bg.generateToneFlowStaticFrame
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 小部件渲染的共用底座（2026-11-17 对齐 NexioSchedule 的 WidgetWallpaperRender/WidgetTextSizes）。
 *
 * 两条硬口径：
 * - 尺寸：API 31+ 用 OPTION_APPWIDGET_SIZES 报的候选尺寸逐个烘一份 RemoteViews，交给桌面
 *   按实际尺寸挑；低版本退回 min/max 两种朝向 —— 这就是「宽度自适应多尺寸自调节」。
 * - 位图：整张背景（壁纸/模糊封面 + 压暗 + 圆角 + 浮动封面）1:1 烘成一张，像素数封顶
 *   防 Binder 1MB 事务超限。
 */

internal data class WidgetSize(val widthDp: Int, val heightDp: Int)

/** 组件可能的渲染尺寸：API31+ 用桌面报的候选，低版本退回横/竖两种。 */
internal fun widgetRenderSizes(
    manager: AppWidgetManager,
    appWidgetId: Int,
    fallback: WidgetSize,
): List<WidgetSize> {
    val options: Bundle = runCatching { manager.getAppWidgetOptions(appWidgetId) }
        .getOrNull() ?: Bundle.EMPTY
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val sizes = androidx.core.os.BundleCompat
            .getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            .orEmpty()
            .map { WidgetSize(it.width.roundToInt(), it.height.roundToInt()) }
            .filter { it.widthDp in 80..900 && it.heightDp in 60..420 }
            .filter { it.widthDp.toFloat() / it.heightDp in 0.4f..6f }
            .distinct()
        if (sizes.isNotEmpty()) return pickSpread(sizes, 4)
    }
    val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, fallback.widthDp)
        .takeIf { it > 0 } ?: fallback.widthDp
    val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, fallback.heightDp)
        .takeIf { it > 0 } ?: fallback.heightDp
    val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
        .coerceAtLeast(minWidth)
    val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
        .coerceAtLeast(minHeight)
    return listOf(WidgetSize(minWidth, maxHeight), WidgetSize(maxWidth, minHeight)).distinct()
}

/**
 * 候选尺寸最多渲染 [count] 份：每份都带着整张背景位图，全量进 Binder 容易超限。
 * 桌面按「最接近」挑 key，取最小/最大 + 中间均分仍能覆盖常见落点。
 */
private fun pickSpread(sizes: List<WidgetSize>, count: Int): List<WidgetSize> {
    if (sizes.size <= count) return sizes
    return (0 until count).map { i ->
        sizes[(i * (sizes.size - 1) / (count - 1).coerceAtLeast(1)).coerceIn(0, sizes.lastIndex)]
    }.distinct()
}

/** 尺寸指纹必须进内容签名：拉伸后数据没变，签名不变就会被跳过、桌面继续挂旧尺寸的图。 */
internal fun widgetSizeSignature(
    manager: AppWidgetManager,
    appWidgetId: Int,
    fallback: WidgetSize,
): String = widgetRenderSizes(manager, appWidgetId, fallback)
    .joinToString(",") { "${it.widthDp}x${it.heightDp}" }

/** 按尺寸分包：API 31+ 交给桌面挑；低版本退回「横/竖」两份。 */
internal fun widgetResponsiveViews(views: List<Pair<WidgetSize, RemoteViews>>): RemoteViews = when {
    views.size == 1 -> views.first().second
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> RemoteViews(
        views.associate { (size, remote) ->
            SizeF(size.widthDp.toFloat(), size.heightDp.toFloat()) to remote
        }
    )
    else -> RemoteViews(views[1].second, views[0].second)
}

/** 小部件文字色板：深色（白字）/ 浅色（深字）两套，主题档位与壁纸明暗共同决定。 */
internal data class WidgetPalette(
    val isDark: Boolean,
    val title: Int,
    val state: Int,
    val lyric: Int,
    val lyricNext: Int,
    val iconTint: Int,
)

internal fun widgetPalette(dark: Boolean): WidgetPalette = if (dark) {
    WidgetPalette(
        isDark = true,
        title = 0xFFFFFFFF.toInt(),
        state = 0xD9FFFFFF.toInt(),
        lyric = 0xFFFFFFFF.toInt(),
        lyricNext = 0x80FFFFFF.toInt(),
        iconTint = 0xFFFFFFFF.toInt(),
    )
} else {
    WidgetPalette(
        isDark = false,
        title = 0xFF1A1A1A.toInt(),
        state = 0xB31A1A1A.toInt(),
        lyric = 0xFF111111.toInt(),
        lyricNext = 0x80111111.toInt(),
        iconTint = 0xFF1A1A1A.toInt(),
    )
}

/** 位图像素上限：ARGB 8888 下 ≈1.1MB，给文案/色条位图留余量。 */
private const val MAX_BG_PIXELS = 1_100_000f

/** 超采样系数：OPTIONS 报的是最小尺寸，显示端放大时边缘更锐。 */
private const val RENDER_OVERSAMPLE = 1.25f

/**
 * 小部件圆角：交给宿主按真实尺寸裁，不烘进位图。
 * HyperOS/小米系按系统规范 24dp，其余 20dp（对齐 Nexio 课程表）。
 * 小部件实际显示尺寸约为 OPTION_MIN_* 的 1.4 倍，圆角烘进位图会被 fitXY 一起放大。
 */
internal val isXiaomiWidget: Boolean by lazy {
    val brands = setOf("xiaomi", "redmi", "poco")
    Build.BRAND.lowercase(Locale.ROOT) in brands || Build.MANUFACTURER.lowercase(Locale.ROOT) in brands
}

/**
 * 宿主裁剪背景圆角：Nexio 同口径的 clipToOutline + outline drawable。
 *
 * [compact] = 紧凑规格（2×1）。它的卡片比 4×2 标准版矮得多，同样的圆角在视觉上占比过大
 * （2026-12-13 用户「圆角过大，需要略微调小」），所以单独用一档更小的圆角。
 */
internal fun applyWidgetBackgroundOutline(views: RemoteViews, imageId: Int, compact: Boolean = false) {
    val res = when {
        compact && isXiaomiWidget -> R.drawable.widget_background_clip_xiaomi_compact
        compact -> R.drawable.widget_background_clip_compact
        isXiaomiWidget -> R.drawable.widget_background_clip_xiaomi
        else -> R.drawable.widget_background_clip
    }
    views.setInt(imageId, "setBackgroundResource", res)
    views.setBoolean(imageId, "setClipToOutline", true)
}

/** 预览端用的圆角 dp（与桌面 outline 同一口径）。[compact] 见 [applyWidgetBackgroundOutline]。 */
internal fun widgetCornerDp(compact: Boolean = false): Float = when {
    compact && isXiaomiWidget -> 18f
    compact -> 15f
    isXiaomiWidget -> 24f
    else -> 20f
}

/**
 * 烘一张完整背景：壁纸（或模糊封面）铺满 → 压暗/提亮 → 整体圆角。
 *
 * 封面**不烘进背景**：它和文字列分属两个视图，各自跟着桌面的实际尺寸走，
 * 才不会出现「背景按候选尺寸画、布局按另一尺寸排」的错位。
 *
 * @param key WidgetStyleStore 的种类槽位（player/lyrics/quick）
 * @param cover 播放封面；无壁纸时作为模糊底图
 * @param compact 紧凑规格（2×2 / 2×1）：只影响磨砂玻璃档的圆角半径（与宿主 outline 同口径）
 */
internal fun composeWidgetBackground(
    context: Context,
    key: String,
    cover: Bitmap?,
    wDp: Int,
    hDp: Int,
    dark: Boolean,
    compact: Boolean = false,
): Bitmap {
    val density = context.resources.displayMetrics.density
    val w0 = (wDp * density).coerceAtLeast(64f)
    val h0 = (hDp * density).coerceAtLeast(64f)
    val renderScale = minOf(RENDER_OVERSAMPLE, sqrt(MAX_BG_PIXELS / (w0 * h0)))
    val wPx = (w0 * renderScale).toInt().coerceAtLeast(64)
    val hPx = (h0 * renderScale).toInt().coerceAtLeast(64)

    val out = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    // 壁纸自定义已移除，前三档背景模式与播放界面三档材质一一对应，第 4 档磨砂玻璃为小组件独有：
    // - 模糊封面 = 现有封面盒式模糊 + 可读性薄膜（播放页 BlurredArtworkBackground 自带压暗/提亮）；
    // - 取色流光 = 播放页 FlowingBackground：取色纵向渐变底 + AGSL 色团（同公式 CPU 烘焙一帧，无额外薄膜）；
    // - 彩色流光 = 播放页 DynamicFlowBackground：同一管线生成一帧 + 顶/底 scrim（无额外薄膜）；
    // - 磨砂玻璃 = 仿系统日历 4×1 MAML 小组件的 HyperMaterial 玻璃（ColorBlendConfig 色值 +
    //   BloomStroke 高光描边），底层仍是雾化封面，全部在本地位图里合成。
    val mode = WidgetStyleStore.loadStyle(context, key).backgroundMode
    val dst = RectF(0f, 0f, wPx.toFloat(), hPx.toFloat())
    when (mode) {
        WidgetStyleStore.BackgroundMode.FOLLOW_COVER -> {
            val fill = blurredCoverOrSolid(cover, dark)
            val scale = max(wPx.toFloat() / fill.width, hPx.toFloat() / fill.height)
            val fillW = (fill.width * scale).toInt().coerceAtLeast(wPx)
            val fillH = (fill.height * scale).toInt().coerceAtLeast(hPx)
            val filled = Bitmap.createScaledBitmap(fill, fillW, fillH, true)
            val src = android.graphics.Rect(
                (fillW - wPx) / 2, (fillH - hPx) / 2,
                (fillW - wPx) / 2 + wPx, (fillH - hPx) / 2 + hPx
            )
            canvas.drawBitmap(filled, src, dst, paint)
            if (filled !== fill) filled.recycle()
            fill.recycle()
            // 可读性薄膜（只属于模糊封面这一档）
            canvas.drawColor(if (dark) 0x40000000 else 0x1FFFFFFF)
        }
        WidgetStyleStore.BackgroundMode.TONE_FLOW -> {
            // 与播放页 FlowingBackground 同口径：先铺 4 档取色纵向渐变底（深色档往白里混 12%），
            // 再叠 AGSL 同公式烘焙的静态色团帧（含 alpha 覆盖度，透出底色）。
            val tones = widgetBackgroundTones(cover, dark)
            val isTablet = context.resources.configuration.screenWidthDp >= 600
            drawToneFlowBase(canvas, tones, dark, wPx, hPx)
            val frame = generateToneFlowStaticFrame(
                albumColors = tones.map { androidx.compose.ui.graphics.Color(it) },
                dark = dark,
                widthPx = wPx,
                heightPx = hPx,
                isTablet = isTablet,
            )
            canvas.drawBitmap(frame, 0f, 0f, paint)
            frame.recycle()
        }
        WidgetStyleStore.BackgroundMode.COLOR_FLOW -> {
            // 彩色流光：直接复用播放页 DynamicFlow 管线生成一帧真实静态图
            if (cover != null) {
                val usable = if (cover.config == Bitmap.Config.HARDWARE) {
                    cover.copy(Bitmap.Config.ARGB_8888, false)
                } else cover
                val frame = generateDynamicFlowStaticFrame(
                    cover = usable,
                    dark = dark,
                    widthPx = wPx,
                    heightPx = hPx,
                    densityDpi = context.resources.displayMetrics.densityDpi,
                )
                canvas.drawBitmap(frame, null, dst, paint)
                if (frame !== usable) frame.recycle()
                if (usable !== cover) usable.recycle()
            } else {
                canvas.drawColor(if (dark) 0xFF242424.toInt() else 0xFFF2F2F2.toInt())
            }
            // 与播放页 DynamicFlowBackground 末尾的 scrim 同口径：顶 18% → 中 0 → 底 30%
            drawDynamicFlowScrim(canvas, dark, wPx, hPx)
        }
        WidgetStyleStore.BackgroundMode.GLASS -> {
            // 磨砂玻璃：底图（雾化封面/取色底）→ 系统同款玻璃色渐变 → 左上斜向柔光 →
            // 底部内阴影 → BloomStroke 内描边 → 极轻磨砂颗粒，全部画进 out
            // （圆角仍由宿主裁，内描边只按圆角半径走）。
            drawGlassBackground(
                out = out,
                cover = cover,
                dark = dark,
                wPx = wPx,
                hPx = hPx,
                cornerPx = widgetCornerDp(compact) * density * renderScale,
                pxPerDp = density * renderScale,
            )
        }
    }

    // 圆角不烘进位图：位图用 fitXY 铺满 ImageView，实际显示尺寸约为 OPTION_MIN_* 的
    // 1.4 倍，烘进位图的圆角会被同步放大。改由宿主 setClipToOutline 按真实尺寸裁
    // （Nexio 同口径），调用方在 setImageViewBitmap 后施加 outline。
    return out
}

/** 封面缩到 40px 两遍盒式模糊；无封面时给中性纯色兜底。返回新建位图，调用方负责回收。 */
private fun blurredCoverOrSolid(cover: Bitmap?, dark: Boolean): Bitmap {
    if (cover == null) {
        return Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(if (dark) Color.parseColor("#FF3A3A3E") else Color.parseColor("#FFF2F2F4"))
        }
    }
    // cover 跨多个候选尺寸复用，绝不就地模糊或回收；downscale 小图会返回同一实例，先复制。
    val downscaled = downscaleBitmap(cover, 40)
    val small = if (downscaled === cover) {
        cover.copy(Bitmap.Config.ARGB_8888, true) ?: cover
    } else {
        downscaled
    }
    val smallWidth = small.width
    val smallHeight = small.height
    val pixels = IntArray(smallWidth * smallHeight)
    small.getPixels(pixels, 0, smallWidth, 0, 0, smallWidth, smallHeight)
    val tmp = IntArray(pixels.size)
    repeat(2) {
        boxBlurPass(smallWidth, smallHeight, pixels, tmp, horizontal = true)
        boxBlurPass(smallWidth, smallHeight, tmp, pixels, horizontal = false)
    }
    if (small !== cover) small.recycle()
    return Bitmap.createBitmap(pixels, smallWidth, smallHeight, Bitmap.Config.ARGB_8888)
}

/**
 * 磨砂玻璃背景（第 4 档，小组件独有）。
 *
 * 第三方普通 AppWidget（RemoteViews）拿不到桌面/个人助理的真背景模糊（那是 MAML 小组件
 * HyperMaterial 引擎的能力，详见 docs/xiaomi-widget-adaptation.md），这里在自绘位图里仿制：
 * - 底图：与「模糊封面」同一份重度雾化的封面（无封面时用取色流光渐变底），略提饱和度让颜色透出来；
 * - 玻璃着色：直接沿用系统日历 calendar_os4_material 的 ColorBlendConfig 色值
 *   （浅色 #B3FFFFFF→#33F9F9F9，深色 #52000000→#75000000），上浓下淡；
 * - 高光：左上→右下的斜向柔光 + BloomStroke 风格内描边（左上亮、右下弱）+ 底部内阴影；
 * - 磨砂颗粒：±3/255 的逐像素噪声，消除纯色区的塑料感。
 *
 * 圆角不在这里裁：与其余三档一致，交给宿主 setClipToOutline / 预览 RoundedCornerShape，
 * 内描边半径取 [widgetCornerDp]（与宿主 outline 同一 dp 口径）。
 */
private fun drawGlassBackground(
    out: Bitmap,
    cover: Bitmap?,
    dark: Boolean,
    wPx: Int,
    hPx: Int,
    cornerPx: Float,
    pxPerDp: Float,
) {
    val canvas = Canvas(out)
    val w = wPx.toFloat()
    val h = hPx.toFloat()

    // 1. 玻璃后面的内容：雾化封面（略提饱和度），无封面时用取色流光渐变底。
    if (cover == null) {
        drawToneFlowBase(canvas, widgetBackgroundTones(null, dark), dark, wPx, hPx)
    } else {
        val fill = blurredCoverOrSolid(cover, dark)
        val scale = max(w / fill.width, h / fill.height)
        val fillW = (fill.width * scale).toInt().coerceAtLeast(wPx)
        val fillH = (fill.height * scale).toInt().coerceAtLeast(hPx)
        val filled = Bitmap.createScaledBitmap(fill, fillW, fillH, true)
        val src = android.graphics.Rect(
            (fillW - wPx) / 2, (fillH - hPx) / 2,
            (fillW - wPx) / 2 + wPx, (fillH - hPx) / 2 + hPx,
        )
        val basePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.22f) })
        }
        canvas.drawBitmap(filled, src, RectF(0f, 0f, w, h), basePaint)
        if (filled !== fill) filled.recycle()
        fill.recycle()
    }

    // 2. 玻璃着色（系统日历 ColorBlendConfig 同色值）。
    val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, h,
            if (dark) intArrayOf(0x52000000, 0x75000000)
            else intArrayOf(0xB3FFFFFF.toInt(), 0x33F9F9F9),
            null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, w, h, tintPaint)

    // 3. 斜向柔光（BloomStroke 的定向光：左上强、右下弱）。
    val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                if (dark) 0x24FFFFFF else 0x40FFFFFF,
                if (dark) 0x0AFFFFFF else 0x14FFFFFF,
                0x00FFFFFF,
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, w, h, sheenPaint)

    // 4. 底部内阴影：给玻璃一点厚度（上亮下暗）。
    val shadeTop = h * 0.62f
    val bottomShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, shadeTop, 0f, h,
            intArrayOf(0x00000000, if (dark) 0x26000000 else 0x14000000),
            null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, shadeTop, w, h, bottomShade)

    // 5. BloomStroke 内描边：亮边从左上衰减到右下。
    val radius = cornerPx.coerceAtMost(minOf(w, h) / 2f)
    val strokeW = (1.1f * pxPerDp).coerceAtLeast(1.5f)
    val inset = strokeW / 2f
    val strokeRect = RectF(inset, inset, w - inset, h - inset)
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeW
        shader = LinearGradient(
            0f, 0f, w, h,
            if (dark) intArrayOf(0x66FFFFFF, 0x24FFFFFF, 0x0DFFFFFF)
            else intArrayOf(0xCCFFFFFF.toInt(), 0x47FFFFFF, 0x1AFFFFFF),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    val strokeRadius = (radius - inset).coerceAtLeast(0f)
    canvas.drawRoundRect(strokeRect, strokeRadius, strokeRadius, strokePaint)

    // 6. 磨砂颗粒。
    applyFrostGrain(out, amplitude = 3)
}

/** 逐像素叠加 ±[amplitude]/255 的确定性噪声（LCG），只动 RGB 不动 alpha。 */
private fun applyFrostGrain(bitmap: Bitmap, amplitude: Int) {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return
    val px = IntArray(w * h)
    bitmap.getPixels(px, 0, w, 0, 0, w, h)
    var seed = 0x2545F491
    for (i in px.indices) {
        seed = seed * 1664525 + 1013904223
        // 取高 8 位映射到 -amplitude..amplitude
        val n = (((seed ushr 24) and 0xFF) - 128) * amplitude / 128
        val c = px[i]
        val r = (((c shr 16) and 0xFF) + n).coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) + n).coerceIn(0, 255)
        val b = ((c and 0xFF) + n).coerceIn(0, 255)
        px[i] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
    }
    bitmap.setPixels(px, 0, w, 0, 0, w, h)
}

/** 供设置页预览与桌面端共用：同一份 AlbumTones 取色，保证所见即所得。 */
internal fun widgetBackgroundTones(cover: Bitmap?, dark: Boolean): IntArray {
    val usable = when (cover?.config) {
        Bitmap.Config.HARDWARE -> cover.copy(Bitmap.Config.ARGB_8888, false)
        else -> cover
    }
    return usable?.let { runCatching { AlbumTones.tonesFor(it, dark) }.getOrNull() }
        // 无封面兜底与播放页 FlowingBackground 的 FallbackFlowColors / FallbackFlowColorsDark 同色
        ?: if (dark) {
            intArrayOf(0xFF8C4A6B.toInt(), 0xFF6B54A0.toInt(), 0xFF4E7CA6.toInt(), 0xFFA6714E.toInt())
        } else {
            intArrayOf(0xFFC98BA6.toInt(), 0xFF9E8AC9.toInt(), 0xFF8FB8D9.toInt(), 0xFFD9A08C.toInt())
        }
}

/** 取色流光底色：与播放页 FlowingBackground 相同的 4 档取色纵向渐变（深色档往白里混 12%）。 */
private fun drawToneFlowBase(
    canvas: Canvas,
    tones: IntArray,
    dark: Boolean,
    wPx: Int,
    hPx: Int,
) {
    val baseColors = if (dark) IntArray(tones.size) { liftColorTowardWhite(tones[it], 0.12f) } else tones
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, hPx.toFloat(),
            baseColors, null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, wPx.toFloat(), hPx.toFloat(), paint)
}

private fun liftColorTowardWhite(argb: Int, amount: Float): Int {
    fun lift(channel: Int) = (channel + (255 - channel) * amount).roundToInt().coerceIn(0, 255)
    return Color.argb(
        Color.alpha(argb),
        lift(Color.red(argb)),
        lift(Color.green(argb)),
        lift(Color.blue(argb)),
    )
}

/** 彩色流光 scrim：与播放页 DynamicFlowBackground 末尾的竖向渐变一致（深色黑 / 浅色白，0.18 → 0 → 0.30）。 */
private fun drawDynamicFlowScrim(canvas: Canvas, dark: Boolean, wPx: Int, hPx: Int) {
    val channel = if (dark) 0 else 255
    fun scrimColor(alpha: Float) =
        Color.argb((alpha * 255f).roundToInt().coerceIn(0, 255), channel, channel, channel)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, hPx.toFloat(),
            intArrayOf(scrimColor(0.18f), scrimColor(0f), scrimColor(0.30f)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, wPx.toFloat(), hPx.toFloat(), paint)
}

/**
 * 封面独立位图：中心裁成正方形 + 圆角，交给布局里的 ImageView 按实际高度缩放。
 * 圆角比例按 10dp 边长对 90dp 封面取，桌面无论放多大都保持同一观感。
 */
internal fun squareCoverBitmap(cover: Bitmap, sidePx: Int): Bitmap {
    val side = sidePx.coerceAtLeast(32)
    val srcScale = max(side.toFloat() / cover.width, side.toFloat() / cover.height)
    val srcW = (cover.width * srcScale).toInt().coerceAtLeast(side)
    val srcH = (cover.height * srcScale).toInt().coerceAtLeast(side)
    val scaled = Bitmap.createScaledBitmap(cover, srcW, srcH, true)
    val cropped = Bitmap.createBitmap(scaled, (srcW - side) / 2, (srcH - side) / 2, side, side)
    val out = roundedBitmap(cropped, side * 0.11f)
    // 同一实例会被复用（side 已够大时 createScaledBitmap 原样返回），逐级比较后再回收
    if (cropped !== scaled) cropped.recycle()
    if (scaled !== cover) scaled.recycle()
    return out
}

internal fun downscaleBitmap(bitmap: Bitmap, maxSide: Int): Bitmap {
    val maxCur = max(bitmap.width, bitmap.height)
    if (maxCur <= maxSide) return bitmap
    val scale = maxSide.toFloat() / maxCur
    return Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true,
    )
}

/** 把 src 按圆角矩形裁出透明角（ARGB_8888 输出）。 */
internal fun roundedBitmap(src: Bitmap, radiusPx: Float): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val rect = RectF(0f, 0f, src.width.toFloat(), src.height.toFloat())
    canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    paint.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
    paint.xfermode = null
    paint.shader = null
    return out
}

/** 两遍可分离盒式模糊（近似高斯）。 */
internal fun boxBlurBitmap(bitmap: Bitmap, radius: Int) {
    if (radius < 2 || bitmap.width <= 0 || bitmap.height <= 0) return
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val tmp = IntArray(pixels.size)
    repeat(2) {
        boxBlurPass(w, h, pixels, tmp, horizontal = true)
        boxBlurPass(w, h, tmp, pixels, horizontal = false)
    }
    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
}

internal fun boxBlurPass(w: Int, h: Int, src: IntArray, dst: IntArray, horizontal: Boolean) {
    val r = 3
    val n = r * 2 + 1
    if (horizontal) {
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sr = 0; var sg = 0; var sb = 0
                for (k in -r..r) {
                    val p = src[row + (x + k).coerceIn(0, w - 1)]
                    sr += (p shr 16) and 0xFF
                    sg += (p shr 8) and 0xFF
                    sb += p and 0xFF
                }
                dst[row + x] = -0x1000000 or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
            }
        }
    } else {
        for (x in 0 until w) {
            for (y in 0 until h) {
                var sr = 0; var sg = 0; var sb = 0
                for (k in -r..r) {
                    val p = src[(y + k).coerceIn(0, h - 1) * w + x]
                    sr += (p shr 16) and 0xFF
                    sg += (p shr 8) and 0xFF
                    sb += p and 0xFF
                }
                dst[y * w + x] = -0x1000000 or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
            }
        }
    }
}
