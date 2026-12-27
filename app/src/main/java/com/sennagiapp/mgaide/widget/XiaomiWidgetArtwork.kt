@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package com.sennagiapp.mgaide.widget

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.theme.colorsFromSeed

/**
 * 小米小组件的取色工具（迁移自 Melox `ArtworkColor.kt` / `ArtworkPalette.kt`）。
 *
 * 两个小组件都按封面主色动态上色：主色当种子，用 Miuix 的 `colorsFromSeed` 推出浅/深
 * 两套 primaryContainer / onPrimaryContainer，RemoteViews 里再按当前明暗挑对应一套。
 */

/** 封面采样边长（与 Melox 同口径）。 */
internal const val XIAOMI_WIDGET_ARTWORK_SAMPLE_PX = 512

internal data class XiaomiWidgetContainerColors(val background: Color, val foreground: Color)

internal fun xiaomiWidgetContainerColors(seed: Color, dark: Boolean): XiaomiWidgetContainerColors {
    val colors = colorsFromSeed(seed, ThemeColorSpec.Spec2021, ThemePaletteStyle.Cmf, dark)
    return XiaomiWidgetContainerColors(colors.primaryContainer, colors.onPrimaryContainer)
}

/** 按饱和度加权提取封面主色；跳过过暗/过亮的像素，失败返回 null。 */
internal fun Bitmap.extractXiaomiArtworkColor(): Color? {
    if (width <= 0 || height <= 0) return null
    val stepX = (width / 32).coerceAtLeast(1)
    val stepY = (height / 32).coerceAtLeast(1)
    var redTotal = 0.0
    var greenTotal = 0.0
    var blueTotal = 0.0
    var weightTotal = 0.0
    var opaqueRedTotal = 0.0
    var opaqueGreenTotal = 0.0
    var opaqueBlueTotal = 0.0
    var opaquePixelCount = 0
    for (y in stepY / 2 until height step stepY) {
        for (x in stepX / 2 until width step stepX) {
            val pixel = getPixel(x, y)
            if (android.graphics.Color.alpha(pixel) < 128) continue
            val red = android.graphics.Color.red(pixel) / 255.0
            val green = android.graphics.Color.green(pixel) / 255.0
            val blue = android.graphics.Color.blue(pixel) / 255.0
            opaqueRedTotal += red
            opaqueGreenTotal += green
            opaqueBlueTotal += blue
            opaquePixelCount += 1
            val maximum = maxOf(red, green, blue)
            val minimum = minOf(red, green, blue)
            val luminance = red * 0.2126 + green * 0.7152 + blue * 0.0722
            if (luminance !in 0.05..0.95) continue
            val saturation = if (maximum == 0.0) 0.0 else (maximum - minimum) / maximum
            val weight = 0.25 + saturation * 1.75
            redTotal += red * weight
            greenTotal += green * weight
            blueTotal += blue * weight
            weightTotal += weight
        }
    }
    if (weightTotal == 0.0) {
        if (opaquePixelCount == 0) return null
        return Color(
            red = (opaqueRedTotal / opaquePixelCount).toFloat().coerceIn(0f, 1f),
            green = (opaqueGreenTotal / opaquePixelCount).toFloat().coerceIn(0f, 1f),
            blue = (opaqueBlueTotal / opaquePixelCount).toFloat().coerceIn(0f, 1f),
        )
    }
    return Color(
        red = (redTotal / weightTotal).toFloat().coerceIn(0f, 1f),
        green = (greenTotal / weightTotal).toFloat().coerceIn(0f, 1f),
        blue = (blueTotal / weightTotal).toFloat().coerceIn(0f, 1f),
    )
}
