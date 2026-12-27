# 小米小组件适配说明

> 小米桌面专属的 **2×2 / 4×2 两个小组件**、**小米桌面一键添加能力**与**设置页自定义界面**。原有安卓小组件（4×2 / Pad 2×1）的渲染逻辑与版式保持不变；小米 4×2 使用独立专属版式，背景与深浅配色接入 `WidgetStyleStore`，与安卓小组件共享同一套「修改背景设计」能力（模糊封面 / 取色流光 / 彩色流光 + 深浅模式），2×2 为封面铺满 + 封面主色上色。

---

## 1. 成果一览

| 能力 | 说明 |
| --- | --- |
| 小米小组件 2×2 | 封面铺满 + 底部渐变遮罩，左下歌名/艺术家、右下播放/暂停，按封面主色动态上色 |
| 小米小组件 4×2 | 独立专属版式：左侧圆角封面 + 右侧歌名/艺术家 + 上一首 / 播放 / 下一首；背景位图按 `WidgetStyleStore` 三档背景模式合成（模糊封面 / 取色流光 / 彩色流光），文字与图标颜色跟深浅色板（跟随系统 / 跟随播放界面 / 深色 / 浅色） |
| 一键添加 | 设置页点一下，直接调起小米桌面安装小部件；权限不足自动引导去授权，成功后弹「添加成功」 |
| 设置双入口 | 设置 → 「小组件」分区下分 **桌面小组件**（原有安卓小组件）与 **小米小组件**（小米桌面专属）两个入口 |
| 自定义界面（桌面小组件页） | 顶部 4×2 实拍翻转预览 + 外观设置卡：深浅模式 / 字号 / 背景模式 / 小组件适应布局，改完即时重绘桌面小组件 |
| 自定义界面（小米小组件页） | 顶部小米 4×2 实拍预览 + 外观设置卡：深浅模式 / 背景模式，改完即时重绘小米小组件 |

> 为什么单独做一套：原有安卓小组件是给所有桌面用的通用 AppWidget；小米小组件带 `miuiWidget` 标记，由小米桌面按自家小部件规范加载，并且支持小米私有的免拖拽安装广播。两者互不影响，各自独立开关、独立添加。

---

## 2. 与原安卓小组件的区别

| 维度 | 原有安卓小组件 | 小米小组件 |
| --- | --- | --- |
| Provider 类 | `MusicPlayerWidgetProvider`（4×2）、`MusicPlayerPadWidgetProvider`（Pad 2×1） | `XiaomiWidePlaybackWidgetProvider`（4×2）、`XiaomiCompactPlaybackWidgetProvider`（2×2） |
| 尺寸规格 | 4×2 可缩放、Pad 2×1 | 4×2（300×110dp，4×2 格）、2×2（110×110dp，2×2 格），`resizeMode=none` |
| 布局 | 自研 `widget_music_player.xml`（4×2）、`widget_music_player_pad.xml`（Pad 2×1） | 4×2 专属 `widget_xiaomi_player_wide.xml`（含 `widget_xiaomi_player_controls.xml`）；2×2 独立 `widget_xiaomi_player_compact.xml` |
| 背景 / 上色 | 位图合成背景（模糊封面 / 取色流光 / 彩色流光）+ 深浅色板 | 4×2 走同一套 `composeWidgetBackground` + `resolveDark` + `widgetPalette`；2×2 按封面主色经 Miuix `colorsFromSeed` 生成 `primaryContainer / onPrimaryContainer`，日/夜两套 |
| 字号 / 适应布局 | 支持（设置页可调） | 不支持（固定版式，`resizeMode=none`） |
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
| `initialLayout` / `previewLayout` | `@layout/widget_xiaomi_player_compact` | `@layout/widget_xiaomi_player_wide` |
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
- 设置页改外观后同样走 `MusicWidgetCore.refreshAll(context)` → `XiaomiWidgetRenderer.refreshAll()` 重绘。

### 4.2 两个小组件的版式

