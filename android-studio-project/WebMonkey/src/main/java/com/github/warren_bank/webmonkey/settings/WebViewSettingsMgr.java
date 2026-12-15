package com.github.warren_bank.webmonkey.settings;

import android.content.Context;
import android.os.Build;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

import at.pardus.android.webview.gm.store.ui.BrowserSettingsListener;
import at.pardus.android.webview.gm.store.ui.ScriptBrowserView;

public class WebViewSettingsMgr {

  private static Context context = null;
  private static WebView webView = null;

  public static void notifyClearCache() {
    BrowserSettingsListener l = ScriptBrowserView.getBrowserSettingsListener();
    if (l != null) l.onClearCache();
  }

  public static void notifyClearHistory() {
    BrowserSettingsListener l = ScriptBrowserView.getBrowserSettingsListener();
    if (l != null) l.onClearHistory();
  }

  public static void notifyClearCookies() {
    BrowserSettingsListener l = ScriptBrowserView.getBrowserSettingsListener();
    if (l != null) l.onClearCookies();
  }

  public static void notifyImagesChanged(boolean enabled) {
    BrowserSettingsListener l = ScriptBrowserView.getBrowserSettingsListener();
    if (l != null) l.onImagesChanged(enabled);
  }

  public static void notifyJavaScriptChanged(boolean enabled) {
    BrowserSettingsListener l = ScriptBrowserView.getBrowserSettingsListener();
    if (l != null) l.onJavaScriptChanged(enabled);
  }

  public static void initStaticResources(Context context, WebView webView) {
    WebViewSettingsMgr.context = context;
    WebViewSettingsMgr.webView = webView;
  }

  public static void initWebView() {
    if ((webView == null) || (context == null)) return;

    updateRemoteDebugger();

    applyPageContentSettings(context, webView);

    webView.setInitialScale(0);
    webView.setHorizontalScrollBarEnabled(false);
    webView.setVerticalScrollBarEnabled(false);
  }

  public static void applyPageContentSettings(Context context, WebView webView) {
    if ((context == null) || (webView == null)) return;

    WebSettings webSettings = webView.getSettings();
    webSettings.setLoadWithOverviewMode(true);
    webSettings.setSupportZoom(true);
    webSettings.setBuiltInZoomControls(SettingsUtils.getZoomControls(context));
    webSettings.setDisplayZoomControls(SettingsUtils.getZoomControls(context));
    webSettings.setUseWideViewPort(false);
    webSettings.setJavaScriptEnabled(SettingsUtils.getEnableJavaScript(context));
    webSettings.setDomStorageEnabled(true);
    webSettings.setDatabaseEnabled(true);
    webSettings.setCacheMode(WebSettings.LOAD_DEFAULT);
    webSettings.setSaveFormData(SettingsUtils.getSaveFormData(context));
    webSettings.setSavePassword(false);
    webSettings.setBlockNetworkImage(!SettingsUtils.getLoadImages(context));
    webSettings.setBlockNetworkLoads(false);
    webSettings.setSupportMultipleWindows(!SettingsUtils.getBlockPopups(context));
    webSettings.setJavaScriptCanOpenWindowsAutomatically(false);
    webSettings.setLoadsImagesAutomatically(SettingsUtils.getLoadImages(context));
    webSettings.setAllowFileAccess(SettingsUtils.getAllowFileAccess(context));
    webSettings.setAllowContentAccess(SettingsUtils.getAllowFileAccess(context));
    webSettings.setNeedInitialFocus(false);

    if (Build.VERSION.SDK_INT >= 17) {
      webSettings.setMediaPlaybackRequiresUserGesture(false);
    }
    if (Build.VERSION.SDK_INT >= 21) {
      webSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
    }

    String agent = SettingsUtils.getUserAgent(context, false);
    webSettings.setUserAgentString(agent);
  }

  public static String getDefaultUserAgent() {
    if ((webView == null) || (context == null)) return null;

    if (Build.VERSION.SDK_INT >= 17)
      return WebSettings.getDefaultUserAgent(context);

    try {
      return System.getProperty("http.agent");
    }
    catch(Exception e) {}

    return null;
  }

  public static void updateUserAgent() {
    if ((webView == null) || (context == null)) return;

    WebSettings webSettings = webView.getSettings();
    String agent = SettingsUtils.getUserAgent(context, false);
    webSettings.setUserAgentString(agent);
  }

  public static void updateRemoteDebugger() {
    if ((webView == null) || (context == null)) return;

    boolean enabled = (Build.VERSION.SDK_INT >= 19)
      ? SettingsUtils.getEnableRemoteDebuggerPreference(context)
      : false;

    WebView.setWebContentsDebuggingEnabled(enabled);
  }

  public static void removeAllCookies() {
    CookieManager cookieMgr = CookieManager.getInstance();
    cookieMgr.removeSessionCookie();
    cookieMgr.removeAllCookie();
  }

}

