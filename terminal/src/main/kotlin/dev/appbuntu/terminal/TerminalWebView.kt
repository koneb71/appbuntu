package dev.appbuntu.terminal

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.webkit.ConsoleMessage
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.appbuntu.runtime.LocalEndpoint

/**
 * One WebView showing ttyd. Created once per Activity and reused across tab switches and rotations;
 * recreating it would drop the shell session's scrollback.
 */
@SuppressLint("SetJavaScriptEnabled")
class TerminalWebView(context: Context, private val onLog: (String) -> Unit, private val onMainFrameError: (String) -> Unit) : WebView(context) {
    private var endpoint: LocalEndpoint? = null
    private val imeFix: String = context.assets.open("js/android-ime-fix.js").use { String(it.readBytes()) }

    init {
        // MATCH_PARENT matters: without it Compose's AndroidView measures the WebView AT_MOST, Chromium switches to
        // "wrap content" layout and every percent height on the page (html, body, the terminal) collapses to 0.
        layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
        isFocusable = true; isFocusableInTouchMode = true
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean { onLog("${m.messageLevel()} ${m.message()}"); return true }
        }
        webViewClient = object : WebViewClient() {
            override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
                val ep = endpoint
                if (ep != null && host.startsWith("127.0.0.1")) handler.proceed(ep.basicUser, ep.token) else handler.cancel()
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (url != null && endpoint?.let { url.startsWith(it.httpBase) } == true) view.evaluateJavascript(imeFix, null)
            }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) onMainFrameError("${error.errorCode} ${error.description}")
            }
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) = handler.cancel()
        }
    }

    fun connect(ep: LocalEndpoint) {
        if (endpoint == ep && url?.startsWith(ep.httpBase) == true) return
        endpoint = ep
        loadUrl(ep.httpBase + "/")
    }

    fun disconnect() {
        endpoint = null
        loadUrl("about:blank")
    }

    /** No autocorrect or suggestions: the keyboard then commits one plain insertText per key, which android-ime-fix.js handles. */
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val ic = super.onCreateInputConnection(outAttrs)
        outAttrs.inputType = outAttrs.inputType or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        return ic
    }

    fun showKeyboard() {
        requestFocus()
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    /** Synthesises a hardware key press so xterm.js sees it exactly like a physical keyboard. */
    fun pressKey(keyCode: Int, meta: Int = 0) {
        val now = android.os.SystemClock.uptimeMillis()
        dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }
}
