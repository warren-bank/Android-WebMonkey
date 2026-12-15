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

package at.pardus.android.webview.gm.demo;

import com.github.warren_bank.webmonkey.R;
import com.github.warren_bank.webmonkey.HistoryActivity;
import com.github.warren_bank.webmonkey.BookmarksActivity;
import com.github.warren_bank.webmonkey.HistoryStore;
import com.github.warren_bank.webmonkey.WmScriptUpdateMgr;
import com.github.warren_bank.webmonkey.settings.SettingsActivity;
import com.github.warren_bank.webmonkey.settings.SettingsUtils;
import com.github.warren_bank.webmonkey.util.BlobDownloadHelper;
import com.github.warren_bank.webmonkey.util.SaveFileHelper;

import at.pardus.android.webview.gm.run.WebViewXmlHttpRequest;
import at.pardus.android.webview.gm.run.WebViewXmlHttpResponse;
import at.pardus.android.webview.gm.util.CacheFileHelper;
import at.pardus.android.webview.gm.util.DownloadHelper;

import at.pardus.android.webview.gm.model.ScriptId;
import at.pardus.android.webview.gm.store.ScriptStoreSQLite;
import at.pardus.android.webview.gm.store.ui.ScriptBrowserCompat;
import at.pardus.android.webview.gm.store.ui.ScriptBrowserView;
import at.pardus.android.webview.gm.store.ui.ScriptEditor;
import at.pardus.android.webview.gm.store.ui.ScriptList;
import at.pardus.android.webview.gm.store.ui.ScriptManagerActivity;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;
import android.webkit.URLUtil;
import android.widget.Toast;

import java.util.EmptyStackException;
import java.util.Stack;

/**
 * Implements all parts of the WebView GM library.
 */
public class WebViewGmImpl extends ScriptManagerActivity {

  public static final int REQUEST_OPEN_URL_FROM_BOOKMARKS = 3001;
  public static final int REQUEST_OPEN_URL_FROM_HISTORY = 3002;
  public static final String EXTRA_OPEN_URL = "com.github.warren_bank.webmonkey.extra.OPEN_URL";

  private Stack<Integer> placeHistory = new Stack<Integer>();
  private HistoryStore historyStore;

  private static final Integer LIST = 1;

  private static final Integer BROWSER = 2;

  @Override
  public void openScriptList() {
    if (scriptList == null) {
      if (scriptStore == null) {
        scriptStore = new ScriptStoreSQLite(this);
        scriptStore.open();
      }
      scriptList = new ScriptList(this, scriptStore);
    }
    setTitle(R.string.script_list_title);
    setContentView(scriptList.getScriptList(/* refresh= */ true));
    placeHistory.push(LIST);
  }

  @Override
  public void openScriptEditor(ScriptId scriptId) {
    if (scriptEditor == null) {
      if (scriptStore == null) {
        scriptStore = new ScriptStoreSQLite(this);
        scriptStore.open();
      }
      scriptEditor = new ScriptEditor(this, scriptStore);
    }
    setContentView(scriptEditor.getEditForm(scriptId));
    placeHistory.push(null);
  }

