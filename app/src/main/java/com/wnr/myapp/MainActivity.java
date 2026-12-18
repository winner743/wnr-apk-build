package com.wnr.myapp;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView webView;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        webView.setWebViewClient(new WebViewClient());
        String entry = "__BUNDLE_ONLY__";
        if (entry.toLowerCase().endsWith(".html") || entry.toLowerCase().endsWith(".htm")) {
            webView.loadUrl("file:///android_asset/" + entry);
        } else {
            webView.loadDataWithBaseURL("file:///android_asset/", "<h3>MyApp</h3><p>Bundle siap (9 file).</p>", "text/html", "UTF-8", null);
        }
        setContentView(webView);
    }
    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}