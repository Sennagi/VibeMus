package com.sennagiapp.mgaide.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sennagiapp.mgaide.R
import com.sennagiapp.mgaide.widget.WidgetStyleStore
import com.sennagiapp.mgaide.widget.composeWidgetBackground
import com.sennagiapp.mgaide.widget.widgetPalette
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 小米 4×2 小组件实拍预览：与桌面端同一套版式与外观参数。
 *
 * 左侧 12dp 边距圆角封面 + 右侧歌名/艺术家与上一首/播放/下一首；背景直接调用桌面端
 * 同一个 [composeWidgetBackground] 烘焙函数（模糊封面 / 取色流光 / 彩色流光），
 * 文字与图标颜色跟 [widgetPalette]，所见即所得。
 */
@Composable
internal fun XiaomiWideWidgetPreview(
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
    val context = LocalContext.current
    val corner = dimensionResource(R.dimen.widget_xiaomi_corner_radius)
    val artworkMargin = dimensionResource(R.dimen.widget_xiaomi_wide_artwork_margin)
    val artworkCorner = dimensionResource(R.dimen.widget_xiaomi_wide_artwork_corner_radius)
    BoxWithConstraints(
        modifier = modifier.clip(RoundedCornerShape(corner)),
    ) {
        val wDp = maxWidth.value.roundToInt().coerceAtLeast(64)
        val hDp = maxHeight.value.roundToInt().coerceAtLeast(64)
        val bgBitmap by produceState<ImageBitmap?>(null, widgetKey, cover, dark, style.backgroundMode, wDp, hDp) {
            value = withContext(Dispatchers.IO) {
                composeWidgetBackground(
                    context = context,
                    key = widgetKey,
                    cover = cover?.asAndroidBitmap(),
                    wDp = wDp,
                    hDp = hDp,
                    dark = dark,
                ).asImageBitmap()
            }
        }
        if (bgBitmap != null) {
            Image(
                bitmap = bgBitmap!!,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(if (dark) 0xFF242426 else 0xFFF2F2F4))
            )
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(artworkMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(artworkCorner))
                    .background(Color(if (dark) 0xFF242424 else 0xFFFFFFFF)),
            ) {
                if (cover != null) {
                    Image(
                        bitmap = cover,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.mg_ic_album_placeholder),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = title,
                        color = Color(palette.title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = artist,
                        color = Color(palette.state),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    XiaomiPreviewIcon(
                        res = R.drawable.mg_ic_widget_skip_previous,
                        tint = palette.iconTint,
                        modifier = Modifier.weight(1f),
                    )
                    XiaomiPreviewIcon(
                        res = if (isPlaying) R.drawable.mg_ic_widget_pause else R.drawable.mg_ic_widget_play,
                        tint = palette.iconTint,
                        modifier = Modifier.weight(1f),
                    )
                    XiaomiPreviewIcon(
                        res = R.drawable.mg_ic_widget_skip_next,
                        tint = palette.iconTint,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun XiaomiPreviewIcon(res: Int, tint: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(res),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(Color(tint)),
        )
    }
}
