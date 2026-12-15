/*
 *    Copyright 2012 Werner Bayer
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package at.pardus.android.webview.gm.store.ui;

import at.pardus.android.webview.gm.run.WebViewGm;
import at.pardus.android.webview.gm.run.WebViewClientGm;
import at.pardus.android.webview.gm.store.ScriptStore;
import at.pardus.android.webview.gm.store.BookmarkStore;
import at.pardus.android.webview.gm.util.ScriptJsCode;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

/**
 * Compatibility wrapper for the old ScriptBrowser API.
 * This provides the view-based API expected by legacy code while using
 * the new ScriptBrowserView with full UI (tabs, address bar, bookmarks, etc.).
 */
public class ScriptBrowserCompat {
    private final Activity activity;
    private final ScriptStore scriptStore;
    private final String homeUrl;
    private ScriptBrowserView browserView;
    private WebViewGm webView;
    private String currentUrl = "about:blank";
    private boolean isPaused = false;
    private WebViewClientGm webViewClient;

    public interface HistoryListener {
        void onHistoryItem(String url, String title);
    }

    private HistoryListener historyListener;

    public void setOnHistoryItemListener(HistoryListener listener) {
        this.historyListener = listener;
    }

    public ScriptBrowserCompat(Context context, ScriptStore scriptStore, String homeUrl) {
        this.activity = (Activity) context;
        this.scriptStore = scriptStore;
        this.homeUrl = homeUrl != null && !homeUrl.isEmpty() ? homeUrl : "https://www.google.com";
    }

    public View getBrowser() {
        if (browserView != null) {
            return browserView;
        }
        // Create the new ScriptBrowserView with full UI
        browserView = new ScriptBrowserView(activity);
        browserView.initialize(scriptStore, homeUrl, new ScriptBrowserView.BrowserCallback() {
            @Override
            public void onUrlChanged(String url) {
                currentUrl = url;
            }

            @Override
            public void onTitleChanged(String title) {
                // Title changes are handled by ScriptBrowserView
            }

            @Override
            public void onPageStarted(String url) {
                currentUrl = url;
            }

            @Override
            public void onPageFinished(String url, String title) {
                currentUrl = url;
                if (historyListener != null) {
                    historyListener.onHistoryItem(url, title);
                }
            }

            @Override
            public WebViewGm getWebViewForTab(int position) {
                // Not used in compatibility mode
                return null;
            }

            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype) {
                // Use system download manager
                android.app.DownloadManager.Request request = new android.app.DownloadManager.Request(android.net.Uri.parse(url));
                request.setTitle("Downloading...");
                request.setDescription(url);
                request.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS,
                        android.net.Uri.parse(url).getLastPathSegment());
                android.app.DownloadManager dm = (android.app.DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
                dm.enqueue(request);
            }

            @Override
            public void onHistoryItem(String url, String title) {
                // Handled by historyListener in onPageFinished
            }

            @Override
            public void onDownloadPage(String url) {
                // Handled by downloadPageCallback in ScriptBrowserView
            }
        });
        
        // Get the WebView from the first tab for backward compatibility
        webView = browserView.getCurrentWebView();
        if (webView != null) {
            webViewClient = webView.getWebViewClient();
        }
        
        return browserView;
    }

    public void applyPageContentSettings(boolean loadImages, boolean enableJavaScript) {
        if (browserView != null) {
            browserView.setPageContentSettings(loadImages, enableJavaScript);
        }
    }

    public void setOnWebViewReadyListener(ScriptBrowserView.OnWebViewReadyListener listener) {
        if (browserView != null) {
            browserView.setOnWebViewReadyListener(listener);
        }
    }

    public void loadUrl(String url) {
        if (browserView != null && url != null) {
            browserView.loadUrlPublic(url);
            currentUrl = url;
        }
    }

    public void resume() {
        if (browserView != null) {
            browserView.onResume();
            isPaused = false;
        }
    }

    public void pause() {
        if (browserView != null) {
            browserView.onPause();
            isPaused = true;
        }
    }

    public String getCurrentUrl() {
        if (browserView != null) {
            currentUrl = browserView.getCurrentUrl();
        }
        return currentUrl;
    }

    public boolean back() {
        if (browserView != null) {
            return browserView.onBackPressed();
        }
        return false;
    }

    public void forward() {
        if (browserView != null) {
            BrowserTabFragment fragment = browserView.getCurrentTabFragment();
            if (fragment != null && fragment.canGoForward()) {
                fragment.goForward();
                currentUrl = fragment.getCurrentUrl();
            }
        }
    }

    public void reload() {
        if (browserView != null) {
            BrowserTabFragment fragment = browserView.getCurrentTabFragment();
            if (fragment != null) {
                fragment.reload();
            }
        }
    }

    public void changeAddressField(String url) {
        loadUrl(url);
    }

    public WebViewGm getWebView() {
        if (browserView != null) {
            return browserView.getCurrentWebView();
        }
        return webView;
    }

    public WebViewClientGm getWebViewClient() {
        return webViewClient;
    }

    public void setWebViewClient(WebViewClientGm client) {
        this.webViewClient = client;
        if (browserView != null) {
            browserView.setWebViewClientForCurrentTab(client);
        }
    }

    public void destroy() {
        if (browserView != null) {
            browserView.onDestroy();
            browserView = null;
        }
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
    }

    /**
     * Base WebViewClient for compatibility with legacy code that extends
     * the old ScriptBrowser.ScriptBrowserWebViewClientGm
     */
    public static class ScriptBrowserWebViewClientGm extends WebViewClientGm {
        private ScriptBrowserCompat scriptBrowserCompat;

        public ScriptBrowserWebViewClientGm(ScriptStore scriptStore, String jsBridgeName, String secret) {
            super(scriptStore, jsBridgeName, secret);
        }

        public ScriptBrowserWebViewClientGm(ScriptStore scriptStore, String jsBridgeName, String secret, ScriptBrowserCompat scriptBrowserCompat) {
            super(scriptStore, jsBridgeName, secret);
            this.scriptBrowserCompat = scriptBrowserCompat;
        }

        public ScriptBrowserCompat getScriptBrowser() {
            return scriptBrowserCompat;
        }

        public void setScriptBrowser(ScriptBrowserCompat scriptBrowserCompat) {
            this.scriptBrowserCompat = scriptBrowserCompat;
        }

        private BrowserTabFragment.TabCallback tabCallback;
        private int tabPosition = -1;

        public void setTabCallback(BrowserTabFragment.TabCallback tabCallback) {
            this.tabCallback = tabCallback;
        }

        public void setTabPosition(int tabPosition) {
            this.tabPosition = tabPosition;
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            super.onPageStarted(view, url, favicon);
            installBlobGuard(view);
            if (tabCallback != null && tabPosition >= 0) {
                tabCallback.onPageStarted(tabPosition, url);
            }
        }

        private void installBlobGuard(WebView view) {
            try {
                view.evaluateJavascript(ScriptJsCode.BLOB_GUARD_JS, null);
            } catch (Exception ignored) {
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            installBlobGuard(view);
            if (tabCallback != null && tabPosition >= 0) {
                tabCallback.onPageFinished(tabPosition, url, view.getTitle());
            }
        }
    }
}