| 文件 | 作用 |
| --- | --- |
| `res/layout/widget_xiaomi_player_wide.xml` | **小米 4×2 专属版式**：`RelativeLayout@android:id/background`（`@drawable/widget_xiaomi_background` 圆角底 + `clipToOutline`）→ `ImageView@+id/widget_dynamic_background`（match_parent，fitXY，背景位图）→ 左侧 `ImageView@+id/widget_artwork`（正方形、圆角底 `@drawable/widget_xiaomi_artwork_background`、四周 12dp 边距）→ 右侧 `widget_track`（`widget_title` 16sp / `widget_artist` 12sp）→ `<include layout="@layout/widget_xiaomi_player_controls">` |
| `res/layout/widget_xiaomi_player_controls.xml` | 4×2 控制条：三个等宽 `ImageButton`（`widget_previous` / `widget_play_pause` / `widget_next`），`background=@null`、`scaleType=centerInside` |
| `res/drawable/widget_xiaomi_artwork_background.xml` | 4×2 封面圆角底：`@dimen/widget_xiaomi_wide_artwork_corner_radius` + `@color/widget_xiaomi_placeholder_background` |
| `res/layout/widget_xiaomi_player_compact.xml` | 2×2：封面铺满 + `widget_artwork_fade` 底部渐变 + `widget_track_labels`（标题 12sp、艺术家 11sp）+ 右下 24dp 播放/暂停 |
| `res/drawable/widget_xiaomi_background.xml` | 圆角底：`@dimen/widget_xiaomi_corner_radius` + `@color/widget_xiaomi_surface`（4×2 与 2×2 共用） |
| `res/drawable/widget_xiaomi_artwork_fade.xml` | 2×2 底部渐变（透明 → 60% 黑 → 94% 黑） |
| `res/values/widget_xiaomi_dimens.xml` | `widget_xiaomi_corner_radius` 16dp；4×2 封面边距 12dp、封面圆角 10dp |
| `res/values-v31/widget_xiaomi_dimens.xml` | API 31+ 圆角改用系统 `@android:dimen/system_app_widget_background_radius` |
| `res/values/widget_xiaomi_colors.xml` + `values-night/...` | 无封面时的兜底色板（`widget_xiaomi_surface` / `widget_xiaomi_placeholder_background` / `widget_xiaomi_content` / `widget_xiaomi_secondary`；2×2 艺术家回退色 `widget_xiaomi_compact_fallback_artist`） |

图标直接复用 VibeMus 现有资源：`mg_ic_widget_play / mg_ic_widget_pause / mg_ic_widget_skip_previous / mg_ic_widget_skip_next`、占位图 `mg_ic_album_placeholder`，没有另画一套。

**4×2 如何支持修改背景设计**：`XiaomiWidgetRenderer.render()` 中 `compact == false` 时：

- **背景位图**：`composeWidgetBackground(context, KEY_PLAYER, artwork, width, height, dark = wideDark)` 按 `WidgetStyleStore.loadStyle(KEY_PLAYER).backgroundMode` 烘位图，三档与安卓 4×2 同款 —— `FOLLOW_COVER` 模糊封面、`TONE_FLOW` 取色流光、`COLOR_FLOW` 彩色流光；通过 `setImageViewBitmap(R.id.widget_dynamic_background, ...)` 设到 `ImageView`（`fitXY` 铺满），根布局圆角底 + `clipToOutline` 负责裁圆角；
- **深浅**：`wideDark = WidgetStyleStore.resolveDark(context, KEY_PLAYER, artwork)`（跟随系统 / 跟随播放界面 / 深色 / 浅色 + 封面明暗），`widePalette = widgetPalette(wideDark)`；
- **文字与图标颜色**：`applyStylePalette(widePalette)` —— 标题 `palette.title`、艺术家 `palette.state`、三键 `setInt(id, "setColorFilter", palette.iconTint)`；
- **封面**：`coverForLayout(context, compact = false, width, height, artwork)`：API 31+ 原图直接交给 `ImageView` 圆角背景 + outline 裁切；低版本按 `height - 2×margin(12dp)` 烘正方形圆角位图（圆角 10dp），无封面时用 `mg_ic_album_placeholder` 烘占位图；
- **固定版式**：不套字号缩放与适应布局留白，字号固定 16sp / 12sp、封面边距固定 12dp；
- 改背景模式 / 深浅主题后由 `MusicWidgetCore.refreshAll()` → `XiaomiWidgetRenderer.refreshAll()` 重绘，与安卓小组件同一条链路。

