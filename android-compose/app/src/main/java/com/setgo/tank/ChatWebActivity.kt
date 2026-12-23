package com.setgo.tank

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.setgo.tank.core.CrashLog
import java.io.ByteArrayInputStream

/**
 * 匿名聊天本体承载页（原生 View 体系，自用接入，不上传远端仓库）。
 * 独立 Activity 承载 WebView，避免 Compose 渲染层与 WebView GL 上下文冲突导致原生段错误。
 * 通讯协议仍由站点脚本在 WebView 内运行；通过注入 CSS 把主界面改成 App(miuix) 风格。
 */
class ChatWebActivity : ComponentActivity() {

    companion object {
        const val EXTRA_URL = "extra_url"
    }

    private var webView: WebView? = null

    /** 注入到页面的 App 风格皮肤（miuix / 澎湃OS 浅色） */
    private val skinCss: String = """
        html,body{background:#F5F5F7 !important;}
        header{display:none !important;}
        .mobile-ad,.sidebar-ad,#video-pause-ad,.footer{display:none !important;}
        #chat-messages{background:#F5F5F7 !important;}
        .message.other{background:#FFFFFF !important;color:#1F1F1F !important;box-shadow:0 1px 3px rgba(0,0,0,0.06) !important;}
        .message.self{background:#3482FF !important;}
        .message.system-message{color:#8A8A8E !important;}
        #message-form-container{background:#FFFFFF !important;border-radius:18px !important;box-shadow:0 1px 4px rgba(0,0,0,0.08) !important;margin:8px !important;}
        #message-input{color:#1F1F1F !important;}
        #send-button{background:#3482FF !important;}
        .room-sidebar,.media-sidebar{background:#FFFFFF !important;}
    """.trimIndent()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent?.getStringExtra(EXTRA_URL).orEmpty()
        CrashLog.log(this, "chatweb-activity", "create url=$url")

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density + 0.5f).toInt()

        val root = FrameLayout(this).apply {
            setBackgroundColor(0xFFF5F5F7.toInt())
            fitsSystemWindows = true
        }

        // 原生顶栏：返回 / 房间历史菜单 / 标题 / 设置 / 浏览器兜底
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFFFFFFFF.toInt())
            elevation = dp(1).toFloat()
            setPadding(dp(6), dp(10), dp(6), dp(10))
        }
        fun barButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            textSize = 18f
            setTextColor(0xFF1F1F1F.toInt())
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { onClick() }
        }
        val back = barButton("‹") { finish() }
        val menu = barButton("☰") { clickSiteElement("room-sidebar-toggle") }
        val title = TextView(this).apply {
            text = "匿名聊天室"
            textSize = 16f
            setTextColor(0xFF1F1F1F.toInt())
            setPadding(dp(6), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val settingsBtn = barButton("⚙") { clickSiteElement("edit-username") }
        val browser = TextView(this).apply {
            text = "浏览器"
            textSize = 13f
            setTextColor(0xFF3482FF.toInt())
            setPadding(dp(10), dp(4), dp(6), dp(4))
            setOnClickListener { openInBrowser(url) }
        }
        topBar.addView(back)
        topBar.addView(menu)
        topBar.addView(title)
        topBar.addView(settingsBtn)
        topBar.addView(browser)

        val wv = runCatching {
            WebView(this).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                }
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        applySkin()
                    }
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val u = request?.url?.toString() ?: return null
                        if (isAdUrl(u)) return emptyResponse()
                        return null
                    }
                }
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(this, true)
                CrashLog.log(this@ChatWebActivity, "chatweb-activity", "webview created")
                // attach 到窗口后再加载，避免初始化阶段渲染冲突
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        CrashLog.log(this@ChatWebActivity, "chatweb-activity", "loadUrl=$url")
                        loadUrl(url)
                    }
                    override fun onViewDetachedFromWindow(v: View) {}
                })
            }
        }.getOrElse {
            CrashLog.append(this, "chatweb-activity", it)
            null
        }
        webView = wv

        val wvContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        if (wv != null) {
            wvContainer.addView(
                wv,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        } else {
            val err = TextView(this).apply {
                text = "WebView 初始化失败，点右上角用浏览器打开"
                setTextColor(0xFF8A8A8E.toInt())
                gravity = Gravity.CENTER
            }
            wvContainer.addView(err)
        }

        root.addView(
            topBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        )
        root.addView(
            wvContainer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(root)
    }

    /** 广告域名/脚本黑名单，命中即拦截，避免广告 iframe 与脚本占用主线程和网络 */
    private fun isAdUrl(u: String): Boolean {
        val needles = listOf(
            "54ads.com", "aj2758.top", "chinxuan.com",
            "ads.qdqqd.com", "ads.412291.xyz", "ads.0147258.xyz",
            "xxloli/ads", "adss.min.js"
        )
        return needles.any { u.contains(it, ignoreCase = true) }
    }

    private fun emptyResponse() =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /** 向当前页面注入皮肤样式表（常驻 head，后续动态插入的消息/气泡同样生效） */
    private fun applySkin() {
        val wv = webView ?: return
        val js = "(function(){var s=document.createElement('style');s.id='stegotank-skin';s.textContent=`" +
            skinCss.replace("`", "\\`") + "`;document.head.appendChild(s);})();"
        wv.evaluateJavascript(js, null)
    }

    /** 触发站点内指定 id 元素的点击（菜单 / 设置等），保留网页原有功能入口 */
    private fun clickSiteElement(id: String) {
        val wv = webView ?: return
        wv.evaluateJavascript("var e=document.getElementById('$id');if(e){e.click();}", null)
    }

    private fun openInBrowser(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure { CrashLog.append(this, "chatweb-activity", it) }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        runCatching {
            webView?.apply {
                stopLoading()
                destroy()
            }
        }
        webView = null
        super.onDestroy()
    }
}
