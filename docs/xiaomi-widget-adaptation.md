# 小米小组件适配说明

> 小米桌面专属的 **2×2 / 4×2 两个小组件**、**小米桌面一键添加能力**与**设置页自定义界面**。原有安卓小组件（4×2 / Pad 2×1）保持不变；其中小米 4×2 直接复用原有安卓 4×2 小组件的版式与背景合成管线，2×2 为独立版式。

---

## 1. 成果一览

| 能力 | 说明 |
| --- | --- |
| 小米小组件 2×2 | 布局为左上小圆角封面 + 右上打开应用图标、歌名 / 艺术家、底部上一首 / 播放暂停 / 下一首；背景与 4×2 同源（同一套位图合成背景：模糊封面 / 取色流光 / 彩色流光 + 深浅色板），受设置页深浅模式 / 背景模式控制 |
| 小米小组件 4×2 | 承接原有安卓 4×2 小组件的设计：位图合成背景（模糊封面 / 取色流光 / 彩色流光）+ 左侧圆角封面 + 右侧状态/歌名 + 上一首 / 播放 / 下一首，支持同一套背景设计与深浅主题 |
| 一键添加 | 设置页点一下，直接调起小米桌面安装小部件；权限不足自动引导去授权，成功后弹「添加成功」 |
| 设置双入口 | 设置 → 「小组件」分区下分 **桌面小组件**（原有安卓小组件）与 **小米小组件**（小米桌面专属）两个入口 |
| 自定义界面（桌面小组件页） | 顶部 4×2 实拍翻转预览 + 外观设置卡：深浅模式 / 字号 / 背景模式 / 小组件适应布局，改完即时重绘桌面小组件 |
| 自定义界面（小米小组件页） | 顶部小米 4×2 实拍预览（与安卓 4×2 同一套版式）+ 外观设置卡：深浅模式 / 背景模式，改完即时重绘小米小组件 |

> 为什么单独做一套：原有安卓小组件是给所有桌面用的通用 AppWidget；小米小组件带 `miuiWidget` 标记，由小米桌面按自家小部件规范加载，并且支持小米私有的免拖拽安装广播。两者互不影响，各自独立开关、独立添加。

---

## 2. 与原安卓小组件的区别

| 维度 | 原有安卓小组件 | 小米小组件 |
| --- | --- | --- |
| Provider 类 | `MusicPlayerWidgetProvider`（4×2）、`MusicPlayerPadWidgetProvider`（Pad 2×1） | `XiaomiWidePlaybackWidgetProvider`（4×2）、`XiaomiCompactPlaybackWidgetProvider`（2×2） |
| 尺寸规格 | 4×2 可缩放、Pad 2×1 | 4×2（300×110dp，4×2 格）、2×2（110×110dp，2×2 格），`resizeMode=none` |
| 布局 | 自研 `widget_music_player.xml`（4×2）、`widget_music_player_pad.xml`（Pad 2×1） | 4×2 复用 `widget_music_player.xml`；2×2 独立 `widget_xiaomi_player_compact.xml` |
| 背景 / 上色 | 位图合成背景（模糊封面 / 取色流光 / 彩色流光）+ 深浅色板 | 4×2 与原有安卓 4×2 共用同一套 `composeWidgetBackground` + `widgetPalette`；2×2 同样走 `composeWidgetBackground(KEY_PLAYER)` + `resolveDark` + `widgetPalette`（与 4×2 同一套背景与深浅，受设置页控制） |
| Manifest 标记 | 普通 `APPWIDGET_UPDATE`，`exported=true` | 额外声明 `miuiWidget=true`、`miuiAutoScale=false`，接收 `miui.appwidget.action.APPWIDGET_UPDATE`，`exported=false` |
| 添加方式 | 系统 `requestPinAppWidget`（不支持时提示去桌面长按添加） | 小米私有广播 `com.miui.home.launcher.action.INSTALL_WIDGET` |
| 设置入口 | 设置 → 小组件 → 桌面小组件（预览 + 四行外观设置 + 添加） | 设置 → 小组件 → 小米小组件（4×2 预览 + 两行外观设置 + 添加） |

---

## 3. 小米桌面如何识别「小米小部件」

全部在 `app/src/main/AndroidManifest.xml` 中完成：

```xml
<!-- 发送小米安装广播需要声明此权限（当前小米桌面已默认授予） -->
<uses-permission android:name="com.miui.home.launcher.permission.INSTALL_WIDGET" />

<!-- Android 11+ 包可见性：必须能查询 com.miui.home，否则 queryBroadcastReceivers 查不到接收器 -->
<queries>
    <package android:name="com.miui.home" />
</queries>

<application ...>
    <!-- 告诉小米桌面：本应用提供 miuiWidget 版本 1 的小部件 -->
    <meta-data android:name="miuiWidgetVersion" android:value="1" />

    <receiver
        android:name=".widget.XiaomiCompactPlaybackWidgetProvider"
        android:exported="false"
        android:label="@string/widget_xiaomi_compact_name">
        <intent-filter>
            <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            <action android:name="miui.appwidget.action.APPWIDGET_UPDATE" />
        </intent-filter>
        <meta-data android:name="android.appwidget.provider"
            android:resource="@xml/xiaomi_playback_widget_compact_info" />
        <meta-data android:name="miuiWidget" android:value="true" />
        <meta-data android:name="miuiAutoScale" android:value="false" />
    </receiver>

    <!-- 4×2 同上，provider 换成 .widget.XiaomiWidePlaybackWidgetProvider -->
</application>
```

对应的小米规格 XML（`res/xml/xiaomi_playback_widget_*_info.xml`）：

| 字段 | 2×2（compact） | 4×2（wide） |
| --- | --- | --- |
| `initialLayout` / `previewLayout` | `@layout/widget_xiaomi_player_compact` | `@layout/widget_music_player`（与原有安卓 4×2 共用） |
| `minWidth` / `minHeight` | 110dp × 110dp | 300dp × 110dp |
| `targetCellWidth` / `targetCellHeight` | 2 × 2 | 4 × 2 |
| `resizeMode` | `none` | `none` |
| `updatePeriodMillis` | 0（状态由 App 主动推送） | 0 |
| `previewImage` | `@mipmap/ic_launcher` | `@mipmap/ic_launcher` |

`miuiAutoScale=false` 表示由我们按桌面回报的尺寸自己出图，不让小米桌面拉伸；`miui.appwidget.action.APPWIDGET_UPDATE` 是小米桌面在主题/深浅切换等场景下会发的刷新广播。

---

## 4. 渲染管线：从播放状态到桌面画面

### 4.1 数据源复用（不另起一套状态）

```
MusicPlaybackController.updateWidget()
  └─ WidgetUpdater.update(context, title, artist, coverUrl, isPlaying)
       ├─ Coil 加载封面（targetCoverPx 现在也把两个小米 provider 的实际高度算进去）
       └─ MusicPlayerWidgetProvider.updateWidget(...)
            └─ MusicWidgetCore.updateAll(context, title, artist, coverBitmap, isPlaying)
                 ├─ SharedPreferences「widget_music_state」落盘 title / artist / isPlaying
                 ├─ 封面原子写入 filesDir/widget_cover.png（最长边 ≤ 640，写锁串行）
                 └─ MusicWidgetCore.refreshAll(context)
                      ├─ pushToWidgets(...)              // 原有 4×2
                      ├─ PadWidgetCore.refreshPlayer(...) // 原有 Pad 2×1
                      └─ XiaomiWidgetRenderer.refreshAll(...) // 小米 2×2 + 4×2
```

- 持久化：`MusicWidgetCore` 存 `title / artist / isPlaying`，供小米小组件显示艺术家以及冷启动 `onUpdate` 重绘。
- 冷启动 / 桌面触发 `onUpdate`：`XiaomiWidgetRenderer.renderSaved()` 直接读 `stateTitle / stateArtist / stateIsPlaying / cachedCover`，不依赖进程里是否有播放器实例。
- `targetCoverPx()` 的尺寸探测列表加入了 `XiaomiWidePlaybackWidgetProvider` 与 `XiaomiCompactPlaybackWidgetProvider`（都按 110dp 高度算），保证只装了小米小组件时封面解码也够清晰。

### 4.2 两个小组件的版式

| 文件 | 作用 |
| --- | --- |
| `res/layout/widget_music_player.xml` | 4×2 通用版式（原有安卓 4×2 与小米 4×2 共用）：`widget_background` 位图背景 + 左侧 `widget_cover` + 右侧 `widget_state_label` / `widget_title` + 底部 `widget_prev / widget_play_pause / widget_next` |
| `res/layout/widget_xiaomi_player_compact.xml` | 2×2：背景 `widget_background`（`composeWidgetBackground` 位图，fitXY + 圆角 outline，与 4×2 同款）；内容（内边距 12dp）为左上 `widget_cover`（42dp 圆角小封面，底 `@drawable/widget_xiaomi_compact_cover_background`）+ 右上 `widget_open_app`（26dp 图标）+ 弹性留白 + `widget_title`（16sp 粗体）+ `widget_artist`（11sp）+ 底部 `widget_previous / widget_play_pause / widget_next` 三等分按钮（30dp 高） |
| `res/drawable/widget_xiaomi_compact_cover_background.xml` | 2×2 左上小封面圆角底（`widget_xiaomi_compact_cover_corner` 10dp + 细描边） |
| `res/drawable/mg_ic_widget_cast.xml` | 2×2 右上「打开应用」图标（投屏样式，点击打开 VibeMus） |
| `res/drawable/widget_xiaomi_background.xml` | 2×2 初始占位圆角底：`@dimen/widget_xiaomi_corner_radius` + `@color/widget_xiaomi_surface`（位图渲染前占位；渲染后由 `applyWidgetBackgroundOutline` 换成圆角 outline） |
| `res/values/widget_xiaomi_dimens.xml` | 2×2 占位卡片圆角 16dp；小封面 42dp、圆角 9dp |
| `res/values-v31/widget_xiaomi_dimens.xml` | API 31+ 占位圆角改用系统 `@android:dimen/system_app_widget_background_radius` |
| `res/values/widget_xiaomi_colors.xml` + `values-night/...` | 2×2 占位底与小封面底色 `widget_xiaomi_surface`（日：`#FFF5F7F9`；夜：`#FF121417`） |

