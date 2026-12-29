package com.sennagiapp.mgaide.ui.settings

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sennagiapp.mgaide.R
import com.sennagiapp.mgaide.widget.WidgetAudioDeviceDetector
import com.sennagiapp.mgaide.widget.WidgetAudioDeviceIcons
import com.sennagiapp.mgaide.widget.WidgetStyleStore
import com.sennagiapp.mgaide.widget.composeWidgetBackground
import com.sennagiapp.mgaide.widget.widgetCornerDp
import com.sennagiapp.mgaide.widget.widgetPalette
import com.sennagiapp.mgaide.ui.i18n.tr
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 小部件实拍预览：与桌面端 RemoteViews 同一套版式与外观参数
 * （壁纸取景 / 模糊 / 深浅 / 字号 / 边距样式），只是这里用 Compose 画。
 *
 * 桌面端把背景烘成位图；预览直接按同一裁剪公式现画，所见即所得。
 */
@Composable
internal fun WidgetPreview(
    widgetKey: String,
    style: WidgetStyleStore.Style,
    dark: Boolean,
    title: String,
    isPlaying: Boolean,
    cover: ImageBitmap?,
    layoutMode: Int = style.layoutMode,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = widgetPalette(dark)
    // 可读性薄膜 / scrim 已由 composeWidgetBackground 按背景模式烘进位图（与桌面端同一份位图），
    // 预览端不再叠第二层，否则浅色会被二次提亮发白、深色被二次压暗。
    // 档位补偿是「整卡外边距」（背景 + 内容一起内缩），与 Nexio 课程表同口径；
    // padding 在外、clip 在内，圆角落在内缩后的卡片边缘，与桌面端烘焙的背景位图一致。
    // 所有规格（含紧凑）都吃档位，和桌面端五种 RemoteViews 保持所见即所得。
    val (padTopDp, padBottomDp) = WidgetStyleStore.verticalPaddingDp(layoutMode)
    Box(
        modifier
            .padding(top = padTopDp.dp, bottom = padBottomDp.dp)
            .clip(RoundedCornerShape(widgetCornerDp(compact = compact).dp))
    ) {
        // 背景：三档全部调用桌面端同一个烘焙函数，所见即所得（流光静态帧同源）。
        WidgetPreviewBackground(
            widgetKey = widgetKey,
            cover = cover,
            dark = dark,
            backgroundMode = style.backgroundMode,
            modifier = Modifier.fillMaxSize(),
        )
        val textScale = style.textScale
        if (compact) {
            // 紧凑规格在桌面端用独立最小布局，预览也必须换一套，否则所见非所得
            CompactPlayerPreviewBody(
                palette = palette, title = title, isPlaying = isPlaying, cover = cover,
            )
            return@Box
        }
        // 内容列不再吃档位补偿：那部分已经变成整卡外边距，在上面统一内缩了
        // 2026-12-12 小部件精简：歌词 / 快捷两种预览已随对应小部件删除，只剩播放控制一套。
        PlayerPreviewBody(
            palette = palette, textScale = textScale, title = title, isPlaying = isPlaying,
            cover = cover,
        )
    }
}

/**
 * 小米小组件 2×2 实拍预览：与桌面端 `widget_xiaomi_player_compact.xml` 同一套版式
 * （13dp 内边距、左上 40dp 圆角封面、右上 28dp 妙播按钮、底对齐歌名 15sp + 艺术家 12sp、
 * 28 / 34 / 28dp 播放控制行），背景走同一份 [composeWidgetBackground] 合成与圆角口径。
 *
 * 小米 2×2 不套适应布局留白，字号随「字号」设置缩放（基准 15sp / 12sp × style.textScale，与 4×2 同口径）。
 */
@Composable
internal fun XiaomiCompactWidgetPreview(
    widgetKey: String,
    style: WidgetStyleStore.Style,
    dark: Boolean,
    title: String,
    artist: String,
    isPlaying: Boolean,
    cover: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val palette = widgetPalette(dark)
    Box(
        modifier.clip(RoundedCornerShape(widgetCornerDp(compact = true).dp))
    ) {
        WidgetPreviewBackground(
            widgetKey = widgetKey,
            cover = cover,
            dark = dark,
            backgroundMode = style.backgroundMode,
            modifier = Modifier.fillMaxSize(),
        )
        XiaomiCompactPreviewBody(
            palette = palette,
            textScale = style.textScale,
            title = title,
            artist = artist,
            isPlaying = isPlaying,
            cover = cover,
        )
    }
}

