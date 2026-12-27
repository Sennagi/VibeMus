// Copyright 2026 MGAide
// SPDX-License-Identifier: Apache-2.0
//
// Modified for MGAide: 自研 AM 风格流光 shader 的 uniform 驱动层 ——
// 只保留分辨率 / 时间 / 四色 / 饱和亮度偏移；miuix 的 uBound 取景重映射与
// uPoints 圆周漂移机制移除（色团位置/半径由 shader 内按时间确定性计算，
// 跨重挂载续播由 BgEffectModifier 的 animTime 保证）。

package com.sennagiapp.mgaide.ui.components.bg

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Brush
import top.yukonga.miuix.kmp.material.RuntimeShader
import top.yukonga.miuix.kmp.material.asBrush
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

internal class BgEffectPainter {

    val runtimeShader by lazy {
        RuntimeShader(AM_BG_FRAG)
    }

    val brush: Brush get() = runtimeShader.asBrush()

    private val resolution = FloatArray(2)
    private val colorsBuffer = FloatArray(16)

    private var animTime = Float.NaN
    private var cachedColorStage = Float.NaN
    private var cachedColorsPreset: BgEffectConfig.Config? = null

    private var presetApplied = false

    fun updateResolution(width: Float, height: Float) {
        if (resolution[0] == width && resolution[1] == height) return
        resolution[0] = width
        resolution[1] = height
        runtimeShader.setFloatUniform("uResolution", resolution)
    }

    fun updateAnimTime(time: Float) {
        if (animTime == time) return
        animTime = time
        runtimeShader.setFloatUniform("uAnimTime", animTime)
    }

    fun updatePresetIfNeeded(preset: BgEffectConfig.Config) {
        if (presetApplied && cachedColorsPreset === preset) return
        runtimeShader.setFloatUniform("uSaturateOffset", preset.saturateOffset)
        runtimeShader.setFloatUniform("uLightOffset", preset.lightOffset)
        presetApplied = true
    }

    fun updateColors(preset: BgEffectConfig.Config, stage: Float) {
        if (cachedColorsPreset === preset && cachedColorStage == stage) return

        val base = stage.toInt()
        val fraction = stage - base
        val start = colorsForCycleIndex(preset, base)
        val end = colorsForCycleIndex(preset, base + 1)
        for (i in 0 until 16) {
            colorsBuffer[i] = start[i] + (end[i] - start[i]) * fraction
        }
        runtimeShader.setFloatUniform("uColors", colorsBuffer)

        cachedColorsPreset = preset
        cachedColorStage = stage
    }

    private fun colorsForCycleIndex(preset: BgEffectConfig.Config, index: Int): FloatArray = when (index.mod(3)) {
        0 -> preset.colors1
        1 -> preset.colors2
        else -> preset.colors3
    }
}

/**
 * 给桌面小部件用：与播放界面**同一套算法**的取色流光静态帧（t 固定的一帧）。
 *
 * 直接按 [AM_BG_FRAG] 的数学逐像素复刻：低频 Perlin 域扭曲 → 4 个大半径高斯色团
 * （exp(-d²/r²)）融合 → 覆盖度透明度 → 噪声场调制饱和/亮度，颜色取
 * [BgEffectConfig.fromPalette]（深浅相间四色团，与播放页同一套调色）。
 * 底层取色纵向渐变由调用方（composeWidgetBackground）先铺，这里生成的位图带 alpha 叠加其上。
 *
 * 小部件是静态位图，无法跑 AGSL，所以在 CPU 上按同一公式烘焙；最长边降到
 * [TONE_FLOW_STATIC_MAX_SIDE] 再双线性放大（色团本身是大半径平滑渐变，观感无差）。
 */