图标直接复用 VibeMus 现有资源：`mg_ic_widget_play / mg_ic_widget_pause / mg_ic_widget_skip_previous / mg_ic_widget_skip_next`、占位图 `mg_ic_album_placeholder`，没有另画一套。

**4×2 如何承接原有安卓 4×2 的设计**：`XiaomiWidgetRenderer.renderWide()` 直接调用
`MusicWidgetCore.renderForId(..., applyTextScale = false, applyLayoutPadding = false, fallback = 300×110dp)`：

- 版式：与原有安卓 4×2 共用 `widget_music_player.xml`；
- 背景：`composeWidgetBackground()` 按 `WidgetStyleStore.loadStyle(KEY_PLAYER).backgroundMode` 烘位图，三档与原有安卓 4×2 相同 —— `FOLLOW_COVER` 模糊封面、`TONE_FLOW` 取色流光、`COLOR_FLOW` 彩色流光；
- 深浅：`WidgetStyleStore.resolveDark()` + `widgetPalette()`，跟随主题档位（跟随系统 / 跟随播放界面 / 深色 / 浅色）与封面明暗；
- 圆角：`applyWidgetBackgroundOutline()`（小米设备 24dp）；
- 关闭 `applyTextScale`（不套字号缩放）与 `applyLayoutPadding`（不套适应布局五档留白），字号固定 18dp / 12dp，卡片外边距固定 10dp；
- 改背景模式 / 深浅主题后由 `MusicWidgetCore.refreshAll()` → `XiaomiWidgetRenderer.refreshAll()` → `renderWide()` 重绘，与原有安卓小组件同一条链路。

### 4.3 多尺寸与圆角

- **4×2**：沿用原有安卓 4×2 的 `widgetRenderSizes()` + `widgetResponsiveViews()`：API 31+ 读 `OPTION_APPWIDGET_SIZES` 的候选尺寸（过滤后最多挑 4 份），低版本退回 `OPTION_APPWIDGET_MIN/MAX_WIDTH/HEIGHT` 的横/竖两份；兜底尺寸 300×110dp。
- **2×2**：API 31+ 读 `OPTION_APPWIDGET_SIZES` 的候选尺寸（去重、最多 16 个），每个尺寸各生成一份 `RemoteViews`，用 `RemoteViews(Map<SizeF, RemoteViews>)` 一次提交，桌面按实际落点挑最合适的；API 30 退回 `OPTION_APPWIDGET_MIN/MAX_WIDTH/HEIGHT` 的横/竖两份（min==max 时只出一份）。
- 2×2 圆角裁剪优先交给宿主：背景位图不烘圆角，`setImageViewBitmap(widget_background)` 后调 `applyWidgetBackgroundOutline(views, R.id.widget_background, compact = true)`（小米设备 18dp 圆角 outline + `clipToOutline`），根布局同样 `clipToOutline=true` + 占位圆角底；API 31+ 小封面位图原样传入，由 `ImageView` 的圆角背景 + outline 裁切；API 30 由 `compactCoverThumb()` 用 `BitmapShader`（`roundedArtwork()`）自己烘圆角位图（小封面 10dp），无封面时用 `mg_ic_album_placeholder` 烘占位位图。
- 每次 `updateAppWidget` 都包 `try/catch RuntimeException`，防止位图超 Binder 事务上限把桌面刷新带崩。

### 4.4 背景与深浅配色（2×2 与 4×2 同源）

2×2 已移除旧背景（封面铺满 + 底部渐变遮罩 + 封面主色上色），改为与 4×2 完全同一套：

- 背景：`composeWidgetBackground(context, WidgetStyleStore.KEY_PLAYER, artwork, wDp, hDp, dark = compactDark)` 烘位图，按设置页「背景模式」三档 —— `FOLLOW_COVER` 模糊封面、`TONE_FLOW` 取色流光、`COLOR_FLOW` 彩色流光；
- 深浅：`WidgetStyleStore.resolveDark(context, KEY_PLAYER, artwork)` 解析（跟随系统 / 跟随播放界面 / 深色 / 浅色），文字与图标色走 `widgetPalette(compactDark)`（`widget_title` 用 `title`、`widget_artist` 用 `state`、四个图标 `setColorFilter(iconTint)`）；
- 圆角：`applyWidgetBackgroundOutline(views, R.id.widget_background, compact = true)`；
- 设置页切换深浅模式 / 背景模式 → `saveAppearanceToAll` → `MusicWidgetCore.refreshAll()` → `XiaomiWidgetRenderer.refreshAll()` → 2×2 与 4×2 一起重绘，无需重新添加小组件。

### 4.5 交互

- **4×2**：完全复用 `MusicWidgetCore.renderForId()`：点背景 / 标题 / 状态文字打开 `MainActivity`；上一首 / 播放暂停 / 下一首复用 `MusicWidgetCore.servicePendingIntent(context, requestCode, action)` 发往 `PlaybackService` 的既有动作 `ACTION_PREVIOUS / ACTION_PLAY_PAUSE / ACTION_NEXT`；无曲目时标题显示「未播放」、状态「继续播放」。
- **2×2**：点小封面 `widget_cover` / 标题 / 艺术家 / 右上 `widget_open_app` 用 `MusicWidgetCore.openAppPendingIntent()` 打开 `MainActivity`（`FLAG_ACTIVITY_NEW_TASK | CLEAR_TOP`）；上一首 / 播放暂停 / 下一首复用 `MusicWidgetCore.servicePendingIntent(context, requestCode, action)`（`102 ACTION_PREVIOUS` / `100 ACTION_PLAY_PAUSE` / `101 ACTION_NEXT`）发往 `PlaybackService`；无曲目时（`title` 与 `artist` 都为空）：标题显示 `VibeMus`、副标题「未播放」，三键 `setEnabled(false)` + `setImageAlpha(90)` + 清空点击 PendingIntent。有曲目但字段为空时显示「未知标题 / 未知艺术家」。

---

## 5. 小米一键添加流程（核心）

代码在 `XiaomiWidgetPinning.kt`。

### 5.1 为什么用私有广播

小米桌面没有公开的「一键添加小部件」接口，且 MIUI/HyperOS 对 `requestPinAppWidget` 的支持不稳定。当前做法是直接给小米桌面的 `InstallWidgetReceiver` 发安装广播：

```
Action : com.miui.home.launcher.action.INSTALL_WIDGET
Target : com.miui.home / com.miui.home.launcher.InstallWidgetReceiver
Extras :
  miui.intent.extra.provider_component_name = ComponentName(我们的小米 provider)
  Intent.EXTRA_UID                          = Process.myUid()
  packageName                               = provider.packageName
  className                                 = provider.className
  install-widget                            = true
```

### 5.2 请求前检查与完整流程

```mermaid
flowchart TD
    A[设置页点击 2×2 / 4×2] --> B[requestXiaomiWidget context compact]
    B --> C[构造 INSTALL_WIDGET Intent]
    C --> D{queryBroadcastReceivers<br/>找到 exported 且 enabled 的接收器?}
    D -- 否 --> Z[回落 requestNativeWidgetPin<br/>钉原有安卓小组件]
    D -- 是 --> E{接收器声明的 permission<br/>已授予?}
    E -- 否 --> P[SHORTCUT_PERMISSION_REQUIRED]
    E -- 是 --> F{AppOps checkOpNoThrow<br/>10017 == MODE_ALLOWED?}
    F -- 否/null --> P
    F -- 是 --> G[记录 pending：<br/>该变体现有 widgetIds + 60s 过期时间]
    G --> H[sendBroadcast install]
    H --> I[REQUESTED：设置页无提示，等桌面回调]
    I --> J[小米桌面添加并触发 onUpdate]
    J --> K[confirmXiaomiWidgetPin：<br/>updatedIds 中出现不在 existingIds 里的新 id]
    K --> L[Toast 添加成功]
    P --> Q[依次尝试打开：<br/>1. MIUI 权限编辑页<br/>2. 应用详情页]
    Q --> R[用户返回后自动重试一次 requestXiaomiWidget]
    R --> B
```

关键细节：

