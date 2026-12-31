# StegoTank 更新日志

版本号规则：正式版采用 `v1.0.x`，功能迭代期采用 `v0.1.x.beat`；每次发布的 APK 版本号都会迭代，Release 更新日志随版本记录。

---

## v1.0.65（测试版 · 2027-01-01）

修改：
- miuix 从 0.9.5-rc07 升到 0.9.5-rc08，适配新版图标命名（图标形状不变），顺带拿到新版弹窗键盘焦点和圆角描边绘制优化

---

Changed:
- Upgraded miuix from 0.9.5-rc07 to 0.9.5-rc08, adapted to renamed symbols (same icon shapes), and picked up dialog keyboard focus and squircle border rendering fixes

---

## v1.0.64（测试版 · 2026-12-30）

优化：
- 重做应用图标：蓝圆底与双方块居中对齐，白块内部加蓝色细描边、被重叠的角改成虚线，主题单色图标同步更新
- 首页和关于页里的图标同步换成新样式

---

Optimizations:
- Redesigned the app icon: centered blue disc and symmetric tiles with inner blue outlines and a dashed overlapped corner; monochrome themed icon updated to match
- Home and About in-app logos now use the new icon

---

## v1.0.63（测试版 · 2026-12-30）

优化：
- LSB 容量估算挪到后台计算，输入文字或选文件时不再卡顿
- 历史记录改为后台异步写盘并扩到 50 条，补齐 JPEG、文本、批量处理与隐写检测记录
- 隐写检测页不再常驻两份大图，分析时按需解码原尺寸、用完即回收
- 图夹核心协议补上单元测试，CI 构建前自动跑单测

增加：
- 从系统分享面板把图片发到 StegoTank，直接进入隐写检测并自动分析
- 检测结果可一键跳到对应模块（图夹 / LSB / RAC）并自动切到提取
- 各模块记住上次参数（位数、模式、算法档、RAC 质量与增强档位、幻影/光棱参数等）
- 桌面长按应用图标快捷方式：LSB 嵌入、隐写检测、图片混淆
- 启动时静默检查更新，有新版本时底栏「关于」显示红点并弹窗，设置页可关闭
- 随机密码按钮、全屏看图双指缩放与双击放大、自适应图标（含 monochrome 主题图标）

删除：
- 清理已废弃的 LsbHistory

---

Optimizations:
- Moved LSB capacity estimation to a background calculation so typing or picking files no longer stutters
- Unified history now saves asynchronously, keeps 50 entries and records JPEG, text, batch and detect actions
- Detect screen no longer keeps a second full-size bitmap in memory; decodes at original size only while analyzing and recycles right after
- Added unit tests for the Tujia core protocol; CI runs unit tests before building

Added:
- Share images from the system share sheet straight into Stego Detect with auto-analysis
- One-tap jump from detect results to Tujia / LSB / RAC extract
- Modules remember last-used options (bit depth, mode, algorithm, RAC quality/enhance tiers, phantom/prism params, etc.)
- App shortcuts on long-press: LSB Encode, Stego Detect, Image Scramble
- Silent update check at launch with a dot on About and a dialog; can be turned off in Settings
- Random password button, pinch/double-tap zoom in fullscreen viewer, adaptive icon with monochrome layer

Removed:
- Cleaned up the obsolete LsbHistory
---

## v1.0.62（测试版 · 2026-12-30）

优化：
- 二级页「嵌入 / 提取」等吸顶分段条去掉下面垫着的白色横条底板（含下沿羽化），改为纯悬浮分段胶囊，随顶栏折叠自然上移

---

Optimizations:
- Removed the white backing strip (and bottom fade) behind pinned mode segmented bars on secondary pages; the segmented pill now floats cleanly over content and follows the collapsing top bar
---

## v1.0.61（测试版 · 2026-12-30）

优化：
- 全部去掉预测性返回时的黑色阴影压暗遮罩，缩小滑出时露出的上一页保持原亮度不再变暗；推入新页面时的底层压暗也一并去掉（跟手缩放、推开位移与返回状态保留均不变）

---

Optimizations:
- Removed the black scrim overlay during predictive back (and page push); the previous page now stays at full brightness while the top card shrinks and slides away, with gesture geometry and state retention unchanged
---

## v1.0.60（测试版 · 2026-12-30）

删除：
- 移除首页「收藏」分组和功能行右侧的五角星收藏按钮（功能数量不多，没必要单独收藏），行尾恢复统一的右箭头；最近使用和搜索功能保留

---

Removed:
- Removed the Favorites section and the star button on home feature rows (too few modules to need favorites); rows now show the standard chevron again, while Recent and Search stay unchanged
---

## v1.0.59（测试版 · 2026-12-30）

增加：
- 新增深色模式，外观支持「浅色 / 深色 / 跟随系统」三档切换，状态栏与导航栏图标明暗自动跟随，重启后保留设置

优化：
- 分段切换条（主页与所有二级页顶部）统一换成 miuix 官方 TabRowWithContour，带选中胶囊滑动动画
- 开关设置行统一换成官方 SwitchPreference（整行可点、原生按压态）
- 外观模式、调色板样式、颜色规格、界面语言换成官方 WindowDropdownPreference 下拉选择，去掉手风琴打勾列表
- 设置页进度条换成官方 LinearProgressIndicator

修改：
- 全部输入框迁移到新版 TextField(TextFieldState) 接口，密码掩码改用 OutputTransformation

---

Added:
- Added dark mode with Light / Dark / Follow System options, automatic status/navigation bar icon contrast and saved preference

Optimizations:
- Switched segmented bars (home and all feature pages) to official TabRowWithContour with sliding indicator animation
- Switched toggle rows to official SwitchPreference and dropdown selections to official WindowDropdownPreference
- Replaced custom progress bar with official LinearProgressIndicator

