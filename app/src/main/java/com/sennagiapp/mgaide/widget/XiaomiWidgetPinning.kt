package com.sennagiapp.mgaide.widget

import android.app.AppOpsManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import com.sennagiapp.mgaide.R

/**
 * 小米小组件添加能力（迁移自 Melox `PlaybackWidgetPinning.kt`）。
 *
 * 小米桌面没有公开的「一键添加小部件」API，Melox 的做法是向
 * `com.miui.home/.launcher.InstallWidgetReceiver` 发 `com.miui.home.launcher.action.INSTALL_WIDGET`
 * 广播（带目标 provider 的 ComponentName、UID、包名类名）。发送前要确认：
 * 1. 桌面确实有导出的 InstallWidgetReceiver（`<queries>` 已声明 com.miui.home）；
 * 2. receiver 声明的权限已授予；
 * 3. 小米私有 AppOp 10017（创建桌面快捷方式）为 MODE_ALLOWED。
 *
 * 权限不足时由设置页引导去 MIUI 权限编辑页 / 应用详情；没有小米桌面时回落系统
 * `requestPinAppWidget` 钉原有安卓小组件。小米安装广播没有成功回调，因此记录请求前的
 * 已安装 id 列表，在 60 秒内 onUpdate 看到新 id 时弹「添加成功」。
 */
internal enum class XiaomiWidgetPinResult {
    REQUESTED,
    SHORTCUT_PERMISSION_REQUIRED,
    UNAVAILABLE,
}

private const val XIAOMI_HOME = "com.miui.home"
private const val XIAOMI_INSTALL_WIDGET = "com.miui.home.launcher.action.INSTALL_WIDGET"
private const val XIAOMI_INSTALL_WIDGET_RECEIVER = "com.miui.home.launcher.InstallWidgetReceiver"
private const val XIAOMI_INSTALL_SHORTCUT_OP = 10017
private const val XIAOMI_PIN_CONFIRMATION_WINDOW_MS = 60_000L
internal const val ACTION_WIDGET_PINNED = "com.sennagiapp.mgaide.widget.PINNED"

private data class PendingXiaomiWidgetPin(val existingIds: IntArray, val expiresAt: Long)

private val pendingXiaomiWidgetPins = mutableMapOf<XiaomiWidgetVariant, PendingXiaomiWidgetPin>()

/** 设置页「添加小米小组件」入口：compact = true 加 2×2，false 加 4×2。 */
internal fun requestXiaomiWidget(context: Context, compact: Boolean): XiaomiWidgetPinResult {
    val xiaomiVariant = if (compact) XiaomiWidgetVariant.COMPACT else XiaomiWidgetVariant.WIDE
    val provider = ComponentName(context, xiaomiVariant.provider)
    val install = Intent(XIAOMI_INSTALL_WIDGET).setClassName(XIAOMI_HOME, XIAOMI_INSTALL_WIDGET_RECEIVER)
        .putExtra("miui.intent.extra.provider_component_name", provider)
        .putExtra(Intent.EXTRA_UID, Process.myUid())
        .putExtra("packageName", provider.packageName)
        .putExtra("className", provider.className)
        .putExtra("install-widget", true)

    return try {
        val manager = AppWidgetManager.getInstance(context)
        val receiver = context.packageManager.queryBroadcastReceivers(install, 0)
            .mapNotNull { it.activityInfo }
            .firstOrNull { it.exported && it.enabled }
        if (receiver != null) {
            val mode = xiaomiShortcutPermissionMode(context)
            val permission = receiver.permission
            when {
                permission != null && context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED ->
                    XiaomiWidgetPinResult.SHORTCUT_PERMISSION_REQUIRED
                mode == null -> XiaomiWidgetPinResult.UNAVAILABLE
                mode != AppOpsManager.MODE_ALLOWED -> XiaomiWidgetPinResult.SHORTCUT_PERMISSION_REQUIRED
                else -> {
                    // 小米安装广播没有成功回调：记下现有 id，后续 onUpdate 见到新 id 即确认成功。
                    pendingXiaomiWidgetPins[xiaomiVariant] = PendingXiaomiWidgetPin(
                        existingIds = manager.getAppWidgetIds(provider),
                        expiresAt = SystemClock.elapsedRealtime() + XIAOMI_PIN_CONFIRMATION_WINDOW_MS,
                    )
                    try {
                        context.sendBroadcast(install)
                    } catch (exception: RuntimeException) {
                        pendingXiaomiWidgetPins.remove(xiaomiVariant)
                        throw exception
                    }
                    XiaomiWidgetPinResult.REQUESTED
                }
            }
        } else {
            // 非小米桌面：回落系统标准的一键添加（钉原有安卓小组件，与 Melox 回落口径一致）。
            if (requestNativeWidgetPin(context, compact)) XiaomiWidgetPinResult.REQUESTED
            else XiaomiWidgetPinResult.UNAVAILABLE
        }
    } catch (_: SecurityException) {
        XiaomiWidgetPinResult.UNAVAILABLE
    } catch (_: IllegalStateException) {
        XiaomiWidgetPinResult.UNAVAILABLE
    }
}

/** 系统标准一键添加（原有安卓小组件）：compact = true 钉 Pad 2×1，false 钉 4×2。 */
internal fun requestNativeWidgetPin(context: Context, compact: Boolean): Boolean {
    return try {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = if (compact) MusicPlayerPadWidgetProvider::class.java else MusicPlayerWidgetProvider::class.java
        val callback = PendingIntent.getBroadcast(
            context,
            if (compact) 1 else 0,
            Intent(context, XiaomiWidePlaybackWidgetProvider::class.java).setAction(ACTION_WIDGET_PINNED),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_CANCEL_CURRENT,
        )
        var requested = false
        try {
            requested = manager.requestPinAppWidget(ComponentName(context, provider), null, callback)
        } finally {
            if (!requested) callback.cancel()
        }
        requested
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalStateException) {
        false
    }
}

internal fun xiaomiWidgetPermissionIntent(context: Context): Intent =
    Intent("miui.intent.action.APP_PERM_EDITOR")
        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
        .putExtra("extra_pkgname", context.packageName)

internal fun widgetAppDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

internal fun confirmXiaomiWidgetPin(
    context: Context,
    manager: AppWidgetManager,
    variant: XiaomiWidgetVariant,
    updatedIds: IntArray,
) {
    val request = pendingXiaomiWidgetPins[variant] ?: return
    if (SystemClock.elapsedRealtime() >= request.expiresAt) {
        pendingXiaomiWidgetPins.remove(variant)
        return
    }
    val installedIds = manager.getAppWidgetIds(ComponentName(context, variant.provider))
    if (updatedIds.any { it in installedIds && it !in request.existingIds }) {
        pendingXiaomiWidgetPins.remove(variant)
        showWidgetPinSuccess(context)
    }
}

internal fun showWidgetPinSuccess(context: Context) {
    Toast.makeText(context, R.string.widget_xiaomi_add_success, Toast.LENGTH_SHORT).show()
}

private fun xiaomiShortcutPermissionMode(context: Context): Int? {
    val appOps = context.getSystemService(AppOpsManager::class.java) ?: return null
    return runCatching {
        // 小米私有 AppOp，没有公开的字符串常量。
        AppOpsManager::class.java.getMethod(
            "checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java,
        ).invoke(appOps, XIAOMI_INSTALL_SHORTCUT_OP, Process.myUid(), context.packageName) as? Int
    }.getOrNull()
}