| 细节 | 说明 |
| --- | --- |
| 接收器检查 | `packageManager.queryBroadcastReceivers(install, 0)`，只认 `exported && enabled` 的 `activityInfo`；依赖 Manifest 的 `<queries><package android:name="com.miui.home"/></queries>` |
| 权限检查 | `receiver.permission != null` 时用 `checkSelfPermission` 校验（本应用已被授予 `com.miui.home.launcher.permission.INSTALL_WIDGET`） |
| AppOp 10017 | 小米私有「创建桌面快捷方式」AppOp，无公开常量，反射调用 `AppOpsManager.checkOpNoThrow(10017, uid, pkg)`；`mode == null` 视为不可用，`!= MODE_ALLOWED` 视为需要授权（真机上当前为 `MIUIOP(10017): ignore`，所以首次会走授权引导） |
| 权限引导 | 先尝试 `miui.intent.action.APP_PERM_EDITOR` → `com.miui.securitycenter/com.miui.permcenter.permissions.PermissionsEditorActivity`（带 `extra_pkgname`），失败再试 `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`；捕获 `ActivityNotFoundException` 与 `SecurityException` |
| 返回重试 | `rememberLauncherForActivityResult(StartActivityForResult)` 回调里不判断 resultCode（权限页改完不一定返回 `RESULT_OK`），直接用 `pendingCompact` 再调一次 `requestXiaomiWidget` |
| 成功确认 | 小米安装广播没有回调。发送前记录该变体已安装的 widget id 集合与 60 秒有效期；`onUpdate` 里 `confirmXiaomiWidgetPin` 发现 `updatedIds` 中有「已安装且不在旧集合里」的新 id，就移除 pending 并 Toast「添加成功」；过期自动丢弃 |
| 防重复 | pending 按 `XiaomiWidgetVariant`（COMPACT / WIDE）分别记录，2×2 与 4×2 互不干扰 |
| 非小米桌面回落 | `requestNativeWidgetPin(context, compact)`：`compact=true` 钉 `MusicPlayerPadWidgetProvider`，`false` 钉 `MusicPlayerWidgetProvider`；`isRequestPinAppWidgetSupported` 为 false 时返回 `UNAVAILABLE` |

### 5.3 结果码与提示

| `XiaomiWidgetPinResult` | 含义 | 设置页行为 |
| --- | --- | --- |
| `REQUESTED` | 广播已发出 / 系统 pin 已发起 | 不弹提示，等桌面触发 `onUpdate` 后弹「添加成功」 |
| `SHORTCUT_PERMISSION_REQUIRED` | 缺少小米快捷方式权限（AppOp 10017 或接收器权限） | 先 Toast 提示「请在系统设置中允许 VibeMus 创建桌面快捷方式」，并跳权限编辑页 / 应用详情；返回后自动重试 |
| `UNAVAILABLE` | 没有小米接收器且系统不支持一键添加 / 安全异常 | Toast「无法添加小米小组件，请在桌面安卓小部件列表中添加」 |

### 5.4 刷新广播处理

`XiaomiPlaybackWidgetProvider.onReceive()` 除 `ACTION_WIDGET_PINNED`（系统 pin 成功回调 → Toast）外，还处理：

- `miui.appwidget.action.APPWIDGET_UPDATE`：取 `EXTRA_APPWIDGET_IDS` 与本 provider 已安装 id 求交集，有交集就 `onUpdate`；
- 其余交给 `super.onReceive`（`APPWIDGET_UPDATE` 由 `AppWidgetProvider` 基类分发给 `onUpdate`）。

---

## 6. 设置页双入口

| 位置 | 内容 |
| --- | --- |
| `SettingsActivity.kt`（设置主页） | 在「外观」与「应用」之间新增「小组件」分区：<br>· **桌面小组件** → `Route.SettingsWidgets`<br>· **小米小组件** → `Route.SettingsXiaomiWidgets` |
| `SettingsWidgetsScreen.kt` → `SettingsWidgetsScreen` | **桌面小组件页**（恢复旧 MGAide 的自定义界面）：<br>① 顶部 `HorizontalPager` 实拍预览卡（`WidgetPreview`，翻转动画 + 推离模糊；手机 1 页 4×2、平板 1 页 Pad 2×1）<br>② 跑动胶囊指示器 `WidgetPagerIndicator`<br>③ 外观设置卡（`Card` + `WidgetSettingDropdownRow` → `MgGlassDropdownPreference`）：**深浅模式**（跟随系统 / 跟随播放界面 / 深色 / 浅色）、**字号**（仅手机，80%–140% 步进 5%）、**背景模式**（模糊封面 / 取色流光 / 彩色流光）、**小组件适应布局**（仅手机，标准 / 4×6 / 4×7 / 4×6 无字 / 4×7 无字）<br>④ 「添加到桌面」：播放控制（4×2）/ 播放控制（Pad 2×1）→ `requestNativeWidgetPin`，系统不支持一键添加时 Toast 提示「当前桌面不支持一键添加，请在桌面空白处长按，进入小部件列表添加」 |
| `SettingsWidgetsScreen.kt` → `SettingsXiaomiWidgetsScreen` | **小米小组件页**：<br>① 顶部小米 4×2 实拍预览：直接复用 `WidgetPreview`（与安卓 4×2 同一套版式；`textScale` 固定 1f、`layoutMode` 固定 0，对应小米 4×2 关闭字号缩放与适应布局留白）<br>② 外观设置卡：**深浅模式**、**背景模式**（不含字号与适应布局）<br>③ 「添加到小米桌面」：播放控件（2×2）/ 播放控件（4×2）→ `requestXiaomiWidget`，包含权限引导与返回重试逻辑 |
| `WidgetPreview.kt` | 实拍预览组件（自旧 MGAide `f78f46f^` 恢复）：背景走 `composeWidgetBackground(...).asImageBitmap()`，深浅由 `WidgetStyleStore.resolveDark(...)` 计算；安卓 4×2 与小米 4×2 两个设置页共用 |
| `Route.kt` / `NavGraph.kt` | 新增 `Route.SettingsWidgets`、`Route.SettingsXiaomiWidgets` 并在 `NavGraph` 注册 `entry` |

外观修改生效链路（两页一致）：下拉选择 → `applyAppearance(...)` → `WidgetStyleStore.saveLayoutMode`（仅安卓页）/ `WidgetStyleStore.saveAppearanceToAll(context, theme, scale, bg)`（写入 `text_scale_ / theme_ / bg_mode_$key` 并 `revision++`）→ `appearanceRevision++` 触发预览重组 → `CoroutineScope(Dispatchers.IO).launch { MusicWidgetCore.refreshAll(context) }` 重绘桌面上的安卓 + 小米小组件。

页面文案全部走 `tr(zh, ja, en, hk)`；仅小组件 label、Toast（Receiver 内使用）和布局默认文本走 `res/values/strings.xml`：

| 字符串 | 值 |
| --- | --- |
| `widget_xiaomi_compact_name` | 播放控件（2×2） |
| `widget_xiaomi_wide_name` | 播放控件（4×2） |
| `widget_xiaomi_empty` | 未播放 |
| `widget_xiaomi_unknown_title` | 未知标题 |
| `widget_xiaomi_unknown_artist` | 未知艺术家 |
| `widget_xiaomi_add_success` | 添加成功 |

---

## 7. 文件清单

### 新增

| 文件 | 作用 |
| --- | --- |
| `app/src/main/java/com/sennagiapp/mgaide/widget/XiaomiPlaybackWidgetProvider.kt` | 小米小组件基类 + 2×2 / 4×2 两个 Provider、`XiaomiWidgetVariant`、`XiaomiWidgetRenderer`（4×2 复用 `MusicWidgetCore.renderForId`；2×2 渲染走 `composeWidgetBackground` + `resolveDark` + `widgetPalette`，含尺寸适配与小封面裁切） |
| `app/src/main/java/com/sennagiapp/mgaide/widget/XiaomiWidgetPinning.kt` | 小米安装广播、权限/AppOp 检查、权限引导 Intent、成功确认、原生 `requestNativeWidgetPin` 回落 |
| `app/src/main/java/com/sennagiapp/mgaide/ui/settings/SettingsWidgetsScreen.kt` | 两个设置二级页（桌面小组件 / 小米小组件），含实拍预览与外观自定义卡片 |
| `app/src/main/java/com/sennagiapp/mgaide/ui/settings/WidgetPreview.kt` | 小组件实拍预览组件（自旧 MGAide 恢复，安卓 4×2 与小米 4×2 设置页共用） |
| `app/src/main/res/layout/widget_xiaomi_player_compact.xml` | 2×2 布局（小封面 + 打开应用 + 歌名/艺术家 + 三键） |
| `app/src/main/res/drawable/widget_xiaomi_compact_cover_background.xml` | 2×2 小封面圆角底 |
| `app/src/main/res/drawable/mg_ic_widget_cast.xml` | 2×2 右上打开应用图标 |
| `app/src/main/res/drawable/widget_xiaomi_background.xml` | 2×2 初始占位圆角背景（渲染前占位） |
| `app/src/main/res/values/widget_xiaomi_dimens.xml` | 2×2 圆角与小封面尺寸 |
| `app/src/main/res/values-v31/widget_xiaomi_dimens.xml` | API 31+ 系统小部件圆角 |
| `app/src/main/res/values/widget_xiaomi_colors.xml` | 日间色板 |
| `app/src/main/res/values-night/widget_xiaomi_colors.xml` | 夜间色板 |
| `app/src/main/res/xml/xiaomi_playback_widget_compact_info.xml` | 2×2 小米规格 |
| `app/src/main/res/xml/xiaomi_playback_widget_wide_info.xml` | 4×2 小米规格（`initialLayout` / `previewLayout` 指向 `@layout/widget_music_player`） |

### 修改