### 4.3 多尺寸与圆角

- 两个变体统一在 `XiaomiWidgetRenderer.render()` 里按桌面回报的尺寸出图：API 31+ 读 `OPTION_APPWIDGET_SIZES` 的候选尺寸（去重、最多 16 个），每个尺寸各生成一份 `RemoteViews`，用 `RemoteViews(Map<SizeF, RemoteViews>)` 一次提交，桌面按实际落点挑最合适的；API 30 退回 `OPTION_APPWIDGET_MIN/MAX_WIDTH/HEIGHT` 的横/竖两份（min==max 时只出一份）；兜底尺寸 4×2 为 300×110dp、2×2 为 110×110dp。
- 4×2 圆角：根布局 `clipToOutline=true` + `@drawable/widget_xiaomi_background`（`widget_xiaomi_corner_radius`，API 31+ 走系统小部件圆角）；背景位图与封面都随根布局 / 封面自身圆角底裁切。
- 2×2 圆角裁剪优先交给宿主：根布局 `clipToOutline=true` + 圆角背景；API 31+ 封面位图原样传入，由 `ImageView` 的圆角背景 + outline 裁切；API 30 没有原生裁剪，`coverForLayout()` 用 `BitmapShader` 自己烘圆角位图，并用 `mg_ic_album_placeholder` 画占位位图。
- 每次 `updateAppWidget` 都包 `try/catch RuntimeException`，防止位图超 Binder 事务上限把桌面刷新带崩。

### 4.4 封面主色上色（2×2）

代码在 `XiaomiWidgetArtwork.kt`：

1. `Bitmap.extractXiaomiArtworkColor()`：按 32×32 网格采样，跳过透明（alpha < 128）与过暗/过亮（亮度不在 `0.05..0.95`）像素，按饱和度加权 `weight = 0.25 + saturation * 1.75` 求平均色；全无有效像素时退回所有不透明像素的平均色。
2. `xiaomiWidgetContainerColors(seed, dark)`：调用 Miuix 的
   `colorsFromSeed(seed, ThemeColorSpec.Spec2021, ThemePaletteStyle.Cmf, dark)`，
   取 `primaryContainer` 当背景、`onPrimaryContainer` 当前景，得到浅色/深色两套。
3. `XiaomiWidgetRenderer.applyArtworkPalette()`（仅 2×2）：
   - 渐变层 `widget_artwork_fade` 用 `setColorFilter`（ImageView 默认 SRC_ATOP，保留渐变 alpha 和形状）；标题 / 按钮染前景色；艺术家回退色 `#ADFFFFFF`。
   - **API 31+** 用 `RemoteViews.setColorInt(id, method, notNight, night)` 一次带日/夜两色，由系统按当前模式挑；API 30 用 `setInt` 按 `uiMode` 手动二选一。
   - 无封面（取不到主色）时全部回退 XML 里的 `widget_xiaomi_*` 色板。

### 4.5 交互

