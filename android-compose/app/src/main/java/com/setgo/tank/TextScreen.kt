package com.setgo.tank

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.core.PasswordVault
import com.setgo.tank.core.TextTank
import com.setgo.tank.ui.SuiteImmersivePage
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Extract
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Share

/** 文本隐写二级页：零宽字符藏秘密，可加密与自动压缩。 */
@Composable
fun TextScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var mode by remember { mutableStateOf(false) } // false=嵌入, true=提取
    var coverText by remember { mutableStateOf("") }
    var secretText by remember { mutableStateOf("") }
    var hiddenText by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var extracted by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    // 嵌入 / 提取切换后回到页首
    rememberFeatureModeScrollReset(mode, scrollState)

    fun copy(text: String, label: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("stego_text", text))
        status = label
        error = false
    }

    fun share(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, t("分享隐写文本", "分享隱寫文字", "Share hidden text"))) }
    }

    SuiteImmersivePage(
        title = t("文本隐写", "文字隱寫", "Text Stegano"),
        onBack = onBack,
        belowBar = {
            FeatureModeBar(
                tabs = listOf(t("嵌入", "嵌入", "Encode"), t("提取", "提取", "Decode")),
                selected = if (mode) 1 else 0,
                onSelect = { next -> if (next != (if (mode) 1 else 0)) { mode = next == 1; status = ""; error = false } }
            )
        },
    ) {
        FeatureColumn(scrollState = scrollState, topExtra = FeatureUi.ModeBarHeight) {
            FeatureModeContent(mode = mode) { modeNow ->
                val embed = !(modeNow as Boolean)
                if (embed) {
                    FeatureHero(
                        headline = t("藏在一段话里的零宽字符", "藏在一段話裡的零寬字元", "Zero-width secrets inside plain text"),
                        body = t("把秘密写成不可见字符附在普通文字后面；支持密码加密和自动压缩，复制后依然是一段正常文字。", "把秘密寫成不可見字元附在普通文字後面；支援密碼加密和自動壓縮，複製後依然是一段正常文字。", "Append invisible zero-width characters to ordinary text, optionally encrypted and compressed."),
                        icon = MiuixIcons.Symbol.Document,
                        tint = SuBlue,
                        badges = listOf(
                            t("零宽字符", "零寬字元", "Zero-width"),
                            t("无痕", "無痕", "Invisible"),
                            t("端侧运算", "端側運算", "On-device")
                        )
                    )
                } else {
                    FeatureHero(
                        headline = t("把藏在句尾的秘密取出来", "把藏在句尾的秘密取出來", "Pull the secret out of the trailing characters"),
                        body = t("粘贴收到的完整文本，自动识别零宽载荷，加密内容输入原密码即可还原。", "貼上收到的完整文字，自動識別零寬載荷，加密內容輸入原密碼即可還原。", "Paste the full text; zero-width payload is detected and decrypted with the same password."),
                        icon = MiuixIcons.Symbol.Document,
                        tint = SuBlue,
                        badges = listOf(
                            t("粘贴即识别", "貼上即識別", "Paste & detect"),
                            t("可选密码", "可選密碼", "Password"),
                            t("端侧运算", "端側運算", "On-device")
                        )
                    )
                }

            if (embed) {
                FeatureSection(
                    title = t("表面文字", "表面文字", "Cover text"),
                    subtitle = t("会被正常阅读的内容", "會被正常閱讀的內容", "What the reader sees"),
                    icon = MiuixIcons.Symbol.Document
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = coverText,
                            onValueChange = { coverText = it },
                            placeholder = t("输入一段普通文字（可留空）…", "輸入一段普通文字（可留空）…", "Type ordinary cover text (optional)…"),
                            singleLine = false,
                            minHeight = 96.dp
                        )
                    }
                }

                FeatureSection(
                    title = t("要隐藏的秘密", "要隱藏的秘密", "Secret"),
                    subtitle = t("仅接收方用本工具提取", "僅接收方用本工具提取", "Only the receiver can extract it"),
                    icon = MiuixIcons.Symbol.Lock
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = secretText,
                            onValueChange = { secretText = it },
                            placeholder = t("输入要隐藏的文字…", "輸入要隱藏的文字…", "Type the secret text…"),
                            singleLine = false,
                            minHeight = 96.dp
                        )
                    }
                }

                FeatureSection(
                    title = t("加密保护", "加密保護", "Encryption"),
                    subtitle = t("可选 · 端侧加密", "可選 · 端側加密", "Optional · on-device"),
                    icon = MiuixIcons.Symbol.Lock
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = t("设置密码…（留空不加密）", "設定密碼…（留空不加密）", "Set password… (blank = none)"),
                            password = true
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureRememberedPasswordChip(onUse = { password = it })
                        Spacer(Modifier.height(4.dp))
                        Text(
                            t("零宽载荷同样走 PBKDF2 + AES-256-GCM；部分聊天软件会过滤零宽字符，建议以纯文本或文件发送。", "零寬載荷同樣走 PBKDF2 + AES-256-GCM；部分聊天軟體會過濾零寬字元，建議以純文字或檔案發送。", "Uses the same PBKDF2 + AES-256-GCM; some chat apps strip zero-width chars, so send as plain text or file."),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }

                FeatureStatus(status, error = error && status.isNotBlank())
                FeaturePrimaryButton(
                    text = t("生成隐写文本", "生成隱寫文字", "Generate hidden text"),
                    icon = MiuixIcons.Symbol.MagicClone,
                    enabled = secretText.isNotBlank(),
                    onClick = {
                        try {
                            output = TextTank.encode(coverText, secretText, password)
                            PasswordVault.save(context, password)
                            com.setgo.tank.core.UnifiedHistory.add(context, "text", "encode", null)
                            status = t("已生成，可复制或直接分享", "已生成，可複製或直接分享", "Generated — copy or share")
                            error = false
                        } catch (e: Exception) {
                            status = t("生成失败：", "生成失敗：", "Failed: ") + (e.message ?: "")
                            error = true
                        }
                    }
                )

                if (output.isNotBlank()) {
                    FeatureResultCard(
                        title = t("隐写结果", "隱寫結果", "Result"),
                        bmp = null,
                        subtitle = t("尾巴上的不可见字符就是载荷", "尾巴上的不可見字元就是載荷", "Invisible trailing chars carry the payload"),
                        badge = t("已完成", "已完成", "Done")
                    ) {
                        FeatureOutputText(output)
                        Spacer(Modifier.height(8.dp))
                        FeatureResultActions(
                            primaryText = t("复制隐写文本", "複製隱寫文字", "Copy hidden text"),
                            primaryIcon = MiuixIcons.Symbol.Copy,
                            onPrimary = { copy(output, t("已复制隐写文本", "已複製隱寫文字", "Hidden text copied")) },
                            onShare = { share(output) },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    output = ""; coverText = ""; secretText = ""; status = ""; error = false
                                }
                            )
                        )
                    }
                }
            } else {
                FeatureSection(
                    title = t("带隐写内容的文本", "帶隱寫內容的文字", "Text with hidden data"),
                    subtitle = t("粘贴收到的完整文本", "貼上收到的完整文字", "Paste the full received text"),
                    icon = MiuixIcons.Symbol.Document
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = hiddenText,
                            onValueChange = { hiddenText = it },
                            placeholder = t("粘贴包含零宽字符的文本…", "貼上包含零寬字元的文字…", "Paste text containing zero-width chars…"),
                            singleLine = false,
                            minHeight = 120.dp
                        )
                    }
                }

                FeatureSection(
                    title = t("解密密码", "解密密碼", "Password"),
                    subtitle = t("未加密可留空", "未加密可留空", "Blank if unencrypted"),
                    icon = MiuixIcons.Symbol.Lock
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = t("输入密码…（未加密可留空）", "輸入密碼…（未加密可留空）", "Password… (blank if unencrypted)"),
                            password = true
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureRememberedPasswordChip(onUse = { password = it })
                    }
                }

                FeatureStatus(status, error = error && status.isNotBlank())
                FeaturePrimaryButton(
                    text = t("提取秘密", "提取秘密", "Extract secret"),
                    icon = MiuixIcons.Symbol.Extract,
                    enabled = hiddenText.isNotBlank(),
                    onClick = {
                        try {
                            val r = TextTank.decode(hiddenText, password)
                            com.setgo.tank.core.UnifiedHistory.add(context, "text", "extract", null)
                            extracted = r.text
                            PasswordVault.save(context, password)
                            val tags = buildList {
                                if (r.encrypted) add("AES-256-GCM")
                                if (r.compressed) add("GZIP")
                            }
                            status = t("提取完成", "提取完成", "Done") + if (tags.isNotEmpty()) " · " + tags.joinToString(" / ") else ""
                            error = false
                        } catch (e: Exception) {
                            extracted = null
                            val m = e.message ?: ""
                            status = when {
                                m.contains("no hidden text") -> t("这段文字里没有检测到隐藏载荷", "這段文字裡沒有偵測到隱藏載荷", "No hidden payload found in this text")
                                m.contains("wrong password") -> t("密码错误", "密碼錯誤", "Wrong password")
                                m.contains("password required") -> t("这段文字已加密，请输入密码", "這段文字已加密，請輸入密碼", "Encrypted; enter the password")
                                else -> t("提取失败：", "提取失敗：", "Failed: ") + m
                            }
                            error = true
                        }
                    }
                )

                if (extracted != null) {
                    val secretValue = extracted.orEmpty()
                    FeatureResultCard(
                        title = t("提取结果", "提取結果", "Secret"),
                        bmp = null,
                        subtitle = t("文本 · ", "文字 · ", "Text · ") + secretValue.length + t(" 字", " 字", " chars"),
                        badge = t("已完成", "已完成", "Done")
                    ) {
                        FeatureOutputText(secretValue)
                        Spacer(Modifier.height(8.dp))
                        FeatureResultActions(
                            primaryText = t("复制提取内容", "複製提取內容", "Copy extracted text"),
                            primaryIcon = MiuixIcons.Symbol.Copy,
                            onPrimary = { copy(secretValue, t("已复制提取内容", "已複製提取內容", "Extracted text copied")) },
                            onShare = { share(secretValue) },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    hiddenText = ""; password = ""; extracted = null; status = ""; error = false
                                }
                            )
                        )
                    }
                }
            }
            }

            FeatureNote(
                text = t("提示：不要把零宽文本再经过排版、翻译或富文本编辑器，部分平台会直接丢弃隐藏字符。", "提示：不要把零寬文字再經過排版、翻譯或富文字編輯器，部分平台會直接丟棄隱藏字元。", "Tip: avoid rich-text editors, translation or reformatting; some platforms drop zero-width chars."),
                icon = MiuixIcons.Symbol.Info
            )
        }
    }
}