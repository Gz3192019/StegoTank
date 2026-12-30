# StegoTank

> 把秘密藏进一张图片 —— 图片隐写算法聚合的原生 Android 应用。

StegoTank 是一个把 **LSB 隐写 / JPEG 隐写 / RAC 图隐 / 图夹 Pro / 文本隐写 / 幻影坦克 / 光棱坦克 / 图片混淆 / 表情包混淆 / 批量队列** 等图片隐写与混淆算法整合进一个原生 Android 应用的聚合项目。所有处理均在本地完成，图片不会上传到任何服务器（表情包混淆使用网络公共资源模板除外；图夹网页载入仅在用户主动粘贴链接时联网抓取原图）。

算法与实现致敬以下上游项目：

| 模块 | 上游项目 | 原作者 |
| --- | --- | --- |
| LSB 隐写 | [RobinDavid/LSB-Steganography](https://github.com/RobinDavid/LSB-Steganography) · [aagarwal1012/Image-Steganography-Library-Android](https://github.com/aagarwal1012/Image-Steganography-Library-Android) | Robin David · aagarwal1012 |
| RAC 图隐 | [rac-hide](https://github.com/tuoPzf/rac-hide) | [tuoPzf](https://github.com/tuoPzf) |
| 光棱坦克 | [Mirage_Decode](https://github.com/TankFactory/Mirage_Decode) | TankFactory |
| 幻影坦克 | [Mirage_Colored](https://github.com/TankFactory/Mirage_Colored) | TankFactory |
| 图片混淆 | [ObfuscationUtils](https://github.com/2195517546/ObfuscationUtils) | 2195517546 |

UI 组件基于 [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix)。

## 功能

- **LSB 隐写**：文字或文件藏进 PNG 像素低位（1/2 bit 可选），自动 GZIP 压缩，可选 PBKDF2-HMAC-SHA256 + AES-256-GCM 加密；结果支持像素痕迹放大预览与一键分享
- **JPEG 隐写**：基于 DCT 系数隐写，支持容量计算、透明压缩与加密
- **隐写检测**：单张 / 批量扫描（最多 10 张），给出「确定 / 疑似 / 未发现」判断与详细指标，支持复制 / 分享报告；已接入图夹容器结构检测（PNG IDAT / iTXt / GIF STEGDATA）
- **文本隐写**：零宽字符把秘密藏进一段话，支持加密、自动压缩、复制与分享
- **统一历史**：自动记录各模块嵌入 / 提取 / 混淆记录，点击可回到对应模块并载入缩略图
- **RAC 图隐**：封面藏秘密图，支持画质容量调节与鲁棒性模拟
- **图夹 Pro**：与 tujiapro.com 现行格式互通的原生实现，支持 PNG / GIF 多文件打包、可选 AES-256-GCM 密码加密、PNG 水印、自检、分享与历史记录；提取页支持粘贴图片直链或含图网页链接自动载入原图
- **批量队列**：一次最多选 10 张图，支持 LSB / JPEG 批量嵌入同一载荷，或按同一算法/密钥批量混淆、还原；逐张显示进度，可取消并全部保存
- **幻影坦克**：白底 / 黑底呈现不同画面
- **光棱坦克**：双权重合成与曝光调节
- **图片混淆**：Arnold 置乱、小番茄、PicEncrypt / ybzj 五种网络标准模式等
- **表情包混淆**：对接网络公共资源模板；支持读取剪贴板文本/图片或选择二维码图片，自动提取 4–6 位水印并查看资源

## 应用信息

- 包名：`com.setgo.tank`
- 应用名：StegoTank
- 当前版本：`v1.0.63`（versionCode 139，release + R8；性能与一致性优化、分享接图自动检测、检测结果一键去提取、记住上次参数、桌面快捷方式、启动静默查更新、看图缩放、随机密码、自适应图标）
- 正式版：`v1.0.7`（versionCode 83）
- 更新日志见 [Releases](https://github.com/Gz3192019/StegoTank/releases)

## 构建

### GitHub Actions（推荐）

仓库内置 [.github/workflows/build-apk.yml](.github/workflows/build-apk.yml)，推送到 `main` 并打 tag `v1.0.x`（或手动触发）即可自动编译 APK 并发布到 Releases。

### 本地构建

```bash
# 环境：JDK 21+ / Gradle 9.6（wrapper 已内置）
cd android-compose
./gradlew assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

## 隐私与安全

隐写 ≠ 加密。本工具用于研究、版权水印与合法隐蔽通信。当前各模块加密现状：

- **LSB / JPEG / RAC 图隐**：可选密码，使用 `SuiteCrypto` 的 PBKDF2-HMAC-SHA256（12 万轮 + 16B 随机盐）+ AES-256-GCM（含完整性校验）；旧版 AES-128-CBC 载体仍兼容读取。
- **图夹 Pro**：可选密码，兼容站点格式，使用 PBKDF2-HMAC-SHA256（salt `xcn2025`，10 万轮）+ AES-256-GCM；留空则为动态混淆（仅混淆，不具备保密性）。
- **幻影坦克 / 光棱坦克 / 图片混淆 / 表情包混淆**：视觉混淆或双显手段，不具备密码学保密能力。

请勿将未启用密码的载体用于保护真正敏感的信息。详见 [SECURITY.md](SECURITY.md)。

## 贡献

欢迎提交 Issue 与 PR，请阅读 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)。

## 许可

[GPL-3.0-or-later](LICENSE) · 尊重各上游项目的开源许可与原作者署名。