- **4×2**：点封面 `widget_artwork` / 文字区 `widget_track` 用 `MusicWidgetCore.openAppPendingIntent()` 打开 `MainActivity`；上一首 / 播放暂停 / 下一首复用 `MusicWidgetCore.servicePendingIntent(context, requestCode, action)` 发往 `PlaybackService` 的既有动作（`102 ACTION_PREVIOUS` / `100 ACTION_PLAY_PAUSE` / `101 ACTION_NEXT`）；无曲目时标题显示 `app_name`（VibeMus）、副标题「未播放」，三键 `setEnabled(false)` + `setImageAlpha(90)` + 清空点击 PendingIntent。有曲目但字段为空时显示「未知标题 / 未知艺术家」。
- **2×2**：点封面 / 文字区用 `MusicWidgetCore.openAppPendingIntent()` 打开 `MainActivity`（`FLAG_ACTIVITY_NEW_TASK | CLEAR_TOP`）；播放/暂停复用 `MusicWidgetCore.servicePendingIntent(context, 100, "ACTION_PLAY_PAUSE")` 发往 `PlaybackService`；无曲目时（`title` 与 `artist` 都为空）：标题显示 `VibeMus`、副标题「未播放」，按钮 `setEnabled(false)` + `setImageAlpha(90)` + 清空点击 PendingIntent。有曲目但字段为空时显示「未知标题 / 未知艺术家」。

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

## 6. 设置页双入口与自定义界面

| 位置 | 内容 |
| --- | --- |
| `SettingsActivity.kt`（设置主页） | 在「外观」与「应用」之间新增「小组件」分区：<br>· **桌面小组件** → `Route.SettingsWidgets`<br>· **小米小组件** → `Route.SettingsXiaomiWidgets` |
| `SettingsWidgetsScreen.kt` → `SettingsWidgetsScreen` | **桌面小组件页**（恢复旧 MGAide 的自定义界面）：<br>① 顶部 `HorizontalPager` 实拍预览卡（`WidgetPreview`，翻转动画 + 推离模糊，手机 1 页 4×2、平板 1 页 Pad 2×1）<br>② 跑动胶囊指示器 `WidgetPagerIndicator`<br>③ 外观设置卡（`Card` + `WidgetSettingDropdownRow` → `MgGlassDropdownPreference`）：**深浅模式**（跟随系统 / 跟随播放界面 / 深色 / 浅色）、**字号**（仅手机，80%–140% 步进 5%）、**背景模式**（模糊封面 / 取色流光 / 彩色流光）、**小组件适应布局**（仅手机，标准 / 4×6 / 4×7 / 4×6 无字 / 4×7 无字）<br>④ 「添加到桌面」：播放控制（4×2）/ 播放控制（Pad 2×1）→ `requestNativeWidgetPin`，附手动添加说明 |
| `SettingsWidgetsScreen.kt` → `SettingsXiaomiWidgetsScreen` | **小米小组件页**：<br>① 顶部小米 4×2 实拍预览 `XiaomiWideWidgetPreview`（与桌面版式同比例 300:110、同一 `composeWidgetBackground` 背景与 `widgetPalette` 配色）<br>② 外观设置卡：**深浅模式**、**背景模式**（不含字号与适应布局，符合小米固定版式）<br>③ 「添加到小米桌面」：播放控件（2×2）/ 播放控件（4×2）→ `requestXiaomiWidget`，含权限引导与返回重试逻辑 |
| `WidgetPreview.kt` / `XiaomiWidgetPreview.kt` | 两个预览组件：背景都走 `composeWidgetBackground(...).asImageBitmap()`，深浅都由 `WidgetStyleStore.resolveDark(...)` 计算；`WidgetPreview` 从旧 MGAide（`f78f46f^`）原样恢复，`XiaomiWidgetPreview` 为小米 4×2 新写 |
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
| `app/src/main/java/com/sennagiapp/mgaide/widget/XiaomiPlaybackWidgetProvider.kt` | 小米小组件基类 + 2×2 / 4×2 两个 Provider、`XiaomiWidgetVariant`、`XiaomiWidgetRenderer`（4×2 独立渲染：专属版式 + 背景位图 + 深浅色板；2×2 渲染、尺寸、封面裁切、上色） |
| `app/src/main/java/com/sennagiapp/mgaide/widget/XiaomiWidgetPinning.kt` | 小米安装广播、权限/AppOp 检查、权限引导 Intent、成功确认、原生 `requestNativeWidgetPin` 回落 |
| `app/src/main/java/com/sennagiapp/mgaide/widget/XiaomiWidgetArtwork.kt` | 2×2 封面主色提取 + Miuix `colorsFromSeed` 容器色生成 |
| `app/src/main/java/com/sennagiapp/mgaide/ui/settings/SettingsWidgetsScreen.kt` | 两个设置二级页（桌面小组件 / 小米小组件），含实拍预览与外观自定义卡片 |
| `app/src/main/java/com/sennagiapp/mgaide/ui/settings/WidgetPreview.kt` | 安卓小组件实拍预览组件（自旧 MGAide 恢复） |
| `app/src/main/java/com/sennagiapp/mgaide/ui/settings/XiaomiWidgetPreview.kt` | 小米 4×2 实拍预览组件 |
| `app/src/main/res/layout/widget_xiaomi_player_wide.xml` | 小米 4×2 专属布局 |
| `app/src/main/res/layout/widget_xiaomi_player_controls.xml` | 小米 4×2 三键控制条 |
| `app/src/main/res/drawable/widget_xiaomi_artwork_background.xml` | 小米 4×2 封面圆角底 |
| `app/src/main/res/layout/widget_xiaomi_player_compact.xml` | 2×2 布局 |
| `app/src/main/res/drawable/widget_xiaomi_background.xml` | 圆角背景 |
| `app/src/main/res/drawable/widget_xiaomi_artwork_fade.xml` | 2×2 底部渐变 |
| `app/src/main/res/values/widget_xiaomi_dimens.xml` | 圆角 / 4×2 封面边距与圆角尺寸 |
| `app/src/main/res/values-v31/widget_xiaomi_dimens.xml` | API 31+ 系统小部件圆角 |
| `app/src/main/res/values/widget_xiaomi_colors.xml` | 日间色板 |
| `app/src/main/res/values-night/widget_xiaomi_colors.xml` | 夜间色板 |
| `app/src/main/res/xml/xiaomi_playback_widget_compact_info.xml` | 2×2 小米规格 |
| `app/src/main/res/xml/xiaomi_playback_widget_wide_info.xml` | 4×2 小米规格（`initialLayout` / `previewLayout` 指向 `@layout/widget_xiaomi_player_wide`） |

