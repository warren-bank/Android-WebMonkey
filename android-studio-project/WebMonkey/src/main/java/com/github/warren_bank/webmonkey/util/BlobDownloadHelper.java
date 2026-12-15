package com.github.warren_bank.webmonkey.util;

import at.pardus.android.webview.gm.util.CacheFileHelper;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.webkit.MimeTypeMap;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

public class BlobDownloadHelper {

  private static final String TAG = "BlobDownloadHelper";
  private static final long SESSION_TIMEOUT_MS = 30000;
  private static final long POLL_MS = 300;
  private static final long CHUNK_CHARS = 32768;

  private static final String POLL_JS =
    "(window.__wmDlState||'nostate')+':'+((window.__wmDlData||'').length)";

  private static String lastBlobUrl = null;
  private static long lastBlobStartMs = 0;
  private static DlSession currentSession = null;

  private static String buildStartJs(final String blobUrl) {
    String q = JSONObject.quote(blobUrl);
    return "(function(){try{"
      + "window.__wmDlState='pending';window.__wmDlData='';window.__wmDlMime='';"
      + "var __b=null;try{if(window.__wmBlobs&&window.__wmBlobs[" + q + "]){__b=window.__wmBlobs[" + q + "];}}catch(e){}"
      + "var __p=__b?Promise.resolve(__b):fetch(" + q + ").then(function(r){if(!r.ok)throw new Error('http '+r.status);return r.blob();});"
      + "__p.then(function(b){window.__wmDlMime=b.type||'';__read(b,'read');}).catch(function(e1){"
      + "try{var x=new XMLHttpRequest();x.open('GET'," + q + ",true);x.responseType='blob';"
      + "x.onload=function(){if((x.status>=200&&x.status<300)||x.status===0){__read(x.response,'read-xhr');}else{window.__wmDlState='err:xhr-'+x.status;}};"
      + "x.onerror=function(){window.__wmDlState='err:fetch-'+e1;};"
      + "x.send(null);}catch(e2){window.__wmDlState='err:'+e1;}});"
      + "function __read(b,suffix){var fr=new FileReader();"
      + "fr.onload=function(){var d=fr.result;var i=d.indexOf(',');window.__wmDlData=d.substring(i+1);window.__wmDlState='done';};"
      + "fr.onerror=function(){window.__wmDlState='err:'+suffix;};"
      + "fr.readAsDataURL(b);}"
      + "return 'started';"
      + "}catch(e){window.__wmDlState='err:'+e;return 'error:'+e;}})()";
  }

  private static String decodeResult(String result) {
    if ((result == null) || "null".equals(result)) return null;
    try {
      Object value = new JSONTokener(result).nextValue();
      return (value != null) ? value.toString() : null;
    } catch (Exception ignored) {
      return result;
    }
  }

  private static class DlSession implements Runnable {
    private final Activity activity;
    private final WebView webView;
    private final String blobUrl;
    private final String fileName;
    private final String cacheUUID;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean finished = new AtomicBoolean(false);
    private long offset = 0;
    private long totalLen = -1;
    private String mimeType = "";
    private boolean draining = false;

    DlSession(Activity activity, WebView webView, String blobUrl, String fileName) {
      this.activity = activity;
      this.webView = webView;
      this.blobUrl = blobUrl;
      this.fileName = fileName;
      this.cacheUUID = String.valueOf(System.currentTimeMillis()) + "_" + Math.abs(blobUrl.hashCode());
    }

    void start() {
      Log.d(TAG, "session start url=" + blobUrl.substring(0, Math.min(80, blobUrl.length()))
        + " fileName=" + fileName);
      handler.postDelayed(new Runnable() {
        @Override
        public void run() {
          fail("blob content unavailable from page");
        }
      }, SESSION_TIMEOUT_MS);
      eval(buildStartJs(blobUrl), new ValueCallback<String>() {
        @Override
        public void onReceiveValue(String result) {
          Log.d(TAG, "start result=" + result);
          if (!finished.get()) handler.postDelayed(DlSession.this, POLL_MS);
        }
      });
    }

    private void eval(String js, ValueCallback<String> callback) {
      try {
        webView.evaluateJavascript(js, callback);
      } catch (Exception e) {
        Log.e(TAG, "evaluateJavascript failed", e);
        fail("eval failed: " + e.getMessage());
      }
    }

    private void schedulePoll() {
      if (!finished.get()) handler.postDelayed(this, POLL_MS);
    }