Changed:
- Migrated all text fields to the TextFieldState API with OutputTransformation for password masking
---

## v1.0.58（测试版 · 2026-12-30）

优化：
- 更新 miuix 至 0.9.5-rc07，修复背景模糊接缝、弹窗系统栏颜色跟随主题、弹层退出时立即恢复背后触摸
- 更新 activity-compose 至 1.13.1、ZXing 至 3.6.0，以及 AGP 9.5.3 与 Gradle 9.9.4

---

Optimizations:
- Updated miuix to 0.9.5-rc07 for blur seam fixes, dialog system bar theme sync and smoother popup dismissal
- Updated activity-compose to 1.13.1, ZXing to 3.6.0, AGP to 9.5.3 and Gradle to 9.9.4

---

## v1.0.57（测试版 · 2026-12-26）

修改：
- 修复 LSB、JPEG、RAC、文本隐写、图夹二级页所有卡片叠在一起、挤成一团的问题（上一版切换容器少了纵向排列）
- 嵌入 / 提取切换保留自动回顶和文案、结果卡统一，去掉会导致重叠的整块淡入淡出动画

---

Changed:
- Fixed cards stacking on top of each other in LSB, JPEG, RAC, Text and Tujia pages
- Kept auto-scroll-to-top and unified hero/result cards when switching modes, removed the overlapping cross-fade wrapper

---

## v1.0.56（测试版 · 2026-12-24）

优化：
- 嵌入 / 提取统一成一整套体验：页首文案和徽标跟随当前模式，提取页不再继续讲怎么藏
- 切换模式改淡入淡出，并自动回到页面顶部、清掉上一模式留下的提示
- LSB、JPEG、RAC、文本隐写的上传卡与说明条统一用主题主色，去掉各页硬编码的紫 / 靛蓝 / 青蓝
- 提取结果改用和嵌入结果同款结果卡：标题、徽标、主操作、重置一应俱全，不再嵌入是小卡片、提取是整条红按钮
- 嵌入主按钮图标统一为 MagicClone，与提取的 Extract 对称

修改：
- 版本号递增到 v1.0.56（versionCode 132）

---

Optimizations:
- Unified the Encode / Decode experience across LSB, JPEG, RAC, Text and Tujia pages: hero copy and badges now follow the active mode
- Mode switches cross-fade, scroll back to the top and clear stale status from the other mode
- Upload stages and notes on these pages now follow the theme primary color instead of hard-coded purple / indigo / cyan
- Decode results now use the same result card as encode results (title, badge, primary action, reset)

Changed:
- Version bumped to v1.0.56 (versionCode 132)

---

## v1.0.55（测试版 · 2026-12-24）

优化：
- 二级页页首统一跟随主题色，卡片去掉多余灰框，与首页、设置页质感一致
- 修复「嵌入 / 提取」分段条滚动时背后透出下方文字和图片的问题
- 结果按钮末位不再被误标红；首页最近使用改为横向胶囊，功能重新按用途分组
- 批量队列取消按钮改用关闭图标，避免歧义

增加：
- LSB / JPEG / RAC / 图片混淆 / 幻影 / 光棱 / 批量队列支持直接调起系统分享结果图，无需先存相册
- LSB 结果新增「像素痕迹放大」，用热力色标出被改写的像素位置与占比
- 设置页新增「隐私与缓存」：密码记忆开关、清除已记住的密码、清理临时结果缓存

修改：
- 版本号递增到 v1.0.55（versionCode 131）

---

Optimizations:
- Subpage heroes now follow the app theme color with cleaner borderless miuix cards
- Fixed content showing through behind the floating Encode/Decode bar while scrolling
- Result action buttons no longer mis-color the last button red; compact recent strip and clearer home groups

Added:
- One-tap system share for LSB, JPEG, RAC, scramble, Phantom, Prism and batch outputs without saving to gallery first
- LSB result pixel trace map showing modified pixels and their ratio
- Settings Privacy & Cache section: password memory switch, clear saved password and temp cache cleanup

Changed:
- Version bumped to v1.0.55 (versionCode 131)

---

## v1.0.54（测试版 · 2026-12-24）

优化：
- 图夹 Pro 提取页支持从图片直链或含图网页载入原图，自动解析 og:image / img，仅接受 PNG / GIF 原图
- 表情包混淆新增快捷识别：读取剪贴板文本 / 图片或选择二维码图片，自动提取 4–6 位水印并直接查看
- 二维码识别增加小图放大与旋转重试，截图和横置二维码更容易识别

增加：
- 批量队列模块：最多 10 张图，支持 LSB / JPEG 批量嵌入同一载荷，或批量混淆 / 还原，逐张显示进度，可取消并全部保存
- 图夹网页链接解析（TujiaWeb）与表情包水印解析（BqbWatermark）

修改：
- 版本递增到 v1.0.54（versionCode 130）

---

Optimizations:
- Tujia Pro extraction can load originals from direct image URLs or pages containing images (og:image / img; PNG/GIF only)
- Sticker Obfuscator quick detect: read clipboard text/image or pick a QR image, extract a 4–6 char watermark and reveal it
- QR scanning retries with upscaling and rotation for small or sideways screenshots

Added:
- Batch Queue: up to 10 images, batch LSB/JPEG embedding or scramble/restore, per-item progress, cancel and save all
- Web link resolver for Tujia Pro and watermark parser for Sticker Obfuscator

Changed:
- Version bumped to v1.0.54 (versionCode 130)

---

## v1.0.53（测试版 · 2026-12-24）