### 修改

| 文件 | 改动 |
| --- | --- |
| `app/src/main/AndroidManifest.xml` | `INSTALL_WIDGET` 权限、`<queries>`、`miuiWidgetVersion`、两个小米 receiver |
| `app/src/main/java/com/sennagiapp/mgaide/widget/MusicPlayerWidgetProvider.kt` | 仅 `MusicWidgetCore` 侧新增：持久化 `artist`、`stateArtist()`、`refreshAll()` 联动小米渲染、`targetCoverPx()` 纳入小米 provider；安卓 4×2 渲染逻辑与 `renderForId()` 签名保持旧版不变 |
| `app/src/main/java/com/sennagiapp/mgaide/ui/settings/SettingsActivity.kt` | 设置主页新增「小组件」分区双入口 |
| `app/src/main/java/com/sennagiapp/mgaide/nav/Route.kt` | 新增两个路由 |
| `app/src/main/java/com/sennagiapp/mgaide/nav/NavGraph.kt` | 注册两个页面入口 |
| `app/src/main/res/values/strings.xml` | 新增小米小组件名称/占位文案/成功提示 |

---

## 8. 设计取舍

| 做法 | 原因 |
| --- | --- |
| 小米 4×2 用独立专属版式 `widget_xiaomi_player_wide.xml`，不复用安卓 `widget_music_player.xml` | 小米 4×2 与安卓 4×2 各自独立演进，改小米版式不会波及安卓小组件；同时通过 `WidgetStyleStore` + `composeWidgetBackground` + `widgetPalette` 共享同一套背景模式与深浅设置，保留「修改背景设计」的能力 |
| 安卓 4×2 渲染逻辑保持旧版不动（`renderForId` 不加任何小米专用参数） | 用户明确要求安卓小组件行为不因小米组件改动而变化 |
| 小米 4×2 不套字号缩放与适应布局留白 | 固定 4×2 格（`resizeMode=none`），设置页也只给深浅 / 背景两行 |
| 2×2 保留独立版式与封面主色上色 | 2×2 面积小，需要封面铺满 + 底部渐变 + 主色容器色 |
| 背景位图放在 `ImageView@id/widget_dynamic_background`（fitXY） | RemoteViews 不能直接给容器设位图背景，改用 ImageView 承载 `composeWidgetBackground` 结果，根布局圆角底 + `clipToOutline` 裁圆角 |
| 设置页恢复实拍预览 + 外观下拉（旧 MGAide 口径） | 与旧版体验一致，改外观前能直接看到效果；下拉复用现有 `MgGlassDropdownPreference` |
| 只保留 `XIAOMI_WIDE / XIAOMI_COMPACT` 两个变体，独立成 `XiaomiPlaybackWidgetProvider` | VibeMus 已有自己的安卓小组件与渲染体系，不覆盖原有实现 |
| 直接读 `MusicWidgetCore` 落盘的 `title / artist / isPlaying` 与封面缓存 | 复用现有持久化状态与封面缓存，冷启动 `onUpdate` 也能重绘 |
| 复用 `WidgetUpdater` 的 Coil 封面加载链路 + `cachedCover()` | 沿用现有封面加载、磁盘缓存与原子写逻辑 |
| `MusicWidgetCore.servicePendingIntent()` 直接发 `PlaybackService` 既有 `ACTION_*` | 复用现有控制通道 |
| 2×2 取色固定 `ThemePaletteStyle.Cmf` + `ThemeColorSpec.Spec2021` | 保持与 Miuix 默认容器色一致的观感 |
| 控件图标复用 `mg_ic_widget_*` | 减少重复资源，视觉与现有小组件统一 |
| 非小米桌面回落钉 `MusicPlayerPadWidgetProvider` / `MusicPlayerWidgetProvider` | 对应 VibeMus 自己的安卓小组件 |