/**
 * 小米小组件 2×1 标题版实拍预览：与桌面端 `widget_xiaomi_player_bar_title.xml` 同一套版式
 * （14dp / 8dp 内边距、左侧歌名 15sp + 艺术家 12sp、右侧 36dp 圆形播放暂停钮），
 * 背景走同一份 [composeWidgetBackground] 合成与圆角口径，字号随 style.textScale 缩放。
 */
@Composable
internal fun XiaomiBarTitleWidgetPreview(
    widgetKey: String,
    style: WidgetStyleStore.Style,
    dark: Boolean,
    title: String,
    artist: String,
    isPlaying: Boolean,
    cover: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val palette = widgetPalette(dark)
    val textScale = style.textScale
    Box(modifier.clip(RoundedCornerShape(widgetCornerDp(compact = true).dp))) {
        WidgetPreviewBackground(
            widgetKey = widgetKey,
            cover = cover,
            dark = dark,
            backgroundMode = style.backgroundMode,
            modifier = Modifier.fillMaxSize(),
        )
        // 预览高度按桌面 145×57dp 等比缩放（约 53.7dp）；上下不设固定 padding，由居中对齐均分留白，
        // 并显式收紧行高与桌面 TextView(includeFontPadding=false) 对齐，避免字号调大时艺术家行被底边裁切。
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color(palette.title),
                    fontSize = (15f * textScale).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = (18f * textScale).sp,
                )
                Text(
                    text = artist,
                    color = Color(palette.state),
                    fontSize = (12f * textScale).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = (15f * textScale).sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.size(10.dp))
            XiaomiBarCircleButton(
                palette = palette,
                iconRes = if (isPlaying) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
            )
        }
    }
}

/**
 * 小米小组件 2×1 封面版实拍预览：与桌面端 `XiaomiPlaybackWidgetProvider.barCoverViews` 同一套容器自适应
 * （上下 padding 为 0、由居中对齐按实际高度均分上下留白，左右 padding = (高 - 封面边长)/2，
 * 封面边长 = min(40dp, 高 - 12dp)，保证封面容器不被挤出裁切且距左 ≈ 距上 = 距下；图片显示方式不变）。
 */
@Composable
internal fun XiaomiBarCoverWidgetPreview(
    widgetKey: String,
    style: WidgetStyleStore.Style,
    dark: Boolean,
    isPlaying: Boolean,
    cover: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val palette = widgetPalette(dark)
    Box(modifier.clip(RoundedCornerShape(widgetCornerDp(compact = true).dp))) {
        WidgetPreviewBackground(
            widgetKey = widgetKey,
            cover = cover,
            dark = dark,
            backgroundMode = style.backgroundMode,
            modifier = Modifier.fillMaxSize(),
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // 与桌面端 `barCoverViews` 同一套 145×57dp 设计基准：封面 40dp、上下留白 8.5dp、
            // 播放键左缘距卡左 63dp、播放/下一首均 34dp。预览框（约 136.7×53.8dp）比基准小，
            // 所有长度按 scale 等比缩放，否则固定 63dp/34dp 会把播放键与下一首挤到一起/重叠。
            val scale = minOf(maxWidth / 145.dp, maxHeight / 57.dp)
            val coverBase = minOf(40.dp, 57.dp - 12.dp)
            val coverSize = coverBase * scale
            val inset = (57.dp - coverBase) / 2 * scale
            val gap = (63.dp * scale - inset - coverSize).coerceAtLeast(0.dp)
            val actionSize = 34.dp * scale
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = inset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(coverSize)
                        .clip(RoundedCornerShape(coverSize / 4f))
                ) {
                    if (cover != null) {
                        Image(
                            bitmap = cover,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.mg_ic_album_placeholder),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    }
                }
                Spacer(Modifier.size(gap))
                PreviewIcon(
                    if (isPlaying) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
                    palette.iconTint,
                    actionSize,
                )
                Spacer(Modifier.weight(1f))
                PreviewIcon(R.drawable.mg_ic_widget_skip_next, palette.iconTint, actionSize)
            }
        }
    }
}

