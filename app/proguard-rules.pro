# The JavaScript bridge is reached by name from the WebView, so its methods
# must survive any future shrinking pass.
-keepclassmembers class org.oskel.playground.engine.EngineHost$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