优化：
- LSB 隐写新增低 1 位 / 低 2 位模式，低 1 位痕迹更轻，提取时自动识别
- LSB、JPEG 嵌入自动启用 GZIP 透明压缩（仅在更小时写入），文本类载荷容量更高
- LSB、JPEG、图夹 Pro 记住最近一次成功使用的密码，下次可一键填入
- 隐写检测支持单张 / 批量（最多 10 张）扫描，可复制或分享检测报告
- 首页新增搜索、收藏置顶与最近使用

增加：
- 文本隐写模块：零宽字符藏秘密，支持密码加密、自动压缩、复制与分享

修改：
- 版本递增到 v1.0.53（versionCode 129）

---

## v1.0.52（测试版 · 2026-12-24）

- **关于页检查更新：发现新版本改为弹窗**
  - 使用 miuix `WindowDialog`：标题显示版本号（预发布标注），摘要显示当前版本与发布时间
  - 正文展示清理后的 Release 更新说明（可滚动，最高 300dp），底部提供「下载 APK」「查看发布页」「稍后再说」
  - 检测到更高版本后自动弹出，移除关于页内嵌更新卡片
- **版本递增**：versionCode 128 / versionName v1.0.52

---

## v1.0.51（测试版 · 2026-12-24）

- **关于页「检查更新」改为应用内检测 GitHub Releases**
  - 新增 `core/UpdateChecker.kt`：请求 `api.github.com/repos/Gz3192019/StegoTank/releases`，跳过 draft，解析全部发行版并按数字段逐段比较版本号（`1.0.51 > 1.0.7`），选出线上最高版本；API 直连失败自动回退 `gh-proxy.com` / `ghfast.top` 镜像前缀
  - 点击「检查更新」后不再跳转浏览器：行内依次显示「正在检查更新…」→ 比较结果（发现新版本 / 已是最新 / 当前版本已高于线上 / 检查失败可重试）
  - 发现更高版本时在项目分组下方展开「发现新版本」卡片：显示版本号、发布时间、发布标题、更新说明（最多 8 行），并提供「下载 APK」（release 附件直链）与「查看发布页」两个显式按钮
- **版本递增**：versionCode 127 / versionName v1.0.51

---

## v1.0.50（测试版 · 2026-12-23）

- **修复匿名聊天室选线页界面异常**
  - 该页此前直接渲染滚动列，缺少统一的沉浸壳：没有不透明根背景、没有折叠玻璃顶栏与返回键，导致切换 / 预测性返回时透出下层页面，内容也从状态栏下方直接开始
  - 改为接入 `SuiteImmersivePage`：补全全屏不透明背景与点击拦截、折叠玻璃顶栏 + 返回按钮、状态栏与大标题区留白，弹窗 / 滚动折叠行为与其他二级页一致
  - 页首 Hero 标题改为「选一条最快的线路」，避免与顶栏大标题重复
- **版本递增**：versionCode 126 / versionName v1.0.50

---

## v1.0.49（测试版 · 2026-12-22）

- **表情包混淆新增「接口」模式：改版不再等人**
  - 模式条从两项扩展为「解密 / 制作 / 接口」，原布局与功能保持不变
  - **自动探测**：输入探测入口（默认 `https://bqb.qdqqd.com/`）→ 页面找 `bqb.js` → 解开 `\xNN` 转义与 `'+'` 拼接 → 提取表情包中转、沃丰凭证、沃丰 CDN、bqb-edge、欧普上传/索引、共轨 token/上传/域名、上报登记并重算 4 / 5 / 6 位解密候选模板；成功后自动保存并立即执行连通性检测，提示本次变化的项目
  - **手动附着**：所有核心地址、候选模板（每行一条，`{wm}` 占位）均可直接编辑；预设「重建模板」按当前前缀一键恢复默认候选顺序；欧普 / 共轨备用节点折叠在高级区域；「保存并立即应用」写入本地 SharedPreferences 长期保留，「恢复内置默认接口」一键还原
  - **接口连通性检测**：逐项检查 沃丰凭证 / 表情包中转 / 表情包 CDN / 沃丰 CDN / 索引查询，显示 ✓/✗ 与 HTTP 状态
  - 制作页「上传通道」卡片底部显示当前使用内置 / 自定义接口，并提供「接口设置」入口直达接口页
  - 解密、上传、复制到备用节点、封面登记全部改为读取已保存接口配置，自定义接口保存后立即生效
- **新增文件**：`core/BqbEndpointConfig.kt`（配置模型 + 持久化）、`core/BqbEndpointDetector.kt`（线上脚本探测 + 健康检查）
- **版本递增**：versionCode 125 / versionName v1.0.49

---

## v1.0.48（测试版 · 2026-12-22）

- **表情包混淆接口全面对齐线上 bqb.js（2026-12 新版）**
  - 上传：移除已失效的「智慧职教直传」与旧 icve 签名/上传链路；新增**沃丰直传（5 位水印，50MB）**为默认通道，**表情包中转（4 位水印，5MB）**切换为新地址 `bqbjk.caozhilou.cn`；两张通道上传成功后都会用同一水印在后台复制到备用节点（欧普 / 共轨）
  - 解密：候选地址改为新版顺序——4 位走 bqb-edge png/mp4 → 沃丰 CDN png/mp4 → 欧普索引；6 位走欧普索引 → 沃丰；其他（多为 5 位）走沃丰 png/mp4 → 欧普索引
  - 封面登记：`tc.qdqqd.com/url` 上报链接改为 bqb-edge / 沃丰 CDN 新地址
  - 二维码识别：原远端 ali-esa 接口已 404，改为本地 ZXing 离线解码（新增 zxing core 3.5.3 依赖）
  - 上传文件支持图片与视频（视频可抽帧显示缩略图），文件大小按通道上限校验；表单改为定长流式写入，避免 50MB 级文件重复拷贝
  - 页面提示同步：水印输入支持 4 / 5 / 6 位，上传通道文案更新为「沃丰直传 · 5 位」「表情包中转 · 4 位」