/** 2×1 播放条圆形按钮预览：36dp 圆片底（深 12% 白 / 浅 8% 墨）+ 20dp 图标，与桌面端同款。 */
@Composable
private fun XiaomiBarCircleButton(
    palette: com.sennagiapp.mgaide.widget.WidgetPalette,
    iconRes: Int,
) {
    val circleColor = if (palette.isDark) Color(0x1FFFFFFF) else Color(0x141A1A1A)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(circleColor),
        contentAlignment = Alignment.Center,
    ) {
        PreviewIcon(iconRes, palette.iconTint, 20.dp)
    }
}

/**
 * 预览背景：三档全部调用桌面端同一个烘焙函数，所见即所得（流光静态帧同源）。
 * 背景档位显式传入（不读磁盘），供「背景」面板三档卡片同屏预览。
 */
@Composable
internal fun WidgetPreviewBackground(
    widgetKey: String,
    cover: ImageBitmap?,
    dark: Boolean,
    backgroundMode: WidgetStyleStore.BackgroundMode,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    BoxWithConstraints(modifier) {
        val wDp = maxWidth.value.roundToInt().coerceAtLeast(64)
        val hDp = maxHeight.value.roundToInt().coerceAtLeast(64)
        val bgBitmap by produceState<ImageBitmap?>(null, widgetKey, cover, dark, backgroundMode, wDp, hDp) {
            value = withContext(Dispatchers.IO) {
                composeWidgetBackground(
                    context = context,
                    key = widgetKey,
                    cover = cover?.asAndroidBitmap(),
                    wDp = wDp,
                    hDp = hDp,
                    dark = dark,
                    mode = backgroundMode,
                ).asImageBitmap()
            }
        }
        if (bgBitmap != null) {
            Image(
                bitmap = bgBitmap!!,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        if (dark) listOf(Color(0xFF3A3A3E), Color(0xFF242426))
                        else listOf(Color(0xFFF2F2F4), Color(0xFFDDDDE2))
                    )
                )
            )
        }
    }
}

/** 小米 2×2 内容版式：逐项对齐 `widget_xiaomi_player_compact.xml`。 */
@Composable
private fun XiaomiCompactPreviewBody(
    palette: com.sennagiapp.mgaide.widget.WidgetPalette,
    textScale: Float,
    title: String,
    artist: String,
    isPlaying: Boolean,
    cover: ImageBitmap?,
) {
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(13.dp),
        ) {
            // 左上 40dp 封面，圆角 10dp
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                if (cover != null) {
                    Image(
                        bitmap = cover,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.mg_ic_album_placeholder),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                }
            }
            // 弹性空白把歌名 / 艺术家 / 按钮行压到底部
            Spacer(Modifier.weight(1f))
            Text(
                text = title,
                color = Color(palette.title),
                fontSize = (15f * textScale).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artist,
                color = Color(palette.state),
                fontSize = (12f * textScale).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            // 按钮行：上一首 / 下一首 28dp，播放键 34dp 居中，行高取 34dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp)
                    .height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreviewIcon(R.drawable.mg_ic_widget_skip_previous, palette.iconTint, 28.dp)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    PreviewIcon(
                        if (isPlaying) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
                        palette.iconTint, 34.dp,
                    )
                }
                PreviewIcon(R.drawable.mg_ic_widget_skip_next, palette.iconTint, 28.dp)
            }
        }
        // 右上角妙播 / 设备按钮：28dp 圆片距上 / 右各 13dp，与封面顶边、文字列右缘同线
        PreviewOpenAppButton(palette, Modifier.align(Alignment.TopEnd), margin = 13.dp)
    }
}