| 文件 | 改动 |
| --- | --- |
| `app/src/main/AndroidManifest.xml` | `INSTALL_WIDGET` 权限、`<queries>`、`miuiWidgetVersion`、两个小米 receiver |
| `app/src/main/java/com/sennagiapp/mgaide/widget/MusicPlayerWidgetProvider.kt` | `MusicWidgetCore`：持久化 `artist`、`stateArtist()`、`refreshAll()` 联动小米渲染、`targetCoverPx()` 纳入小米 provider；`renderForId()` 增加 `applyTextScale / applyLayoutPadding / fallback` 参数供小米 4×2 复用 |
| `app/src/main/java/com/sennagiapp/mgaide/ui/settings/SettingsActivity.kt` | 设置主页新增「小组件」分区双入口 |
| `app/src/main/java/com/sennagiapp/mgaide/nav/Route.kt` | 新增两个路由 |
| `app/src/main/java/com/sennagiapp/mgaide/nav/NavGraph.kt` | 注册两个页面入口 |
| `app/src/main/res/values/strings.xml` | 新增小米小组件名称/占位文案/成功提示、`widget_open_app_desc`（打开应用） |

---

## 8. 设计取舍

| 做法 | 原因 |
| --- | --- |
| 小米 4×2 直接复用 `widget_music_player.xml` 与 `MusicWidgetCore.renderForId()` | 与原有安卓 4×2 观感、背景模式（模糊封面 / 取色流光 / 彩色流光）、深浅主题完全一致；后续改背景设计只改一处。小米 4×2 只新增「编辑背景 / 深浅」设置入口，不单独换样式 |
| 小米小组件页预览复用 `WidgetPreview`（`textScale=1f`、`layoutMode=0`） | 与桌面小米 4×2 实际渲染（关闭字号缩放与适应布局）保持一致，所见即所得 |
| 设置页恢复实拍预览 + 外观下拉（旧 MGAide 口径） | 与旧版体验一致，改外观前能直接看到效果；下拉复用现有 `MgGlassDropdownPreference` |
| 4×2 关闭 `applyTextScale` 与 `applyLayoutPadding` | 小米 4×2 为固定 4×2 格（`resizeMode=none`），不需要字号缩放与适应布局留白 |
| 2×2 保留独立版式，背景与深浅与 4×2 同源 | 布局为参考图的「左上小封面 + 右上打开应用 + 歌名/艺术家 + 三键」；背景统一走 `composeWidgetBackground(KEY_PLAYER)` + `resolveDark` + `widgetPalette`，与 4×2 同一套背景模式（模糊封面 / 取色流光 / 彩色流光）与深浅设置，改背景只改一处 |
| 只保留 `XIAOMI_WIDE / XIAOMI_COMPACT` 两个变体，独立成 `XiaomiPlaybackWidgetProvider` | VibeMus 已有自己的安卓小组件与渲染体系，不覆盖原有实现 |
| 直接读 `MusicWidgetCore` 落盘的 `title / artist / isPlaying` 与封面缓存 | 复用现有持久化状态与封面缓存，冷启动 `onUpdate` 也能重绘 |
| 复用 `WidgetUpdater` 的 Coil 封面加载链路 + `cachedCover()` | 沿用现有封面加载、磁盘缓存与原子写逻辑 |
| `MusicWidgetCore.servicePendingIntent()` 直接发 `PlaybackService` 既有 `ACTION_*` | 复用现有控制通道 |
| 控件图标复用 `mg_ic_widget_*` | 减少重复资源，视觉与现有小组件统一 |
| 非小米桌面回落钉 `MusicPlayerPadWidgetProvider` / `MusicPlayerWidgetProvider` | 对应 VibeMus 自己的安卓小组件 |

---

## 9. 验证情况与排查

### 已验证

- `./gradlew assembleRelease` 编译通过（版本号未改，仍为 `versionCode 10000 / versionName 1.0.0`）。
- 已覆盖安装到真机（Xiaomi 18 Pro，`M610BB`）。
- `adb shell dumpsys appwidget | grep sennagi` 已能看到
  `XiaomiCompactPlaybackWidgetProvider` 与 `XiaomiWidePlaybackWidgetProvider` 注册。
- 合并后的 Manifest 已包含 `INSTALL_WIDGET` 权限、`<queries>`、`miuiWidgetVersion` 与两个 receiver。
- 系统里 `com.sennagi.vibemus` 的 `MIUIOP(10017)` 为 `ignore`，符合「首次点添加 → 引导去系统设置允许创建桌面快捷方式 → 返回自动重试」的预期路径。

### 本轮改动（设置页自定义界面）

- 曾短暂把小米 4×2 改回旧专属版式（`1de8b6d`），用户反馈「样式变丑，只需要加编辑背景」，已恢复为 aa28b71 的「小米 4×2 复用安卓 4×2 版式」并删除专属版式资源；设置页恢复 / 新增自定义界面（安卓页四行、小米页两行），`assembleRelease` 通过。
- `assembleRelease` 通过并已覆盖安装到真机：桌面小米 4×2 已恢复为「继续播放 + 大标题 + 三键」样式（与改之前一致）；设置页两个小组件页的预览与下拉待手动点开确认。

### 2×2 布局改版（本轮）

- 2×2 布局按参考图改为：左上 48dp 圆角小封面 + 右上打开应用图标、18sp 粗体歌名 + 13sp 艺术家、底部三等分上一首 / 播放暂停 / 下一首；背景仍沿用封面铺满 + 底部渐变 + 封面主色着色。
- 修复：RemoteViews 不允许 `android.widget.Space`（宿主报 `Class not allowed to be inflated` → 桌面显示「载入窗口小部件时出现问题」），已改用空白 `FrameLayout` 占位；`assembleRelease` 通过并已装机，日志无 InflateException，桌面 2×2 小组件已正常渲染（小封面、右上图标、歌名/艺术家、三键）。

### 2×2 背景改为与 4×2 同源（本轮）

- 2×2 移除旧的「封面铺满 + 底部渐变遮罩 + 封面主色上色」背景（删除 `XiaomiWidgetArtwork.kt`、`widget_xiaomi_artwork_fade.xml` 与无引用色值），布局新增 `widget_background`，渲染改调 `composeWidgetBackground(KEY_PLAYER)` + `resolveDark` + `widgetPalette` + `applyWidgetBackgroundOutline(compact = true)`。
- `./gradlew assembleRelease` 编译通过（版本号未改，仍为 `versionCode 10000 / versionName 1.0.0`）。
- 真机（M610BB 无线调试）本轮验证时未在线（`adb connect` 超时），尚未装机截图确认；待设备在线后覆盖安装，切换设置页深浅模式 / 背景模式确认 2×2 背景与 4×2 同步变化。

### 2×2 按钮被裁切修复（本轮）

- 原因：2×2 在桌面实际渲染高度约 145–152dp，而旧布局固定内容高度（上下 14dp 内边距 + 48dp 封面 + 18sp 标题 + 13sp 艺术家 + 36dp 按钮行 + 间距）约 157dp，弹性留白被压成 0 后仍溢出，底部按钮贴到卡片下缘被圆角裁切。
- 修复：压缩垂直尺寸 —— 内边距 14→12dp、小封面 48→42dp（圆角 10→9dp）、打开应用图标 28→26dp、标题 18→16dp、艺术家 13→11dp（上边距 3→2dp）、按钮行高 36→30dp（上边距 6→4dp）；固定内容降到约 134dp，弹性留白可正常撑开，底部留出 12dp 内边距。运行时 `setTextViewTextSize` 同步改为 16/11 DIP。
- `assembleRelease` 通过并已覆盖安装到真机（versionCode 10000 / versionName 1.0.0）；安装后 `dumpsys appwidget` 显示两个 2×2 实例位图内存已更新（2394724），无 `XiaomiWidget` 异常日志。手机当前处于折叠状态（内屏未点亮），2×2 位于内屏桌面，未能截屏确认视觉；请在内屏查看。

### 2×2 按钮左右对齐 + 小组件流光背景对齐播放界面（本轮）

- **2×2 按钮对齐文字**：`widget_xiaomi_player_compact.xml` 按钮行改为与 4×2 同构 —— `widget_previous` 30dp 贴左、`FrameLayout(weight=1)` 内居中 `widget_play_pause` 30dp、`widget_next` 30dp 贴右，三键改 `fitCenter`（与 4×2 同口径）。图标矢量 24dp 视口内左右各有约 25% 透明留白（30dp 下可见笔画距按钮外缘约 7.7dp），按钮行左右各 `-8dp` 外扩，使上一首 / 下一首的可见边缘与歌名文字列左右边缘对齐，播放键仍居中。
- **小组件背景与播放界面不一致的根因（不是档位做反）**：
  1. `WidgetPreview` 在 `composeWidgetBackground` 已烘好的位图之上又叠了一层 `0x1FFFFFFF / 0x40000000` 薄膜，设置页预览被二次提亮/压暗（浅色发白、彩色流光发粉）；
  2. `TONE_FLOW` 原实现用「模糊封面」当底 + 4 个线性径向渐变近似色团，而播放页 `FlowingBackground` 是「4 档取色纵向渐变底（深色往白混 12%）+ AGSL 高斯色团 + 覆盖度 alpha + 噪声场调制」；
  3. `COLOR_FLOW` 原实现缺少播放页 `DynamicFlowBackground` 末尾的顶/底 scrim，并同样被末尾统一薄膜洗淡。
