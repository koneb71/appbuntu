package dev.appbuntu.desktop

import android.annotation.SuppressLint
import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import dev.appbuntu.runtime.GuestPorts
import dev.appbuntu.runtime.LocalEndpoint

/**
 * noVNC from the app's own assets, served through WebViewAssetLoader so the page has a real origin, with the
 * WebSocket URL and VNC password handed over through a JS bridge rather than query parameters.
 */
@SuppressLint("SetJavaScriptEnabled")
class DesktopWebView(context: Context, private val onLog: (String) -> Unit, private val onStateChanged: (String) -> Unit) : WebView(context) {
    @Volatile private var endpoint: LocalEndpoint? = null
    // https origin: noVNC needs a secure context (crypto.subtle). ws://127.0.0.1 is still allowed from it because
    // loopback counts as potentially trustworthy, so no mixed-content block.
    private val loader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context)).build()

    private inner class Bridge {
        @JavascriptInterface fun wsUrl(): String = endpoint?.let { "ws://127.0.0.1:${it.port}/websockify" } ?: ""
        @JavascriptInterface fun vncPassword(): String = endpoint?.vncPassword ?: ""
        @JavascriptInterface fun onState(s: String) { onStateChanged(s) }
    }

    init {
        // MATCH_PARENT matters: without it Compose's AndroidView measures the WebView AT_MOST, Chromium switches to
        // "wrap content" layout and every percent height on the page (html, body, the terminal) collapses to 0.
        layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.setSupportZoom(false)
        settings.allowFileAccess = false
        settings.mediaPlaybackRequiresUserGesture = false
        isFocusable = true; isFocusableInTouchMode = true
        addJavascriptInterface(Bridge(), "appbuntu")
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean { onLog("${m.messageLevel()} ${m.message()}"); return true }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(request.url)
        }
    }

    /**
     * [scale] is the desktop resolution relative to the WebView's physical pixels (0.5 = half-res, upscaled 2x).
     * WebView's initial scale is device px per CSS px in percent, so a 0.5 desktop needs 200%: the CSS viewport is
     * then physical/2 and noVNC's resizeSession asks Xvnc for exactly that.
     */
    fun connect(ep: LocalEndpoint, scale: Float) {
        val sameEndpoint = endpoint == ep
        endpoint = ep
        setInitialScale((100f / scale.coerceIn(0.25f, 1f)).toInt())
        if (sameEndpoint && url?.contains("desktop.html") == true) evaluateJavascript("window.appbuntuConnect && window.appbuntuConnect()", null)
        else loadUrl("$ORIGIN/assets/novnc/desktop.html")
    }

    fun disconnect() { endpoint = null; loadUrl("about:blank") }

    fun showKeyboard() {
        requestFocus()
        evaluateJavascript("window.appbuntuFocus && window.appbuntuFocus()", null)
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(this, 0)
    }

    fun ctrlAltDel() = evaluateJavascript("window.appbuntuCtrlAltDel && window.appbuntuCtrlAltDel()", null)

    companion object {
        const val ORIGIN = "https://appassets.androidplatform.net"
        val defaultPort = GuestPorts.NOVNC
    }
}