  @Override
  public void openScriptBrowser() {
    if (scriptBrowser == null) {
      if (scriptStore == null) {
        scriptStore = new ScriptStoreSQLite(this);
        scriptStore.open();
      }
      if (historyStore == null) {
        historyStore = new HistoryStore(this);
      }
      scriptBrowser = new ScriptBrowserCompat((Activity)this, scriptStore, SettingsUtils.getHomePage(this));
      scriptBrowser.setOnHistoryItemListener((url, title) -> {
        if (historyStore != null) {
          historyStore.addVisit(url, title);
        }
      });
    }
    View browserView = scriptBrowser.getBrowser();
    scriptBrowser.applyPageContentSettings(
        SettingsUtils.getLoadImages(this),
        SettingsUtils.getEnableJavaScript(this));
    if (browserView instanceof ScriptBrowserView) {
        ScriptBrowserView sbv = (ScriptBrowserView) browserView;
        sbv.setOnSettingsOpenListener(() -> {
            Intent in = new Intent(WebViewGmImpl.this, SettingsActivity.class);
            startActivity(in);
        });
        sbv.setOnBookmarksOpenListener(() -> {
            Intent in = new Intent(WebViewGmImpl.this, BookmarksActivity.class);
            startActivityForResult(in, REQUEST_OPEN_URL_FROM_BOOKMARKS);
        });
        sbv.setOnHistoryOpenListener(() -> {
            Intent in = new Intent(WebViewGmImpl.this, HistoryActivity.class);
            startActivityForResult(in, REQUEST_OPEN_URL_FROM_HISTORY);
        });
        sbv.setOnScriptListOpenListener(() -> {
            openScriptList();
        });
        sbv.setOnUpdateScriptsListener(() -> {
            WmScriptUpdateMgr.run_check_now(WebViewGmImpl.this, scriptStore);
        });
        sbv.setOnBackupDatabaseListener(() -> {
            com.github.warren_bank.webmonkey.util.BackupRestoreHelper.chooseBackupFile(
                WebViewGmImpl.this, getDbFilename());
        });
        sbv.setOnRestoreDatabaseListener(() -> {
            com.github.warren_bank.webmonkey.util.BackupRestoreHelper.chooseRestoreFile(
                WebViewGmImpl.this, getDbFilename());
        });
        sbv.setOnDownloadPageListener((url) -> {
            String fileName = URLUtil.guessFileName(url, null, null);
            downloadHttpUri(url, fileName);
        });
    }
    setContentView(browserView);
    placeHistory.push(BROWSER);
  }

  private void showSavePicker(final String cacheUUID, final String mimeType, final String fileName) {
    runOnUiThread(new Runnable() {
      @Override
      public void run() {
        SaveFileHelper.Download download = new SaveFileHelper.Download(cacheUUID, mimeType);
        SaveFileHelper.showFilePicker(WebViewGmImpl.this, download, fileName);
      }
    });
  }

  private void downloadHttpUri(final String url, final String fileName) {
    if (url == null) return;

    if (url.toLowerCase().startsWith("data:")) {
      downloadDataUri(url, fileName);
      return;
    }

    if (url.toLowerCase().startsWith("blob:")) {
      if (scriptBrowser != null && scriptBrowser.getWebView() != null) {
        BlobDownloadHelper.fetchBlob(this, scriptBrowser.getWebView(), url, fileName);
      }
      return;
    }

    // Snapshot WebView state on the UI thread (WebView APIs are UI-thread-only)
    final android.webkit.WebView webView = (scriptBrowser != null) ? scriptBrowser.getWebView() : null;
    final String userAgent = (webView != null) ? webView.getSettings().getUserAgentString() : null;
    final String cookie = android.webkit.CookieManager.getInstance().getCookie(url);

    new Thread() {
      @Override
      public void run() {
        String cacheUUID = null;
        String mimeType = null;
        int status = 0;
        try {
          org.json.JSONObject json = new org.json.JSONObject();
          json.put("url", url);
          json.put("method", "GET");
          json.put("synchronous", true);
          json.put("timeout", 60000);

          org.json.JSONObject headers = new org.json.JSONObject();
          if (userAgent != null && !userAgent.isEmpty()) {
            headers.put("User-Agent", userAgent);
          }
          if (cookie != null && !cookie.isEmpty()) {
            headers.put("Cookie", cookie);
          }
          if (headers.length() > 0) {
            json.put("headers", headers);
          }

          WebViewXmlHttpRequest request = new WebViewXmlHttpRequest(webView, json.toString());
          WebViewXmlHttpResponse response = request.execute();
          if (response != null) {
            status = response.getStatus();
            if ((status == 200) && !android.text.TextUtils.isEmpty(response.getResponseCacheUUID())) {
              cacheUUID = response.getResponseCacheUUID();
              mimeType = response.getMimeType();
            }
          }
        }
        catch(Exception e) {
          // fall through to the direct-download fallback below
        }

        if (cacheUUID == null) {
          // Fallback: plain HttpURLConnection download
          try {
            byte[] bytes = DownloadHelper.downloadBytes(url);
            if (bytes != null && bytes.length > 0) {
              cacheUUID = String.valueOf(System.currentTimeMillis());
              CacheFileHelper.write(WebViewGmImpl.this, cacheUUID, bytes);
              String extension = android.webkit.MimeTypeMap.getFileExtensionFromUrl(url);
              mimeType = (extension != null)
                ? android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                : null;
            }
          }
          catch(Exception e) {
            // fall through to the error toast below
          }
        }

        if (cacheUUID == null) {
          postDownloadError("Download failed" + ((status != 0) ? " (HTTP " + status + ")" : "") + ": " + url);
          return;
        }

        if (android.text.TextUtils.isEmpty(mimeType)) {
          mimeType = "*/*";
        }
        showSavePicker(cacheUUID, mimeType, fileName);
      }
    }.start();
  }