- **修复**：
  - `composeWidgetBackground`：模糊封面保留薄膜；`TONE_FLOW` 改为 `drawToneFlowBase`（`LinearGradient` 纵向取色渐变，与播放页 `Brush.verticalGradient(baseColors)` 同口径）+ `generateToneFlowStaticFrame`；`COLOR_FLOW` 在动态流光帧后叠 `drawDynamicFlowScrim`（深色黑 / 浅色白，0.18 → 0 → 0.30，与播放页 scrim 同口径）；移除三档统一末尾薄膜。`widgetBackgroundTones` 无封面兜底改用播放页 `FallbackFlowColors / FallbackFlowColorsDark` 同色。
  - `BgEffectPainter.generateToneFlowStaticFrame` 改为按 `AM_BG_FRAG` 公式在 CPU 逐像素复刻（Perlin 域扭曲 + 4 个 `exp(-d²/r²)` 高斯色团 + 覆盖度 alpha + 噪声场饱和/亮度调制；最长边 384px 计算再双线性放大），并支持 `isTablet` 传入 `BgEffectConfig.fromPalette`。
  - `WidgetPreview` 删除重复薄膜层（预览与桌面端现在显示同一份烘焙位图）。
  - 小米设置页 2×2 添加行过时文案改为「左上小封面 + 歌名 / 艺术家 + 播放控制，背景与 4×2 同源」。
- **验证**：`./gradlew assembleRelease` 通过（版本号未改，`versionCode 10000 / versionName 1.0.0`）；真机 M610BB 覆盖安装后截屏对比：浅色 / 深色的取色流光（黄绿/橄榄色调 + 柔和色团）与彩色流光（封面主色暖调渐变 + 顶底 scrim）预览均与播放界面同档观感一致；负一屏 2×2 小组件截屏确认上一首左缘 / 下一首右缘与歌名文字列对齐、播放键居中且无裁切。

### 尚未真机验证

- 2×2 小米小组件的实际点击添加与桌面视觉（当时设备停在锁屏界面未点）；解锁后可按下面路径自测：
  1. 设置 → 小组件 → 小米小组件 → 播放控件（2×2）或（4×2）；
  2. 首次会跳系统权限页，允许「创建桌面快捷方式」后返回；
  3. 回到桌面查看小组件样式、封面主色、播放/暂停/切歌与点击打开 App。

### 排查命令

```bash
ADB="$HOME/Library/Android/sdk/platform-tools/adb"

# 小米小组件 provider 是否注册
"$ADB" shell dumpsys appwidget | grep -iE "vibemus|Xiaomi.*Widget"

# 小米快捷方式 AppOp 10017 当前状态（ignore = 需要用户授权）
"$ADB" shell cmd appops get com.sennagi.vibemus 10017

# 小米桌面是否有安装广播接收器
"$ADB" shell dumpsys package com.miui.home | grep -A3 InstallWidgetReceiver

# 渲染异常日志（标签 XiaomiWidget）
"$ADB" logcat -s XiaomiWidget
```

## 2×2 比例对齐小米控制中心音乐卡 + 妙播设备识别（2026-12-21）

### 2×2 比例对齐（量化自小米控制中心音乐卡，148dp 卡宽）

- 封面 42dp→40dp（圆角 9→10dp，≈封面边长 25%）；内边距 12→13dp；标题 16→15sp 粗体、艺术家 11→12sp（70% 透明度）；按钮 30→28dp、播放键 34dp 居中。
- 控制按钮**不对齐文字列**（小米实测：文字距卡左≈14dp，上一首可见笔画距卡左≈19.7dp、下一首距卡右≈21.7dp，比文字列更靠内约 7dp）：去掉按钮行 `-7dp` 负边距，按钮视图直接贴 13dp 内边距，矢量透明留白让可见笔画落在距卡边≈20dp。真机实测：标题左缘距卡左 13dp、上一首可见左缘距卡左 19.7dp、下一首可见右缘距卡右 20.7dp，播放键居中。
- 右上角「妙播」按钮默认 `background=@null`（没设备不套圈），有设备时由 Provider 套圆片底并换设备图标。

### 妙播按钮设备识别（`widget/WidgetAudioDevice.kt`）

- 识别数据源：
  1. `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` 取全部音频输出并过滤内置听筒/本机扬声器/电话/FM/远程混音等 → 剩空即「无设备」；
  2. API 33+ 优先用 `getAudioDevicesForAttributes(USAGE_MEDIA + CONTENT_TYPE_MUSIC)` 取系统实际路由的媒体输出，否则按外接类型优先级（有线耳麦 > 有线耳机 > USB > 蓝牙 A2DP > BLE > SCO > HDMI > 线路输出…）挑一个；
  3. 蓝牙类输出用 `BluetoothClass`（`getRemoteDevice(address).bluetoothClass` 的 deviceClass / majorDeviceClass，需 BLUETOOTH_CONNECT，失败 runCatching 兜底）细分；
  4. 类别仍泛或读不到 BluetoothClass 时用 `AudioDeviceInfo.productName` 关键词兜底（buds/airpods/tws→真无线耳机、watch→手表、band→手环、glass→眼镜、car/车机→车载、soundbar→回音壁、tv→电视、speaker/音箱→音箱、headphone/耳机→耳机、mac/book/pc→电脑、game/switch/ps/xbox→游戏机）。
- 类别 → miuix symbol 图标（`MiuixIcons.Symbol.*`）：`BluetoothHeadphones` 耳机、`Earphones` 真无线/有线耳机、`EarphonesWithMicrophone` 有线耳麦、`Speaker` 音箱、`TvSoundbar` 回音壁、`Tv` 电视、`Car` 车载、`Computer` 电脑、`PhoneIcon` 手机、`XiaomiWatchRound` 手表、`XiaomiSmartBand` 手环、`Glasses` 眼镜、`GameConsole` 游戏机、`HearingAid` 助听器、`Usb` USB 音频、`BluetoothMediaDevice` 泛蓝牙、`Audio` 其他外接音频。
- 图标渲染：`VariableSymbolPainter` + `CanvasDrawScope.draw` 把 symbol 光栅化为白色 Bitmap（16dp×density，LruCache 缓存），RemoteViews `setImageViewBitmap` 显示，颜色仍由 `setColorFilter(palette.iconTint)` 上色。
- 设备变化刷新：`MGAideApplication.onCreate` 注册 `AudioDeviceCallback`，插拔/连接断开时 `appScope` 调 `MusicWidgetCore.refreshAll` 重绘小组件。
- 真机验证：手机当前连接蓝牙「Mijia Glasses Lite」（A2DP；BluetoothClass 0x240404 = AUDIO_VIDEO_WEARABLE_HEADSET，名称含 glass → Glasses），2×2 右上角显示圆底 + miuix 眼镜图标。

### 2×2 统一内边距（2026-12-28）

- 新增 `@dimen/widget_xiaomi_compact_inset = 13dp`，内容 `LinearLayout` 的 `padding` 与右上 `widget_open_app` 的 `layout_marginTop / layout_marginEnd` 共用同一个 dimen，保证四角内缩一致：
  - 左侧封面：距卡上 = 距卡左 = 13dp（统一内边距，原本已一致）；
  - 右上圆钮：距卡上 = 距卡右 = 13dp（原为 7dp/7dp，与封面 13dp 内缩不统一），圆钮顶边与封面顶边同线、圆钮右边与文字列右缘同线。
- 真机实测（1120px / density 3）：
  - 桌面实例（442×442，无缩放）：封面距左 37px、距上 38px；圆钮距右 38px、距上 38px，圆钮顶边 y 与封面顶边 y 均为 990；
  - 负一屏实例（452×452，宿主缩放 0.95）：封面距左/距上 37px；圆钮距右/距上 37px，圆钮顶边与封面顶边同为 y=1251。

### 4×2 右上角妙播/设备标识 + 下一首边距修正（2026-12-28）

- 4×2（`XiaomiWidePlaybackWidgetProvider` → `MusicWidgetCore.renderForId` → `widget_music_player.xml`）新增根级浮层 `widget_open_app` ImageButton（28dp，`layout_gravity="top|end"`，`layout_marginTop/End=10dp`，`padding=6dp`，`background=@null`，`src=@drawable/mg_ic_widget_cast`，tint white），点击同样打开 App。
  - 与 2×2 共用同一套逻辑：`WidgetAudioDevice.kt` 新增 `RemoteViews.bindOpenAppButton(context, palette, audioDevice)`（2×2 与 4×2 都调用它）：有外接音频设备时套圆片底（`widget_xiaomi_compact_circle_button[_dark]`）+ `WidgetAudioDeviceIcons.bitmap()` 的 miuix 设备图标（alpha 230）；无设备时不套圈、显示 cast 图标（alpha 255）。
  - 边距：卡片内容内边距 10dp（`contentMarginDp()=10`），封面距卡左/上 10dp；圆钮距卡右/上 10dp，与封面距左/上一致。
  - 真机实测（1120px / density 3，蓝牙「Mijia Glasses Lite」已连接）：卡 (76,161)-(1044,603)；封面 (107,192)-(487,572) → 距左 31px、距上 31px（≈10.3dp）；圆钮 (930,191)-(1014,275) → 距右 30px、距上 30px（=10dp）；圆钮内眼镜图标 bbox (950,221)-(993,244) 中心 (971.5,232.5) 与圆钮中心 (972,233) 重合。
  - 设置页 4×2 实拍预览（`WidgetPreview.kt` 的 `PlayerPreviewBody`）同步新增 `PreviewOpenAppButton`：`remember { WidgetAudioDeviceDetector.current(context) }`，有设备 `CircleShape` 圆底（深色 0x1FFFFFFF / 浅色 0x141A1A1A）+ `WidgetAudioDeviceIcons.bitmap` 着色图标，无设备仅 cast 图标，`padding(top=10.dp, end=10.dp)`。真机进入 设置 → 小米小组件 截屏确认预览右上角圆底 + 眼镜图标正常。
