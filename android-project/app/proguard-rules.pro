-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.kitedev.browser.bridge.DevToolsBridge { *; }
-dontwarn org.json.**
