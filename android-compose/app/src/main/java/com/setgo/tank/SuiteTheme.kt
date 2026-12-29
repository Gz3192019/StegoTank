package com.setgo.tank

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpC
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/**
 * 图隐套件主题引擎（v1.0.29，对齐 REmusic 的 Theme.kt 思路）：
 *
 * 1. 强调色由 [SuiteAccent] 从种子派生（保留色相 + 夹紧亮度/饱和度 + 自动前景对比度）；
 * 2. 中性色（bg / card / surfaceContainer）走 [suiteBackgroundOf] / [suiteCardOf]，带「染色强度」；
 * 3. 其余语义色（error、disabled、slider keypoint…）来自 Miuix 的 Monet 引擎（paletteStyle + colorSpec）；
 * 4. 最后全部塞进 [Colors.copy] 交给 `MiuixTheme(colors = ...)`，配合 AppTheme 的 480ms seed 动画，
 *    换主题色时整屏（背景、卡片、按钮、开关、底栏、顶栏玻璃带）一起「化」过去。
 */
@Composable
fun rememberSuiteColors(
    seed: Color,
    tint: Float,
    paletteStyle: SuitePaletteStyle,
    colorSpec: SuiteColorSpec,
    dark: Boolean,
): Colors {
    val palette = when (paletteStyle) {
        SuitePaletteStyle.TonalSpot -> ThemePaletteStyle.TonalSpot
        SuitePaletteStyle.Vibrant -> ThemePaletteStyle.Vibrant
        SuitePaletteStyle.Expressive -> ThemePaletteStyle.Expressive
        SuitePaletteStyle.Rainbow -> ThemePaletteStyle.Rainbow
        SuitePaletteStyle.FruitSalad -> ThemePaletteStyle.FruitSalad
        SuitePaletteStyle.Monochrome -> ThemePaletteStyle.Monochrome
    }
    val spec = if (colorSpec == SuiteColorSpec.Spec2025) ThemeColorSpec.Spec2025 else ThemeColorSpec.Spec2021
    // 每帧种子都变，所以 controller 跟着 seed 重建；MonetLight/MonetDark 里 dynamicColors 按 (seed, spec, palette, mode) remember
    val controller = remember(seed, palette, spec, dark) {
        ThemeController(
            colorSchemeMode = if (dark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
            keyColor = seed,
            paletteStyle = palette,
            colorSpec = spec,
        )
    }
    val monet = controller.currentColors()
    // 主色跟随 Monet 调色板样式/规格（Expressive 偏色相、Vibrant 提饱和、Monochrome 去色）
    val accent = SuiteAccent.fromSeed(
        seed = seed,
        dark = dark,
        palettePrimary = monet.primary,
        paletteStyle = paletteStyle,
    )
    val amount = tint.coerceIn(0f, 1f)
    val title = if (dark) Color(0xFFF2F2F4) else Color(0xFF141417)
    val sub = if (dark) Color(0xFFA0A0A8) else Color(0xFF7C7C82)
    // 背景/卡片保留白瓷/深灰底与染色强度，同时混入 Monet 的中性色板：
    // 不同样式（Vibrant 更活、Expressive 暖紫、Monochrome 纯灰）与 2021/2025 规格
    // 会真正改变整套界面的底色与层次，而不是只影响描边。
    val neutralWhite = SuiteAccent.isNeutralWhite(seed)
    val bg = if (neutralWhite) suiteBackgroundOf(seed, tint, dark)
    else lerpC(suiteBackgroundOf(seed, tint, dark), monet.background, 0.55f)
    val card = if (neutralWhite) suiteCardOf(seed, tint, dark)
    else lerpC(suiteCardOf(seed, tint, dark), monet.surfaceContainer, 0.55f)
    val cardHigh = if (neutralWhite) suiteCardHighOf(seed, tint, dark)
    else lerpC(suiteCardHighOf(seed, tint, dark), monet.surfaceContainerHigh, 0.55f)
    val seg = if (neutralWhite) suiteSegOf(seed, tint, dark)
    else lerpC(suiteSegOf(seed, tint, dark), monet.surfaceVariant, 0.55f)
    return monet.copy(
        primary = accent.primary,
        onPrimary = accent.onPrimary,
        primaryVariant = accent.deep,
        onPrimaryVariant = accent.onPrimary,
        primaryContainer = accent.soft,
        onPrimaryContainer = accent.primary,
        secondary = accent.primary,
        onSecondary = accent.onPrimary,
        secondaryContainer = accent.soft,
        onSecondaryContainer = accent.primary,
        secondaryVariant = cardHigh,
        onSecondaryVariant = title,
        tertiaryContainer = accent.soft,
        onTertiaryContainer = accent.primary,
        background = bg,
        onBackground = title,
        onBackgroundVariant = sub,
        surface = card,
        onSurface = title,
        surfaceVariant = seg,
        onSurfaceSecondary = sub,
        onSurfaceVariantSummary = sub,
        onSurfaceVariantActions = sub,
        surfaceContainer = card,
        onSurfaceContainer = title,
        surfaceContainerHigh = cardHigh,
        onSurfaceContainerHigh = title,
        surfaceContainerHighest = cardHigh,
        onSurfaceContainerHighest = title,
        outline = lerpC(monet.outline, accent.primary, 0.08f + amount * 0.25f),
        dividerLine = lerpC(monet.dividerLine, accent.primary, 0.08f + amount * 0.30f),
        sliderBackground = lerpC(seg, accent.primary, 0.10f + amount * 0.15f),
    )
}