- 下一首右侧边距偏大：根因是 `widget_music_player.xml` 中 `widget_next` 带 `android:layout_marginEnd="2dp"`，而 `widget_prev` 无对应 margin，导致下一首比上一首靠内约 2dp（6px）；删除该 marginEnd 后修复。
  - 真机实测：`widget_text_column` (487,192)-(1013,572)，按钮行 `widget_prev` (535,467)-(625,557)、`widget_next` (875,467)-(965,557) → prev 左缘 535 与 next 右缘 965 分别贴文字列左右缘（535/965）；可见笔画上一首距内容左缘 22px、下一首距内容右缘 23px（±1px 为矢量抗锯齿差异），视觉对称。

### 设置页「桌面小组件 / 小米小组件」引导页（2026-12-28，照搬 Nexio 课程表）

参考 `/tmp/NexioSchedule`（commit `e62d931`，不提交）：`WidgetIntroRoute` + `WidgetIntroScreen.kt` + `PagerPageIndicator.kt` + `WidgetCustomizeOverlay.kt`。

- 两页共用新骨架 `WidgetIntroPage`（`SettingsWidgetsScreen.kt`），自上而下：
  1. **预览横滑**：`HorizontalPager`，`WidgetPreviewMaxWidth = 340dp`、`WidgetPreviewRatio4x2 = 2.15f`、`WidgetPreviewVerticalPadding = 12dp`、`WidgetPreviewBlurBleed = 8dp`、`WidgetPreviewBlurStartProgress = 0.12f`、`WidgetPreviewFlipBlurRadius = 8dp`；页偏移 `offset = (currentPage + currentPageOffsetFraction) - page`，`graphicsLayer { cameraDistance = 48f * density; rotationY = -offset * 56f; scale = 1 - 0.2 * |offset| }`，Android 12+ 叠 `Modifier.blur(blurProgress * 8dp)`；槽位 `padding(horizontal = horizontalPadding - bleed, vertical = verticalPadding - bleed)`。
     - 安卓原生页（`SettingsWidgetsScreen`）：手机 1 页 4×2（`WIDE_4X2`），大屏（`smallestScreenWidthDp >= 600`）1 页 Pad 2×1（`PAD_2X1`，尺寸 = 槽宽 0.58 倍 × 一半高）。
     - 小米页（`SettingsXiaomiWidgetsScreen`）：2 页横滑 `XIAOMI_2X2`（正方形边长 = 4×2 槽位高，`XiaomiCompactWidgetPreview`）→ `XIAOMI_4X2`（`WidgetPreview` 4×2 版式）。
  2. **指示器** `WidgetPagerIndicator`：仅 `pageCount > 1` 显示；点 6dp、间距 6dp、选中拉长 12dp，`weight = (1 - |position - index|)` 插值颜色与宽度，点击带 `VirtualKey` 触感。
  3. **「自定义」胶囊**：36dp 高、`CircleShape`、`surfaceContainerHigh`、`GridView` 16dp + 14sp Medium；点击记录当前页小部件 `boundsInRoot()` 并弹全屏 `WidgetCustomizeOverlay`。
  4. **特性列表**：`FeatureItem` 同款 —— 8dp 圆点（`primary`，顶部 7dp 对齐首行）+ 12dp 间距 + 标题 16sp Medium + 说明 14sp `onSurfaceVariantActions`，行距 20dp，左右 `horizontalPadding + 18dp`；文案为自拟四语言，讲清几乘几 / 功能 / 特性。
  5. **底部白卡**：仅安卓原生页有「小组件适应布局」`MgGlassDropdownPreference`（标准 / 4×6 / 4×7 / 4×6无字 / 4×7无字，即 `WidgetStyleStore.verticalPaddingDp` 五档）；小米页不显示。
  6. 列表底 `Spacer(120dp)` + 页面底部固定实色「添加到桌面」按钮：`Button(colors = buttonColorsPrimary(), cornerRadius = 25.dp, indication = null)`，高 50dp，`padding(start/end = horizontalPadding + 16dp, bottom = 20dp)` + `navigationBarsPadding()`，**不套 pressable/SinkFeedback**（无柔性反馈）；小米页按当前页 `pagerState.currentPage == XIAOMI_PAGE_COMPACT` 决定添加 2×2 还是 4×2，安卓页按大屏/手机决定。
- **全屏自定义浮层** `WidgetCustomizeOverlay.kt`（照搬 Nexio `WidgetCustomizeOverlay.kt`，非连底弹窗）：
  - 常量同 Nexio：压屏 `0xFF1A1A1A`、工具钮 `0xFF363636`、取消胶囊 `0xFF5C5C5C`、工具钮 56dp / 外圈 7dp / 距底 80dp、`MOVE_IN 460` / `DIM_IN 320` / `TOOL_IN 260` / `MOVE_OUT 360` / `DIM_OUT 260`、`CubicBezierEasing(0.2f, 0f, 0f, 1f)`。
  - 入场：小部件从页面原位（`boundsInRoot` 平移到浮层坐标）只位移不缩放到屏幕正中（`targetLeft/Top = (screen - source) / 2`），压屏与工具钮并行淡入（工具钮 `translationY` 40dp → 0）；页面内同位置预览先隐藏，退场落回后再显示，首尾逐像素衔接。
  - 顶栏：`statusBarsPadding().padding(16dp, 8dp)` 左右两颗 84×40dp 实色胶囊（取消 / 应用，白字 16sp Medium），点击带 `VirtualKey` 触感。
  - 底部：一颗 56dp 圆形工具钮（`GridView` 24dp），点击打开 `MgaideBlurBottomSheet`（标题「自定义」，左上 `SheetGlassIconButton(Close)`）；面板高度变化时小部件上移 `sheetHeight / 2`（`sheetShift`，320ms），落在面板之上那半屏的正中。VibeMus 无壁纸自定义，故只保留这一颗工具钮。
  - 面板内容（草稿 `draftStyle`，实时驱动浮层预览）：安卓原生页 = 深浅模式 / 字号 / 背景模式；小米页 = 深浅模式 / 背景模式（`WidgetSettingDropdownRow` → `MgGlassDropdownPreference`）。面板内容包在 `Card(cornerRadius = 20dp)` 内。
  - `应用`：`onApply(draftStyle)` 落盘（`saveLayoutMode` / `saveAppearanceToAll` + `MusicWidgetCore.refreshAll`）后统一退场；`取消` / 返回键 / 点压屏：丢弃草稿，退场后 `onDismiss`。
- 真机实测（M610BB，1120×2436）：安卓原生 4×2 页预览、自定义胶囊、5 条特性、底部蓝色实色按钮显示正常；点「自定义」→ 小部件居中（中心 y ≈ 1227px ≈ 屏中 1218px）、深灰压屏、取消/应用胶囊与底部工具钮（y ≈ 2032px）；点工具钮 → 面板升起、小部件上移；面板内下拉可选（跟随 / 跟随播放界面 / 深色 / 浅色），选「浅色」浮层预览即时变浅色；点「取消」→ 面板先收、再点「取消」→ 小部件落回原位、草稿丢弃、页面预览恢复深色。小米页 2×2/4×2 横滑、指示器、自定义浮层同样正常。
- 未照搬：Nexio 点「添加到桌面」后的引导对话框（`OverlayDialog` + 文案 + 「完成」），VibeMus 沿用原有直接触发添加流程（含小米权限跳转/返回重试）。

### 小米 2×1 标题版 / 封面版小组件（2026-12-28，提交 `fc26ff7`）

- 新增两个小米专属 2×1 provider（`XiaomiWidgetVariant.BAR_TITLE` / `BAR_COVER`，`minWidth 110dp / minHeight 55dp`、`targetCellWidth=2 / targetCellHeight=1`、`resizeMode=none`）：
  - `XiaomiBarTitlePlaybackWidgetProvider` → `widget_xiaomi_player_bar_title.xml`：左侧歌名 15sp 粗体 + 艺术家 12sp（随「字号」缩放），右侧 36dp 圆形半透明播放 / 暂停钮（`bindBarCircleButton`，深浅圆片底）；点文字 / 背景打开应用。
  - `XiaomiBarCoverPlaybackWidgetProvider` → `widget_xiaomi_player_bar_cover.xml`：左侧 40dp 圆角 10dp 专辑封面（`compactCoverThumb`），随后 34dp 播放 / 暂停与最右侧 34dp 下一首；**不套圆底**，图标与尺寸同 2×2 播放控制行（白色矢量 + `setColorFilter(palette.iconTint)`）；点封面 / 背景打开应用。
  - 背景仍走 `applyXiaomiBackground`（`composeWidgetBackground` 位图 + 紧凑档 18dp outline），色板 `resolveDark` / `widgetPalette` 同 2×2。