---

## 9. 验证情况与排查

### 已验证

- `./gradlew assembleRelease` 编译通过（版本号未改，仍为 `versionCode 10000 / versionName 1.0.0`）。
- 前序版本已覆盖安装到真机（Xiaomi 18 Pro，`M610BB`），`adb shell dumpsys appwidget | grep sennagi` 能看到
  `XiaomiCompactPlaybackWidgetProvider` 与 `XiaomiWidePlaybackWidgetProvider` 注册。
- 合并后的 Manifest 已包含 `INSTALL_WIDGET` 权限、`<queries>`、`miuiWidgetVersion` 与两个 receiver。
- 系统里 `com.sennagi.vibemus` 的 `MIUIOP(10017)` 为 `ignore`，符合「首次点添加 → 引导去系统设置允许创建桌面快捷方式 → 返回自动重试」的预期路径。

### 尚未真机验证（本轮改动：安卓回退 / 小米 4×2 专属版式 + 背景模式 / 设置页自定义界面）

- 本轮完成时设备离线（`adb devices` 为空），尚未安装到真机验证。重连后可按下面路径自测：
  1. 桌面已有小米 4×2：检查独立版式（左圆角封面 + 右歌名/艺术家 + 三键）是否正常渲染；
  2. 设置 → 小组件 → 小米小组件：顶部 4×2 预览是否正常，切换「背景模式」「深浅模式」后桌面小米 4×2 是否即时重绘；
  3. 设置 → 小组件 → 桌面小组件：顶部翻转预览 + 四行外观设置（深浅 / 字号 / 背景 / 适应布局）是否正常，安卓 4×2 观感与改动前一致；
  4. 两个页面的「添加到桌面 / 添加到小米桌面」一键添加仍可用。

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
