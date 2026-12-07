# KernelSU Theme Store (KernelSU 主题商店)

> 基于 LSPosed / DexKit 的 KernelSU 独立主题商店与深度外观定制模块（包名：`com.ksu.bainiao`，当前版本：`1.0.1`）。
>
> **完全免费、用爱发电制作与维护，严禁任何形式的倒卖、付费代下或二次打包售卖。**

---

## 核心特性

### 1. 主题商店与本地库管理
- **多镜像源切换**：支持国际主站及大陆多线镜像，自动回退拉取主题目录。
- **筛选与搜索**：支持按关键词（名称 / 作者 / 标签）搜索，支持「未下载」、「最近更新」、「明暗自适应」筛选。
- **批量下载与状态标识**：商店卡片自动标记「使用中」与「已下载」；支持多选批量下载（仅保存不应用）及单主题「仅下载」/「直接应用」。
- **本地主题导入**：支持从本地导入 `.ksutheme` / `.zip` 主题包，支持分项独立还原（色彩、文案/渲染、壁纸、卡片、底栏/氛围、字体、交互/平板）。

### 2. 多引擎渲染模式（Miuix / Material 3 / COUI）
- **独立渲染配置**：选择 `Miuix`、`Material 3` 或 `COUI (ColorOS 17)` 时，自动展开对应渲染引擎的专属参数（Monet 动态取色、`PaletteStyle`、实时模糊、悬浮底栏、液态模糊、平板侧边栏等）。
- **COUI 视觉与图标注入**：内置全套 COUI 风格矢量图标（首页/授权/模块/设置底栏图标、工作状态、SELinux、版本/指纹/机型等）与样式差异注入，原版 KernelSU 即可体验完整 COUI 视觉风格。

### 3. 壁纸、卡片与全屏粒子特效
- **壁纸定制**：支持静态壁纸、跟随动态壁纸（Wallpaper Engine / 系统壁纸）、深浅色双壁纸切换、4 页面独立壁纸（主页/授权/模块/设置）、视差滚动与条纹/倾斜 3D 光栅壁纸。
- **卡片与遮罩控制**：自定义状态卡片背景图、不透明度、模糊强度、背景遮罩明暗、饱和度与对比度。
- **全屏粒子特效**：内置全屏樱花飘落 / 雪花飘落效果，支持自由调节粒子数量、飘落速度与粒子大小。

### 4. 底栏、装扮、字体与交互增强
- **在线装扮库 & 本地震动提取**：支持提取装扮中的底栏图标、顶部氛围图与底栏背景条，支持调节图标缩放与胶囊滑块颜色/透明度。
- **自定义文案与字体**：支持自定义主页标题、工作状态文字、底栏 4 个标签名，支持导入 `.ttf` / `.otf` 字体、字重（300~600）、文字颜色与缩放。
- **平板适配与手势**：支持手机/平板自适应缩放、预测性返回、页面侧滑返回、主页左右滑动拦截模式、设置页左滑快捷进入 LSPosed。
- **实时预览**：设置首页内置实时交互预览卡片，所见即所得。

---

## 界面预览

| 主题商店 | 设置与实时预览 |
| :---: | :---: |
| ![主题商店](docs/screenshots/store_main.jpg) | ![设置与实时预览](docs/screenshots/settings_preview.jpg) |

| 渲染模式与自定义文案 | Miuix 专属渲染配置 |
| :---: | :---: |
| ![渲染模式与自定义文案](docs/screenshots/render_texts.png) | ![Miuix 专属渲染配置](docs/screenshots/miuix_config.png) |

| 背景与状态卡片设置 | 光栅壁纸与卡片参数 |
| :---: | :---: |
| ![背景与状态卡片设置](docs/screenshots/background_card.png) | ![光栅壁纸与卡片参数](docs/screenshots/wallpaper_effects.png) |

| 全屏粒子特效与裁剪 | 底栏装扮与在线装扮库 |
| :---: | :---: |
| ![全屏粒子特效与裁剪](docs/screenshots/particles_crop.png) | ![底栏装扮与在线装扮库](docs/screenshots/skin_library.png) |

| 底栏图标与胶囊滑块 | 平板适配、字体与手势 |
| :---: | :---: |
| ![底栏图标与胶囊滑块](docs/screenshots/bottombar_capsule.png) | ![平板适配、字体与手势](docs/screenshots/tablet_gestures.png) |

| 字体预览与分项独立还原 |
| :---: |
| ![字体预览与分项独立还原](docs/screenshots/details_reset.png) |

---

## 使用说明

1. 安装 **KernelSU 主题商店**（`com.ksu.bainiao`）。
2. 在 **LSPosed 管理器** 中启用本模块，默认推荐作用域：
   - `me.weishu.kernelsu` / `me.weishu.kernelsu.pr`（必需）
   - `com.android.shell` / `org.lsposed.manager`（可选，仅用于 LSPosed 页面滑动返回手势）
3. 在主题商店内下载或配置外观后，**强行停止并重启 KernelSU** 即可生效。

---

## 贡献者与致谢

- **[@bainiao0706](https://github.com/bainiao0706)** — 作者 / 主导开发（[酷安个人主页](https://www.coolapk.com/u/34045139)）
- **[@SukiSU-Nova](https://github.com/SukiSU-Nova)** — 核心灵感与主题生态参考
- **[@ItosEO](https://github.com/ItosEO)** — COUI 视觉风格与交互细节参考（[酷安个人主页](https://www.coolapk.com/u/3287595)）

---

## 免责声明

本模块仅用于个人设备界面美化与技术学习交流，不对因不当操作、系统环境差异或第三方主题资源引起的界面异常或数据问题承担任何责任。软件完全免费，严禁一切商业售卖与倒卖行为。
