# Keep token-gated JS bridge used for blob: file downloads.
-keepclassmembers class app.pico.browser.BlobBridge {
    @android.webkit.JavascriptInterface <methods>;
}