- **版本递增**：versionCode 124 / versionName v1.0.48

---## v1.0.47（测试版 · 2026-12-21）

- **修复二级页「嵌入 / 提取」按钮显示不全**：`FeatureModeBar` / `FeatureSegmented` 从 miuix `TabRow` 固定 42dp 高度改为基于 miuix `Button` 的自适应分段控件（外层浅灰容器 + 选中态主题主色实心胶囊 + 未选中态透明底），文字不再因高度不足被裁切；模式条容器高度同步调整为 68dp，滚动内容底部额外加上系统导航栏安全间距
- **修复所有页面顶栏提前展开**：新增统一的 `rememberSuiteCollapseState()`（覆盖二级页、主页、关于页）
  - 折叠进度改为通过 `onPostScroll` 累计**实际被内容消费的滚动位移**，不再拿手指原始位移硬算，到顶 / 到底过冲不会误触发
  - 加入滞回：内容离开顶部超过 18dp 立刻收起并模糊，只有真正回到顶部（≤ 2dp）才展开，中途往回滑一点不会再出现大标题提前弹出
  - 折叠与玻璃带强度使用 220ms / 260ms 缓动动画过渡，模式条位移改用 `graphicsLayer` 驱动，避免折叠动画每帧重组整页
- **版本递增**：versionCode 123 / versionName v1.0.47

---## v1.0.46（测试版 · 2026-12-21）

- **全新二级页设计系统 `FeatureUi`**：所有功能二级页面改用统一版式令牌（Hero 主题晕染头图 + 描边圆角卡片 + miuix `TabRow` 模式条 + miuix 分段选择 + miuix `Button` 多选网格 + miuix `Slider` / `Switch` / `TextField`）
- **修复 LSB 嵌入内容分段选中态反色**：`FeatureSegmented` / `FeatureModeBar` 选中态统一为主题主色实心胶囊 + 对比色文字，未选中为浅灰底，纯白默认主题下不再出现「选中更白、未选灰底」
- **全部功能二级页彻底重做布局**：
  - LSB / JPEG 隐写：模式条分嵌入 / 提取，大图载体舞台（LSB 含容量进度），嵌入内容 miuix 分段 + 加密卡 + 结果卡；JPEG 提取页新增所选隐写图解码预览
  - 图片混淆（Arnold）、幻影坦克、光棱坦克：Hero + 当前工作图/双图并排选择（可交换）+ miuix 多选网格与滑块分组 + 结果预览卡（幻影坦克支持白/黑底切换预览）
  - 隐写检测：待检测图舞台 + 诊断结论卡（等级徽章、两列指标卡、JPEG DCT 指标、可疑线索框）+ 重新检测
  - 表情包混淆：模式条分解密 / 制作，miuix 分段切换上传通道，图片/视频结果卡与 OCR 输出统一
  - RAC 图隐：封面 / 秘密图双图选择、容量评估进度、封面增强 miuix 网格（自定义尺寸内联输入不再弹窗）、画质容量滑块与自定义参数、通道模拟 6 档缩放 / 7 档质量网格、受攻击图与恢复秘密图结果卡
  - 图夹 Pro：Hero + 模式条，封面舞台、隐藏文件列表（逐个移除 / 清空）、加密与外观卡、提取结果文件列表（逐个保存 / 分享 / 文本预览 / 复制 / 全部保存）
  - 匿名聊天区：Hero + miuix 线路列表卡片、延迟徽章、最快线路推荐与重新测速
  - 历史记录：分类筛选改用 miuix `TabRow`，记录卡片改用 miuix `Card` + 徽章
- **版本递增**：versionCode 122 / versionName v1.0.46

---## v1.0.45（测试版 · 2026-12-21）

- **miuix 升级 0.9.5-rc06**：`miuix-ui` / `miuix-blur` / `miuix-icons-symbol` 全部跟进本地最新 rc06（导航栏 insets 统一、玻璃阴影与模糊修复、backdrop 自采样防护）
- **纯白主题按钮可读性修复**：幽灵按钮由「白卡底 + 主题字」改为主题色 10% 淡底 + 16% 描边 + 主题色字（浅色主色自动转墨字）；主按钮禁用态由浅灰底白字改为浅灰底中灰字，不再糊成一片
- **上传选图卡面增强**：未选图占位由纯白无边界改为整块主题色淡染渐变卡面 + 26% 描边 + 卡片外框留白，图标底座放大到 52dp，「＋」与标题在纯白背景下清晰可辨

---
## v1.0.44（测试版 · 2026-12-21）

- **新增「默认」纯白主题并设为默认**：主题色板第一位加入白色「默认」色块；白瓷底 + 纯白卡片 + 墨黑主色，独立于 Monet 偏色，染色强度只压灰不凭空染色。旧版自动落盘的默认澎湃蓝会一次性迁移为纯白，用户主动选过的其它颜色保持不变
- **选图卡「＋」改为 miuix 原生图标**：二级页所有 `SuitePickCard` 的自绘「＋」文本替换为 miuix `Add` 图标 + 主题色轻染圆角底座，默认白色主题下自动转墨色，全部上传 / 选图入口统一视觉
- **关于页参考 HyperCeiler 重做**：
  - 顶部品牌 Hero（图标 + 名称 + 标语 + 版本胶囊），滚动时图标随滚动收拢
  - 新增「本机设备」卡：自动读取设备名、型号、Android 版本与 HyperOS / MIUI 系统版本
  - 新增「项目与支持」分组：GitHub 仓库、检查更新、问题反馈、开源许可（GPL-3.0-or-later）
  - 保留开发者、功能开源出处、技术支持、软件说明与版权页脚，分组之间加入 miuix 分割线，全部使用 miuix 图标
