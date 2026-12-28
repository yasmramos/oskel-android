package org.oskel.playground.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.AssetManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException

/**
 * The engine, as the app sees it: a `WebView` that loads `assets/www/index.html`
 * and runs the compiler and the VM compiled to WebAssembly.
 *
 * The page owns the session (`ReplSession`, the same object the terminal and
 * the browser REPL drive) and this class owns the transport: it forwards a
 * program to `window.Oskel.run` and receives the output through the bridge the
 * page calls back on. Every callback is posted to the main thread, so the view
 * model never has to think about which thread the JavaScript ran on.
 */
class EngineHost(context: Context) {

    /** Everything the page can tell the shell. */
    sealed interface Event {
        /** The module is instantiated and the session printed its banner. */
        data object Ready : Event

        /** One chunk of the program's stdout or stderr. */
        data class Output(val text: String, val isError: Boolean) : Event

        /**
         * The run finished: `0` ready for the next entry, `1` the entry is
         * still open (a brace or a string), `2` the session asked to exit.
         */
        data class Done(val status: Int) : Event

        /** The module failed to load or aborted while running. */
        data class Failure(val message: String) : Event
    }

    private val assets: AssetManager = context.assets
    private val main = Handler(Looper.getMainLooper())
    private val assetLoader: WebViewAssetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", AssetHandler(assets))
        .build()

    private var webView: WebView? = null
    private var ready = false
    private var queued: String? = null

    var onEvent: ((Event) -> Unit)? = null

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    fun attach(view: WebView) {
        if (webView === view) return
        webView = view
        ready = false
        view.settings.apply {
            javaScriptEnabled = true
            // The page needs no storage and no file access: the engine and the
            // standard library are read-only assets served by `assetLoader`.
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = true
            cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
        }
        view.addJavascriptInterface(Bridge(), "Android")
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val url = request.url
                if (url.host != ASSET_HOST) return blocked()
                return assetLoader.shouldInterceptRequest(url) ?: blocked()
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean = request.url.host != ASSET_HOST
        }
        view.loadUrl(PAGE_URL)
    }

    /**
     * Runs `source` in the current session. A program is fed line by line, so
     * the session keeps the definitions a previous run declared -- the same
     * semantics as the terminal, where each entry is a line.
     */
    fun run(source: String) {
        if (!ready) {
            queued = source
            return
        }
        val script = "window.Oskel && window.Oskel.run(${JSONObject.quote(source)});"
        webView?.evaluateJavascript(script, null)
    }

    /**
     * Throws the session away and loads the engine again.
     *
     * This is also the stop button. WebAssembly runs on the page's thread, so a
     * program that never returns owns that thread and a queued navigation would
     * never run: when a run is in flight the renderer is terminated first, and
     * only then is the page loaded again.
     */
    fun restart(kill: Boolean = false) {
        ready = false
        queued = null
        val view = webView ?: return
        if (kill && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            view.webViewRenderProcess?.terminate()
        }
        view.loadUrl(PAGE_URL)
    }

    fun release() {
        ready = false
        queued = null
        webView?.let { view ->
            view.removeJavascriptInterface("Android")
            view.loadUrl("about:blank")
            view.destroy()
        }
        webView = null
    }

    private fun emit(event: Event) {
        main.post {
            if (event is Event.Ready) {
                ready = true
                queued?.let { pending ->
                    queued = null
                    run(pending)
                }
            }
            onEvent?.invoke(event)
        }
    }

    /** The page's side of the bridge; every method is called from JavaScript. */
    inner class Bridge {
        @JavascriptInterface
        fun onReady() = emit(Event.Ready)

        @JavascriptInterface
        fun onOutput(text: String, isError: Boolean) = emit(Event.Output(text, isError))

        @JavascriptInterface
        fun onDone(status: Int) = emit(Event.Done(status))

        @JavascriptInterface
        fun onFailure(message: String) = emit(Event.Failure(message))
    }

    /**
     * Serves a file from `assets/` with the content type the browser needs.
     * `WebViewAssetLoader`'s own handler guesses from the extension, and a
     * `.wasm` guessed as `application/octet-stream` makes Emscripten fall back
     * from streaming compilation; naming it here keeps the fast path.
     */
    private class AssetHandler(private val assets: AssetManager) :
        WebViewAssetLoader.PathHandler {

        override fun handle(path: String): WebResourceResponse? {
            val name = path.trimStart('/')
            if (name.isEmpty()) return null
            val stream = try {
                assets.open(name)
            } catch (_: IOException) {
                return null
            }
            return WebResourceResponse(
                mimeTypeOf(name),
                null,
                200,
                "OK",
                mapOf("Cache-Control" to "no-store"),
                stream,
            )
        }

        private fun mimeTypeOf(name: String): String = when (name.substringAfterLast('.', "")) {
            "html" -> "text/html"
            "js", "mjs" -> "text/javascript"
            "wasm" -> "application/wasm"
            "json" -> "application/json"
            "css" -> "text/css"
            "png" -> "image/png"
            else -> "application/octet-stream"
        }
    }

    companion object {
        private const val ASSET_HOST = "appassets.androidplatform.net"
        private const val PAGE_URL = "https://$ASSET_HOST/assets/www/index.html?embedded=1"

        /** An empty response for anything that is not our own page. */
        private fun blocked() = WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0)),
        )
    }
}
