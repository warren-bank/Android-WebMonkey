package com.github.warren_bank.webmonkey;

import com.github.warren_bank.webmonkey.R;
import com.github.warren_bank.webmonkey.util.BlobDownloadHelper;
import com.github.warren_bank.webmonkey.util.SaveFileHelper;

import at.pardus.android.webview.gm.run.WebViewXmlHttpRequest;
import at.pardus.android.webview.gm.run.WebViewXmlHttpResponse;
import at.pardus.android.webview.gm.util.CacheFileHelper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.WebView;
import android.widget.Toast;

public class WmDownloadListener implements DownloadListener {

  private static final String TAG = "WmDownloadListener";

  public Activity activity;
  public WebView  webview;

  public WmDownloadListener(Activity activity, WebView webview) {
    this.activity = activity;
    this.webview  = webview;
  }

  @Override
  public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
    if (TextUtils.isEmpty(url) || (url.length() < 6)) return;

    String protocol = url.substring(0, Math.min(8, url.length())).toLowerCase();
    boolean is_http = protocol.startsWith("http:") || protocol.startsWith("https:");
    boolean is_data = protocol.startsWith("data:");
    boolean is_blob = protocol.startsWith("blob:");
    if (!is_http && !is_data && !is_blob) return;

    if (is_blob) {
      // Fetch immediately: pages commonly revoke blob URLs right after
      // triggering the download, so waiting for a confirmation dialog
      // would lose the content. The save-location picker is shown by
      // BlobDownloadHelper once the content has been cached.
      String _contentDisposition = TextUtils.isEmpty(contentDisposition) ? "attachment;filename=\"download\"" : contentDisposition;
      String fileName = URLUtil.guessFileName(null, _contentDisposition, mimetype);
      Log.d(TAG, "blob download: url=" + url.substring(0, Math.min(80, url.length()))
        + " fileName=" + fileName + " mime=" + mimetype + " cd=" + contentDisposition);
      BlobDownloadHelper.fetchBlob(activity, webview, url, fileName);
      return;
    }

    String message = (is_data || is_blob) ? (is_data ? "data: URI" : "blob: URI") : (
      (url.length() > 100)
        ? ( url.substring(0, 50) + "..." + url.substring(url.length() - 50, url.length()) )
        : url
    );

    new AlertDialog.Builder(activity)
      .setTitle(R.string.alertdialog_downloadlistener_title)
      .setMessage(message)
      .setPositiveButton(R.string.alertdialog_downloadlistener_label_button_positive, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface dialog, int id) {
          if (is_http) {
            final String capturedUserAgent = userAgent;
            final String capturedCookie = android.webkit.CookieManager.getInstance().getCookie(url);
            Thread thread = new Thread() {
              @Override
              public void run() {
                String fileName = URLUtil.guessFileName(url, contentDisposition, mimetype);
                downloadHttpUri(url, fileName, capturedUserAgent, capturedCookie);
              }
            };
            thread.start();
            return;
          }

          if (is_data) {
            String _contentDisposition = TextUtils.isEmpty(contentDisposition) ? "attachment;filename=\"data\"" : contentDisposition;
            String fileName = URLUtil.guessFileName(null, _contentDisposition, mimetype);
            downloadDataUri(url, fileName);
            return;
          }

          if (is_blob) {
            // Handled immediately in onDownloadStart; unreachable here.
            return;
          }
        }
      })
      .setNegativeButton(R.string.alertdialog_downloadlistener_label_button_negative, null)
      .show();
  }

  private void downloadHttpUri(String url, String fileName, String userAgent, String cookie) {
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

      WebViewXmlHttpRequest  request  = new WebViewXmlHttpRequest(webview, json.toString());
      WebViewXmlHttpResponse response = request.execute();
      if (response != null) {
        status = response.getStatus();
        if ((status == 200) && !TextUtils.isEmpty(response.getResponseCacheUUID())) {
          cacheUUID = response.getResponseCacheUUID();
          mimeType  = response.getMimeType();
        }
      }
    }
    catch(Exception e) {
      // fall through to the direct-download fallback below
    }

    if (cacheUUID == null) {
      try {
        byte[] bytes = at.pardus.android.webview.gm.util.DownloadHelper.downloadBytes(url);
        if ((bytes != null) && (bytes.length > 0)) {
          cacheUUID = String.valueOf(System.currentTimeMillis());
          CacheFileHelper.write(activity, cacheUUID, bytes);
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
      final int finalStatus = status;
      activity.runOnUiThread(new Runnable() {
        @Override
        public void run() {
          Toast.makeText(activity, "Download failed" + ((finalStatus != 0) ? " (HTTP " + finalStatus + ")" : ""), Toast.LENGTH_LONG).show();
        }
      });
      return;
    }

    if (TextUtils.isEmpty(mimeType)) {
      mimeType = "*/*";
    }

    final String finalCacheUUID = cacheUUID;
    final String finalMimeType = mimeType;
    activity.runOnUiThread(new Runnable() {
      @Override
      public void run() {
        SaveFileHelper.Download download = new SaveFileHelper.Download(finalCacheUUID, finalMimeType);
        SaveFileHelper.showFilePicker(activity, download, fileName);
      }
    });
  }

  private void downloadDataUri(String url, String fileName) {
    try {
      String cacheUUID = String.valueOf(System.currentTimeMillis());
      String mimeType  = "*/*";

      int index_start, index_end;

      // MIME-type
      index_start = 5;
      index_end   = url.indexOf(';', index_start);
      if (index_end != -1) {
        mimeType = url.substring(index_start, index_end).trim();
      }

      // encoding
      boolean isBase64Encoding = false;
      index_end = url.indexOf(',', index_start);
      if (index_end != -1) {
        index_start = url.lastIndexOf(';', index_end);
        if (index_start != -1) {
          isBase64Encoding = url.substring(index_start + 1, index_end).trim().toLowerCase().equals("base64");
        }
      }

      // data
      String data = null;
      if (index_end != -1) {
        data = url.substring(index_end + 1);
      }
      if (TextUtils.isEmpty(data)) return;

      if (isBase64Encoding) {
        CacheFileHelper.write(activity, cacheUUID, data);
      }
      else {
        CacheFileHelper.write(activity, cacheUUID, Uri.decode(data).getBytes("UTF-8"));
      }

      SaveFileHelper.Download download = new SaveFileHelper.Download(cacheUUID, mimeType);
      SaveFileHelper.showFilePicker(activity, download, fileName);
    }
    catch(Exception e) {
    }
  }

}