  private void downloadDataUri(String url, String fileName) {
    try {
      String cacheUUID = String.valueOf(System.currentTimeMillis());
      String mimeType = "*/*";

      int index_start = 5;
      int index_end = url.indexOf(';', index_start);
      if (index_end != -1) {
        mimeType = url.substring(index_start, index_end).trim();
      } else {
        index_end = url.indexOf(',', index_start);
        if (index_end != -1) {
          mimeType = url.substring(index_start, index_end).trim();
        }
      }

      boolean isBase64Encoding = false;
      int commaIndex = url.indexOf(',', index_start);
      if (commaIndex != -1) {
        int semiIndex = url.lastIndexOf(';', commaIndex);
        if (semiIndex != -1) {
          isBase64Encoding = url.substring(semiIndex + 1, commaIndex).trim().toLowerCase().equals("base64");
        }
      }

      String data = (commaIndex != -1) ? url.substring(commaIndex + 1) : null;
      if (android.text.TextUtils.isEmpty(data)) return;

      if (isBase64Encoding) {
        CacheFileHelper.write(this, cacheUUID, data);
      } else {
        CacheFileHelper.write(this, cacheUUID, Uri.decode(data).getBytes("UTF-8"));
      }

      if (android.text.TextUtils.isEmpty(mimeType)) mimeType = "*/*";
      SaveFileHelper.Download download = new SaveFileHelper.Download(cacheUUID, mimeType);
      SaveFileHelper.showFilePicker(this, download, fileName);
    }
    catch(Exception e) {
      Toast.makeText(this, "Download error: " + e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  private void postDownloadError(final String message) {
    runOnUiThread(new Runnable() {
      @Override
      public void run() {
        Toast.makeText(WebViewGmImpl.this, message, Toast.LENGTH_LONG).show();
      }
    });
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    MenuInflater inflater = getMenuInflater();
    inflater.inflate(R.menu.impl_menu, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int itemId = item.getItemId();
    if (itemId == R.id.menu_browse) {
      openScriptBrowser();
      return true;
    } else if (itemId == R.id.menu_list) {
      openScriptList();
      return true;
    } else if (itemId == R.id.menu_settings) {
      openSettings();
      return true;
    } else if (itemId == R.id.menu_new_tab) {
      if (scriptBrowser != null) {
        openScriptBrowser();
        if (scriptBrowser.getBrowser() instanceof ScriptBrowserView) {
          ((ScriptBrowserView) scriptBrowser.getBrowser()).newTab();
        }
      }
      return true;
    } else if (itemId == R.id.menu_close_tab) {
      if (scriptBrowser != null && scriptBrowser.getBrowser() instanceof ScriptBrowserView) {
        ((ScriptBrowserView) scriptBrowser.getBrowser()).closeCurrentTab();
      }
      return true;
    } else if (itemId == R.id.menu_bookmarks) {
      startActivityForResult(new Intent(this, BookmarksActivity.class), REQUEST_OPEN_URL_FROM_BOOKMARKS);
      return true;
    } else if (itemId == R.id.menu_history) {
      startActivityForResult(new Intent(this, HistoryActivity.class), REQUEST_OPEN_URL_FROM_HISTORY);
      return true;
    } else if (itemId == R.id.menu_download_page) {
      if (scriptBrowser != null && scriptBrowser.getBrowser() instanceof ScriptBrowserView) {
        ((ScriptBrowserView) scriptBrowser.getBrowser()).downloadCurrentPage();
      }
      return true;
    } else if (itemId == R.id.menu_database_backup) {
      com.github.warren_bank.webmonkey.util.BackupRestoreHelper.chooseBackupFile(
          WebViewGmImpl.this, getDbFilename());
      return true;
    } else if (itemId == R.id.menu_database_restore) {
      com.github.warren_bank.webmonkey.util.BackupRestoreHelper.chooseRestoreFile(
          WebViewGmImpl.this, getDbFilename());
      return true;
    } else if (itemId == R.id.menu_find_in_page) {
      if (scriptBrowser != null && scriptBrowser.getBrowser() instanceof ScriptBrowserView) {
        ((ScriptBrowserView) scriptBrowser.getBrowser()).showFindInPageDialog();
      }
      return true;
    } else if (itemId == R.id.menu_request_desktop_site) {
      if (scriptBrowser != null && scriptBrowser.getBrowser() instanceof ScriptBrowserView) {
        ((ScriptBrowserView) scriptBrowser.getBrowser()).toggleDesktopSite();
      }
      return true;
    } else if (itemId == R.id.menu_search_engines) {
      if (scriptBrowser != null && scriptBrowser.getBrowser() instanceof ScriptBrowserView) {
        ((ScriptBrowserView) scriptBrowser.getBrowser()).showSearchEngineDialog();
      }
      return true;
    } else {
      return super.onOptionsItemSelected(item);
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (com.github.warren_bank.webmonkey.util.BackupRestoreHelper.onActivityResult(
            this, scriptStore, requestCode, resultCode, data)) {
      return;
    }

    if ((requestCode == REQUEST_OPEN_URL_FROM_BOOKMARKS || requestCode == REQUEST_OPEN_URL_FROM_HISTORY)
        && (resultCode == RESULT_OK) && (data != null)) {
      String url = data.getStringExtra(EXTRA_OPEN_URL);
      if ((url != null) && !url.isEmpty()) {
        openScriptBrowser();
        if (scriptBrowser != null) {
          scriptBrowser.loadUrl(url);
        }
      }
    }
  }

  private void openSettings() {
    Intent in = new Intent(this, SettingsActivity.class);
    startActivity(in);
  }

  private String getDbFilename() {
    return getString(R.string.app_name) + ".db";
  }

  @Override
  public void onCreate(Bundle savedInstanceState) {
    requestWindowFeature(Window.FEATURE_PROGRESS);
    super.onCreate(savedInstanceState);
    openScriptBrowser();
  }

  @Override
  protected void onResume() {
    if (scriptStore != null) {
      scriptStore.open();
    }
    if (scriptBrowser != null) {
      scriptBrowser.resume();
    }
    super.onResume();
  }

  @Override
  protected void onPause() {
    if (scriptBrowser != null) {
      SettingsUtils.setLastUrl(this, scriptBrowser.getCurrentUrl());
      scriptBrowser.pause();
    }
    if (scriptStore != null) {
      scriptStore.close();
    }
    super.onPause();
  }

  @Override
  public void onBackPressed() {
    try {
      Integer thisPlace = placeHistory.pop();
      if (BROWSER.equals(thisPlace) && scriptBrowser.back()) {
        placeHistory.push(thisPlace);
      } else {
        while (true) {
          Integer prevPlace = placeHistory.pop();
          if (prevPlace == null || prevPlace.equals(thisPlace)) {
            continue;
          }
          if (LIST.equals(prevPlace)) {
            openScriptList();
            return;
          }
          if (BROWSER.equals(prevPlace)) {
            openScriptBrowser();
            return;
          }
        }
      }
    } catch (EmptyStackException e) {
      super.onBackPressed();
    }
  }

  @Override
  public void setContentView(View view) {
    super.setContentView(view);

    // fix for Android 15+ edge-to-edge layout enforcement
    if ((view != null) && (Build.VERSION.SDK_INT >= 14))
      view.setFitsSystemWindows(true);
  }

}
