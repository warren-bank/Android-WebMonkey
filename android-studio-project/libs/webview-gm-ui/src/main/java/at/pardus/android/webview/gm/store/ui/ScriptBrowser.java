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
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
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
import android.webkit.DownloadListener;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.List;

/**
 * Main browser activity with tabs, bookmarks, and search functionality.
 */
public class ScriptBrowser extends AppCompatActivity {

    private static final String TAG = "ScriptBrowser";
    private static final String DEFAULT_HOME_URL = "https://www.google.com";
    private static final String PREFS_NAME = "ScriptBrowserPrefs";
    private static final String KEY_DEFAULT_SEARCH_ENGINE = "default_search_engine";
    private static final String KEY_CUSTOM_SEARCH_ENGINE = "custom_search_engine";

    // Search engines
    private static final String[] SEARCH_ENGINE_NAMES = {"Google", "DuckDuckGo", "Bing", "Yahoo", "Custom"};
    private static final String[] SEARCH_ENGINE_URLS = {
            "https://www.google.com/search?q=%s",
            "https://duckduckgo.com/?q=%s",
            "https://www.bing.com/search?q=%s",
            "https://search.yahoo.com/search?p=%s",
            ""
    };

    // UI Components
    private TabLayout tabLayout;
    private ViewPager2 viewPager;
    private TabAdapter tabAdapter;
    private EditText addressField;
    private ImageButton btnBack, btnForward, btnRefresh, btnBookmark, btnNewTab, btnMenu;

    // Data
    private ScriptStore scriptStore;
    private BookmarkStore bookmarkStore;
    private String defaultSearchEngine;
    private String customSearchEngineUrl;
    private String homeUrl;

    // For download listener
    private BrowserTabFragment currentTabFragment;

    public ScriptBrowser() {
        // Default constructor
    }

    public ScriptBrowser(Context context, ScriptStore scriptStore, String homeUrl) {
        this.scriptStore = scriptStore;
        this.homeUrl = homeUrl != null && !homeUrl.isEmpty() ? homeUrl : DEFAULT_HOME_URL;
        // Note: bookmarkStore will be initialized in onCreate
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.script_browser);

        // Initialize stores
        if (scriptStore == null) {
            scriptStore = new ScriptStoreSQLite(this);
            ((ScriptStoreSQLite) scriptStore).open();
        }
        bookmarkStore = new BookmarkStore(this);

        // Use home URL from constructor or default
        String effectiveHomeUrl = homeUrl != null ? homeUrl : DEFAULT_HOME_URL;

        // Load preferences
        loadPreferences();

        // Setup UI
        setupViews();
        setupTabLayout();
        setupAddressField();
        setupButtons();

