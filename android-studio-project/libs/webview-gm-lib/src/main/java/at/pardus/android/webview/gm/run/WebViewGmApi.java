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

package at.pardus.android.webview.gm.run;

import at.pardus.android.webview.gm.model.Script;
import at.pardus.android.webview.gm.model.ScriptId;
import at.pardus.android.webview.gm.model.ScriptResource;
import at.pardus.android.webview.gm.store.ScriptStore;
import at.pardus.android.webview.gm.util.CacheFileHelper;
import at.pardus.android.webview.gm.util.CookieHelper;
import at.pardus.android.webview.gm.util.DownloadHelper;
import at.pardus.android.webview.gm.util.ScriptPermissionHelper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Contains methods simulating GM functions that need access to the app/database.
 * Used as interface accessible from javascript code.
 */
public class WebViewGmApi {

  private static final String TAG = WebViewGmApi.class.getName();

  private WebViewGm view;

  private ScriptStore scriptStore;

  private String secret;

  private static final Map<Integer, Download> downloads = new HashMap<Integer, Download>();
  private static int lastRequestCode = 200;

  private static final class BlobPending {
    final CountDownLatch latch = new CountDownLatch(1);
    volatile String mimeType;
    volatile boolean error;
  }

  private static final Map<String, BlobPending> pendingBlobs = new HashMap<String, BlobPending>();

