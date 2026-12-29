# PromptTake

[English](#english)

**PromptTake** 是一款极简、纯离线、无账号的 Android 分镜提词与纯音频口播录制 App。使用 **Kotlin + Jetpack Compose + Miuix 0.9.4（Xiaomi HyperOS 风格组件库）** 构建，单 Activity 架构、零 Material 3 组件依赖，专为短视频口播、播客分段录制及 AI Agent 后期工作流设计。

---

## 界面预览

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="220" alt="首页项目列表" /><br /><sub>首页多项目列表</sub></td>
    <td align="center"><img src="docs/screenshots/create.png" width="220" alt="新建项目" /><br /><sub>新建项目与粘贴稿件</sub></td>
    <td align="center"><img src="docs/screenshots/project.png" width="220" alt="项目分镜管理" /><br /><sub>项目分镜列表与进度</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/teleprompter.png" width="220" alt="暗色提词页" /><br /><sub>暗色提词与参数滑块</sub></td>
    <td align="center"><img src="docs/screenshots/recording.png" width="220" alt="专注录制模式" /><br /><sub>录制中自动收起与波形</sub></td>
    <td align="center"><img src="docs/screenshots/export.png" width="220" alt="打包分享弹窗" /><br /><sub>打包分享弹窗</sub></td>
  </tr>
</table>

---

## 功能特性

- **多项目管理与独立目录隔离**
  - 首页展示全部口播项目列表（含项目名称、创建日期与「已录 / 总镜数」进度条），右下角提供 Miuix 悬浮 `+` 按钮新建项目。
  - 新建项目时自动按 **`项目名_yyyyMMdd`** 创建独立私有目录（同日同名项目自动追加 `_2`、`_3` 后缀防冲突），多项目并行录制互不干扰。
  - 支持随时**重命名项目**；支持**删除项目**，删除前弹出红色警示确认框，明确提示将同时删除该项目下全部录音文件且无法恢复。
  - 粘贴完整稿件（支持一键从剪贴板粘贴），按一个或多个空行自动拆分为 `S01`、`S02`… 分镜列表。
- **逐镜编辑与进度追踪**
  - 项目页使用可折叠大标题 `TopAppBar`，右上角收纳为 Miuix `OverlayListPopup` 更多菜单（重命名项目 / 刷新状态 / 删除项目）。
  - 顶部配备动画完成度圆环与胶囊进度条，实时平滑过渡「已录 / 总镜数」进度。
  - 支持单镜编辑（改名时同步重命名对应 `.m4a` 文件）、新建分镜、删除分镜（增删自带平滑重排动画）。
- **大字高对比暗色提词页**
  - 进入提词页自动**防息屏**（`keepScreenOn`），切换为纯暗色 Miuix 主题（`ColorSchemeMode.Dark`），稿件区配备上下边缘渐隐遮罩与视线基准参考线；其余主界面跟随系统浅/深色（`ColorSchemeMode.System`）。
  - **自动滚动状态开关**：开启后顶部横幅提示「已开启自动滚动，开始录制后文本将自动滚动」，未录制时不提前滚动；点击「开始录制」后才按帧平滑滚动，停录/切镜自动停止但保留开关偏好，重录回顶自动重新开滚。
  - 参数抽屉内置 Miuix 原生粗条 `Slider`，实时平滑调节滚动速度（15–150）与字号（24–64sp）并持久化记忆。
  - 底部左右大触控区 **「上一镜 / 下一镜」**（高度 58dp，等宽对齐），切镜时稿件区按方向横向滑入，每镜独立保留滚动位置。
- **专注录制模式与实时波形**
  - 录音参数：`AAC` / `44.1 kHz` / `单声道 (Mono)` / `128 kbps` / `.m4a`。
  - 录音主按钮使用全局主题蓝色并与切镜按钮严格等宽对齐，支持「麦克风 ↔ 停止方块」弹簧形变与呼吸光晕。
  - **开始录制后，上方工具栏与下方切镜行平滑收起**，实时录音波形条（呼吸红点 + 等宽计时 + 44 柱渐变弹簧波形）平滑弹出，聚焦提词与录音本身。
  - 支持录音中「放弃」「重录」、已录镜「重录」以及项目页 / 提词页随时「回听」（提词页带实时播放进度条）。
- **私有目录存储与一键打包分享**
  - 录音全部保存在 App 内部私有目录 **`filesDir/recordings/<项目名_yyyyMMdd>/<镜名>.m4a`**，采用临时文件写入 + 原子替换策略，**彻底避免 MediaStore 同名 `(1)` 冲突、系统音乐库污染与外部误删风险**，全版本无需存储权限。
  - 在项目页点击 **「打包分享」**，可自定义压缩包名称（默认 `<项目名>-<yyyyMMdd>.zip`），将全部已录 `.m4a` 与 UTF-8 编码的 **`全文稿件.txt`**（含项目名、导出时间、各镜状态/未录标注及完整台词）导出至公共 **`Download/PromptTake/`** 目录并自动拉起系统分享菜单。

---

## 设计与动画

PromptTake 全部界面已统一为纯 **Miuix 0.9.4（Xiaomi HyperOS）** 组件体系（零 `androidx.compose.material3` 依赖），全部动效参数集中定义在 `ui/Animations.kt`（`PromptMotion`）：

- **原生 HyperOS 交互质感**：主页与项目页采用可折叠大标题 `TopAppBar` + `MiuixScrollBehavior`、`overScrollVertical()` 弹性越界与 `scrollEndHaptic()` 触底微震；所有弹窗统一使用 Miuix `WindowDialog`；输入框与滑块全部使用 Miuix `TextField` / 粗条 `Slider`。
- **全透明 Edge-to-Edge 小白条适配**：通过透明 `SystemBarStyle` 与关闭导航栏强制对比度遮罩，内容自然延伸至底部小白条下方，结合 `WindowInsets.navigationBars` 与 `imePadding()` 保证安全区与键盘体验。
- **弹簧微交互与低重组波形**：卡片、按钮与切镜大热区采用克制弹簧（`dampingRatio 0.82–0.88`），缩放仅作用于 `graphicsLayer`；44 柱实时波形在 `Canvas` 绘制期延迟读取状态，配合独立作用域呼吸动画避免整页重组。
- **克制的触感反馈**：仅在开始录音、保存完成、切镜、打包完成及弹窗操作等关键节点触发轻震动。

---

## 典型使用流程

1. **新建项目**：点击首页右下角 `+`，填写项目名称并粘贴按空行分段的稿件，点击 **「创建项目」**。
2. **整理分镜**：在项目页按需编辑单镜镜名与台词，或新增 / 删除分镜。
3. **逐镜录制**：进入提词页按需调节速度/字号并开启「自动滚动」，点击 **「开始录制」**（控制区自动收起、波形弹出、文本自动滚动），满意后点击 **「停止保存」** 并切换下一镜。
4. **打包导出**：返回项目页点击 **「打包分享」**，生成 `.zip`（含全部 `.m4a` 与 `全文稿件.txt`）存入 `Download/PromptTake/` 并通过系统分享发送给剪辑工具或 AI Agent 工作流。

> **存储提示**：录音保存在 App 内部私有目录，覆盖升级不会丢失数据；但**卸载 App** 会清空尚未导出的录音，录制完成后请及时使用「打包分享」导出备份。

---

## 技术栈与构建要求

- **语言与框架**：Kotlin `2.4.20` · Jetpack Compose（BOM `2026.12.00`）
- **UI 组件库**：[Miuix](https://github.com/compose-miuix-ui/miuix) `0.9.4`（`top.yukonga.miuix.kmp:miuix-ui-android:0.9.4`）
- **构建工具链**：AGP `9.4.1` · Gradle `9.7.1` · JDK `17+`
- **Android SDK**：`minSdk = 26`（Android 8.0）· `compileSdk = 37.2` · `targetSdk = 37`

### 本地编译步骤

> **Gradle Wrapper 说明**：本仓库不包含二进制 `gradle-wrapper.jar` 及启动脚本。使用 Android Studio 打开本工程根目录时会自动同步 Gradle `9.7.1`；如需在命令行使用 `./gradlew`，请先在本地已安装 Gradle 的环境中执行 `gradle wrapper`。

1. 克隆本仓库并用 **Android Studio** 打开根目录。
2. 在 SDK Manager 中确认已安装 **Android SDK Platform 37**，并将 Gradle JDK 设为 **JDK 17+**。
3. 等待 Gradle Sync 完成，连接真机或启动模拟器，点击 **Run (`▶`)** 编译安装。
4. 命令行构建 Debug APK：
   ```bash
   gradle assembleDebug
   ```

---

## 隐私与权限

- **纯离线运行**：`AndroidManifest.xml` 中**不包含 `INTERNET` 权限**，无任何网络请求、账号体系或统计上报。
- **最小权限原则**：
  - `RECORD_AUDIO`：用于录制口播音频（全版本录音存入内部私有目录，无需存储权限）。
  - `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`（仅 `maxSdkVersion="28"`，供 Android 8–9 导出 ZIP 至公共下载目录使用）。

---

## License

本项目采用 [MIT License](LICENSE) 开源。

---

<a id="english"></a>

# PromptTake (English)

**PromptTake** is a minimalist, completely offline, account-free Android teleprompter and shot-by-shot audio recorder. Built with **Kotlin + Jetpack Compose + Miuix 0.9.4** (Xiaomi HyperOS-style UI library) in a single-Activity architecture with zero Material 3 UI usage, designed for voiceover creators, podcasters, and AI Agent post-production workflows.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="220" alt="Projects Home" /><br /><sub>Projects Home</sub></td>
    <td align="center"><img src="docs/screenshots/create.png" width="220" alt="Create Project" /><br /><sub>New Project & Script Paste</sub></td>
    <td align="center"><img src="docs/screenshots/project.png" width="220" alt="Shot List" /><br /><sub>Shot List & Progress</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/teleprompter.png" width="220" alt="Dark Teleprompter" /><br /><sub>Dark Teleprompter & Sliders</sub></td>
    <td align="center"><img src="docs/screenshots/recording.png" width="220" alt="Focused Recording" /><br /><sub>Focused Recording & Waveform</sub></td>
    <td align="center"><img src="docs/screenshots/export.png" width="220" alt="Zip Export Dialog" /><br /><sub>Zip & Share Dialog</sub></td>
  </tr>
</table>

## Features

- **Multi-Project Management & Isolated Storage**
  - Home screen displays all projects (name, creation date, recorded/total progress bar) with a floating Miuix `+` button to create new projects.
  - Each new project automatically gets an isolated folder named **`<ProjectName>_yyyyMMdd`** inside app-private storage (auto-suffixed `_2`, `_3` on same-day collisions).
  - Supports renaming projects and deleting projects with a red warning dialog that removes all recordings inside that project.
  - Blank-line script splitting turns pasted paragraphs into `S01`, `S02`, ... with per-shot editing, adding, and deleting (renaming a shot renames its `.m4a` file in sync).
- **Pure Miuix 0.9.4 UI & Full Edge-to-Edge**
  - Zero Material 3 components: collapsible `TopAppBar` with `MiuixScrollBehavior`, `OverlayListPopup` overflow menu, native `WindowDialog`, Miuix `TextField` / thick `Slider`, `overScrollVertical()`, `scrollEndHaptic()`, and fully transparent gesture bar insets.
- **High-Contrast Dark Teleprompter & Focused Recording**
  - Dedicated dark Miuix theme (`ColorSchemeMode.Dark`) with `keepScreenOn`, top/bottom edge fade masks, and an eye-line reference divider.
  - **Auto-Scroll Toggle**: persisted preference that only starts scrolling when recording begins (with a top banner hint upon enabling) and stops cleanly on stop/switch without resetting the toggle.
  - **Distraction-Free Recording Mode**: when recording starts, the top toolbar/parameter drawer and bottom Previous/Next buttons smoothly collapse while the 44-bar live waveform pops in, paired with a theme-blue morphing `Mic ↔ Stop` button aligned cleanly with the `58dp` shot navigation buttons.
  - Records `AAC` / `44.1 kHz` / `Mono` / `128 kbps` / `.m4a` with instant discard, retake, and in-place playback.
- **App-Private Recordings & One-Click Zip Export**
  - Recordings are stored atomically under `filesDir/recordings/<ProjectFolder>/<ShotName>.m4a` — eliminating MediaStore `(1)` duplicate names, music library clutter, and accidental deletion (no storage permission required to record).
  - **Zip & Share** bundles all recorded `.m4a` files plus a structured UTF-8 transcript (`全文稿件.txt`) into public **`Download/PromptTake/`** and opens the system share sheet.

> **Note**: App-private recordings persist across app updates, but **uninstalling the app** clears unexported recordings. Export via **Zip & Share** when finished.

## Tech Stack & Build Requirements

- **Stack**: Kotlin `2.4.20`, Jetpack Compose (BOM `2026.12.00`), [Miuix](https://github.com/compose-miuix-ui/miuix) `0.9.4`
- **Toolchain**: AGP `9.4.1`, Gradle `9.7.1`, JDK `17+`, `minSdk = 26`, `compileSdk = 37.2`, `targetSdk = 37`
- **Gradle Wrapper Note**: Binary `gradle-wrapper.jar` is excluded from Git. Open in Android Studio to sync automatically, or run `gradle wrapper` locally if you need `./gradlew`.

## Privacy

- **100% Offline**: No `INTERNET` permission, no accounts, no analytics, no telemetry.
- **Minimal Permissions**: Only `RECORD_AUDIO` is required for recording on all Android versions (`READ/WRITE_EXTERNAL_STORAGE` are capped at `maxSdkVersion="28"` for legacy ZIP export).

## License

Released under the [MIT License](LICENSE).
