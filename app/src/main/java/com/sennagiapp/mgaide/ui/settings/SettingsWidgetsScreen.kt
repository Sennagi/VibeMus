package com.sennagiapp.mgaide.ui.settings

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sennagiapp.mgaide.ui.i18n.tr
import com.sennagiapp.mgaide.widget.XiaomiWidgetPinResult
import com.sennagiapp.mgaide.widget.requestNativeWidgetPin
import com.sennagiapp.mgaide.widget.requestXiaomiWidget
import com.sennagiapp.mgaide.widget.widgetAppDetailsIntent
import com.sennagiapp.mgaide.widget.xiaomiWidgetPermissionIntent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference

/**
 * 设置 → 小组件 → 桌面小组件（原有安卓小组件）。
 *
 * 列出 VibeMus 原有的两个安卓桌面小组件（4×2 播放控制、Pad 2×1 紧凑播放控制），
 * 点击走系统标准 `requestPinAppWidget` 一键添加。小米桌面专属的两个小组件在
 * [SettingsXiaomiWidgetsScreen] 单独一个入口。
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

    SettingsSecondaryPage(
        title = tr("桌面小组件", ja = "ホーム画面ウィジェット", en = "Home screen widgets", hk = "桌面小組件"),
        onBack = onBack,
    ) {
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
        }
    }
}

/**
 * 设置 → 小组件 → 小米小组件（迁移自 Melox `WidgetSettingsScreen.kt`）。
 *
 * 小米桌面专属的 2×2 / 4×2 播放控件，走小米安装广播一键添加；权限不足时先跳
 * MIUI 权限编辑页（或应用详情页），回来后自动重试一次。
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

    SettingsSecondaryPage(
        title = tr("小米小组件", ja = "Xiaomi ウィジェット", en = "Xiaomi widgets", hk = "小米小組件"),
        onBack = onBack,
    ) {
        item {
            SmallTitle(
                text = tr("添加到小米桌面", ja = "Xiaomi ホームに追加", en = "Add to Xiaomi Home", hk = "添加到小米桌面"),
                modifier = Modifier.padding(start = 16.dp).offset(x = (-16.dp)),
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
                            "封面铺满 + 渐变遮罩，显示歌名与播放控制",
                            ja = "ジャケット全面にグラデーション、曲名と再生コントロールを表示",
                            en = "Full-bleed artwork with gradient scrim, title and play/pause",
                            hk = "封面鋪滿 + 漸變遮罩，顯示歌名與播放控制",
                        ),
                        onClick = { addWidget(compact = true) },
                    )
                    ArrowPreference(
                        title = tr("播放控件（4×2）", ja = "再生コントロール（4×2）", en = "Player (4×2)", hk = "播放控件（4×2）"),
                        summary = tr(
                            "左侧封面，右侧歌名与上一首 / 播放 / 下一首",
                            ja = "左にジャケット、右に曲名と前へ／再生／次へ",
                            en = "Artwork on the left, title with previous / play / next on the right",
                            hk = "左側封面，右側歌名與上一首 / 播放 / 下一首",
                        ),
                        onClick = { addWidget(compact = false) },
                    )
                }
            }
        }
    }
}