- **自绘符号收尾**：设置页三处展开箭头与历史页行尾箭头由文本符号替换为 miuix `ChevronForward` 图标（带旋转动画），界面不再混用自绘符号

---
## v1.0.43（测试版 · 2026-12-21）

- **全量迁移 miuix 原生文本组件**：全部 12 个二级页与 SuiteUi 公共组件中约 100 处 `BasicText` 全部替换为 miuix `Text`（沿用澎湃OS 文本样式管线与内容色合并逻辑），不再混用 Compose 基础文本
- **输入框全部改为 miuix TextField**：统一输入框 `SuiteTextField`（各模块密码 / 文本 / HEX 输入）、RAC 数字输入框、设置页 HEX 颜色输入框均改为 miuix 原生 `TextField`（浮动标签 / 占位、圆角、聚焦描边、光标、密码显示切换走 miuix 渲染）
- **开关改为 miuix Switch**：公共 `SuiteSwitch` 由自绘轨道滑块替换为 miuix 原生 `Switch`（folme 弹簧、按压变形与无障碍语义），设置页所有开关自动升级
- **清理自绘残留**：删除全部 `BasicText` / `BasicTextField` 调用与导入，界面文本、输入、开关、卡片、按钮全面统一到 miuix 设计语言

---
## v1.0.42（测试版 · 2026-12-21）

- **二级页统一「历史」入口**：LSB / JPEG / RAC 图隐 / 图夹 Pro / 光棱 / 幻影 / 图片混淆 / 表情包 / 隐写检测的顶栏右侧统一新增主题色胶囊「历史」按钮，直接进入统一历史页；LSB 首页里单独的历史卡片随之移除，各页结构一致
- **隐写检测结果页重构**：原来一整段 12sp 小字改为「判定标题 + 彩色判定胶囊 + 两列指标磁贴」（bit0 / bit1 相同率、LSB 卡方、分通道、Alpha、灰度、JPEG DCT 系数与零系数占比、载荷长度），异常项自动用警示色高亮；可疑线索独立成警示色卡片逐条列出，结果更易读
- **历史页分类筛选**：新增「全部 / 生成 / 提取 / 保存」分段筛选，按动作归类（嵌入·混淆·上传·本地 → 生成；提取·还原 → 提取；保存 → 保存），空分类有独立空态；筛选状态可保存
- **聊天页配色语义化**：线路延迟分级颜色统一使用语义色令牌（SuWarn / SuDanger / SuSub）

---
## v1.0.41（测试版 · 2026-12-19）

- **软键盘避让**：`SuiteImmersivePage` 内容区统一加 `imePadding()`，Manifest 增加 `windowSoftInputMode="adjustResize"`；设置页 HEX 输入框、各模块密码 / 文本输入框和底部操作按钮都能滚到键盘上方，不再被输入法遮住（顶栏与吸顶分段条保持固定）
- **历史页缩略图性能**：缩略图解码改为 `produceState + Dispatchers.IO` 异步加载，LRU 缓存上限 64，打开历史页或滚动时不再在主线程同步解码造成卡顿
- **历史缩略图清理**：`UnifiedHistory` 超出 20 条裁剪记录时同步删除不再被引用的旧缩略图文件，长期使用不再累积垃圾文件
- **历史无缩略图记录交互修正**：没有缩略图的记录不再显示无效的「›」箭头，也不会出现点了没反应的假可点击态
- **LSB 提取文字一键复制**：提取出的文本卡片右上角新增「复制」按钮，点击写入系统剪贴板并给出状态提示

---

## v1.0.40（测试版 · 2026-12-19）

- **整条路由栈常驻组合**：二级页压栈时不再销毁上一页的 Compose 状态，只是隐藏绘制；返回或预测性返回缩小时，上一页的输入内容、已选图片 / 处理结果、表单开关、滚动位置都原样保留并直接露出（此前只有部分 `rememberSaveable` 字段能恢复，普通 `remember` 的图片与输入仍会丢）
- **隐藏页零绘制开销**：非顶层页面仅在转场 / 预测性返回时参与绘制（静止时 `alpha=0`），深层页面完全不参与绘制；主页模糊采样层也只在主页可见时挂载，避免后台持续采样
- **历史页自动刷新**：`UnifiedHistory` 增加响应式 `revision`，历史页常驻组合后，从任何模块新增 / 清空记录返回历史页都会即时更新，不再停留在旧列表
- **关于页返回逻辑**：在主页「关于」tab 按系统返回键先切回「功能」tab，而不是直接退出应用

---

## v1.0.39（测试版 · 2026-12-19）

- **修复「取色算法」几乎无效**：此前调色板样式（Vibrant / Expressive / Rainbow / Fruit Salad / Monochrome）与颜色规格（Spec 2021 / 2025）算出的 Monet 配色只用在描边 / 分割线 / 滑轨三处，而且与主题色混合后仅占 8%–33%，主色、背景、卡片全部被自有公式覆盖，切换算法几乎看不出变化
- **取色算法真正接入主题引擎**：强调色改由 Monet 主色派生（保留各算法带来的色相偏移与饱和度差异，Monochrome 正确变灰，Vibrant 更鲜艳，Expressive / Rainbow / Fruit Salad 色调明显不同）；背景、卡片、高亮卡片、分段条底色混入 Monet 中性色板（55% 权重），同时保留瓷白底与染色强度滑杆
- **默认品牌外观保持**：澎湃蓝 + Tonal Spot 仍保留原品牌亮蓝，仅底色/卡片轻微跟随中性色板
- **设置页提示**：Rainbow / Fruit Salad / Monochrome 不支持 Spec 2025 时，摘要与实际生效规格统一显示为 Spec 2021，并给出自动回退提示

---

## v1.0.38（测试版 · 2026-12-19）

