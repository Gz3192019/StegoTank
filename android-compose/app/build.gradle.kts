plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.setgo.tank"
    // Miuix 0.9.5 起要求 compileSdk 37.2（平台 37 的 minor revision 2），
    // AGP 9 用 spec 写法指定 minor：release(37) { minorApiLevel = 2 }
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.setgo.tank"
        minSdk = 33
        targetSdk = 37
        // 105 / v1.0.29：升级 Miuix 0.9.5-rc05（blur / glass / icons-symbol），
        // 顶栏改为渐进模糊玻璃带、悬浮底栏改为真玻璃采样、主题色切换 480ms 平滑「化过去」。
        // 111 / v1.0.35：嵌入/提取分段切换条改为高对比实心主题药丸，选中态一眼可辨。
        // 117 / v1.0.41：软键盘避让（imePadding + adjustResize）、历史缩略图异步解码与过期清理、LSB 提取文字一键复制。
        // 120 / v1.0.44：新增默认纯白主题并设为新默认；选图卡加号改为 miuix 图标；
        // 关于页参考 HyperCeiler 重做（Hero / 本机设备 / 项目链接 / 开源致谢）；设置与历史箭头统一 miuix 图标。
        // 121 / v1.0.45：miuix 升级 0.9.5-rc06；修复纯白主题下幽灵按钮 / 禁用主按钮 / 选图卡面对比度不足。
        // 129 / v1.0.53：LSB 低 1 位模式 + 透明 GZIP 压缩；密码保险箱一键带入；新增零宽文本隐写；
        // 隐写检测支持批量扫描与报告复制/分享；首页增加搜索、收藏与最近使用。
        // 130 / v1.0.54：新增批量队列（LSB/JPEG/图片混淆）；图夹支持网页链接载入原图；
        // 表情包支持剪贴板/二维码自动提取水印并查看。
        // 131 / v1.0.55：二级页视觉统一（Hero 跟随主题色、原生卡片、吸顶分段条防透底）；
        // 全模块结果图一键系统分享；LSB 像素痕迹放大；设置页隐私与缓存管理；首页分组整理。
        // 132 / v1.0.56：嵌入 / 提取双模式统一（页首文案跟随模式、切换淡入淡出并回顶、清上一模式状态）；
        // 上传舞台与注记统一主题主色；提取结果卡与嵌入结果卡同款（含主/次操作）；文本隐写结果同步统一。
        // 133 / v1.0.57：修复 v1.0.56 的 FeatureModeContent 用裸 AnimatedContent 包裹多个并列组件导致卡片重叠挤压的问题，
        // 改回等距纵向 Column 容器（保留切换回顶与 Hero/结果卡统一）。
        // 134 / v1.0.58：依赖更新（miuix 0.9.5-rc07、activity-compose 1.13.1、zxing 3.6.0、AGP 9.5.3、Gradle 9.9.4）。
        // 135 / v1.0.59：主题放开深色模式（浅色/深色/跟随系统三档）；分段条全换官方 TabRowWithContour 滑动动画；
        // 输入框全迁新版 TextFieldState API；开关/下拉换官方 SwitchPreference、WindowDropdownPreference（引入 miuix-preference）。
        // 136 / v1.0.60：移除首页功能收藏分组与行内五角星（功能不多无需收藏），行尾回归官方跳转箭头；保留最近使用与搜索。
        // 137 / v1.0.61：全部移除预测性返回/页面推入时的底层黑色压暗遮罩（scrim），返回滑出时上一页原亮度直出；手势几何与状态保留逻辑不变。
        // 138 / v1.0.62：吸顶「嵌入/提取」等分段条去掉折叠时垫在下面的白色横条底板（含下沿羽化），改为纯悬浮胶囊跟随顶栏上移。
        // 139 / v1.0.63：性能与一致性（LSB 容量后台算、历史异步写盘并扩到 50 条补齐各模块、检测页按需全尺寸解码不常驻两份大图）；新功能（系统分享接图自动检测、检测结果一键去对应模块提取、各模块记住上次参数、桌面长按快捷方式、启动静默查更新+关于红点+设置开关、全屏看图缩放、随机密码、自适应图标）；CI 跑单测。
        // 140 / v1.0.64：应用图标重做（60dp 居中蓝圆底 + 16×16 重叠双方块 + 白块内蓝描边、被重叠角虚线；单色图标同步镂空虚线；首页/关于页图标同步新样式）。
        // 141 / v1.0.65：miuix 升级至 0.9.5-rc08（跟进 Symbol 规范化改名，图标矢量不变；弹窗 IME 焦点与 squircle 边框离屏缓存优化）。
        versionCode = 141
        versionName = "v1.0.65"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        create("tuyin") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            // 体积优化：开启 R8 代码压缩 + 资源收缩（v1.0.27 起）
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("tuyin")
        }
        debug {
            signingConfig = signingConfigs.getByName("tuyin")
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/*.kotlin_module",
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.1")

    // Compose Multiplatform（Android 目标）：Miuix 0.9.5-rc08 的 pom 要求 foundation 1.13.0 + kotlin-stdlib 2.5.0
    implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
    implementation("org.jetbrains.compose.ui:ui:1.13.0")
    implementation("org.jetbrains.compose.animation:animation:1.13.0")

    // Miuix 0.9.5-rc08（当前最新）：ui + 真玻璃采样（blur）+ 官方设置项（preference）+ 符号图标（icons-symbol）
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-blur:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol:0.9.5-rc08")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.google.zxing:core:3.6.0")

    testImplementation("junit:junit:4.13.2")
}