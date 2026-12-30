package com.setgo.tank

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.ui.SuiteDetailScaffold
import com.setgo.tank.ui.displayTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 二级页：按功能分发（已实现的功能走对应页面） */
@Composable
fun FeatureScreen(
    item: FeatureItem,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    loadPath: String? = null,
    autoExtract: Boolean = false,
    onOpenExtract: (String, String) -> Unit = { _, _ -> },
) {
    when (item.id) {
        "rac" -> RacScreen(onBack = onBack, onOpenHistory = onOpenHistory, loadPath = loadPath, autoExtract = autoExtract)
        "phantom" -> MirageTankScreen(onBack = onBack, onOpenHistory = onOpenHistory, loadPath = loadPath)
        "prism" -> PrismTankScreen(onBack = onBack, onOpenHistory = onOpenHistory, loadPath = loadPath)
        "arnold" -> ArnoldScreen(onBack = onBack, onOpenHistory = onOpenHistory, loadPath = loadPath)
        "lsb" -> LsbScreen(onBack = onBack, onOpenHistory = onOpenHistory, loadPath = loadPath, autoExtract = autoExtract)
        "jpeg" -> JpegScreen(onBack = onBack, onOpenHistory = onOpenHistory)
        "text" -> TextScreen(onBack = onBack)
        "detect" -> DetectScreen(onBack = onBack, onOpenHistory = onOpenHistory, loadPath = loadPath, autoExtract = autoExtract, onOpenExtract = onOpenExtract)
        "bqb" -> BqbScreen(onBack = onBack, loadPath = loadPath, onOpenChat = onOpenChat, onOpenHistory = onOpenHistory)
        "tujia" -> TujiaScreen(onBack = onBack, onOpenHistory = onOpenHistory, loadPath = loadPath, autoExtract = autoExtract)
        "batch" -> BatchScreen(onBack = onBack, onOpenHistory = onOpenHistory)
        else -> FeaturePlaceholder(item = item, onBack = onBack)
    }
}

/** 未实现功能的占位页（miuix Scaffold + 顶栏） */
@Composable
private fun FeaturePlaceholder(item: FeatureItem, onBack: () -> Unit) {
    SuiteDetailScaffold(title = item.displayTitle(), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(item.color),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.tag,
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = item.displayTitle(),
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = t("功能正在迁移中，敬请期待", "功能正在遷移中，敬請期待", "Feature migrating, stay tuned"),
                fontSize = 14.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant
            )
        }
    }
}