- **预测性返回手势重写**：按 REmusic / 旧版 SetGo 的 `CrossActivityPredictive` 几何完整移植到自建导航栈：跟手期间顶层页缩放至 0.68、沿手势方向推开 26% 屏宽、随手指上下缓出漂移且保持不透明；支持左右边缘手势方向
- **返回时露出真实上一页**：跟手 / 退场期间底层改为真正的返回目标页（不再是空白背景），上一页滚动位置同时恢复；松手提交后以 `FastOutExtraSlowIn` 滑行到站（时长 190–380ms 自适应）、尾部 35% 才淡出；中途取消弹性回弹
- **Android 14+ 才启用进度流**：低版本系统回退为普通 `BackHandler` 一次性返回，避免旧系统手势进度异常
- **底栏归位主页图层**：悬浮玻璃底栏并入主页图层，推入二级页时被新页滑入覆盖，预测性返回缩小时随主页一起透出，去掉单独显隐动画造成的割裂感

---

## v1.0.37（测试版 · 2026-12-19）

- **二级页面统一视觉语言**：建立 `SuiteUi` 公共设计组件（`SuitePageColumn` / `SuiteTextField` / `SuitePillButton` / `SuiteStatusText` 与语义色 `SuDanger` / `SuSuccess` / `SuWarn`），统一页边距、12dp 卡片间距、84dp 底部留白、输入框圆角与高度、状态文字与选图卡配色
- **全部二级页接入统一规范**：LSB / JPEG / RAC / 图夹 Pro / 光棱 / 幻影 / 图片混淆 / 表情包 / 检测 / 聊天区 / 历史 / 设置全部对齐同一套卡片、输入框、按钮、状态行与配色；LSB / JPEG / 光棱 / 表情包 / 图夹的分段切换条统一吸顶固定在顶栏下方
- **恢复预测性返回手势**：`AppShell` 改用 `PredictiveBackHandler`，返回手势跟随手指进度缩放 / 右移当前页并带圆角裁切，松手取消自动回弹，提交后完成出栈
- **修复返回后位置重置**：路由栈改为带唯一 id 的 `NavEntry`，配合 `rememberSaveableStateHolder` 为每个路由与首页 tab 保存可保存状态；二级页返回后上一页的滚动位置、列表位置与顶栏折叠状态不再重置（首页 / 关于页顶栏折叠状态同步改为可保存）
- **细节统一**：重置按钮、错误提示、检测等级、历史动作标签统一使用语义色；主题摘要卡圆角、诊断日志按钮与状态提示对齐公共组件

---

## v1.0.36（测试版 · 2026-12-19）

- **图夹 Pro 引擎加固**：嵌入增加 96MB 隐藏体量上限与分阶段回调；写入后自动回读原始 payload 逐字节自检，自检失败立即报错不落盘
- **图夹兼容性**：PNG 扫描线大小改按位深 / 颜色类型精确计算，支持 Adam7 隔行 PNG；解压加入 512MB 防爆上限
- **图夹界面**：真实阶段进度提示；密码输入支持显示/隐藏 + 二次确认；EXIF 方向自动校正，转 PNG 时清除 GPS 等隐私元数据；GIF 封面的水印输入禁用并提示；生成结果与提取文件支持系统分享（FileProvider）、提取文本支持一键复制
- **EXIF / 大文件保护**：封面与伪装图读取改为分块限流（单文件上限 128MB），误选超大文件不再直接 OOM
- **隐写检测接入图夹结构检测**：直接识别 PNG IDAT 尾部附加 / iTXt 标记 / GIF `STEGDATA V6`，无需密码即可给出「确定」判断并显示结构细节
- **统一历史**：图夹嵌入 / 提取结果纳入统一历史，支持点击缩略图回到图夹作为封面；历史页新增「图夹 Pro / 夹 / 提取」标签
- **文档**：README 功能列表与隐私说明更新为各模块加密现状（PBKDF2 + AES-256-GCM、图夹 PRO AES-256-GCM），修正过期的「仅 LSB 加密」描述

---

## v1.0.35（测试版 · 2026-12-19）

- 重做嵌入 / 提取分段切换条（统一 `SuiteSegmentedSwitch`）：选中项改为**实心主题色药丸 + 自动对比文字 + 加粗 + 平滑颜色过渡**，解决部分主题色（浅色 / 白瓷色）下选中态与背景几乎无差别、看不出当前在嵌入还是提取的问题
- 覆盖 RAC 图隐、图夹 Pro，以及共用 `SuiteModeSwitch` 的 LSB / JPEG / 光棱 / 表情包制作页，六处切换条状态保持一致且高辨识

---
## v1.0.34（测试版 · 2026-12-19）

- 图夹 Pro 全面重写为**原生本地引擎 + Compose 界面**，不再依赖网页 / WebView 与网络：打包隐藏、解包提取全部离线完成，算法与 tujiapro.com 现行版本互通
- 图夹引擎 `TujiaTank`：支持 PNG（IDAT 扫描线尾部附加 + iTXt `Software` 标记）、GIF（`STEGDATA V6` Application Extension）两种通道，多文件任意类型打包，JPG/WebP 封面自动转 PNG
- 图夹 PRO 密码加密与站点一致：PBKDF2-HMAC-SHA256（salt `xcn2025`、10 万轮，UTF-8 原始密码字节）→ AES-256-GCM，12B IV + 16B tag，中文密码逐字节对齐 WebCrypto（已用对照向量验证）
- 图夹界面按 miuix / REmusic 风格重做：顶栏下方「打包隐藏 / 解包提取」分段条、玻璃卡片、PNG 可选水印、结果预览、提取文本文件点按预览、单文件 / 全部保存到 `Download/图夹`
- 移除已无用的 `TujiaWebActivity`、`TujiaConstants` 与 `assets/tujia` 离线站点资源（约 780KB），APK 体积减小

---
## v1.0.33（测试版 · 2026-12-19）