@Composable
private fun CompactPlayerPreviewBody(
    palette: com.sennagiapp.mgaide.widget.WidgetPalette,
    title: String,
    isPlaying: Boolean,
    cover: ImageBitmap?,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cover != null) {
            Image(
                bitmap = cover, contentDescription = null,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(6.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
            Spacer(Modifier.size(10.dp))
        }
        // 与 4×2 标准版同构：上方「状态 / 歌名」垂直居中，下方三键行（2026-12-13 用户
        // 「文案和按钮的排版不一致，手机这边有播放状态、歌名、上下一首暂停播放」）。
        Column(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (isPlaying) tr("正在播放", ja = "再生中", en = "Now playing", hk = "正在播放") else tr("继续播放", ja = "続きを再生", en = "Continue", hk = "繼續播放"),
                    color = Color(palette.state),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
                Text(
                    text = title.ifBlank { tr("未播放", ja = "停止中", en = "Not playing", hk = "未播放") },
                    color = Color(palette.title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PreviewControls(palette, isPlaying, iconSize = 22.dp, playSize = 28.dp)
        }
    }
}

@Composable
private fun PlayerPreviewBody(
    palette: com.sennagiapp.mgaide.widget.WidgetPalette,
    textScale: Float,
    title: String,
    isPlaying: Boolean,
    cover: ImageBitmap?,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 内容列固定 10dp；档位补偿已变成整卡外边距，在外层统一内缩
        val coverSide = (maxHeight - 20.dp).coerceAtLeast(24.dp)
        if (cover != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 10.dp)
                    .size(coverSide)
                    .clip(RoundedCornerShape(coverSide * 0.11f))
            ) {
                Image(
                    bitmap = cover, contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (cover != null) 10.dp + coverSide + 16.dp else 26.dp,
                    end = 26.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                )
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (isPlaying) tr("正在播放", ja = "再生中", en = "Now playing", hk = "正在播放") else tr("继续播放", ja = "続きを再生", en = "Continue", hk = "繼續播放"),
                    color = Color(palette.state),
                    fontSize = (12f * textScale).sp,
                    maxLines = 1,
                )
                Text(
                    text = title.ifBlank { tr("未播放", ja = "停止中", en = "Not playing", hk = "未播放") },
                    color = Color(palette.title),
                    fontSize = (18f * textScale).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PreviewControls(palette, isPlaying, iconSize = 30.dp, playSize = 40.dp)
        }
        // 右上角「妙播 / 打开应用」按钮：与桌面端 4×2 版式同口径（距卡上/右各 10dp，对齐封面内边距）
        PreviewOpenAppButton(palette, Modifier.align(Alignment.TopEnd))
    }
}

/**
 * 4×2 预览右上角「妙播 / 打开应用」按钮：与桌面端 `bindOpenAppButton` 同口径 ——
 * 28dp 按钮 + 16dp 图标内容区，距卡上/右各 10dp；有外接音频输出设备才套圆片底并显示设备图标，
 * 没设备不套圈，只显示默认投屏图标。
 */
@Composable
private fun PreviewOpenAppButton(
    palette: com.sennagiapp.mgaide.widget.WidgetPalette,
    modifier: Modifier = Modifier,
    margin: androidx.compose.ui.unit.Dp = 10.dp,
) {
    val context = LocalContext.current
    val audioDevice = remember { WidgetAudioDeviceDetector.current(context) }
    val iconPx = with(LocalDensity.current) { 16.dp.roundToPx() }.coerceAtLeast(16)
    val deviceIcon = remember(audioDevice, iconPx) {
        audioDevice?.let { WidgetAudioDeviceIcons.bitmap(it, iconPx) }
    }
    val circleColor = if (palette.isDark) Color(0x1FFFFFFF) else Color(0x141A1A1A)
    Box(
        modifier = modifier
            .padding(top = margin, end = margin)
            .size(28.dp)
            .then(if (audioDevice != null) Modifier.clip(CircleShape).background(circleColor) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val tint = ColorFilter.tint(Color(palette.iconTint))
        val contentModifier = Modifier
            .size(16.dp)
            .alpha(if (audioDevice != null) 0.9f else 1f)
        if (audioDevice != null && deviceIcon != null) {
            Image(
                bitmap = deviceIcon.asImageBitmap(),
                contentDescription = null,
                modifier = contentModifier,
                colorFilter = tint,
            )
        } else {
            Image(
                painter = painterResource(R.drawable.mg_ic_widget_cast),
                contentDescription = null,
                modifier = contentModifier,
                colorFilter = tint,
            )
        }
    }
}

@Composable
private fun PreviewControls(
    palette: com.sennagiapp.mgaide.widget.WidgetPalette,
    isPlaying: Boolean,
    iconSize: androidx.compose.ui.unit.Dp,
    playSize: androidx.compose.ui.unit.Dp,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PreviewIcon(R.drawable.mg_ic_widget_skip_previous, palette.iconTint, iconSize)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            PreviewIcon(
                if (isPlaying) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
                palette.iconTint, playSize,
            )
        }
        PreviewIcon(R.drawable.mg_ic_widget_skip_next, palette.iconTint, iconSize)
    }
}

@Composable
private fun PreviewIcon(res: Int, tint: Int, size: androidx.compose.ui.unit.Dp) {
    Image(
        painter = painterResource(res),
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(Color(tint)),
    )
}