- 版式踩坑（真机实测）：小米桌面 2×1 卡片约 145×57dp。封面版最初两钮 36dp 圆片 + 12dp 间距共 152dp → 下一首被裁切；去掉圆片后总宽 138dp 可放下；「下一首」调到 34dp 并与播放键等大后内容 145dp（14+40+9+34+34+14），`marginStart` 取 9dp 抵消图标矢量内部留白（下一首左内边距更大），使播放键在封面与下一首之间视觉居中（实测两侧可见留白约 17.7 / 18.3dp）；按钮透明内边距可吸收 1~2dp 尺寸偏差。
- 预览：`WidgetPreview.kt` 新增 `XiaomiBarTitleWidgetPreview` / `XiaomiBarCoverWidgetPreview`（封面版同样用无圆底 `PreviewIcon` 34dp ×2）；`widgetPreviewSize` 对两个 2×1 种类改为 `previewWidth * 0.43f` × `previewWidth * 0.43f / 2.54f`（约 146×57.5dp，对齐桌面实测比例，保证预览版式与桌面一致）。
- 设置页小米页扩为 4 页：`2×2 → 4×2 → 2×1 标题版 → 2×1 封面版`，每页只显示当前样式一条介绍；`addWidget(variant: XiaomiWidgetVariant)` 与 `requestXiaomiWidget(context, variant)` 按当前页添加对应 provider（`pendingVariantName` 跨权限页保存）；设置主页摘要补「2×1」。
- 真机验证（M610BB）：桌面两个 2×1 实例刷新后，标题版（文字 + 圆钮）与封面版（封面 + 34dp 播放暂停 + 34dp 下一首，无裁切、播放键视觉居中）显示正常；设置页 4 页预览与文案、指示器正常。
- 边距对称化（同日后续）：用户反馈封面版左边距（14dp）比上下边距（8dp，卡片 57dp 高下实测留白约 8.6dp）大、不协调。新增 `widget_xiaomi_bar_cover_padding_h = 8dp` 专供封面版左右内边距（标题版仍用 14dp 的 `widget_xiaomi_bar_padding_h`）；封面→播放键 `marginStart` 9dp → 15dp，播放键在屏幕上的位置与上一轮完全一致（`8 + 40 + 15 = 14 + 40 + 9 = 63dp`），封面左移 6dp、下一首右移 6dp（仍贴右 8dp），内容宽 8+40+15+34+34+8 = 139dp，剩余约 6dp 由 `weight` 占位吸收；`XiaomiBarCoverWidgetPreview` 同步为 `padding(horizontal = 8.dp, vertical = 8.dp)` + `Spacer(15.dp)`。`assembleRelease` BUILD SUCCESSFUL；提交时 M610BB 无线调试离线（ARP incomplete、mDNS 无服务），未再做装机截屏验证。
- 边距再微调 8dp → 9dp：用户反馈 8dp 版「左边距又比上下边距小了」（普通态左 24px vs 上下 26px；编辑态 MIUI 白色外框约 +2.5px，左 ≈26px vs 上下 ≈28.5px，确实略窄）。`widget_xiaomi_bar_cover_padding_h` 改 9dp（27px），播放键 `marginStart` 15dp → 14dp 保持 `9+40+14 = 63dp` 屏幕位置不变，内容宽 9+40+14+34+34+9 = 140dp；普通态 27 vs 26px、编辑态 ≈29 vs 28.5px 均基本等距。`XiaomiBarCoverWidgetPreview` 同步 `padding(horizontal = 9.dp, vertical = 8.dp)` + `Spacer(14.dp)`。`assembleRelease` BUILD SUCCESSFUL，已装机（lastUpdateTime 23:12:21）。
- 改为代码约束（同 2×2 思路）：用户指出 2×2 左上封面距左=距上是靠「四边同一个 `widget_xiaomi_compact_inset` 内边距」保证的，2×1 封面版不该手调左右 / 上下。删除 `widget_xiaomi_bar_cover_padding_h`，改为 `widget_xiaomi_bar_cover_inset = 8.7dp` 作为内容行 `android:padding` 四边统一值：卡片高 57.3dp、封面 40dp → 上下留白 =(57.3-40)/2≈8.65dp，取 8.7dp（density 3 下 26px），8.7+40+8.7=57.4dp 恰等于卡高，封面距左=距上=距下=8.7dp；播放键间距 `widget_xiaomi_bar_cover_action_gap = 14.3dp`（8.7+40+14.3=63dp，屏幕位置不变），内容宽 139.7dp，余量由 weight 吸收。`XiaomiBarCoverWidgetPreview` 同步 `padding(8.7.dp)` + `Spacer(14.3.dp)`。`assembleRelease` BUILD SUCCESSFUL，已装机（00:17:00）。
- 封面版上下切割修复（同日，提交见下）：用户指出 2×1 封面里的专辑图「上下切割」——部分歌曲封面是「16:9 清晰插画 + 上下模糊填充」拼成的 1:1 图，直接铺进小方形封面会在清晰画面上下出现两条水平切割线。新增顶层 `internal fun trimBlurredBars(source: Bitmap)`（带单引用缓存）：把图缩放到 48 宽、按行算水平灰度梯度能量，仅当上下四个之一的边缘带能量均 < 中间带的 0.55 倍、且中间带能量 > 6 时，定位清晰区上下界并裁出中间全宽区域；正常 1:1 封面不触发（实测边缘/中间能量比 0.90 / 1.83），用户反馈图实测 0.46 / 0.54、裁出 [23%, 74%] 的清晰区。2×1 封面版始终走 `roundedArtwork`（复用已有 centerCrop + 圆角逻辑）把裁后清晰图烘成 1:1 圆角方图，不再在 API 31+ 直出原图；同时去掉 `setViewLayoutWidth/Height` 对 `widget_cover` 的动态尺寸修改（固定 XML 40dp 正方形，避免桌面端缩放异常），仅保留 `setViewPadding` 四边统一内边距 `inset = (H - 40dp)/2` 与播放键联动 margin。`XiaomiBarCoverWidgetPreview` 复用同一 `trimBlurredBars` 并同步固定 40dp 封面。`assembleRelease` BUILD SUCCESSFUL。
- 修正方向：不是图片被裁切，是封面**容器**被裁切（同日）：撤销上一轮 `trimBlurredBars` 与强制 `roundedArtwork`，图片显示方式完全恢复 2×2 / 4×2 同款（API 31+ 原图 + `centerCrop` + 圆角 outline，低版本 `compactCoverThumb` 烘圆角）。根因是内容行四边动态 `setViewPadding(inset)` 在桌面高度与 `OPTION_APPWIDGET_SIZES` 存在偏差时把上下 padding 挤得过大，40dp 封面容器可用高度不足而被裁。改为 `setViewPadding(content, insetPx, 0, insetPx, 0)`——上下 padding 恒为 0、由 `gravity="center_vertical"` 按卡片实际高度自动均分上下留白，左右 padding = `(H - cover)/2`，封面容器边长 `cover = min(40dp, H - 12dp)` 由 `setViewLayoutWidth/Height` 设为正方形，播放键间距随 `cover / inset` 联动保持距卡左 63dp。`XiaomiBarCoverWidgetPreview` 同步 `padding(horizontal = inset)` + 居中对齐。`assembleRelease` BUILD SUCCESSFUL。

### 小米小组件页改版为瀑布流卡片（2026-12-29）

