# Keep JavaScript bridge entry point if minification is enabled later.
-keepclassmembers class com.remsynch.douyinemoji.data.web.DouyinJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