    @Override
    public void run() {
      if (finished.get()) return;
      if (draining) {
        drainNext();
        return;
      }
      eval(POLL_JS, new ValueCallback<String>() {
        @Override
        public void onReceiveValue(String result) {
          if (finished.get()) return;
          String state = decodeResult(result);
          Log.d(TAG, "poll state=" + state);
          if (state == null) {
            schedulePoll();
            return;
          }
          int lastColon = state.lastIndexOf(':');
          String phase = (lastColon >= 0) ? state.substring(0, lastColon) : state;
          long len = -1;
          if (lastColon >= 0) {
            try {
              len = Long.parseLong(state.substring(lastColon + 1).trim());
            } catch (Exception ignored) {
            }
          }
          if ("done".equals(phase)) {
            totalLen = len;
            draining = true;
            eval("(window.__wmDlMime||'')", new ValueCallback<String>() {
              @Override
              public void onReceiveValue(String mimeResult) {
                String mime = decodeResult(mimeResult);
                mimeType = (mime != null) ? mime : "";
                drainNext();
              }
            });
          } else if (phase.startsWith("err")) {
            fail(state);
          } else {
            schedulePoll();
          }
        }
      });
    }

    private void drainNext() {
      if (finished.get()) return;
      if ((totalLen >= 0) && (offset >= totalLen)) {
        finishSuccess();
        return;
      }
      final long off = offset;
      String js = "(window.__wmDlData||'').substring(" + off + "," + (off + CHUNK_CHARS) + ")";
      eval(js, new ValueCallback<String>() {
        @Override
        public void onReceiveValue(String result) {
          if (finished.get()) return;
          String chunk = decodeResult(result);
          if ((chunk == null) || chunk.isEmpty()) {
            finishSuccess();
            return;
          }
          boolean ok = false;
          try {
            ok = CacheFileHelper.write(activity, cacheUUID, chunk);
          } catch (Exception ignored) {
          }
          if (!ok) {
            fail("cache write failed");
            return;
          }
          offset += chunk.length();
          Log.d(TAG, "chunk off=" + off + " len=" + chunk.length() + " total=" + totalLen);
          drainNext();
        }
      });
    }

    private void finishSuccess() {
      if (finished.getAndSet(true)) return;
      Log.d(TAG, "complete base64Chars=" + totalLen + " mime=" + mimeType);
      final String finalMimeType = (mimeType != null && !mimeType.isEmpty()) ? mimeType : "*/*";
      final long finalTotalLen = totalLen;
      activity.runOnUiThread(new Runnable() {
        @Override
        public void run() {
          if (finalTotalLen <= 0) {
            File cacheFile = new File(activity.getCacheDir(), "download_" + cacheUUID + ".tmp");
            if (!cacheFile.exists() || cacheFile.length() == 0) {
              Toast.makeText(activity, "Download failed: empty blob content", Toast.LENGTH_LONG).show();
              return;
            }
          }
          String saveAs = fileName;
          if (TextUtils.isEmpty(saveAs)) saveAs = "download";
          int slash = Math.max(saveAs.lastIndexOf('/'), saveAs.lastIndexOf('\\'));
          if (slash >= 0) saveAs = saveAs.substring(slash + 1);
          if (!saveAs.contains(".")) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(
              finalMimeType.split(";")[0].trim());
            if (ext != null) saveAs = saveAs + "." + ext;
          }
          SaveFileHelper.Download download = new SaveFileHelper.Download(cacheUUID, finalMimeType);
          SaveFileHelper.showFilePicker(activity, download, saveAs);
        }
      });
    }

    private void fail(final String message) {
      if (finished.getAndSet(true)) return;
      Log.e(TAG, "session failed: " + message);
      activity.runOnUiThread(new Runnable() {
        @Override
        public void run() {
          String msg = message;
          if (msg.length() > 160) msg = msg.substring(0, 160);
          Toast.makeText(activity, "Download failed: " + msg, Toast.LENGTH_LONG).show();
        }
      });
    }
  }

  public static void fetchBlob(final Activity activity, final WebView webView, final String blobUrl, final String fileName) {
    if (activity == null || webView == null || TextUtils.isEmpty(blobUrl)) return;
    synchronized (BlobDownloadHelper.class) {
      long now = System.currentTimeMillis();
      if (blobUrl.equals(lastBlobUrl) && ((now - lastBlobStartMs) < 10000)) {
        Log.d(TAG, "fetchBlob deduped (same url within 10s): "
          + blobUrl.substring(0, Math.min(60, blobUrl.length())));
        return;
      }
      lastBlobUrl = blobUrl;
      lastBlobStartMs = now;
      if (currentSession != null) currentSession.finished.set(true);
      DlSession session = new DlSession(activity, webView, blobUrl, fileName);
      currentSession = session;
      session.start();
    }
  }

}
