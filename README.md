# PromptTake

[English](#english)

**PromptTake** 是一款极简、纯离线、无账号的 Android 分镜提词与纯音频口播录制 App。使用 **Kotlin + Jetpack Compose + Miuix 0.9.4（Xiaomi HyperOS 风格组件库）** 构建，单 Activity 架构，专为短视频口播、播客分段录制及 AI Agent 后期工作流设计。

---

## 功能特性

- **项目管理与空行自动分镜**
  - 初始页内置纯 Canvas 声波品牌视觉与实时预计镜数提示，新建项目可自定义项目名称（支持随时改名），粘贴完整稿件（支持一键从剪贴板粘贴），按一个或多个空行自动拆分为 `S01`、`S02`… 分镜列表。
  - **逐镜编辑与增删**：支持对单个分镜编辑镜名与台词、新建分镜、删除分镜（增删自带平滑列表重排动画，删除分镜或关闭项目均保留本地已录音频，不误删素材）。
  - 项目页顶部配备动画完成度圆环与胶囊进度条，实时平滑过渡「已录 / 总镜数」进度。
  - 修改镜名时，对应已录 `.m4a` 音频文件同步自动重命名。
  - 支持「关闭项目」，一键清空当前稿件与分镜回到初始粘贴页（已录音频保留在共享目录）。
- **大字高对比提词页（录制场景专属暗色）**
  - 进入提词页自动**防息屏**（`keepScreenOn`），保持高对比暗色大字界面，稿件区配备上下边缘渐隐遮罩与视线参考线，其余主界面遵循系统浅色 / 深色（Miuix `ColorSchemeMode.System`）。
  - 支持**手动自由滑动**与**平滑定速自动滚动**，滚动速度（15–150）与字号（24–64sp）实时平滑插值调节并持久化记忆。
  - 底部左右大触控区 **「上一镜 / 下一镜」**（高度 64dp，带弹簧按压反馈且不缩小热区），切镜时稿件区与顶栏按方向横向滑动过渡，**录音中点击会自动停止并保存当前镜后再切镜**。
- **实时录音波形与高效重录**
  - 录音参数：`AAC` / `44.1 kHz` / `单声道 (Mono)` / `128 kbps` / `.m4a`。
  - 录音按钮支持「麦克风 ↔ 停止方块」弹簧形变与录音中外圈扩散呼吸光晕；上方实时显示弹簧插值渐变柱状波形（最新一柱高亮、停录平滑收束淡出）+ 呼吸红点 + 等宽不跳动计时。
  - 支持录音中 **「录错重录」**（立即丢弃当前轨、回到段首重新开录）与已录镜 **「一键重录（覆盖）」**。
  - 支持在项目页与提词页随时 **回听**，提词页展示实时播放进度条。
- **一键打包分享（适配 AI Agent / 剪辑流程）**
  - 在项目页点击 **「打包分享」**，可自定义压缩包名称（默认 `<项目名>-<yyyyMMdd>.zip`，自动过滤非法文件名字符）。
  - 压缩包内含各镜已录 `.m4a` 文件以及一份 UTF-8 编码的 **`全文稿件.txt`**（包含项目名、导出时间、每镜镜名、录制状态/未录标注及完整台词，方便 AI Agent 直接读取与对齐）。
  - 压缩包写入共享存储目录（优先 `Music/Teleprompter/`；Android 11+ 若受 Scoped Storage 目录类型限制则自动回退至共享 `Download/Teleprompter/`），打包过程中顶部横幅展示细进度条，完成后伴随轻触感反馈并自动拉起系统分享菜单。
- **顶部非遮挡轻提示与统一弹窗动效**
  - 所有操作反馈通过顶部弹簧横幅短时呈现并自动消失，不遮挡底部或周围控制按钮；全应用弹窗统一采用 `0.92 → 1` 缩放淡入与反向退场动效。

---

## 设计与动画

PromptTake 的界面与动效围绕 **「克制、有质感、不干扰录制」** 三个原则设计，全部动效参数集中定义在 `ui/Animations.kt`（`PromptMotion`）中：

- **Miuix 视觉语言与双场景配色**：初始页与项目页基于 Miuix `0.9.4`（Xiaomi HyperOS 风格大圆角卡片、柔和分隔与系统深浅色自适应）；进入提词页则切换为低眩光高对比暗色视窗，突出文字阅读与波形辨识度。
- **弹簧驱动微交互**：卡片、主要按钮与提词页 64dp 切镜大按钮均采用 `dampingRatio 0.82–0.88` 的克制弹簧（按压轻缩约 `0.97` + 圆角贴合轻高亮，松手自然回弹），且缩放仅作用于 `graphicsLayer` 绘制层，不引发布局重排，也不缩减触控热区。
- **方向感知转场与切镜**：初始页 ↔ 项目页使用水平滑入淡入，项目页 ↔ 提词页采用柔和上浮进入 / 下沉退出；提词页内上一镜 / 下一镜切换时，稿件区与顶栏镜名/进度同步按方向横向滑入，且每镜独立维护滚动位置，退场不闪跳。
- **实时波形与低重组开销**：44 柱实时波形通过 `animateFloatAsState` 弹簧平滑插值，在 `Canvas` 绘制阶段延迟读取状态，配合独立作用域的呼吸红点与录音光晕，避免高频动画引起整页重组；柱体采用录音红到暖橙的圆角渐变并高亮最新一柱，停录后平滑收束至基线再淡出。
- **克制的触感反馈**：仅在开始录音、停止保存成功、切镜以及打包完成四个关键节点触发轻震动（`LocalHapticFeedback`），兼顾操作确认感与录音专注度。

---

## 界面预览（待补充）

> 本地真机运行后可将截图放入 `docs/screenshots/` 并替换下方占位图。

| 新建项目 / 粘贴稿件 | 项目分镜列表（Miuix） | 暗色提词页 + 实时波形 | 打包分享弹窗 |
| :---: | :---: | :---: | :---: |
| `docs/screenshots/start.png` | `docs/screenshots/project.png` | `docs/screenshots/teleprompter.png` | `docs/screenshots/export.png` |

---

## 典型使用流程

1. **粘贴稿件**：填写项目名称，粘贴按空行分段的口播稿件，点击 **「创建项目并分镜」**。
2. **整理分镜**：在项目页按需逐镜编辑镜名与台词，或新增 / 删除分镜。
3. **逐镜录制**：点击进入提词页开始录制，实时观察波形；录错点 **「录错重录」**，满意可直接点底部大按钮 **「保存并下一镜」** 连续推进。
4. **打包分享给 Agent / 剪辑**：全部录完后返回项目页点击 **「打包分享」**，生成包含全部 `.m4a` 与 `全文稿件.txt` 的 `.zip` 并通过系统分享发送给你的剪辑工具或 AI Agent 工作流。

---

## 技术栈与构建要求

- **语言与框架**：Kotlin `2.4.20` · Jetpack Compose（BOM `2026.12.00`）
- **UI 组件库**：[Miuix](https://github.com/compose-miuix-ui/miuix) `0.9.4`（`top.yukonga.miuix.kmp:miuix-ui-android:0.9.4`）+ Material 3 兜底
- **构建工具链**：AGP `9.4.1` · Gradle `9.7.1` · JDK `17+`
- **Android SDK**：`minSdk = 26`（Android 8.0）· `compileSdk = 37.2` · `targetSdk = 37`
- **IDE**：Android Studio（支持 AGP 9.4+ 与 SDK 37.2 的最新版本）

### 本地编译步骤

> **Gradle Wrapper 说明**：本仓库不包含二进制 `gradle-wrapper.jar` 及启动脚本。使用 Android Studio 打开本工程根目录时会自动同步并拉取 Gradle `9.7.1`；如需在命令行使用 `./gradlew`，请先在本地已安装 Gradle 的环境中执行一次 `gradle wrapper` 生成 wrapper 文件。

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
  - `RECORD_AUDIO`：用于录制口播音频。
  - `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`（仅限 `maxSdkVersion="28"`，Android 8–9 写入共享目录使用；Android 10+ 通过 `MediaStore` 写入，无需存储权限）。
- **数据完全归你所有**：所有 `.m4a` 录音均保存在本机共享存储 `Music/Teleprompter/` 目录，可随时通过系统文件管理器直接访问或备份。

---

## License

本项目采用 [MIT License](LICENSE) 开源。

---

<a id="english"></a>

# PromptTake (English)

**PromptTake** is a minimalist, completely offline, account-free Android teleprompter and shot-by-shot audio recorder. Built with **Kotlin + Jetpack Compose + Miuix 0.9.4** (Xiaomi HyperOS-style UI library) in a single-Activity architecture, designed for voiceover creators, podcasters, and AI Agent post-production workflows.

## Features

- **Project Management & Blank-Line Shot Splitting**
  - Start screen features a pure-Canvas animated acoustic brand hero and live estimated shot count; name each project on creation (rename anytime), paste your script (one-tap clipboard paste), and automatically split paragraphs separated by blank lines into shots (`S01`, `S02`, ...).
  - **Per-shot editing**: edit individual shot names and scripts, add new shots, or delete shots with smooth `LazyColumn` `animateItem` reordering (audio files on disk are always preserved).
  - Animated circular completion ring and capsule progress bar track recorded progress smoothly.
  - Renaming a shot automatically renames its recorded `.m4a` file in sync.
  - **Close Project** resets the workspace back to the start screen while keeping all recorded audio files safely in shared storage.
- **High-Contrast Dark Teleprompter**
  - Dedicated dark high-contrast reading screen with `keepScreenOn`, top/bottom gradient edge fade masks, and a subtle eye-line guide, while main screens follow the system Light/Dark theme via Miuix `ColorSchemeMode.System`.
  - Smooth constant-speed auto-scroll compatible with manual touch scrolling, with smoothly interpolated persisted speed (15–150) and font size (24–64sp) controls.
  - Large bottom **Previous / Next Shot** touch targets (`64dp` height with spring press feedback) with directional horizontal shot slide transitions — tapping while recording automatically stops, saves the current shot, and switches to the adjacent shot.
- **Live Waveform & Fast Retakes**
  - Records `AAC` / `44.1 kHz` / `Mono` / `128 kbps` / `.m4a` directly into shared storage (`Music/Teleprompter/<shot>.m4a`).
  - Morphing **Mic ↔ Stop** record button with a low-opacity breathing halo while active, paired with a spring-interpolated red-to-amber gradient bar waveform (latest bar highlighted, smooth collapse-and-fade on stop), breathing record dot, and tabular (`tnum`) timer digits.
  - One-tap **Discard & Retake** mid-recording, **Overwrite Retake** for recorded shots, and built-in **Playback** with live progress.
- **One-Click Zip & Share (AI Agent Ready)**
  - Export all recorded `.m4a` files together with a structured UTF-8 transcript (`全文稿件.txt`, including project title, timestamp, per-shot status/unrecorded markers, and full text) into a `.zip` archive with a customizable filename (default `<ProjectName>-<yyyyMMdd>.zip`).
  - Saves to shared storage (`Music/Teleprompter/`, with automatic fallback to shared `Download/Teleprompter/` on Android 11+ Scoped Storage when non-audio MIME types are restricted in `Music/`) with a sleek top loading progress indicator, subtle haptic confirmation, and automatic system share sheet launch.
- **Non-Blocking Top Notifications & Unified Dialog Motion**
  - Spring-animated top banners auto-dismiss without blocking bottom controls, and all dialogs share a consistent `0.92 → 1` scale-and-fade entrance and reverse exit.

## Design & Motion

PromptTake's UI and motion system is designed to feel refined, tactile, and distraction-free during recording, with all timing and spring tokens centralized in `ui/Animations.kt` (`PromptMotion`):

- **Miuix HyperOS Aesthetic & Dual-Context Palette**: Home and project screens use Miuix `0.9.4` rounded cards, soft dividers, and system Light/Dark adaptation, while the teleprompter transitions into a dedicated low-glare dark viewport for effortless reading.
- **Restrained Spring Micro-Interactions**: Cards, primary actions, and the `64dp` Previous/Next shot buttons use calibrated springs (`dampingRatio 0.82–0.88`) with subtle `~0.97` press scaling and shape-matched highlight overlays applied on `graphicsLayer` so touch targets and layouts never shift.
- **Direction-Aware Navigation & Shot Transitions**: `Start ↔ Project` uses directional horizontal slide + fade, `Project ↔ Teleprompter` rises softly into view and settles downward on exit, and shot switching slides both the script and top bar header horizontally in sync while preserving each shot's scroll position during exit.
- **Scoped Waveform & Breathing Performance**: The 44-bar live waveform uses spring-interpolated heights read directly inside `Canvas` draw scope (avoiding full-screen recompositions), paired with isolated infinite transitions for the breathing record dot, button halo, and Canvas brand visual.
- **Restrained Haptics**: `LocalHapticFeedback` triggers only at four key milestones — recording start, save completion, shot switching, and zip export completion.

## Screenshots (Placeholders)

> Add screenshots locally under `docs/screenshots/` after testing on a device.

- `docs/screenshots/start.png` — New Project & Script Paste
- `docs/screenshots/project.png` — Shot List (Miuix UI)
- `docs/screenshots/teleprompter.png` — Dark Teleprompter & Live Waveform
- `docs/screenshots/export.png` — Zip & Share Dialog

## Workflow

`Paste Script` → `Auto-Split Shots` → `Record Shot-by-Shot` → `One-Click Zip & Share to AI Agent / Editor`

## Tech Stack & Build Requirements

- **Stack**: Kotlin `2.4.20`, Jetpack Compose (BOM `2026.12.00`), [Miuix](https://github.com/compose-miuix-ui/miuix) `0.9.4` (`top.yukonga.miuix.kmp:miuix-ui-android:0.9.4`), Material 3 fallback
- **Toolchain**: Android Studio (supporting AGP 9.4+ / SDK 37.2), JDK `17+`, AGP `9.4.1`, Gradle `9.7.1`, `minSdk = 26`, `compileSdk = 37.2`, `targetSdk = 37`
- **Gradle Wrapper Note**: Binary `gradle-wrapper.jar` is intentionally excluded from Git. Open the project in Android Studio to sync automatically, or run `gradle wrapper` locally if you need `./gradlew`.

## Privacy

- **100% Offline**: No `INTERNET` permission, no accounts, no analytics, no telemetry.
- **Local Shared Storage Only**: Recordings live in `Music/Teleprompter/` on your device and remain under your full control.

## License

Released under the [MIT License](LICENSE).
