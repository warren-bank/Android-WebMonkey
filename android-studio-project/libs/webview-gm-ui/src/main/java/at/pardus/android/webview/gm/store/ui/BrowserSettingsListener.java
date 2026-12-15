package at.pardus.android.webview.gm.store.ui;

/**
 * Listener for runtime browser settings changes originating from the
 * Settings screen, propagated back to the active tab(s).
 */
public interface BrowserSettingsListener {
    void onClearCache();

    void onClearHistory();

    void onClearCookies();

    void onImagesChanged(boolean enabled);

    void onJavaScriptChanged(boolean enabled);
}
