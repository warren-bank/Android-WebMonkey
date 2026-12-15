package com.github.warren_bank.webmonkey;

import com.github.warren_bank.webmonkey.R;
import com.github.warren_bank.webmonkey.settings.SettingsUtils;
import com.github.warren_bank.webmonkey.util.BlobDownloadHelper;

import at.pardus.android.webview.gm.run.WebViewClientGm;
import at.pardus.android.webview.gm.run.WebViewGm;
import at.pardus.android.webview.gm.store.ScriptStore;
import at.pardus.android.webview.gm.store.ui.ScriptBrowserCompat;
import at.pardus.android.webview.gm.model.Script;
import at.pardus.android.webview.gm.util.DownloadHelper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.http.SslError;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.widget.Toast;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONTokener;

public class WmScriptBrowserWebViewClient_Base extends ScriptBrowserCompat.ScriptBrowserWebViewClientGm implements SharedPreferences.OnSharedPreferenceChangeListener {
  private static final String TAG = "WmBrowserClient";

  protected Context context;

  private final Handler blobPollHandler = new Handler(Looper.getMainLooper());
  private int blobPollGeneration = 0;
  private String lastPolledBlobHref = null;
  private WebView blobPollView = null;

  private final Runnable blobPollTask = new Runnable() {
    @Override
    public void run() {
      final WebView view = blobPollView;
      if (view == null) return;
      final int generation = blobPollGeneration;
      try {
        view.evaluateJavascript(
          "(window.__wmLastDownload?window.__wmLastDownload.href+'\\n'+window.__wmLastDownload.name:'')",
          new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String result) {
              if (generation != blobPollGeneration) return;
              try {
                if ((result != null) && !"null".equals(result)) {
                  Object decoded = new JSONTokener(result).nextValue();
                  if (decoded != null) {
                    String text = decoded.toString();
                    int nl = text.indexOf('\n');
                    String href = (nl >= 0) ? text.substring(0, nl) : text;
                    String name = (nl >= 0) ? text.substring(nl + 1) : null;
                    if (href.startsWith("blob:") && !href.equals(lastPolledBlobHref)) {
                      lastPolledBlobHref = href;
                      Log.d(TAG, "poll detected blob download name=" + name
                        + " href=" + href.substring(0, Math.min(60, href.length())));
                      if (context instanceof Activity) {
                        BlobDownloadHelper.fetchBlob((Activity) context, view, href, name);
                      }
                    }
                  }
                }
              } catch (Exception ignored) {
              }
              blobPollHandler.postDelayed(blobPollTask, 700);
            }
          });
      } catch (Exception e) {
        blobPollHandler.postDelayed(blobPollTask, 700);
      }
    }
  };

  @Override
  public void onPageStarted(WebView view, String url, Bitmap favicon) {
    super.onPageStarted(view, url, favicon);
    blobPollGeneration++;
    lastPolledBlobHref = null;
    blobPollView = view;
  }

  @Override
  public void onPageFinished(WebView view, String url) {
    super.onPageFinished(view, url);
    blobPollView = view;
    blobPollGeneration++;
    blobPollHandler.removeCallbacks(blobPollTask);
    blobPollHandler.postDelayed(blobPollTask, 500);
  }

  public WmScriptBrowserWebViewClient_Base(Context context, WebViewGm webView) throws Exception {
    this(
      context,
      (ScriptBrowserCompat.ScriptBrowserWebViewClientGm) webView.getWebViewClient()
    );
  }

  public WmScriptBrowserWebViewClient_Base(Context context, ScriptBrowserCompat.ScriptBrowserWebViewClientGm webViewClient) {
    this(
      context,
      webViewClient.getScriptStore(),
      webViewClient.getJsBridgeName(),
      webViewClient.getSecret(),
      webViewClient.getScriptBrowser()
    );
  }

  public WmScriptBrowserWebViewClient_Base(Context context, ScriptStore scriptStore, String jsBridgeName, String secret, ScriptBrowserCompat scriptBrowser) {
    super(scriptStore, jsBridgeName, secret, scriptBrowser);

    this.context = context;

    updateRunAtDocumentEndImplementation();
    SettingsUtils.getPrefs(context).registerOnSharedPreferenceChangeListener(this);
  }

  private void updateRunAtDocumentEndImplementation() {
    SettingsUtils.DocumentEndImplementation runAtDocumentEndImplementation = SettingsUtils.getRunAtDocumentEndImplementation(context);

    emulateOnPageFinished = (runAtDocumentEndImplementation == SettingsUtils.DocumentEndImplementation.document_domcontentloaded);
  }

  @Override
  public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
    if (context.getString(R.string.pref_run_at_document_end_implementation_key).equals(key)) {
      updateRunAtDocumentEndImplementation();
    }
  }

  @Override
  public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
    String behavior = SettingsUtils.getBadSslPageloadBehavior(context);

    if (behavior.equals(context.getString(R.string.pref_pageloadbehavior_array_value_ask)))
      askBadSslPageloadBehavior(handler, error);
    else if (behavior.equals(context.getString(R.string.pref_pageloadbehavior_array_value_proceed)))
      handler.proceed();
    else if (behavior.equals(context.getString(R.string.pref_pageloadbehavior_array_value_cancel)))
      handler.cancel();
    else
      handler.cancel();
  }

  private void askBadSslPageloadBehavior(SslErrorHandler handler, SslError error) {
    AlertDialog.Builder builder = new AlertDialog.Builder(context);

    StringBuilder sb = new StringBuilder();

    int error_code = error.getPrimaryError();
    switch(error_code) {
      case SslError.SSL_DATE_INVALID:
        sb.append(context.getString(R.string.alertdialog_badssl_pageloadbehavior_reason_ssl_date_invalid));
        break;
      case SslError.SSL_EXPIRED:
        sb.append(context.getString(R.string.alertdialog_badssl_pageloadbehavior_reason_ssl_expired));
        break;
      case SslError.SSL_IDMISMATCH:
        sb.append(context.getString(R.string.alertdialog_badssl_pageloadbehavior_reason_ssl_idmismatch));
        break;
      case SslError.SSL_INVALID:
        sb.append(context.getString(R.string.alertdialog_badssl_pageloadbehavior_reason_ssl_invalid));
        break;
      case SslError.SSL_NOTYETVALID:
        sb.append(context.getString(R.string.alertdialog_badssl_pageloadbehavior_reason_ssl_notyetvalid));
        break;
      case SslError.SSL_UNTRUSTED:
        sb.append(context.getString(R.string.alertdialog_badssl_pageloadbehavior_reason_ssl_untrusted));
        break;
    }

    if (Build.VERSION.SDK_INT >= 14) {
      String url = error.getUrl();

      if ((url != null) && !url.isEmpty()) {
        if (sb.length() > 0) {
          sb.append("\n\n");
        }

        sb.append(context.getString(R.string.alertdialog_badssl_pageloadbehavior_label_url));
        sb.append("\n");
        sb.append(url);
      }
    }

    if (sb.length() > 0) {
      builder.setMessage(sb.toString());
    }

    builder
      .setTitle(
        R.string.alertdialog_badssl_pageloadbehavior_title
      )
      .setPositiveButton(
        R.string.alertdialog_badssl_pageloadbehavior_label_button_positive,
        new DialogInterface.OnClickListener() {
          @Override
          public void onClick(DialogInterface dialog, int which) {
            handler.proceed();
          }
        }
      )
      .setNegativeButton(
        R.string.alertdialog_badssl_pageloadbehavior_label_button_negative,
        new DialogInterface.OnClickListener() {
          @Override
          public void onClick(DialogInterface dialog, int which) {
            handler.cancel();
          }
        }
      )
      .show();
  }

  @Override
  public boolean shouldOverrideUrlLoading(WebView view, String url) {
    if (TextUtils.isEmpty(url)) return false;

    if (url.endsWith(".user.js")) {
      promptInstallUserscript(url);
      return true;
    }

    if (url.toLowerCase().startsWith("blob:")) {
      Log.d(TAG, "shouldOverrideUrlLoading blob: " + url.substring(0, Math.min(80, url.length())));
      if (context instanceof Activity) {
        BlobDownloadHelper.fetchBlob((Activity) context, view, url, "download");
      }
      return true;
    }

    return super.shouldOverrideUrlLoading(view, url);
  }

  @SuppressWarnings("deprecation")
  @Override
  public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
    return shouldOverrideUrlLoading(view, request.getUrl().toString());
  }

  private void promptInstallUserscript(final String url) {
    final AlertDialog.Builder builder = new AlertDialog.Builder(context);
    builder.setTitle(R.string.alertdialog_userscriptinstall_title);
    builder.setMessage(context.getString(R.string.alertdialog_userscriptinstall_message) + "\n\n" + url);
    builder.setPositiveButton(R.string.alertdialog_userscriptinstall_label_button_install, new DialogInterface.OnClickListener() {
      @Override
      public void onClick(DialogInterface dialog, int which) {
        installUserscript(url);
      }
    });
    builder.setNegativeButton(R.string.alertdialog_userscriptinstall_label_button_cancel, null);
    builder.show();
  }

  private void installUserscript(final String url) {
    new Thread() {
      @Override
      public void run() {
        try {
          final String scriptStr = DownloadHelper.downloadScript(url);
          if (TextUtils.isEmpty(scriptStr)) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
              @Override
              public void run() {
                Toast.makeText(context, context.getString(R.string.alertdialog_userscriptinstall_error_download) + " " + url, Toast.LENGTH_LONG).show();
              }
            });
            return;
          }

          final Script script = Script.parse(scriptStr, url);
          if (script == null) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
              @Override
              public void run() {
                Toast.makeText(context, context.getString(R.string.alertdialog_userscriptinstall_error_parse) + " " + url, Toast.LENGTH_LONG).show();
              }
            });
            return;
          }

          final ScriptStore store = getScriptStore();
          if (store == null) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
              @Override
              public void run() {
                Toast.makeText(context, context.getString(R.string.alertdialog_userscriptinstall_error_store), Toast.LENGTH_LONG).show();
              }
            });
            return;
          }

          store.add(script);

          new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
              Toast.makeText(context, context.getString(R.string.alertdialog_userscriptinstall_added) + " " + script.getName(), Toast.LENGTH_LONG).show();
            }
          });
        }
        catch(Exception e) {
          new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
              Toast.makeText(context, context.getString(R.string.alertdialog_userscriptinstall_error_exception) + " " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
          });
        }
      }
    }.start();
  }
}
