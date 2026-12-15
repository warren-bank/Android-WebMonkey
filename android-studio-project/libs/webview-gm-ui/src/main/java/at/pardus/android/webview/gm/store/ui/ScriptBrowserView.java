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

import at.pardus.android.webview.gm.run.WebViewClientGm;
import at.pardus.android.webview.gm.run.WebViewGm;
import at.pardus.android.webview.gm.store.ScriptStore;
import at.pardus.android.webview.gm.store.ScriptStoreSQLite;
import at.pardus.android.webview.gm.store.BookmarkStore;
import at.pardus.android.webview.gm.store.BookmarkStore.Bookmark;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.content.res.ColorStateList;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.List;

public class ScriptBrowserView extends LinearLayout implements BrowserSettingsListener {

    private static final String TAG = "ScriptBrowserView";
    private static final String DEFAULT_HOME_URL = "https://www.google.com";
    private static final String PREFS_NAME = "ScriptBrowserPrefs";
    private static final String KEY_DEFAULT_SEARCH_ENGINE = "default_search_engine";
    private static final String KEY_CUSTOM_SEARCH_ENGINE = "custom_search_engine";

    private static final String[] SEARCH_ENGINE_NAMES = {"Google", "DuckDuckGo", "Bing", "Yahoo", "Custom"};
    private static final String[] SEARCH_ENGINE_URLS = {
            "https://www.google.com/search?q=%s",
            "https://duckduckgo.com/?q=%s",
            "https://www.bing.com/search?q=%s",
            "https://search.yahoo.com/search?p=%s",
            ""
    };

    private TabLayout tabLayout;
    private ViewPager2 viewPager;
    private TabAdapter tabAdapter;
    private EditText addressField;
    private ImageButton btnBack, btnForward, btnRefresh, btnBookmark, btnNewTab, btnMenu;

    private ScriptStore scriptStore;
    private BookmarkStore bookmarkStore;
    private String defaultSearchEngine;
    private String customSearchEngineUrl;
    private String homeUrl;
    private Context context;
    private FragmentActivity fragmentActivity;

    private boolean defaultLoadImages = true;
    private boolean defaultEnableJavaScript = true;

    private Runnable settingsOpenListener;

    public void setOnSettingsOpenListener(Runnable listener) {
        this.settingsOpenListener = listener;
    }

    private Runnable bookmarksOpenListener;

    public void setOnBookmarksOpenListener(Runnable listener) {
        this.bookmarksOpenListener = listener;
    }

    private Runnable historyOpenListener;

    public void setOnHistoryOpenListener(Runnable listener) {
        this.historyOpenListener = listener;
    }

    private Runnable scriptListOpenListener;

    public void setOnScriptListOpenListener(Runnable listener) {
        this.scriptListOpenListener = listener;
    }

    private Runnable updateScriptsListener;

    public void setOnUpdateScriptsListener(Runnable listener) {
        this.updateScriptsListener = listener;
    }

    private Runnable backupDatabaseListener;

    public void setOnBackupDatabaseListener(Runnable listener) {
        this.backupDatabaseListener = listener;
    }

    private Runnable restoreDatabaseListener;

    public void setOnRestoreDatabaseListener(Runnable listener) {
        this.restoreDatabaseListener = listener;
    }

    public interface DownloadPageListener {
        void onDownloadPage(String url);
    }

    private DownloadPageListener downloadPageListener;

    public void setOnDownloadPageListener(DownloadPageListener listener) {
        this.downloadPageListener = listener;
    }

    private static BrowserSettingsListener browserSettingsListener;

    public static void setBrowserSettingsListener(BrowserSettingsListener listener) {
        browserSettingsListener = listener;
    }

    public static BrowserSettingsListener getBrowserSettingsListener() {
        return browserSettingsListener;
    }