  @JavascriptInterface
  public void blobChunk(String scriptName, String scriptNamespace, String secret, String uuid, String chunkBase64, String mimeType, boolean last) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"blobChunk\" did not supply correct secret");
      return;
    }
    if ((chunkBase64 != null) && !chunkBase64.isEmpty()) {
      CacheFileHelper.write(view.getContext(), uuid, chunkBase64);
    }
    if (last) {
      BlobPending pending;
      synchronized (pendingBlobs) {
        pending = pendingBlobs.get(uuid);
        if (pending != null) {
          pending.mimeType = mimeType;
        }
      }
      if (pending != null) {
        pending.latch.countDown();
      }
    }
  }

  @JavascriptInterface
  public void blobError(String scriptName, String scriptNamespace, String secret, String uuid) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"blobError\" did not supply correct secret");
      return;
    }
    BlobPending pending;
    synchronized (pendingBlobs) {
      pending = pendingBlobs.get(uuid);
      if (pending != null) {
        pending.error = true;
      }
    }
    if (pending != null) {
      pending.latch.countDown();
    }
  }

  public static final class Download {
    public String cacheUUID;
    public String mimeType;
    public String fileName;

    public Download(String _cacheUUID, String _mimeType, String _fileName) {
      cacheUUID = _cacheUUID;
      mimeType  = _mimeType;
      fileName  = _fileName;
    }
  }

  /**
   * Constructor.
   *
   * @param scriptStore
   *            the database to query for values
   * @param secret
   *            the secret string to compare in each call
   */
  public WebViewGmApi(WebViewGm view, ScriptStore scriptStore, String secret) {
    this.view = view;
    this.scriptStore = scriptStore;
    this.secret = secret;
  }

  /**
   * Handles activity result for file save picker.
   * Call this from the host Activity's onActivityResult.
   */
  public static boolean onActivityResult(Context context, int requestCode, int resultCode, Intent data) {
    Download download = downloads.remove(requestCode);
    boolean handled   = (download != null);

    if (handled && (resultCode == Activity.RESULT_OK) && (data != null)) {
      Uri uri = data.getData();

      if (uri != null) {
        boolean OK = false;

        if (context != null) {
          try {
            java.io.OutputStream out = context.getContentResolver().openOutputStream(uri);

            OK = CacheFileHelper.save(context, download.cacheUUID, out);
          }
          catch(Exception e) {
            OK = false;
          }
        }

        if (!OK && (context != null)) {
          context.getContentResolver().delete(uri, null, null);
        }
      }
    }

    return handled;
  }

  private boolean grant(String scriptName, String scriptNamespace, String api) {
    boolean OK = ScriptPermissionHelper.isGranted(scriptStore, scriptName, scriptNamespace, api);

    if (!OK) {
      Log.w(TAG, "Access to \"" + api + "\" API is not granted to script: " + scriptName);
      return false;
    }
    return true;
  }

  private boolean isAllowed(String scriptName, String scriptNamespace, String url) {
    boolean OK = ScriptPermissionHelper.isAllowed(scriptStore, scriptName, scriptNamespace, url);

    if (!OK) {
      Log.w(TAG, "Access to URL is not allowed by script: " + scriptName + "\nURL: " + url);
      return false;
    }
    return true;
  }

  /**
   * Equivalent of GM_listValues.
   * 
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @return a string consisting of the names of all found values separated by
   *         commas
   * @see <a href="http://wiki.greasespot.net/GM_listValues">GM_listValues</a>
   */
  @JavascriptInterface
  public String listValues(String scriptName, String scriptNamespace, String secret) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"listValues\" did not supply correct secret");
      return null;
    }
    if (!grant(scriptName, scriptNamespace, "GM_listValues")) {
      return null;
    }
    String[] values = scriptStore.getValueNames(new ScriptId(scriptName, scriptNamespace));
    if (values == null || values.length == 0) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (String v : values) {
      sb.append(",");
      sb.append(v);
    }
    sb.deleteCharAt(0);
    return sb.toString();
  }

  /**
   * Equivalent of GM_getValue.
   * 
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param name
   *            the name of the value to get
   * @param defaultValue
   *            the value to return in case the one to retrieve does not exist
   * @return the value of name or defaultValue if not found
   * @see <a href="http://wiki.greasespot.net/GM_getValue">GM_getValue</a>
   */
  @JavascriptInterface
  public String getValue(String scriptName, String scriptNamespace, String secret, String name, String defaultValue) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"getValue\" did not supply correct secret");
      return null;
    }
    if (!grant(scriptName, scriptNamespace, "GM_getValue")) {
      return null;
    }
    String v = scriptStore.getValue(new ScriptId(scriptName, scriptNamespace), name);
    return (v != null) ? v : defaultValue;
  }

  /**
   * Equivalent of GM_setValue.
   * 
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param name
   *            the name of the value to set
   * @param value
   *            the value to set
   * @see <a href="http://wiki.greasespot.net/GM_setValue">GM_setValue</a>
   */
  @JavascriptInterface
  public void setValue(String scriptName, String scriptNamespace, String secret, String name, String value) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"setValue\" did not supply correct secret");
      return;
    }
    if (!grant(scriptName, scriptNamespace, "GM_setValue")) {
      return;
    }
    scriptStore.setValue(new ScriptId(scriptName, scriptNamespace), name, value);
  }

  /**
   * Equivalent of GM_deleteValue.
   * 
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param name
   *            the name of the value to delete
   * @see <tt><a href="http://wiki.greasespot.net/GM_deleteValue">GM_deleteValue</a></tt>
   */
  @JavascriptInterface
  public void deleteValue(String scriptName, String scriptNamespace, String secret, String name) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"deleteValue\" did not supply correct secret");
      return;
    }
    if (!grant(scriptName, scriptNamespace, "GM_deleteValue")) {
      return;
    }
    scriptStore.deleteValue(new ScriptId(scriptName, scriptNamespace), name);
  }

  /**
   * Equivalent of GM_log. Output in Android log.
   * 
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param message
   *            the message to log
   * @see <tt><a href="http://wiki.greasespot.net/GM_log">GM_log</a></tt>
   */
  @JavascriptInterface
  public void log(String scriptName, String scriptNamespace, String secret, String message) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"log\" did not supply correct secret");
      return;
    }
    Log.i(TAG, scriptName + ", " + scriptNamespace + ": " + message);
  }

  /**
   * Equivalent of GM_getResourceURL. Retrieve URL of @resource'd data.
   *
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param resourceName
   *            the name of the resource to retrieve from the database.
   * @see <tt><a href="http://wiki.greasespot.net/GM_getResourceURL">GM_getResourceURL</a></tt>
   */
  @JavascriptInterface
  public String getResourceURL(String scriptName, String scriptNamespace, String secret, String resourceName) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"getResourceURL\" did not supply correct secret");
      return "";
    }

    Script script = scriptStore.get(new ScriptId(scriptName, scriptNamespace));

    for (ScriptResource resource : script.getResources()) {
      Log.i(TAG, "Want resource: '" + resourceName + "'. Found resource: '" + resource.getName() + "' from URL: '" + resource.getUrl() + "'.");
      if (!resource.getName().equals(resourceName)) {
        continue;
      }

      return resource.getJavascriptUrl();
    }

    Log.e(TAG, "Requested resource: " + resourceName + " not found! (" + script.getResources().length + ")");

    return "";
  }

  /**
   * Equivalent of GM_getResourceText. Retrieve @resource'd data. as UTF-8 encoded text.
   *
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param resourceName
   *            the name of the resource to retrieve from the database.
   * @see <tt><a href="http://wiki.greasespot.net/GM_getResourceText">GM_getResourceText</a></tt>
   */
  @JavascriptInterface
  public String getResourceText(String scriptName, String scriptNamespace, String secret, String resourceName) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"getResourceText\" did not supply correct secret");
      return "";
    }

    Script script = scriptStore.get(new ScriptId(scriptName, scriptNamespace));

    for (ScriptResource resource : script.getResources()) {
      if (!resource.getName().equals(resourceName)) {
        continue;
      }

      return resource.getJavascriptString();
    }

    return "";
  }

  /**
   * Equivalent of GM_xmlhttpRequest.
   *
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param jsonRequestString
   *            the HTTP Request object encoded as a JSON string.
   * @see <tt><a href="http://wiki.greasespot.net/GM_xmlhttpRequest">GM_xmlhttpRequest</a></tt>
   */
  @JavascriptInterface
  public String xmlHttpRequest(String scriptName, String scriptNamespace, String secret, String jsonRequestString) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"xmlHttpRequest\" did not supply correct secret");
      return "";
    }

    WebViewXmlHttpRequest  request  = new WebViewXmlHttpRequest(view, jsonRequestString);
    WebViewXmlHttpResponse response = request.execute();

    return (response == null)
      ? "null"
      : response.toJSONString();
  }

  @JavascriptInterface
  public boolean writeToCacheFile(String scriptName, String scriptNamespace, String secret, String UUID, String chunkBase64) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"writeToCacheFile\" did not supply correct secret");
      return false;
    }

    return CacheFileHelper.write(view.getContext(), UUID, chunkBase64);
  }

  @JavascriptInterface
  public String readFromCacheFile(String scriptName, String scriptNamespace, String secret, String UUID, long byteOffset) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"readFromCacheFile\" did not supply correct secret");
      return null;
    }

    return CacheFileHelper.read(view.getContext(), UUID, byteOffset);
  }

  @JavascriptInterface
  public boolean deleteCacheFile(String scriptName, String scriptNamespace, String secret, String UUID) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"deleteCacheFile\" did not supply correct secret");
      return false;
    }

    return CacheFileHelper.delete(view.getContext(), UUID);
  }

  /**
   * Equivalent of GM_cookie.list
   *
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param url
   *            the URL for which the cookies are requested
   * @see <tt><a href="https://www.tampermonkey.net/documentation.php#api:GM_cookie.list">GM_cookie.list</a></tt>
   */
  @JavascriptInterface
  public String listCookies(String scriptName, String scriptNamespace, String secret, String url) {
    if ((url == null) || url.isEmpty())
      url = view.getUrl();

    if ((url == null) || url.isEmpty()) {
      return "[]";
    }
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"listCookies\" did not supply correct secret");
      return "[]";
    }
    if (!grant(scriptName, scriptNamespace, "GM_cookie.list")) {
      return "[]";
    }
    if (!isAllowed(scriptName, scriptNamespace, url)) {
      return "[]";
    }

    return CookieHelper.getCookieJSON(url);
  }

  /**
   * Equivalent of GM_cookie.set
   *
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param url
   *            the URL for which the cookie is set
   * @param name
   *            the name of the cookie
   * @param value
   *            the value of the cookie
   * @param secure
   *            whether the cookie should only be sent over HTTPS
   * @param httpOnly
   *            whether JavaScript should be Forbidden from accessing the cookie
   * @param maxAge
   *            the number of seconds until the cookie expires
   * @see <tt><a href="https://www.tampermonkey.net/documentation.php#api:GM_cookie.set">GM_cookie.set</a></tt>
   */
  @JavascriptInterface
  public void setCookie(String scriptName, String scriptNamespace, String secret, String url, String name, String value, boolean secure, boolean httpOnly, int maxAge) {
    if ((url == null) || url.isEmpty())
      url = view.getUrl();

    if ((url == null) || url.isEmpty()) {
      return;
    }
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"setCookie\" did not supply correct secret");
      return;
    }
    if (!grant(scriptName, scriptNamespace, "GM_cookie.set")) {
      return;
    }
    if (!isAllowed(scriptName, scriptNamespace, url)) {
      return;
    }

    CookieHelper.setCookie(url, name, value, secure, httpOnly, maxAge);
  }

  /**
   * Equivalent of GM_cookie.delete
   *
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param url
   *            the URL for which the cookie is deleted
   * @param name
   *            the name of the cookie
   * @see <tt><a href="https://www.tampermonkey.net/documentation.php#api:GM_cookie.delete">GM_cookie.delete</a></tt>
   */
  @JavascriptInterface
  public void deleteCookie(String scriptName, String scriptNamespace, String secret, String url, String name) {
    if ((url == null) || url.isEmpty())
      url = view.getUrl();

    if ((url == null) || url.isEmpty()) {
      return;
    }
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"deleteCookie\" did not supply correct secret");
      return;
    }
    if (!grant(scriptName, scriptNamespace, "GM_cookie.delete")) {
      return;
    }
    if (!isAllowed(scriptName, scriptNamespace, url)) {
      return;
    }

    CookieHelper.deleteCookie(url, name);
  }

  /**
   * Equivalent of GM_download. Downloads content and prompts the user for a save location.
   *
   * @param scriptName
   *            the name of the calling script
   * @param scriptNamespace
   *            the namespace of the calling script
   * @param secret
   *            the transmitted secret to validate
   * @param url
   *            the URL to download (or a cacheUUID from GM_xmlhttpRequest)
   * @param saveAs
   *            the suggested file name
   */
  @JavascriptInterface
  public void download(String scriptName, String scriptNamespace, String secret, String url, String saveAs) {
    if (!this.secret.equals(secret)) {
      Log.e(TAG, "Call to \"download\" did not supply correct secret");
      return;
    }
    if (!grant(scriptName, scriptNamespace, "GM_download")) {
      return;
    }

    final Context ctx = view.getContext();
    if (ctx == null) return;

    new Thread() {
      @Override
      public void run() {
        try {
          String cacheUUID;
          String mimeType;

          String lowerUrl = (url == null) ? "" : url.toLowerCase();

          if (lowerUrl.startsWith("blob:")) {
            cacheUUID = String.valueOf(System.currentTimeMillis());
            final BlobPending pending = new BlobPending();
            synchronized (pendingBlobs) {
              pendingBlobs.put(cacheUUID, pending);
            }

            final String blobUrl = url;
            final String blobUUID = cacheUUID;
            new Handler(Looper.getMainLooper()).post(new Runnable() {
              @Override public void run() {
                String resolveBlob =
                  "var __b=null;"
                  + "try{if(window.__wmBlobs&&window.__wmBlobs[" + JSONObject.quote(blobUrl) + "]){__b=window.__wmBlobs[" + JSONObject.quote(blobUrl) + "];}}catch(e){}"
                  + "if(!__b){try{for(var i=0;i<window.frames.length;i++){try{var f=window.frames[i];if(f.__wmBlobs&&f.__wmBlobs[" + JSONObject.quote(blobUrl) + "]){__b=f.__wmBlobs[" + JSONObject.quote(blobUrl) + "];break;}}catch(e){}}}}catch(e){}}";
                String js = "(function(){try{"
                  + resolveBlob
                  + "var __p=__b?Promise.resolve(__b):fetch(" + JSONObject.quote(blobUrl) + ").then(function(r){return r.blob();});"
                  + "__p.then(function(b){var fr=new FileReader();"
                  + "fr.onload=function(){var d=fr.result;var i=d.indexOf(',');var mime=b.type||'';var data=d.substring(i+1);var CH=32768;"
                  + "if(data.length===0){window." + WebViewGm.JSBRIDGENAME + ".blobChunk('',''," + JSONObject.quote(secret) + "," + JSONObject.quote(blobUUID) + ",'',mime,true);}"
                  + "for(var o=0;o<data.length;o+=CH){window." + WebViewGm.JSBRIDGENAME + ".blobChunk('',''," + JSONObject.quote(secret) + "," + JSONObject.quote(blobUUID) + ",data.substring(o,o+CH),mime,o+CH>=data.length);}};"
                  + "fr.onerror=function(){window." + WebViewGm.JSBRIDGENAME + ".blobError('',''," + JSONObject.quote(secret) + "," + JSONObject.quote(blobUUID) + ");};"
                  + "fr.readAsDataURL(b);})"
                  + ".catch(function(e){window." + WebViewGm.JSBRIDGENAME + ".blobError('',''," + JSONObject.quote(secret) + "," + JSONObject.quote(blobUUID) + ");});"
                  + "}catch(e){window." + WebViewGm.JSBRIDGENAME + ".blobError('',''," + JSONObject.quote(secret) + "," + JSONObject.quote(blobUUID) + ");}})()";
                view.evaluateJavascript(js, null);
              }
            });

            boolean completed;
            try {
              completed = pending.latch.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
              completed = false;
            }
            synchronized (pendingBlobs) {
              pendingBlobs.remove(cacheUUID);
            }
            if (!completed || pending.error) {
              new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override public void run() {
                  android.widget.Toast.makeText(ctx, "Download failed", android.widget.Toast.LENGTH_LONG).show();
                }
              });
              return;
            }
            mimeType = (pending.mimeType != null && !pending.mimeType.isEmpty()) ? pending.mimeType : "*/*";
          }
          else if (lowerUrl.startsWith("data:")) {
            cacheUUID = String.valueOf(System.currentTimeMillis());
            mimeType = "*/*";

            int index_start = 5;
            int index_end = url.indexOf(';', index_start);
            if (index_end != -1) {
              mimeType = url.substring(index_start, index_end).trim();
            } else {
              int comma = url.indexOf(',', index_start);
              if (comma != -1) {
                mimeType = url.substring(index_start, comma).trim();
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
            if (TextUtils.isEmpty(data)) {
              new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override public void run() {
                  android.widget.Toast.makeText(ctx, "Download failed: invalid data URL", android.widget.Toast.LENGTH_LONG).show();
                }
              });
              return;
            }

            if (isBase64Encoding) {
              CacheFileHelper.write(ctx, cacheUUID, data);
            } else {
              CacheFileHelper.write(ctx, cacheUUID, Uri.decode(data).getBytes("UTF-8"));
            }

            if (TextUtils.isEmpty(mimeType)) mimeType = "*/*";
          }
          else if (url != null && (url.startsWith("http:") || url.startsWith("https:"))) {
            // Snapshot the user-agent on the UI thread (WebView APIs are
            // UI-thread-only; this callback runs on a bridge thread).
            final java.util.concurrent.atomic.AtomicReference<String> userAgentRef =
              new java.util.concurrent.atomic.AtomicReference<String>();
            final CountDownLatch uaLatch = new CountDownLatch(1);
            new Handler(Looper.getMainLooper()).post(new Runnable() {
              @Override public void run() {
                try {
                  userAgentRef.set(view.getSettings().getUserAgentString());
                } catch (Exception ignored) {
                } finally {
                  uaLatch.countDown();
                }
              }
            });
            try { uaLatch.await(5, TimeUnit.SECONDS); } catch (Exception ignored) {}

            JSONObject json = new JSONObject();
            json.put("url", url);
            json.put("method", "GET");
            json.put("synchronous", true);
            json.put("timeout", 60000);

            JSONObject headers = new JSONObject();
            String userAgent = userAgentRef.get();
            if (userAgent != null && !userAgent.isEmpty()) {
              headers.put("User-Agent", userAgent);
            }
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null && !cookie.isEmpty()) {
              headers.put("Cookie", cookie);
            }
            if (headers.length() > 0) {
              json.put("headers", headers);
            }

            cacheUUID = null;
            mimeType = null;
            int status = 0;
            try {
              WebViewXmlHttpRequest request = new WebViewXmlHttpRequest(view, json.toString());
              WebViewXmlHttpResponse response = request.execute();
              if (response != null) {
                status = response.getStatus();
                if ((status == 200) && !TextUtils.isEmpty(response.getResponseCacheUUID())) {
                  cacheUUID = response.getResponseCacheUUID();
                  mimeType  = response.getMimeType();
                }
              }
            } catch (Exception ignored) {
            }

            if (TextUtils.isEmpty(cacheUUID)) {
              // Fallback: plain HttpURLConnection download
              byte[] bytes = DownloadHelper.downloadBytes(url);
              if ((bytes != null) && (bytes.length > 0)) {
                cacheUUID = String.valueOf(System.currentTimeMillis());
                CacheFileHelper.write(ctx, cacheUUID, bytes);
                String extension = android.webkit.MimeTypeMap.getFileExtensionFromUrl(url);
                mimeType = (extension != null)
                  ? android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                  : null;
              }
            }

            if (TextUtils.isEmpty(cacheUUID)) {
              final int finalStatus = status;
              new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override public void run() {
                  android.widget.Toast.makeText(ctx, "Download failed" + ((finalStatus != 0) ? " (HTTP " + finalStatus + ")" : ""), android.widget.Toast.LENGTH_LONG).show();
                }
              });
              return;
            }
            if (TextUtils.isEmpty(mimeType)) mimeType = "*/*";
          }
          else {
            cacheUUID = url;
            mimeType  = "*/*";
          }

          if (TextUtils.isEmpty(cacheUUID)) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
              @Override public void run() {
                android.widget.Toast.makeText(ctx, "Download failed", android.widget.Toast.LENGTH_LONG).show();
              }
            });
            return;
          }

          final String finalCacheUUID = cacheUUID;
          final String finalMimeType  = mimeType;
          final String finalFileName  = (saveAs != null) ? saveAs : "download";

          int requestCode = lastRequestCode + 1;
          lastRequestCode = requestCode;
          downloads.put(requestCode, new Download(finalCacheUUID, finalMimeType, finalFileName));

          new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
              if (!(ctx instanceof Activity)) return;
              Activity activity = (Activity) ctx;
              Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
              intent.addCategory(Intent.CATEGORY_OPENABLE);
              String type = finalMimeType;
              if (type != null) {
                int semi = type.indexOf(';');
                if (semi != -1) type = type.substring(0, semi).trim();
              }
              if ((type == null) || type.isEmpty()) type = "*/*";
              intent.setType(type);
              intent.putExtra(Intent.EXTRA_TITLE, finalFileName);
              intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
              activity.startActivityForResult(intent, requestCode);
            }
          });
        }
        catch(Exception e) {
          new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
              android.widget.Toast.makeText(ctx, "Download error: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
            }
          });
        }
      }
    }.start();
  }
}