- 修复 RAC 图隐页「嵌入 / 提取」分段切换条与顶栏大标题重叠的问题：附加条静止时改为排在顶栏大标题区下方，随滚动折叠平滑上移到折叠栏下沿
- RAC 图隐页内容顶部留白同步加大，嵌入/提取面板不再被分段条遮挡

---
## v1.0.32（测试版 · 2026-12-19）

- 图片混淆重构：**新增「小番茄」模式**，与网络在线小番茄混淆/解混淆逐像素互通（Gilbert 曲线 + 黄金分割偏移，免密钥）
- 图片混淆重构：**兼容 PicEncrypt / ybzj 五种模式**——方块混淆（32×32，字符串密钥）、行像素（字符串密钥）、全像素（字符串密钥）、行模式（逻辑斯蒂混沌，小数密钥）、行列混淆（行列双重混沌，小数密钥），算法与密钥与网页版/原版一致即互通
- 图片混淆界面重排为小番茄 + 五种网络标准算法 + 排序/种子随机；切换算法自动填入默认密钥示例
- 图夹网页修复：**内置完整离线版图夹 Pro 站点资源**（HTML/JS/CSS/封面，约 360KB），WebView 通过虚拟 https 源从 assets 加载，不再依赖外网或原站存活；同时在浏览器兜底按钮中保留在线版入口
- 图夹页面修复原生顶栏被 WebView 覆盖的问题；外链改由系统浏览器打开

---
## v1.0.31（测试版 · 2026-12-19）

- 安全升级：**新增统一加密层 SuiteCrypto**——新写入内容改用 PBKDF2-HMAC-SHA256（12 万轮 + 16B 盐）派生密钥 + AES-256-GCM（12B nonce + 16B tag），具备完整性校验；旧版 AES-128-CBC 格式保留读取兼容（LSB / JPEG / 图隐等加密载体），旧图仍可正常解出
- 性能：**图隐引擎 Tuyin 全面去分配化**——DCT/IDCT 扁平数组零分配、色彩重建 `reconstructRgbPacked` 零分配、Ruler 采样表预计算、嵌入提取复用缓冲、RS 纠错预计算与全零快速路径、重复位改多数表决提升抗噪
- 性能：**LSB / JPEG 隐写引擎重写热路径**——LSB 逐字节状态机位读写 + Long 长度校验防溢出；JPEG 复用 DCT 缓冲、消除系数装箱与每块分配、Huffman 改 canonical 数组解码、支持 4:2:0 / 4:2:2 / 4:4:4 通用解码、加固截断 / RST 处理
- 性能：**像素混淆 / 镜像 / 棱镜 / 阿诺德等引擎减少每像素临时数组分配**、计数器排序 O(n) 替代排序
- 修复：JPEG 隐写页的载体容量改为后台线程计算并缓存，避免在主线程跑整图 DCT 造成卡顿；容量提示与进度统一计入加密开销
- 文案：LSB / JPEG 密码提示更新为「PBKDF2 + AES-256-GCM」

---
## v1.0.30（测试版 · 2026-12-19）

- 修复：**切换「功能 / 关于」tab 时底栏玻璃与指示块来回闪烁**——此前底栏放在两个页面内部，Crossfade 时两套玻璃底栏叠加淡入淡出、指示块各自重放；现将采样层与 [SuiteGlassNavBar] 提升到外壳层（单实例、状态连续），指示块以液态弹簧平滑滑到新位置，页面转场不再重建成两套底栏
- 修复：切到二级页时底栏改为淡出 + 轻微下滑隐藏，返回主页淡入
- 变化：跨 tab 共享同一 LayerBackdrop，仅当前激活页写入采样层，避免双页同时录制导致底栏采样内容跳变

---

## v1.0.29（测试版 · 2026-12-19）

- 升级：**miuix 全栈 0.9.5-rc05**（`miuix-ui` / `miuix-blur` / `miuix-icons-symbol`）+ Compose Multiplatform 1.13.0 + 系统图标 Symbol 化
- 重写：**顶栏改为 REmusic 式渐进模糊渐变**——`progressiveTextureBlur` 真实模糊下层滚动内容，滚动时大标题收缩、模糊带按滚动距离羽化；无模糊能力时回退 17 停点 smootherstep 实色渐变
- 重写：**悬浮底栏改为真采样玻璃**——底栏毛玻璃直接采样下层内容并混合主题色、描边、圆角胶囊指示块 `folmeSpring` 弹性动画
- 重写：**主题交互对齐 REmusic**——Monet 引擎派生整套色板 + 9 色预设 + 自定义 HSV 色轮 / HEX + 染色强度 + 取色算法，切换主题时 480ms 颜色平滑过渡
- 新增：设置页玻璃参数（开关 / 模糊半径 / 通透度）、滑动过渡开关等可调项
- 重构：**移除 miuix-nav / kotlinx-serialization / Parcelize**，改为自建返回栈（字符串编码可恢复）+ `AnimatedContent` 方向感知转场 + 双 tab `Crossfade`
- 重写：主页 / 关于页 / 全部功能页统一接入 `SuiteImmersivePage` 沉浸壳与 `LocalSuiteTopInset`
- 瘦身：Release + R8 + 资源收缩，APK 约 **3.15MB**
- 已知：`BasicTextField` 旧重载有弃用告警（不影响功能）；无真机环境，仅完成编译与 release 打包验证

---

## v1.0.26（测试版 · 2026-12-18）