internal fun generateToneFlowStaticFrame(
    albumColors: List<androidx.compose.ui.graphics.Color>,
    dark: Boolean,
    widthPx: Int,
    heightPx: Int,
    isTablet: Boolean = false,
    timeSeconds: Float = 0f,
): Bitmap {
    val preset = BgEffectConfig.fromPalette(albumColors, dark, isTablet)
    val outW = widthPx.coerceAtLeast(1)
    val outH = heightPx.coerceAtLeast(1)
    val scale = minOf(1f, TONE_FLOW_STATIC_MAX_SIDE / maxOf(outW, outH).toFloat())
    val w = (outW * scale).roundToInt().coerceAtLeast(2)
    val h = (outH * scale).roundToInt().coerceAtLeast(2)
    val aspect = w.toFloat() / h.toFloat()
    val t = timeSeconds

    // 与 shader 相同的色团参数（blobBase + blobPos 有机游走 + blobRadius 呼吸）
    val blobX = FloatArray(4)
    val blobY = FloatArray(4)
    val blobR = FloatArray(4)
    val blobRed = FloatArray(4)
    val blobGreen = FloatArray(4)
    val blobBlue = FloatArray(4)
    for (i in 0 until 4) {
        val fi = i.toFloat()
        val baseX = 0.5f + 0.27f * cos(fi * 1.5707964f + 0.65f)
        val baseY = 0.5f + 0.31f * sin(fi * 1.5707964f + 0.35f)
        val a1 = t * 0.16f + fi * 1.9f
        val a2 = t * 0.09f + fi * 4.1f
        val a3 = t * 0.055f + fi * 2.7f
        blobX[i] = (baseX + sin(a1) * 0.17f + sin(a2) * 0.10f) * aspect
        blobY[i] = baseY + cos(a1 * 0.83f + fi) * 0.14f + cos(a3) * 0.10f
        blobR[i] = 0.56f + 0.12f * sin(t * (0.07f + fi * 0.011f) + fi * 2.3f)
        blobRed[i] = preset.colors1[i * 4]
        blobGreen[i] = preset.colors1[i * 4 + 1]
        blobBlue[i] = preset.colors1[i * 4 + 2]
    }
    val blobAlpha = preset.colors1[3]
    val saturateOffset = preset.saturateOffset
    val lightOffset = preset.lightOffset

    val pixels = IntArray(w * h)
    val hsv = FloatArray(3)
    val rgb = FloatArray(3)
    var index = 0
    for (y in 0 until h) {
        val vUvY = 1f - (y + 0.5f) / h
        val fieldY = vUvY * 1.6f - t * 0.05f
        val warpY0 = vUvY * 2.3f - t * 0.04f
        val warpY1 = vUvY * 2.3f + 3.1f + t * 0.05f
        for (x in 0 until w) {
            val vUvX = (x + 0.5f) / w
            // 低频噪声域扭曲：色团边界互相熔化
            val warpX = perlin(vUvX * 2.3f + t * 0.05f, warpY0) - 0.5f
            val warpY = perlin(vUvX * 2.3f + 7.3f - t * 0.045f, warpY1) - 0.5f
            val uvX = vUvX * aspect + warpX * 0.12f
            val uvY = vUvY + warpY * 0.12f
            var sumR = 0f
            var sumG = 0f
            var sumB = 0f
            var weightSum = 0f
            for (i in 0 until 4) {
                val dx = uvX - blobX[i]
                val dy = uvY - blobY[i]
                val weight = exp(-(dx * dx + dy * dy) / (blobR[i] * blobR[i]))
                sumR += blobRed[i] * weight
                sumG += blobGreen[i] * weight
                sumB += blobBlue[i] * weight
                weightSum += weight
            }
            val inv = 1f / maxOf(weightSum, 1e-4f)
            sumR *= inv
            sumG *= inv
            sumB *= inv
            // 覆盖度透明度：色团交汇处更实，边缘微透底色渐变
            val coverage = 1f - exp(-weightSum * 0.9f)
            val alpha = (blobAlpha + (1f - blobAlpha) * coverage).coerceIn(0f, 1f)
            // 缓慢游走的噪声场调制饱和/亮度（参数沿用取色预设，深浅模式各自调校）
            val fieldNoise = smoothstep01(perlin(vUvX * 1.6f - t * 0.06f, fieldY))
            rgbToHsv(sumR, sumG, sumB, hsv)
            hsvToRgb(hsv[0], hsv[1] * (1f - fieldNoise * saturateOffset), hsv[2], rgb)
            val r = (rgb[0] + fieldNoise * lightOffset).coerceIn(0f, 1f)
            val g = (rgb[1] + fieldNoise * lightOffset).coerceIn(0f, 1f)
            val b = (rgb[2] + fieldNoise * lightOffset).coerceIn(0f, 1f)
            pixels[index++] = (android.graphics.Color.argb(
                (alpha * 255f).roundToInt().coerceIn(0, 255),
                (r * 255f).roundToInt().coerceIn(0, 255),
                (g * 255f).roundToInt().coerceIn(0, 255),
                (b * 255f).roundToInt().coerceIn(0, 255),
            ))
        }
    }
    val small = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    if (w == outW && h == outH) return small
    val out = Bitmap.createScaledBitmap(small, outW, outH, true)
    small.recycle()
    return out
}

private const val TONE_FLOW_STATIC_MAX_SIDE = 384f

/** 与 BgEffectShader.kt 的 hash(vec2) 同一公式。 */
private fun hash2(x: Float, y: Float): Float {
    var px = fract(x * 0.13f)
    var py = fract(y * 0.13f)
    var pz = px
    val d = px * (py + 3.333f) + py * (pz + 3.333f) + pz * (px + 3.333f)
    px += d
    py += d
    pz += d
    return fract((px + py) * pz)
}

/** 与 BgEffectShader.kt 的 perlin(vec2) 同一公式。 */
private fun perlin(x: Float, y: Float): Float {
    val ix = floor(x)
    val iy = floor(y)
    val fx = x - ix
    val fy = y - iy
    val a = hash2(ix, iy)
    val b = hash2(ix + 1f, iy)
    val c = hash2(ix, iy + 1f)
    val d = hash2(ix + 1f, iy + 1f)
    val ux = fx * fx * (3f - 2f * fx)
    val uy = fy * fy * (3f - 2f * fy)
    return a + (b - a) * ux + (c - a) * uy * (1f - ux) + (d - b) * ux * uy
}

private fun fract(x: Float): Float = x - floor(x)

private fun smoothstep01(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 与 BgEffectShader.kt 的 rgb2hsv 同一公式（h 归一化到 0..1）。 */
private fun rgbToHsv(r: Float, g: Float, b: Float, out: FloatArray) {
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    out[0] = when {
        d <= 0f -> 0f
        max == r -> {
            var h = ((g - b) / d) % 6f
            if (h < 0f) h += 6f
            h / 6f
        }
        max == g -> (((b - r) / d) + 2f) / 6f
        else -> (((r - g) / d) + 4f) / 6f
    }
    out[1] = d / (max + 1.0e-10f)
    out[2] = max
}

/** 与 BgEffectShader.kt 的 hsv2rgb 同一公式。 */
private fun hsvToRgb(h: Float, s: Float, v: Float, out: FloatArray) {
    val px = abs(fract(h + 1f) * 6f - 3f).coerceIn(0f, 1f)
    val py = abs(fract(h + 2f / 3f) * 6f - 3f).coerceIn(0f, 1f)
    val pz = abs(fract(h + 1f / 3f) * 6f - 3f).coerceIn(0f, 1f)
    out[0] = v * (1f + (px - 1f) * s)
    out[1] = v * (1f + (py - 1f) * s)
    out[2] = v * (1f + (pz - 1f) * s)
}