    public interface BrowserCallback {
        void onUrlChanged(String url);
        void onTitleChanged(String title);
        void onPageStarted(String url);
        void onPageFinished(String url, String title);
        WebViewGm getWebViewForTab(int position);
        void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype);
        void onHistoryItem(String url, String title);
        void onDownloadPage(String url);
    }
    private BrowserCallback browserCallback;

    public interface OnWebViewReadyListener {
        void onWebViewReady(WebViewGm webView);
    }
    private OnWebViewReadyListener webViewReadyListener;

    public ScriptBrowserView(@NonNull Context context) {
        super(context);
        this.context = context;
        init(null);
    }

    public ScriptBrowserView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        this.context = context;
        init(attrs);
    }

    public ScriptBrowserView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        this.context = context;
        init(attrs);
    }

    private void init(AttributeSet attrs) {
        setOrientation(VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.script_browser_view, this, true);

        tabLayout = findViewById(R.id.tabLayout);
        viewPager = findViewById(R.id.viewPager);
        addressField = findViewById(R.id.addressField);
        btnBack = findViewById(R.id.btnBack);
        btnForward = findViewById(R.id.btnForward);
        btnRefresh = findViewById(R.id.btnRefresh);
        btnBookmark = findViewById(R.id.btnBookmark);
        btnNewTab = findViewById(R.id.btnNewTab);
        btnMenu = findViewById(R.id.btnMenu);

        fragmentActivity = findFragmentActivity(context);
        setBrowserSettingsListener(this);
    }

    private static FragmentActivity findFragmentActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof FragmentActivity) {
                return (FragmentActivity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    public void setOnWebViewReadyListener(OnWebViewReadyListener listener) {
        this.webViewReadyListener = listener;
        if (tabAdapter != null) {
            tabAdapter.setOnWebViewReadyListener(listener);
        }
        if (listener != null) {
            WebViewGm webView = getCurrentWebView();
            if (webView != null) {
                listener.onWebViewReady(webView);
            }
        }
    }

    public void initialize(ScriptStore scriptStore, String homeUrl, BrowserCallback callback) {
        this.scriptStore = scriptStore;
        this.homeUrl = homeUrl != null && !homeUrl.isEmpty() ? homeUrl : DEFAULT_HOME_URL;
        this.browserCallback = callback;
        if (bookmarkStore == null) {
            bookmarkStore = new BookmarkStore(context);
        }
        loadPreferences();
        setupTabLayout();
        setupAddressField();
        setupButtons();
        if (tabAdapter != null && tabAdapter.getTabCount() == 0) {
            addNewTab(this.homeUrl);
        }
    }

    private void loadPreferences() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        defaultSearchEngine = prefs.getString(KEY_DEFAULT_SEARCH_ENGINE, "Google");
        customSearchEngineUrl = prefs.getString(KEY_CUSTOM_SEARCH_ENGINE, "");
    }

    private void savePreferences() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(KEY_DEFAULT_SEARCH_ENGINE, defaultSearchEngine);
        editor.putString(KEY_CUSTOM_SEARCH_ENGINE, customSearchEngineUrl);
        editor.apply();
    }

    private void setupTabLayout() {
        if (fragmentActivity == null) {
            Log.e(TAG, "FragmentActivity not available, tabs will not work");
            return;
        }
        tabAdapter = new TabAdapter(fragmentActivity);
        tabAdapter.setOnWebViewReadyListener(webViewReadyListener);
        tabAdapter.setScriptStore(scriptStore);
        tabAdapter.setTabCallback(new BrowserTabFragment.TabCallback() {
            @Override public void onPageStarted(int position, String url) {
                if (position == viewPager.getCurrentItem()) {
                    updateAddressField(url);
                    updateNavigationButtons();
                }
                if (browserCallback != null) browserCallback.onPageStarted(url);
            }
            @Override public void onPageFinished(int position, String url, String title) {
                updateTabTitle(position, title);
                if (position == viewPager.getCurrentItem()) {
                    updateAddressField(url);
                    updateBookmarkButton(url);
                    updateNavigationButtons();
                }
                if (browserCallback != null) {
                    browserCallback.onPageFinished(url, title);
                    browserCallback.onHistoryItem(url, title);
                }
            }
            @Override public void onTitleChanged(int position, String title) {
                updateTabTitle(position, title);
                if (browserCallback != null) browserCallback.onTitleChanged(title);
            }
            @Override public void onUrlChanged(int position, String url) {
                if (position == viewPager.getCurrentItem()) {
                    updateAddressField(url);
                    updateBookmarkButton(url);
                }
                if (browserCallback != null) browserCallback.onUrlChanged(url);
            }
        });
        viewPager.setAdapter(tabAdapter);
        viewPager.setUserInputEnabled(false);
        viewPager.setOffscreenPageLimit(1);
        new TabLayoutMediator(tabLayout, viewPager, (tab, position) -> {
            TabAdapter.TabItem tabItem = tabAdapter.getTab(position);
            String title = (tabItem != null && tabItem.title != null) ? tabItem.title : context.getString(R.string.new_tab_title);
            if (title.length() > 20) title = title.substring(0, 20) + "...";

            View tabView = LayoutInflater.from(context).inflate(R.layout.tab_close_item, tabLayout, false);
            TextView tabTitle = tabView.findViewById(R.id.tab_title);
            tabTitle.setText(title);
            ImageButton btnClose = tabView.findViewById(R.id.tab_close);
            btnClose.setOnClickListener(v -> closeTab(tab.getPosition()));
            tab.setCustomView(tabView);
        }).attach();
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) {
                int position = tab.getPosition();
                viewPager.setCurrentItem(position, false);
                BrowserTabFragment fragment = tabAdapter.getFragment(position);
                if (fragment != null) {
                    updateAddressField(fragment.getCurrentUrl());
                    updateNavigationButtons();
                    updateBookmarkButton(fragment.getCurrentUrl());
                }
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupAddressField() {
        addressField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                String input = addressField.getText().toString().trim();
                if (!input.isEmpty()) loadUrl(input);
                hideKeyboard();
                return true;
            }
            return false;
        });
        addressField.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) addressField.selectAll();
        });
    }

    private void setupButtons() {
        btnBack.setOnClickListener(v -> {
            BrowserTabFragment fragment = getCurrentTabFragment();
            if (fragment != null) fragment.goBack();
        });
        btnForward.setOnClickListener(v -> {
            BrowserTabFragment fragment = getCurrentTabFragment();
            if (fragment != null) fragment.goForward();
        });
        btnRefresh.setOnClickListener(v -> {
            BrowserTabFragment fragment = getCurrentTabFragment();
            if (fragment != null) fragment.reload();
        });
        btnBookmark.setOnClickListener(v -> toggleBookmark());
        btnNewTab.setOnClickListener(v -> addNewTab("about:blank"));
        btnMenu.setOnClickListener(v -> showMainMenu(v));
    }

    BrowserTabFragment getCurrentTabFragment() {
        if (tabAdapter == null) return null;
        return tabAdapter.getFragment(viewPager.getCurrentItem());
    }

    private void addNewTab(String url) {
        if (tabAdapter == null) return;
        final String tabUrl = (url == null || url.isEmpty()) ? "about:blank" : url;
        tabAdapter.addTab(tabUrl, context.getString(R.string.new_tab_title));
        int newPosition = tabAdapter.getTabCount() - 1;
        viewPager.setCurrentItem(newPosition, false);
        if (tabUrl.equals("about:blank")) {
            updateAddressField(tabUrl);
            updateNavigationButtons();
        }
        // ensure the new tab loads the requested URL fresh instead of reusing a stale fragment
        viewPager.post(() -> {
            BrowserTabFragment fragment = tabAdapter.getFragment(newPosition);
            if (fragment != null) {
                fragment.loadUrlPublic(tabUrl);
            }
        });
    }

    public void setPageContentSettings(boolean loadImages, boolean enableJavaScript) {
        this.defaultLoadImages = loadImages;
        this.defaultEnableJavaScript = enableJavaScript;
        if (tabAdapter != null) {
            tabAdapter.setPageContentSettings(loadImages, enableJavaScript);
        }
    }

    private void closeTab(int position) {
        if (tabAdapter == null) return;
        if (position < 0 || position >= tabAdapter.getTabCount()) return;
        int count = tabAdapter.getTabCount();
        if (count <= 1) {
            BrowserTabFragment fragment = tabAdapter.getFragment(position);
            if (fragment != null) fragment.loadUrlPublic(this.homeUrl);
            return;
        }
        tabAdapter.removeTab(position);
        final int newPosition = Math.min(position, tabAdapter.getTabCount() - 1);
        // Post so ViewPager2 settles after notifyItemRemoved before we switch tabs
        viewPager.post(new Runnable() {
            @Override
            public void run() {
                viewPager.setCurrentItem(newPosition, false);
                BrowserTabFragment fragment = tabAdapter.getFragment(newPosition);
                if (fragment != null) {
                    updateAddressField(fragment.getCurrentUrl());
                    updateNavigationButtons();
                    updateBookmarkButton(fragment.getCurrentUrl());
                }
            }
        });
    }

    private void loadUrl(String input) {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;
        String url = normalizeUrl(input);
        fragment.loadUrlPublic(url);
    }

    private String normalizeUrl(String input) {
        input = input.trim();
        if (input.contains(".") && !input.contains(" ") &&
            (input.startsWith("http://") || input.startsWith("https://") ||
             input.startsWith("file://") || input.startsWith("about:"))) {
            return input;
        }
        if (input.matches("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$")) {
            return "https://" + input;
        }
        return buildSearchUrl(input);
    }

    private String buildSearchUrl(String query) {
        String encodedQuery = Uri.encode(query);
        int engineIndex = -1;
        for (int i = 0; i < SEARCH_ENGINE_NAMES.length; i++) {
            if (SEARCH_ENGINE_NAMES[i].equals(defaultSearchEngine)) {
                engineIndex = i;
                break;
            }
        }
        if (engineIndex == SEARCH_ENGINE_NAMES.length - 1 && !TextUtils.isEmpty(customSearchEngineUrl)) {
            return String.format(customSearchEngineUrl, encodedQuery);
        } else if (engineIndex >= 0 && engineIndex < SEARCH_ENGINE_URLS.length) {
            return String.format(SEARCH_ENGINE_URLS[engineIndex], encodedQuery);
        } else {
            return String.format(SEARCH_ENGINE_URLS[0], encodedQuery);
        }
    }

    private void updateAddressField(String url) {
        if (url == null || url.isEmpty() || url.equals("about:blank")) {
            addressField.setText("");
        } else {
            addressField.setText(url);
        }
    }

    private void updateTabTitle(int position, String title) {
        if (title != null && !title.isEmpty()) {
            tabAdapter.updateTabTitle(position, title);
            String displayTitle = title.length() > 20 ? title.substring(0, 20) + "..." : title;
            TabLayout.Tab tab = tabLayout.getTabAt(position);
            if (tab != null) {
                View customView = tab.getCustomView();
                TextView titleView = (customView != null) ? customView.findViewById(R.id.tab_title) : null;
                if (titleView != null) {
                    titleView.setText(displayTitle);
                } else {
                    tab.setText(displayTitle);
                }
            }
        }
    }

    private void updateNavigationButtons() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment != null) {
            btnBack.setEnabled(fragment.canGoBack());
            btnBack.setAlpha(fragment.canGoBack() ? 1.0f : 0.5f);
            btnForward.setEnabled(fragment.canGoForward());
            btnForward.setAlpha(fragment.canGoForward() ? 1.0f : 0.5f);
        }
    }

    private void updateBookmarkButton(String url) {
        if (url != null && bookmarkStore.isBookmarked(url)) {
            btnBookmark.setImageResource(android.R.drawable.btn_star_big_on);
            btnBookmark.setColorFilter(ContextCompat.getColor(context, android.R.color.holo_orange_light));
        } else {
            btnBookmark.setImageResource(android.R.drawable.btn_star_big_off);
            btnBookmark.clearColorFilter();
        }
    }

    private void toggleBookmark() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;
        String url = fragment.getCurrentUrl();
        String title = fragment.getCurrentTitle();
        if (bookmarkStore.isBookmarked(url)) {
            long id = bookmarkStore.getBookmarkIdByUrl(url);
            if (id != -1) {
                bookmarkStore.deleteBookmark(id);
                Toast.makeText(context, R.string.delete_bookmark, Toast.LENGTH_SHORT).show();
            }
        } else {
            showAddBookmarkDialog(title, url);
        }
        updateBookmarkButton(url);
    }

    private void showAddBookmarkDialog(String title, String url) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.add_bookmark);
        EditText nameInput = new EditText(context);
        nameInput.setHint(R.string.bookmark_name);
        nameInput.setText(title != null ? title : "");
        builder.setView(nameInput);
        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String name = nameInput.getText().toString().trim();
            if (!name.isEmpty()) {
                bookmarkStore.addBookmark(name, url);
                Toast.makeText(context, R.string.add_bookmark, Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void showMainMenu(View anchor) {
        PopupMenu popup = new PopupMenu(context, anchor);
        MenuInflater inflater = popup.getMenuInflater();
        inflater.inflate(R.menu.browser_popup_menu, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.menu_new_tab) { addNewTab("about:blank"); return true; }
            else if (itemId == R.id.menu_close_tab) { closeTab(viewPager.getCurrentItem()); return true; }
            else if (itemId == R.id.menu_bookmarks) {
                if (bookmarksOpenListener != null) {
                    bookmarksOpenListener.run();
                }
                return true;
            }
            else if (itemId == R.id.menu_search_engines) { showSearchEngineDialog(); return true; }
            else if (itemId == R.id.menu_history) {
                if (historyOpenListener != null) {
                    historyOpenListener.run();
                }
                return true;
            }
            else if (itemId == R.id.menu_find_in_page) { showFindInPageDialog(); return true; }
            else if (itemId == R.id.menu_request_desktop_site) { toggleDesktopSite(); return true; }
            else if (itemId == R.id.menu_database_backup) {
                if (backupDatabaseListener != null) {
                    backupDatabaseListener.run();
                }
                return true;
            }
            else if (itemId == R.id.menu_database_restore) {
                if (restoreDatabaseListener != null) {
                    restoreDatabaseListener.run();
                }
                return true;
            }
            else if (itemId == R.id.menu_settings) {
                if (settingsOpenListener != null) {
                    settingsOpenListener.run();
                }
                return true;
            }
            else if (itemId == R.id.menu_list) {
                if (scriptListOpenListener != null) {
                    scriptListOpenListener.run();
                }
                return true;
            }
            else if (itemId == R.id.menu_update_scripts) {
                if (updateScriptsListener != null) {
                    updateScriptsListener.run();
                }
                return true;
            }
            else if (itemId == R.id.menu_exit) { if (context instanceof Activity) ((Activity) context).finish(); return true; }
            return false;
        });
        popup.show();
    }

    private void showBookmarksDialog() {
        List<Bookmark> bookmarks = bookmarkStore.getAllBookmarks();
        if (bookmarks.isEmpty()) { Toast.makeText(context, "No bookmarks yet", Toast.LENGTH_SHORT).show(); return; }
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.bookmarks);
        String[] items = new String[bookmarks.size()];
        for (int i = 0; i < bookmarks.size(); i++) items[i] = bookmarks.get(i).title + "\n" + bookmarks.get(i).url;
        builder.setItems(items, (dialog, which) -> {
            Bookmark bookmark = bookmarks.get(which);
            showBookmarkOptionsDialog(bookmark);
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void showBookmarkOptionsDialog(Bookmark bookmark) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(bookmark.title);
        builder.setMessage(bookmark.url);
        builder.setPositiveButton(R.string.open_in_new_tab, (dialog, which) -> addNewTab(bookmark.url));
        builder.setNeutralButton(R.string.edit_bookmark, (dialog, which) -> showEditBookmarkDialog(bookmark));
        builder.setNegativeButton(R.string.delete_bookmark, (dialog, which) -> {
            bookmarkStore.deleteBookmark(bookmark.id);
            Toast.makeText(context, R.string.delete_bookmark, Toast.LENGTH_SHORT).show();
        });
        builder.show();
    }

    private void showEditBookmarkDialog(Bookmark bookmark) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.edit_bookmark);
        EditText nameInput = new EditText(context);
        nameInput.setHint(R.string.bookmark_name);
        nameInput.setText(bookmark.title);
        builder.setView(nameInput);
        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String name = nameInput.getText().toString().trim();
            if (!name.isEmpty()) {
                bookmarkStore.updateBookmark(bookmark.id, name, bookmark.url);
                Toast.makeText(context, "Bookmark updated", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    public void showSearchEngineDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.default_search_engine);
        int checkedItem = 0;
        for (int i = 0; i < SEARCH_ENGINE_NAMES.length; i++) {
            if (SEARCH_ENGINE_NAMES[i].equals(defaultSearchEngine)) { checkedItem = i; break; }
        }
        builder.setSingleChoiceItems(SEARCH_ENGINE_NAMES, checkedItem, (dialog, which) -> {
            defaultSearchEngine = SEARCH_ENGINE_NAMES[which];
            if (which == SEARCH_ENGINE_NAMES.length - 1) showCustomSearchEngineDialog();
            else { savePreferences(); dialog.dismiss(); }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void showCustomSearchEngineDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.search_engine_url);
        EditText input = new EditText(context);
        input.setHint(R.string.search_engine_url);
        input.setText(customSearchEngineUrl);
        builder.setView(input);
        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String url = input.getText().toString().trim();
            if (url.contains("%s")) {
                customSearchEngineUrl = url;
                savePreferences();
                Toast.makeText(context, "Custom search engine saved", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(context, "URL must contain %s for query", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(R.string.cancel, (dialog, which) -> {
            defaultSearchEngine = SEARCH_ENGINE_NAMES[0];
            savePreferences();
        });
        builder.show();
    }

    public void showFindInPageDialog() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.find_in_page);
        EditText input = new EditText(context);
        input.setHint("Search...");
        builder.setView(input);
        builder.setPositiveButton(R.string.find_in_page, (dialog, which) -> {
            String query = input.getText().toString().trim();
            if (!query.isEmpty() && fragment.getWebView() != null) fragment.getWebView().findAllAsync(query);
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    public void toggleDesktopSite() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;
        WebSettings settings = fragment.getWebView().getSettings();
        boolean isDesktop = settings.getUserAgentString().contains("Windows NT");
        if (isDesktop) {
            settings.setUserAgentString(System.getProperty("http.agent"));
            Toast.makeText(context, "Mobile site", Toast.LENGTH_SHORT).show();
        } else {
            settings.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
            Toast.makeText(context, "Desktop site", Toast.LENGTH_SHORT).show();
        }
        fragment.reload();
    }

    public void downloadCurrentPage() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;
        String url = fragment.getCurrentUrl();
        if (url != null && !url.equals("about:blank")) {
            if (downloadPageListener != null) {
                downloadPageListener.onDownloadPage(url);
            }
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && addressField != null) imm.hideSoftInputFromWindow(addressField.getWindowToken(), 0);
    }

    public void onResume() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment != null) fragment.onResume();
    }

    public void onPause() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment != null) fragment.onPause();
    }

    // ---------------------------------------------------------
    // BrowserSettingsListener (runtime settings propagation)
    // ---------------------------------------------------------

    @Override
    public void onClearCache() {
        if (tabAdapter == null) return;
        for (TabAdapter.TabItem tab : tabAdapter.getAllTabs()) {
            BrowserTabFragment fragment = tab.fragment;
            if (fragment != null && fragment.getWebView() != null) {
                fragment.getWebView().clearCache(true);
            }
        }
    }

    @Override
    public void onClearHistory() {
        if (tabAdapter == null) return;
        for (TabAdapter.TabItem tab : tabAdapter.getAllTabs()) {
            BrowserTabFragment fragment = tab.fragment;
            if (fragment != null && fragment.getWebView() != null) {
                fragment.getWebView().clearHistory();
            }
        }
    }

    @Override
    public void onClearCookies() {
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.removeSessionCookie();
        cookieManager.removeAllCookie();
    }

    @Override
    public void onImagesChanged(boolean enabled) {
        this.defaultLoadImages = enabled;
        if (tabAdapter != null) {
            tabAdapter.setPageContentSettings(enabled, this.defaultEnableJavaScript);
        }
    }

    @Override
    public void onJavaScriptChanged(boolean enabled) {
        this.defaultEnableJavaScript = enabled;
        if (tabAdapter != null) {
            tabAdapter.setPageContentSettings(this.defaultLoadImages, enabled);
        }
    }

    public void onDestroy() {
        if (bookmarkStore != null) bookmarkStore.close();
        if (tabAdapter != null) {
            for (int i = 0; i < tabAdapter.getTabCount(); i++) {
                BrowserTabFragment fragment = tabAdapter.getFragment(i);
                if (fragment != null) fragment.onDestroy();
            }
        }
    }

    public boolean onBackPressed() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment != null && fragment.canGoBack()) { fragment.goBack(); return true; }
        else if (tabAdapter != null && tabAdapter.getTabCount() > 1) { closeTab(viewPager.getCurrentItem()); return true; }
        return false;
    }

    public void newTab() {
        addNewTab("about:blank");
    }

    public void closeCurrentTab() {
        if (viewPager != null) {
            closeTab(viewPager.getCurrentItem());
        }
    }

    public WebViewGm getCurrentWebView() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        return fragment != null ? fragment.getWebView() : null;
    }

    public String getCurrentUrl() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        return fragment != null ? fragment.getCurrentUrl() : "about:blank";
    }

    public void loadUrlPublic(String url) {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment != null) fragment.loadUrlPublic(url);
    }

    public void setScriptStore(ScriptStore scriptStore) {
        this.scriptStore = scriptStore;
        if (tabAdapter != null) tabAdapter.setScriptStore(scriptStore);
    }

    public void setWebViewClientForCurrentTab(WebViewClientGm client) {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment != null) fragment.getWebView().setWebViewClient(client);
    }

    public static class ScriptBrowserDownloadListener implements DownloadListener {
        private final Fragment fragment;
        public ScriptBrowserDownloadListener(Fragment fragment) { this.fragment = fragment; }
        @Override public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
            if (fragment.getActivity() instanceof ScriptBrowserView.BrowserCallback) {
                ((ScriptBrowserView.BrowserCallback) fragment.getActivity()).onDownloadStart(url, userAgent, contentDisposition, mimetype);
            }
        }
    }

    public static class ScriptBrowserWebViewClientGm extends WebViewClientGm {
        public ScriptBrowserWebViewClientGm(ScriptStore scriptStore, String jsBridgeName, String secret) {
            super(scriptStore, jsBridgeName, secret);
        }
    }
}