- 重写：**前端 UI 全面改用 miuix 原生组件**——主页 `TopAppBar` 大标题随滚动折叠 + 分组 `Card/BasicComponent` 列表；关于页、设置页同款结构
- 重写：**外壳导航**——自绘玻璃悬浮导航栏换成 miuix `NavigationBar`（功能 / 关于双 tab），二级页仍保留 `NavDisplay` 跟手返回
- 重写：`SuiteMainButton` → miuix `Button`、`SuiteGhostButton` → miuix `TextButton`、`SuiteModeSwitch` → miuix `TabRow`，9 个功能页无需改动即换控件
- 优化：顶栏标题不再逐帧测量文本（缓存基准宽度按字号缩放），滚动更稳
- 优化：主页头像改用 `painterResource` 直读，不再绕 Coil 图片管线
- 修复：未知功能 id 进入二级页会抛异常（`first{}` → `firstOrNull` 兜底）
- 修复：清理旧版自绘主页/关于页遗留代码约 500 行

---

## v1.0.7（正式版 · 2026-10-26）

- 新增：**LSB 卡方检测（Westfeld）**——RGB 三通道低位分布卡方检验，识别顺序 LSB 嵌入；自然图与嵌入图 p 值分离度高（实测自然 0.018 vs 嵌入 0.971）
- 新增：**JPEG DCT 卡方检测**——DCT 幅值相邻对（2k,2k+1）频次配对卡方检验，识别 JSteg 嵌入（实测自然 0.000 vs JSteg 0.633）
- 新增：**RAC 强证据检测**——8×8 网格三通道同步率 + 跳变幅度中位数联合判定，与格式无关（JPEG/WEBP 压缩伪影同步率低、幅度小，不会误报；真 RAC 图即使存为有损格式仍保留同步大幅调制痕迹），检测结果可直接给出「确定」级判定
- 优化：检测分析改用**原尺寸像素**（此前大图被缩放到 2048 长边，双线性插值抹平 RAC 8×8 网格痕迹导致漏检）
- 优化：**低分辨率样本保护**——图像过小时卡方统计不可靠，显示「样本不足」提示而非误判（LSB 像素 <8192 / 窗口 <2048、DCT 块 <512 / 窗口 <64 不判定）
- 优化：RAC 分块检测样本下限（<200 边界样本不判定），低像素图不再出现 RAC 误报

---

## v1.0.5（正式版 · 2026-09-27）

- 优化：**预测性返回动画全面重调**——修复返回结束瞬间二级页"放大跳帧"、系统震动触发时页面闪烁/直接透明的问题；松手后卡片保持大小沿手势方向快速滑出（二次加速、80% 屏宽离场），退场干脆不拖尾
- 优化：**深色模式锁定浅色**——App 不再跟随系统深色，始终保持瓷白底 + 主题色染色（本产品特色）
- 调整：设置页移除「嵌入历史」入口（LSB 页保留入口）

---
---

## v1.0.4（正式版 · 2026-09-27）

- 新增：**LSB 隐写**——把文字或任意文件藏进 PNG 像素末 2 位（RGB 三通道共 6bit/像素），支持可选 AES 加密；提供实时容量进度池提示，超出容量变红
- 新增：**隐写检测**——扫描图片判断是否疑似藏入数据，多维度检测（LSB 魔数 / LSB 位流随机化 / 幻影 alpha 通道 / 光棱对比 / RAC 分块痕迹），结果分级「确定 / 疑似 / 未发现」，仅作判断提示不保证精确
- 新增：**嵌入历史**——自动记录每次 LSB 嵌入（时间 / 类型 / 内容 / 大小 / 是否加密），最多 50 条，可查看全文与清空；LSB 页与设置页均有入口
- 优化：LSB 检测补查第 1 位并分通道统计（R/G/B），对 2-bit 嵌入的命中率提升
- 优化：幻影通道检测修复 alpha 解码丢失问题，灰度幻影图可准确识别
- 优化：光棱高对比误报收紧（改为亮度两极聚集判据）
- 优化：LSB 提取模式新增「重置」按钮

---

- fix：切换语言后 RAC、幻影坦克二级页及关于页文案不变的问题
- 全 App 界面文案（按钮 / 卡片 / 提示 / 关于页 / 各二级页）接入三语机制（简体 / 繁体 / 英文），语言切换全局生效
- 修正繁体翻译用词（表图 / 光稜坦克等）

---

## v1.0.2（正式版 · 2026-09-26）

- 设置页「语言」行优化：改为点击展开选项列表，交互更直观

---

## v1.0.1（正式版 · 2026-09-26）

- fix：RAC 输出图片大于 20MB 后崩溃的问题

## v1.0.27（2026-12-18）

- 安装包体积从 43.22MB 降到 3.19MB（release + R8 + 资源收缩，dex 41MB → 2.85MB）
- 移除 material3 / material-icons-core / coil-compose 依赖，改用 miuix 图标、自绘进度条、本地图片解码
- 图夹：修复文件选择器 accept 非法导致页面卡死；主框架加载失败显示错误页；新增页内「日志」查看/复制崩溃日志
- 其它：UA 去掉 wv 标记；前端 JS 报错写入 crash.log

## v1.0.28（2026-12-18）

- 详情页顶栏全部重做（10 个功能页一次生效）：miuix 圆形返回按钮 + 真箭头图标，标题随滚动从 26sp 收到 17sp 并居中，顶栏背景由透明渐入实色，底部压一条发丝分隔线
- 底栏改成澎湃 OS 3 风格的浮动胶囊导航（FloatingNavigationBar + FloatingNavigationBarItem，28dp 圆角 + 阴影），内容从胶囊下方透出
- 首页：大标题中文「图隐套件」+ 收起后显示 StegoTank，首屏横幅改主题色渐变（应用图标 + 能力胶囊）
- 配色校准：背景 #F7F7F8 微染主题色（3.5%），卡片白 + 主题色 10%（原 18% 偏重），标题 #141417，副标题 #7C7C82，分段控件 #F0F0F3
- 版本 versionCode 104 / v1.0.28，release + R8，安装包 3.19MB
