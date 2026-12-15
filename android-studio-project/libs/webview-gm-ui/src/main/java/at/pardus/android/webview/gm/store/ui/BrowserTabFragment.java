package at.pardus.android.webview.gm.store.ui;

import at.pardus.android.webview.gm.run.WebViewClientGm;
import at.pardus.android.webview.gm.run.WebViewGm;
import at.pardus.android.webview.gm.store.ScriptStore;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * A fragment representing a single browser tab with its own WebView.
 */
public class BrowserTabFragment extends Fragment {

    private static final String ARG_URL = "url";
    private static final String ARG_TITLE = "title";

    private WebViewGm webView;
    private ScriptStore scriptStore;
    private String currentUrl;
    private String currentTitle;
    private TabCallback callback;
    private ScriptBrowserView.OnWebViewReadyListener webViewReadyListener;
    private int position = -1;

    private boolean defaultLoadImages = true;
    private boolean defaultEnableJavaScript = true;

    public interface TabCallback {
        void onPageStarted(int position, String url);
        void onPageFinished(int position, String url, String title);
        void onTitleChanged(int position, String title);
        void onUrlChanged(int position, String url);
    }

    public static BrowserTabFragment newInstance(String url, String title) {
        BrowserTabFragment fragment = new BrowserTabFragment();
        Bundle args = new Bundle();
        args.putString(ARG_URL, url);
        args.putString(ARG_TITLE, title);
        fragment.setArguments(args);
        return fragment;
    }

    public void setPosition(int position) {
        this.position = position;
        propagateToClient();
    }

    public int getPosition() {
        return position;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            currentUrl = getArguments().getString(ARG_URL, "about:blank");
            currentTitle = getArguments().getString(ARG_TITLE, getString(R.string.new_tab_title));
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.browser_tab_fragment, container, false);
        
        webView = view.findViewById(R.id.webView);
        webView.setScriptStore(scriptStore);
        
        setupWebView();
        loadUrl(currentUrl);
        
        return view;
    }

    private void setupWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(defaultEnableJavaScript);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setAllowFileAccess(defaultLoadImages);
        settings.setAllowContentAccess(defaultLoadImages);
        settings.setBlockNetworkImage(!defaultLoadImages);
        settings.setLoadsImagesAutomatically(defaultLoadImages);
        settings.setSaveFormData(true);
        settings.setSavePassword(false);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setNeedInitialFocus(false);
        
        // Enable cookies for Cloudflare support
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);
        
        // Set desktop user agent for better Cloudflare compatibility
        settings.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
        
        webView.setWebViewClient(new ScriptBrowserCompat.ScriptBrowserWebViewClientGm(
                scriptStore, webView.getWebViewClient().getJsBridgeName(),
                webView.getWebViewClient().getSecret()));
        webView.setWebChromeClient(new TabWebChromeClient(null));
        webView.setDownloadListener(new ScriptBrowser.ScriptBrowserDownloadListener(this));

        if (webViewReadyListener != null) {
            webViewReadyListener.onWebViewReady(webView);
            WebChromeClient chrome = webView.getWebChromeClient();
            if (!(chrome instanceof TabWebChromeClient)) {
                webView.setWebChromeClient(new TabWebChromeClient(chrome));
            }
        }
        propagateToClient();
    }

    private void propagateToClient() {
        if (webView == null) return;
        WebViewClient client = webView.getWebViewClient();
        if (client instanceof ScriptBrowserCompat.ScriptBrowserWebViewClientGm) {
            ScriptBrowserCompat.ScriptBrowserWebViewClientGm compatClient =
                    (ScriptBrowserCompat.ScriptBrowserWebViewClientGm) client;
            compatClient.setTabCallback(callback);
            compatClient.setTabPosition(position);
        }
    }

    private void loadUrl(String url) {
        if (url == null || url.isEmpty()) {
            url = "about:blank";
        }
        currentUrl = url;
        if (webView != null) {
            webView.loadUrl(url);
        }
    }

    public void loadUrlPublic(String url) {
        loadUrl(url);
    }

    public void goBack() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        }
    }

    public void goForward() {
        if (webView != null && webView.canGoForward()) {
            webView.goForward();
        }
    }

    public void reload() {
        if (webView != null) {
            webView.reload();
        }
    }

    public void stopLoading() {
        if (webView != null) {
            webView.stopLoading();
        }
    }

    public boolean canGoBack() {
        return webView != null && webView.canGoBack();
    }

    public boolean canGoForward() {
        return webView != null && webView.canGoForward();
    }

    public String getCurrentUrl() {
        return (webView != null) ? webView.getUrl() : currentUrl;
    }

    public String getCurrentTitle() {
        return (webView != null) ? webView.getTitle() : currentTitle;
    }

    public WebViewGm getWebView() {
        return webView;
    }

    public void setScriptStore(ScriptStore scriptStore) {
        this.scriptStore = scriptStore;
        if (webView != null) {
            webView.setScriptStore(scriptStore);
        }
    }

    public void setTabCallback(TabCallback callback) {
        this.callback = callback;
        propagateToClient();
    }

    public void setOnWebViewReadyListener(ScriptBrowserView.OnWebViewReadyListener listener) {
        this.webViewReadyListener = listener;
    }

    public void setPageContentSettings(boolean loadImages, boolean enableJavaScript) {
        this.defaultLoadImages = loadImages;
        this.defaultEnableJavaScript = enableJavaScript;
        if (webView != null) {
            WebSettings settings = webView.getSettings();
            settings.setBlockNetworkImage(!loadImages);
            settings.setLoadsImagesAutomatically(loadImages);
            settings.setAllowFileAccess(loadImages);
            settings.setAllowContentAccess(loadImages);
            settings.setJavaScriptEnabled(enableJavaScript);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (webView != null) {
            webView.onPause();
            webView.pauseTimers();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
            webView.resumeTimers();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (webView != null) {
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.destroy();
            webView = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
    }

    private class TabWebChromeClient extends WebChromeClient {
        private final WebChromeClient delegate;

        TabWebChromeClient(WebChromeClient delegate) {
            this.delegate = delegate;
        }

        @Override
        public void onProgressChanged(WebView view, int progress) {
            if (delegate != null) {
                delegate.onProgressChanged(view, progress);
            }
        }

        @Override
        public void onReceivedTitle(WebView view, String title) {
            if (delegate != null) {
                delegate.onReceivedTitle(view, title);
            }
            currentTitle = title;
            if (callback != null) {
                callback.onTitleChanged(position, title);
            }
        }

        @Override
        public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback, FileChooserParams fileChooserParams) {
            if (delegate != null) {
                return delegate.onShowFileChooser(webView, filePathCallback, fileChooserParams);
            }
            return false;
        }
    }
}