        // Add initial tab if no tabs exist
        if (tabAdapter.getTabCount() == 0) {
            addNewTab(effectiveHomeUrl);
        }
    }

    private void loadPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        defaultSearchEngine = prefs.getString(KEY_DEFAULT_SEARCH_ENGINE, "Google");
        customSearchEngineUrl = prefs.getString(KEY_CUSTOM_SEARCH_ENGINE, "");
    }

    private void savePreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(KEY_DEFAULT_SEARCH_ENGINE, defaultSearchEngine);
        editor.putString(KEY_CUSTOM_SEARCH_ENGINE, customSearchEngineUrl);
        editor.apply();
    }

    private void setupViews() {
        tabLayout = findViewById(R.id.tabLayout);
        viewPager = findViewById(R.id.viewPager);
        addressField = findViewById(R.id.addressField);
        btnBack = findViewById(R.id.btnBack);
        btnForward = findViewById(R.id.btnForward);
        btnRefresh = findViewById(R.id.btnRefresh);
        btnBookmark = findViewById(R.id.btnBookmark);
        btnNewTab = findViewById(R.id.btnNewTab);
        btnMenu = findViewById(R.id.btnMenu);
    }

    private void setupTabLayout() {
        tabAdapter = new TabAdapter(this);
        tabAdapter.setScriptStore(scriptStore);
        tabAdapter.setTabCallback(new BrowserTabFragment.TabCallback() {
            @Override
            public void onPageStarted(int position, String url) {
                updateAddressField(url);
                updateNavigationButtons();
            }

            @Override
            public void onPageFinished(int position, String url, String title) {
                updateTabTitle(position, title);
                updateAddressField(url);
                updateBookmarkButton(url);
                updateNavigationButtons();
            }

            @Override
            public void onTitleChanged(int position, String title) {
                updateTabTitle(position, title);
            }

            @Override
            public void onUrlChanged(int position, String url) {
                updateAddressField(url);
                updateBookmarkButton(url);
            }
        });

        viewPager.setAdapter(tabAdapter);
        viewPager.setOffscreenPageLimit(3);

        new TabLayoutMediator(tabLayout, viewPager, (tab, position) -> {
            TabAdapter.TabItem tabItem = tabAdapter.getTab(position);
            if (tabItem != null) {
                tab.setText(tabItem.title != null ? tabItem.title : getString(R.string.new_tab_title));
            } else {
                tab.setText(getString(R.string.new_tab_title));
            }
        }).attach();

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int position = tab.getPosition();
                viewPager.setCurrentItem(position, false);
                BrowserTabFragment fragment = tabAdapter.getFragment(position);
                if (fragment != null) {
                    updateAddressField(fragment.getCurrentUrl());
                    updateNavigationButtons();
                    updateBookmarkButton(fragment.getCurrentUrl());
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupAddressField() {
        addressField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || 
                (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                String input = addressField.getText().toString().trim();
                if (!input.isEmpty()) {
                    loadUrl(input);
                }
                hideKeyboard();
                return true;
            }
            return false;
        });

        addressField.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                addressField.selectAll();
            }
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

        btnNewTab.setOnClickListener(v -> {
            String effectiveHomeUrl = homeUrl != null ? homeUrl : DEFAULT_HOME_URL;
            addNewTab(effectiveHomeUrl);
        });

        btnMenu.setOnClickListener(v -> showMainMenu(v));
    }

    private BrowserTabFragment getCurrentTabFragment() {
        return tabAdapter.getFragment(viewPager.getCurrentItem());
    }

    private void addNewTab(String url) {
        tabAdapter.addTab(url, getString(R.string.new_tab_title));
        int newPosition = tabAdapter.getTabCount() - 1;
        viewPager.setCurrentItem(newPosition, false);
    }

    private void closeTab(int position) {
        if (tabAdapter.getTabCount() <= 1) {
            // Don't close last tab, just navigate to home
            BrowserTabFragment fragment = tabAdapter.getFragment(position);
            if (fragment != null) {
                fragment.loadUrlPublic(DEFAULT_HOME_URL);
            }
            return;
        }
        tabAdapter.removeTab(position);
    }

    private void loadUrl(String input) {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;

        String url = normalizeUrl(input);
        fragment.loadUrlPublic(url);
    }

    private String normalizeUrl(String input) {
        input = input.trim();
        
        // Check if it's a URL
        if (input.contains(".") && !input.contains(" ") && 
            (input.startsWith("http://") || input.startsWith("https://") || 
             input.startsWith("file://") || input.startsWith("about:"))) {
            return input;
        }

        // Check if it looks like a domain
        if (input.matches("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$")) {
            return "https://" + input;
        }

        // Otherwise treat as search query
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
            // Custom search engine
            return String.format(customSearchEngineUrl, encodedQuery);
        } else if (engineIndex >= 0 && engineIndex < SEARCH_ENGINE_URLS.length) {
            return String.format(SEARCH_ENGINE_URLS[engineIndex], encodedQuery);
        } else {
            // Default to Google
            return String.format(SEARCH_ENGINE_URLS[0], encodedQuery);
        }
    }

    private void updateAddressField(String url) {
        if (url != null && !url.equals("about:blank")) {
            addressField.setText(url);
        }
    }

    private void updateTabTitle(int position, String title) {
        if (title != null && !title.isEmpty()) {
            tabAdapter.updateTabTitle(position, title);
            TabLayout.Tab tab = tabLayout.getTabAt(position);
            if (tab != null) {
                tab.setText(title.length() > 20 ? title.substring(0, 20) + "..." : title);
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
            btnBookmark.setColorFilter(getColor(android.R.color.holo_orange_light));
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
                Toast.makeText(this, R.string.delete_bookmark, Toast.LENGTH_SHORT).show();
            }
        } else {
            showAddBookmarkDialog(title, url);
        }
        updateBookmarkButton(url);
    }

    private void showAddBookmarkDialog(String title, String url) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.add_bookmark);

        EditText nameInput = new EditText(this);
        nameInput.setHint(R.string.bookmark_name);
        nameInput.setText(title != null ? title : "");
        builder.setView(nameInput);

        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String name = nameInput.getText().toString().trim();
            if (!name.isEmpty()) {
                bookmarkStore.addBookmark(name, url);
                Toast.makeText(this, R.string.add_bookmark, Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void showMainMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        MenuInflater inflater = popup.getMenuInflater();
        inflater.inflate(R.menu.impl_menu, popup.getMenu());

        popup.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.menu_new_tab) {
                String effectiveHomeUrl = homeUrl != null ? homeUrl : DEFAULT_HOME_URL;
                addNewTab(effectiveHomeUrl);
                return true;
            } else if (itemId == R.id.menu_bookmarks) {
                showBookmarksDialog();
                return true;
            } else if (itemId == R.id.menu_search_engines) {
                showSearchEngineDialog();
                return true;
            } else if (itemId == R.id.menu_history) {
                // TODO: Implement history
                Toast.makeText(this, "History not implemented yet", Toast.LENGTH_SHORT).show();
                return true;
            } else if (itemId == R.id.menu_find_in_page) {
                showFindInPageDialog();
                return true;
            } else if (itemId == R.id.menu_request_desktop_site) {
                toggleDesktopSite();
                return true;
            } else if (itemId == R.id.menu_download_page) {
                downloadCurrentPage();
                return true;
            } else if (itemId == R.id.menu_settings) {
                // TODO: Open settings
                Toast.makeText(this, "Settings not implemented yet", Toast.LENGTH_SHORT).show();
                return true;
            } else if (itemId == R.id.menu_exit) {
                finish();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void showBookmarksDialog() {
        List<Bookmark> bookmarks = bookmarkStore.getAllBookmarks();
        if (bookmarks.isEmpty()) {
            Toast.makeText(this, "No bookmarks yet", Toast.LENGTH_SHORT).show();
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.bookmarks);

        String[] items = new String[bookmarks.size()];
        for (int i = 0; i < bookmarks.size(); i++) {
            items[i] = bookmarks.get(i).title + "\n" + bookmarks.get(i).url;
        }

        builder.setItems(items, (dialog, which) -> {
            Bookmark bookmark = bookmarks.get(which);
            showBookmarkOptionsDialog(bookmark);
        });

        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void showBookmarkOptionsDialog(Bookmark bookmark) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(bookmark.title);
        builder.setMessage(bookmark.url);

        builder.setPositiveButton(R.string.open_in_new_tab, (dialog, which) -> {
            addNewTab(bookmark.url);
        });
        builder.setNeutralButton(R.string.edit_bookmark, (dialog, which) -> {
            showEditBookmarkDialog(bookmark);
        });
        builder.setNegativeButton(R.string.delete_bookmark, (dialog, which) -> {
            bookmarkStore.deleteBookmark(bookmark.id);
            Toast.makeText(this, R.string.delete_bookmark, Toast.LENGTH_SHORT).show();
        });
        builder.show();
    }

    private void showEditBookmarkDialog(Bookmark bookmark) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.edit_bookmark);

        EditText nameInput = new EditText(this);
        nameInput.setHint(R.string.bookmark_name);
        nameInput.setText(bookmark.title);
        builder.setView(nameInput);

        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String name = nameInput.getText().toString().trim();
            if (!name.isEmpty()) {
                bookmarkStore.updateBookmark(bookmark.id, name, bookmark.url);
                Toast.makeText(this, "Bookmark updated", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void showSearchEngineDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.default_search_engine);

        int checkedItem = 0;
        for (int i = 0; i < SEARCH_ENGINE_NAMES.length; i++) {
            if (SEARCH_ENGINE_NAMES[i].equals(defaultSearchEngine)) {
                checkedItem = i;
                break;
            }
        }

        builder.setSingleChoiceItems(SEARCH_ENGINE_NAMES, checkedItem, (dialog, which) -> {
            defaultSearchEngine = SEARCH_ENGINE_NAMES[which];
            if (which == SEARCH_ENGINE_NAMES.length - 1) {
                // Custom search engine
                showCustomSearchEngineDialog();
            } else {
                savePreferences();
                dialog.dismiss();
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void showCustomSearchEngineDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.search_engine_url);

        EditText input = new EditText(this);
        input.setHint(R.string.search_engine_url);
        input.setText(customSearchEngineUrl);
        builder.setView(input);

        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String url = input.getText().toString().trim();
            if (url.contains("%s")) {
                customSearchEngineUrl = url;
                savePreferences();
                Toast.makeText(this, "Custom search engine saved", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "URL must contain %s for query", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(R.string.cancel, (dialog, which) -> {
            // Revert to Google if cancelled
            defaultSearchEngine = SEARCH_ENGINE_NAMES[0];
            savePreferences();
        });
        builder.show();
    }

    private void showFindInPageDialog() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.find_in_page);

        EditText input = new EditText(this);
        input.setHint("Search...");
        builder.setView(input);

        builder.setPositiveButton(R.string.find_in_page, (dialog, which) -> {
            String query = input.getText().toString().trim();
            if (!query.isEmpty()) {
                fragment.getWebView().findAllAsync(query);
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void toggleDesktopSite() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;

        WebSettings settings = fragment.getWebView().getSettings();
        boolean isDesktop = settings.getUserAgentString().contains("Windows NT");
        
        if (isDesktop) {
            // Switch to mobile
            settings.setUserAgentString(System.getProperty("http.agent"));
            Toast.makeText(this, "Mobile site", Toast.LENGTH_SHORT).show();
        } else {
            // Switch to desktop
            settings.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
            Toast.makeText(this, "Desktop site", Toast.LENGTH_SHORT).show();
        }
        fragment.reload();
    }

    private void downloadCurrentPage() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment == null) return;

        String url = fragment.getCurrentUrl();
        if (url != null && !url.equals("about:blank")) {
            startDownload(url, null, null, null);
        }
    }

    private void startDownload(String url, String userAgent, String contentDisposition, String mimetype) {
        // Use system download manager
        android.app.DownloadManager.Request request = new android.app.DownloadManager.Request(Uri.parse(url));
        request.setTitle("Downloading...");
        request.setDescription(url);
        request.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, 
                Uri.parse(url).getLastPathSegment());
        
        android.app.DownloadManager dm = (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        dm.enqueue(request);
        Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && addressField != null) {
            imm.hideSoftInputFromWindow(addressField.getWindowToken(), 0);
        }
    }

    @Override
    public void onBackPressed() {
        BrowserTabFragment fragment = getCurrentTabFragment();
        if (fragment != null && fragment.canGoBack()) {
            fragment.goBack();
        } else if (tabAdapter.getTabCount() > 1) {
            closeTab(viewPager.getCurrentItem());
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bookmarkStore != null) {
            bookmarkStore.close();
        }
    }

    // Download listener for fragments
    public static class ScriptBrowserDownloadListener implements DownloadListener {
        private final Fragment fragment;

        public ScriptBrowserDownloadListener(Fragment fragment) {
            this.fragment = fragment;
        }

        @Override
        public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
            if (fragment.getActivity() instanceof ScriptBrowser) {
                ((ScriptBrowser) fragment.getActivity()).startDownload(url, userAgent, contentDisposition, mimetype);
            }
        }
    }

    // WebViewClient for handling Greasemonkey scripts
    public static class ScriptBrowserWebViewClientGm extends WebViewClientGm {
        public ScriptBrowserWebViewClientGm(ScriptStore scriptStore, String jsBridgeName, String secret) {
            super(scriptStore, jsBridgeName, secret);
        }
    }
}