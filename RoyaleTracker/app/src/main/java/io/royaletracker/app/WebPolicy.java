package io.royaletracker.app;

import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Native bridges are only for the bundled page, never externally navigated pages. */
final class WebPolicy {
    static final String PAGE = "file:///android_asset/index.html";

    static void configure(WebView web) {
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false); // android_asset is available regardless
        settings.setAllowContentAccess(false); // local media is provided through the file chooser
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBlockNetworkLoads(true);
    }

    static class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) {
            return !PAGE.equals(request.getUrl().toString());
        }

        @Override public boolean shouldOverrideUrlLoading(WebView w, String url) {
            return !PAGE.equals(url);
        }
    }

    private WebPolicy() {}
}