- 页面结构：`SettingsXiaomiWidgetsScreen` 由 HorizontalPager 单页轮播改为 `LazyVerticalStaggeredGrid(StaggeredGridCells.Adaptive(260.dp), userScrollEnabled = false)` 瀑布流（放在 `SettingsSecondaryPage` 的 `item` 内，统一由外层滚动；手机 373dp 下自适应 1 列保证左标题+右双按钮有足够宽度，折叠屏/平板 ≥ 600dp 下自动 2 列错落），移除了底部固定「添加到桌面」按钮、指示器、首次自动切页提示与特性列表。
- 卡片：`Card(cornerRadius = 20.dp, insideMargin = 12.dp)` 白色大卡片，上为按 `widgetPreviewSize` 等比缩放的小组件预览（高度随各组件自身比例变化），下左为标题 14sp Medium + 尺寸副标题 12sp（「2 列 × 2 行」/「4 列 × 2 行」/「2 列 × 1 行」，四语言），下右为 36dp「自定义」胶囊（`surfaceContainerHigh` + `Icons.Rounded.GridView`）与 36dp 主色圆形加号钮（复用 `MgaideIcons.Add` = `MiuixIcons.Symbol.Add`，替代原底部「添加到桌面」）。
- 编辑态动画：`widgetBounds` 按卡片索引记录每张预览的 `boundsInRoot()`；点「自定义」把对应预览原位矩形交给既有 `WidgetCustomizeOverlay`，沿用「从原位飞入屏幕中央 + 压屏 + 底部工具钮 + 预测性返回」整套动画，浮层内按 `cards[page].kind` 渲染同一份 `WidgetPreviewForKind`；卡片预览在浮层未落定前 `alpha = 0`，落定后放行，无双份/跳变。安卓原生页 `SettingsWidgetsScreen` 与 `WidgetIntroPage` 保持原样。
- `assembleRelease` BUILD SUCCESSFUL；未改 versionCode / versionName。
- 闪退修复（同日）：`LazyVerticalStaggeredGrid` 放在 `SettingsSecondaryPage`（LazyColumn）的 `item` 里触发 `java.lang.IllegalStateException: Vertically scrollable component was measured with an infinity maximum height constraints`。改为普通 `Row + 每列 Column` 手动分列瀑布流：`BoxWithConstraints` 按可用宽度 `>= 532dp` 决定 2 列 / 1 列（等价原 `Adaptive(260.dp)` + 12dp 间距），卡片按 `index % columnCount` 交替分配到各列，各列高度随预览比例自然错落，滚动仍统一由外层承担；编辑态原位矩形与「自定义」飞入动画逻辑不变。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机（01:13:53），未触碰设备屏幕。
- 2×1 标题版预览裁切修复（同日）：瀑布流页实拍图显示 2×1 标题版预览胶囊中第二行艺术家文字底部被裁。原因是预览按桌面 145×57dp 等比缩放到约 53.7dp 高，而 `XiaomiBarTitleWidgetPreview` 另加上下各 8dp padding，加上 Compose Text 默认行高比桌面 `includeFontPadding=false` 更占空间，字号调大时两行文字总高超出可用高度。`Row` 去掉上下 padding（仅保留左右 14dp，由 `CenterVertically` 均分上下留白），标题/艺术家显式设 `lineHeight = 18f/15f × textScale` 与桌面紧凑行高对齐；`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机（01:27:57）。
- 卡片边距与自定义胶囊调整（同日）：用户指出预览图上边距未等于左右边距与底部内容下边距、自定义胶囊太小套不住图标+文字。去掉预览区额外的 `WidgetPreviewVerticalPadding * 2`（12dp×2）上下呼吸，改为预览区高度恰为 `previewSize.height`，并在预览与下方文字行之间加 `Spacer(12.dp)`，这样卡片上/左/右/下及预览与文字间距统一为 12dp；「自定义」胶囊由 36dp 高改为 40dp + 水平 padding 13dp、图标 16dp、文字 13sp、图标与文字间距 5dp，圆形加号钮同步 40dp 等高。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机（01:34:21）。
- 卡片内边距加大（同日）：用户反馈预览填充太满太挤，要求小部件向内缩。`XiaomiWidgetStaggerCard` 的 `Card(insideMargin)` 由 12dp → 20dp，预览与下方文字行的 `Spacer` 同步 12dp → 20dp，保持上 / 左 / 右 / 下及行间统一 20dp；预览宽度随内容区减少 16dp 等比缩小，编辑态原位矩形仍由 `boundsInRoot()` 自动跟随。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机（02:14:58）。

### 平板适配：对齐 Melox 的系统圆角与尺寸/字号自适应（2026-12-29）

对照 Melox 2.2.0（`com.melox.player`，仅 pull APK 静态分析布局与 dex，未触碰设备屏幕）确认其自适应机制：
- 圆角：`dimen/playback_widget_corner_radius = 16dp`，且 `(v31) @android:dimen/system_app_widget_background_radius`，2×2 / 4×2 共用同一个 `drawable/playback_widget_background`；
- 布局：`playback_widget.xml`（4×2）与 `playback_widget_compact.xml`（2×2）全用 `0dp + weight` / `match_parent` 驱动（2×2 封面区 weight 2、下半文字+按钮区 weight 1，按钮高度 `match_parent`），无固定 dp 堆叠溢出；
- 字体：XML 用 `sp`（16sp/12sp、12sp/11sp）+ `includeFontPadding=false`，Provider 不调用 `setTextViewTextSize`，因此字号随系统字体大小自适应。

我们的对应修复：
1. 4×2 / 2×2 圆角：`widget_background_clip_xiaomi.xml` 与 `widget_background_clip_xiaomi_compact.xml` 由固定 24dp / 18dp 改 `@dimen/widget_xiaomi_corner_radius`（已有 `values-v31` 指向 `@android:dimen/system_app_widget_background_radius`，低版本 16dp）；`widgetCornerDp` 预览同步读系统 `system_app_widget_background_radius`。
2. 2×2 底部按钮裁切：布局加 `@+id/widget_compact_content` / `widget_compact_controls` / `widget_compact_play_slot`，`compactViews` 按 `scale = (min(W,H)/146dp).coerceIn(0.6f, 1.25f)` 等比缩放 13dp 内边距、40dp 封面、34dp/28dp 按钮、28dp 右上钮与间距（API 31+ 用 `setViewPadding/Width/Height/Margin`），平板上 107dp 卡片缩到 ~0.73 倍，按钮行完整显示；手机 146dp 卡片 scale=1 观感不变。
3. 字号自适应：`MusicPlayerWidgetProvider`（4×2）、`compactViews`（2×2）、`barTitleViews`（2×1）的 `setTextViewTextSize` 由 `COMPLEX_UNIT_DIP` 改 `COMPLEX_UNIT_SP`，系统字体缩放生效，仍乘设置页自定义倍率；2×2 另乘 `scale`。
4. `assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机（02:46:09），未触碰设备屏幕。

### 2×2 尺寸复原：仅保留按钮防裁切兜底（2026-12-29）

用户反馈 4×2 已完美，但 2×2 加入 `scale` 等比缩放 + SP 字号后「完全大小错误」——原本只是平板上底部按钮被吃。因此撤销 2×2 的整套缩放：
- 字号恢复 `COMPLEX_UNIT_DIP`（15f / 12f × `textScale`），不吃系统字体缩放，与改动前设计基准一致；
- 删除按 `min(W,H)/146dp` 缩放内边距 / 封面 / 按钮 / 右上钮 / 间距的全部 `setViewLayout*` 调用；
- 仅在 API 31+ 且桌面给的 `height` 小于内容自然所需高度时，按序压缩上下 padding（13→最低 4dp）、艺术家与按钮行 marginTop（2/3→0）、封面（40→最低 32dp）、按钮行（34→最低 28dp），保证底部三键完整显示；正常尺寸（含手机 146dp）不调用任何尺寸覆盖 API，XML 原比例 100% 还原。
- 4×2 圆角与 SP 字号等「已完美」的改动保持不变。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机，未触碰设备屏幕。

### 2×2 字号对齐 Melox（2026-12-29）
用户实拍反馈「最大问题还是字体太大了」。Melox 2×2（`playback_widget_compact.xml`）标题 12sp / 艺术家 11sp，而我们此前是 15 / 12（偏大 25% / 9%）。将 2×2 三处口径同步下调：`widget_xiaomi_player_compact.xml`（15sp→12sp、12sp→11sp）、`compactViews`（DIP 15f/12f→12f/11f × `textScale`，仍不吃系统字体缩放）、`XiaomiCompactPreviewBody`（15f/12f→12f/11f × `textScale`）；防裁切兜底的自然高度估算同步收紧。2×1 标题版与 4×2 字号不变。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机。

> 注意：这一版全局下调字号影响了手机（详见下节），已由「仅平板小网格收缩」方案取代。

### 2×2 平板适配与手机隔离（2026-12-29）
用户反馈「适配平板不要影响手机的，现在手机上的标题也越来越小了」。改回按桌面实际卡片高度条件分支，不全局改基准：
- 手机基准（XML 与预览）：`widget_xiaomi_player_compact.xml` 恢复 15sp / 12sp，`XiaomiCompactPreviewBody` 恢复 15f/12f × `textScale`。
- `compactViews`：以 `height < 130dp` 判定平板小网格（手机 2×2 均 ≥146dp，平板实测约 107dp，130dp 留足安全余量）；手机分支仅设 `setTextViewTextSize(DIP, 15f/12f × textScale)`，**不调用任何 `setViewPadding/Width/Height/Margin` 覆盖 API**，观感与原始设计一致。
- 仅平板小网格分支按 `shrink = (height/140dp).coerceIn(0.72f, 1f)` 等比收缩标题/艺术家字号（107dp → 0.764 倍），并按序压缩上下 padding、两处 marginTop、封面、按钮行，保证底部三键完整显示。
- 4×2 / 2×1 字号与圆角全部不动。

### 2×2 平板改为完全等比缩小（2026-12-29）
用户实拍平板仍不协调（「没办法根据手机版的完全等比例缩小调整吗」），上一版只缩字号 + 压缩留白/封面，比例与手机版不一致。改为统一 `scale = height / 146dp`（上限 1，不放大；`height >= 144dp` 直接取 1 避免临界抖动）：手机分支仍只设 DIP 15f/12f 字号、零尺寸覆盖；平板小网格分支把内边距 13dp、封面 40dp、字号 15/12、两处 marginTop 2/3dp、播放键 34dp、侧钮 28dp、右上钮 28dp + padding 6dp + 距上/右 13dp 全部同乘 `scale`（107dp → 0.733），设备图标位图由 `fitCenter` 随内容区自动缩小。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机。

### 2×2 平板细节修正：FrameLayout 子视图的 RemoteViews 尺寸覆盖无效（2026-12-29）
用户平板实拍显示右上投屏图标与播放键仍偏大：`RemoteViews.setViewLayoutWidth/Height/Margin` 只对 `LinearLayout` / `RelativeLayout` 的直接子视图生效，而 `widget_open_app` 原在根 `FrameLayout`、`widget_play_pause` 原在 `widget_compact_play_slot`（`FrameLayout`）内，缩放调用被忽略。
- `widget_open_app` 移入 `widget_compact_content` 头部 `RelativeLayout`（`alignParentTop/End`，无额外 margin，距卡上/右由 content padding 13dp×scale 统一提供，仍与封面顶边同线）；Provider 删除其 margin 覆盖，保留宽高 28dp×scale 与 padding 6dp×scale。
- `widget_compact_play_slot` 由 `FrameLayout` 改为 `LinearLayout(horizontal, gravity=center)`，`widget_play_pause` 成为 LinearLayout 子视图，34dp×scale 覆盖生效。
- 手机（scale=1）位置与观感不变（open_app 仍距上/右 13dp）。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机。

### 2×1 封面版预览按钮分布修正（2026-12-29）
用户指出小米小组件页 2×1 封面播放控件预览按钮不均衡：桌面端按 145×57dp 基准布局（封面 40、上下留白 8.5、播放键左缘距卡左 63、按钮 34），但预览框实际约 136.7×53.8dp（`previewWidth*0.43`），此前预览里 40/63/34 全用固定 dp，导致播放键与下一首重叠约 1.2dp。`XiaomiBarCoverWidgetPreview` 改为 `scale = min(maxWidth/145dp, maxHeight/57dp)`，封面（40×scale）、上下留白（8.5×scale）、播放键左缘（63×scale）、按钮（34×scale）、圆角（coverSize/4）全部等比缩放，按钮间距与桌面同比例（≈5.2dp）。`assembleRelease` BUILD SUCCESSFUL，仅 `install -r` 装机。
