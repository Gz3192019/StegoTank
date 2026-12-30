package com.setgo.tank

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import com.setgo.tank.ui.GlassPrefs
import com.setgo.tank.ui.SuiteAppShell
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 图隐套件功能项 */
data class FeatureItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val color: Color,
    val tag: String,
    val avatarRes: Int
)

val features = listOf(
    FeatureItem(
        id = "rac", title = "RAC 图隐", tag = "隐",
        subtitle = "把一张图，藏进另一张图",
        color = Color(0xFF3482FF),
        avatarRes = R.drawable.avatar_rac
    ),
    FeatureItem(
        id = "phantom", title = "幻影坦克", tag = "幻",
        subtitle = "同一张图随观察方式呈现不同画面",
        color = Color(0xFF9C5BFF),
        avatarRes = R.drawable.avatar_phantom
    ),
    FeatureItem(
        id = "prism", title = "光棱坦克", tag = "棱",
        subtitle = "棱镜级光学变换隐写",
        color = Color(0xFF00B96B),
        avatarRes = R.drawable.avatar_prism
    ),
    FeatureItem(
        id = "arnold", title = "图片混淆", tag = "混",
        subtitle = "Arnold 置乱，图像像素级打乱",
        color = Color(0xFFFF7A00),
        avatarRes = R.drawable.avatar_arnold
    ),
    FeatureItem(
        id = "lsb", title = "LSB 隐写", tag = "位",
        subtitle = "把文字或文件藏进像素末位",
        color = Color(0xFF00A3C4),
        avatarRes = R.drawable.avatar_coil
    ),
    FeatureItem(
        id = "jpeg", title = "JPEG 隐写", tag = "J",
        subtitle = "JSteg · DCT 系数隐写，抗再压缩",
        color = Color(0xFF00A3C4),
        avatarRes = R.drawable.avatar_coil
    ),
    FeatureItem(
        id = "text", title = "文本隐写", tag = "文",
        subtitle = "零宽字符，把秘密藏进一段话",
        color = Color(0xFF8E4EC6),
        avatarRes = R.drawable.avatar_compose
    ),
    FeatureItem(
        id = "detect", title = "隐写检测", tag = "检",
        subtitle = "扫描图片是否疑似藏入数据",
        color = Color(0xFFFF375F),
        avatarRes = R.drawable.avatar_dev
    ),
    FeatureItem(
        id = "bqb", title = "表情包混淆", tag = "云",
        subtitle = "云端表情包水印，上传合成封面 / 输入水印还原",
        color = Color(0xFF6464FF),
        avatarRes = R.drawable.avatar_coil
    ),
    FeatureItem(
        id = "tujia", title = "图夹 Pro", tag = "夹",
        subtitle = "多个文件打包藏进一张图片",
        color = Color(0xFF1296DB),
        avatarRes = R.drawable.avatar_compose
    ),
    FeatureItem(
        id = "batch", title = "批量队列", tag = "批",
        subtitle = "多张图片一次处理，队列逐张出结果",
        color = Color(0xFF0EA5A4),
        avatarRes = R.drawable.avatar_coil
    )
)

/** 底部主导航：功能区 / 关于区 */
enum class MainTab {
    Features, About
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 崩溃堆栈落盘（调试用，便于闪退重启后取日志）
        com.setgo.tank.core.CrashLog.install(applicationContext)
        // 恢复持久化主题（SharedPreferences，重启不丢）与玻璃参数
        loadThemePrefs(applicationContext)
        GlassPrefs.load(applicationContext)
        com.setgo.tank.core.ModulePrefs.init(applicationContext)
        com.setgo.tank.core.UpdateCenter.init(applicationContext)
        // 沉浸式：状态栏/导航栏透明，内容延伸
        enableEdgeToEdge()
        // 外部分享接图 / 桌面快捷方式深链（仅首次创建时处理，重建交给已保存状态）
        if (savedInstanceState == null) handleIntakeIntent(intent)
        setContent {
            AppTheme {
                TuyinSuiteApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntakeIntent(intent)
    }

    /** 处理快捷方式深链（stegotank://feature/<id>）与外部图片分享（ACTION_SEND / ACTION_VIEW）。 */
    private fun handleIntakeIntent(intent: Intent?) {
        if (intent == null) return
        ShareIntake.featureFromDeepLink(intent.data)?.let { id ->
            ShareIntake.pendingFeature = id
            return
        }
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_VIEW) return
        val rawUri: Uri? = if (action == Intent.ACTION_SEND) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        } else {
            intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }
        val uri: Uri = rawUri ?: return
        val app = applicationContext
        Thread {
            val path = ShareIntake.cacheSharedImage(app, uri)
            if (path != null) runOnUiThread { ShareIntake.pendingPath = path }
        }.start()
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    // 深色模式三档：浅色 / 深色 / 跟随系统（设置页可选，持久化到 SharedPreferences）
    val systemDark = isSystemInDarkTheme()
    val dark = when (suiteThemeMode) {
        SuiteThemeMode.Light -> false
        SuiteThemeMode.Dark -> true
        SuiteThemeMode.System -> systemDark
    }
    suiteDark = dark
    val context = LocalContext.current
    val view = LocalView.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        val controller = WindowInsetsControllerCompat(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
    // 莫奈取色的种子在首次组合时读一次即可（壁纸不变种子不变）
    val monetSeed = remember { Color(systemAccentSeed(context)) }
    val targetSeed = if (suiteMonet) monetSeed else suiteAccentSeed
    // 主题交互（对齐 REmusic）：选色不是瞬跳，种子色 480ms tween，整套色板逐帧重算 → 整屏「化」过去
    val animatedSeed by animateColorAsState(
        targetValue = targetSeed,
        animationSpec = tween(durationMillis = 480),
        label = "suiteAccentSeed",
    )
    // 同步给旧配色令牌（SuBg / SuCardBg / SuBlue / SuAccentFg …）：
    // AppTheme 自身不读 suiteAccent，这里是单向「前向写」，不会触发反向写回
    suiteAccent = animatedSeed
    val colors = rememberSuiteColors(animatedSeed, suiteTint, suitePaletteStyle, suiteColorSpec, dark)
    // 主题状态持久化：任何主题 / 染色 / 语言 / 过渡变化都落盘
    LaunchedEffect(suiteAccentSeed, suiteMonet, suiteTint, suitePaletteStyle, suiteColorSpec, suiteLang, suiteBackGesture, suiteThemeMode, dark) {
        saveThemePrefs(context)
    }
    MiuixTheme(
        colors = colors,
        content = content
    )
}

/** 系统动态色种子：Android 12+ 取壁纸主色（莫奈取色），低版本回退默认蓝。
 * 优先 WallpaperManager.getWallpaperColors()（官方壁纸色 API，不依赖厂商对
 * system_accent 的实现），失败再回退 system_accent1_500 / 默认蓝。 */
internal fun systemAccentSeed(context: Context): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0xFF3482FF.toInt()
    val fromWallpaper = runCatching {
        val wm = context.getSystemService(Context.WALLPAPER_SERVICE) as? android.app.WallpaperManager
        wm?.getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb()
    }.getOrNull()
    if (fromWallpaper != null) return fromWallpaper
    return runCatching { context.getColor(android.R.color.system_accent1_500) }.getOrDefault(0xFF3482FF.toInt())
}

/** 应用入口：交给新的 miuix 外壳（ui/SuiteAppShell.kt） */
@Composable
fun TuyinSuiteApp() {
    SuiteAppShell()
}