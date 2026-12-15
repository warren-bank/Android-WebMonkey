package com.github.warren_bank.webmonkey;

import com.github.warren_bank.webmonkey.settings.SettingsUtils;

import at.pardus.android.webview.gm.model.Script;
import at.pardus.android.webview.gm.model.ScriptId;
import at.pardus.android.webview.gm.store.ScriptStore;
import at.pardus.android.webview.gm.util.DownloadHelper;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

public final class WmScriptUpdateMgr {

  // --------------------

  private final static class WmScriptUpdateRunner implements Runnable {
    private ScriptStore scriptStore;
    private Context context;

    WmScriptUpdateRunner(Context context, ScriptStore scriptStore) {
      this.context = context;
      this.scriptStore = scriptStore;
    }

    private int parseVersionPart(String part) {
      if (part == null) return 0;
      StringBuilder digits = new StringBuilder();
      for (int i = 0; i < part.length(); i++) {
        char c = part.charAt(i);
        if (c >= '0' && c <= '9') {
          digits.append(c);
        } else if (digits.length() > 0) {
          break;
        }
      }
      try {
        return (digits.length() == 0) ? 0 : Integer.parseInt(digits.toString());
      } catch (NumberFormatException e) {
        return 0;
      }
    }

    private int compareVersions(String a, String b) {
      if ((a == null) || (b == null)) {
        return ((a == null) && (b == null))
          ? 0
          : (a == null)
            ? -1
            : 1
        ;
      }

      String[] aParts = a.split("[^0-9]+");
      String[] bParts = b.split("[^0-9]+");
      int length = Math.max(aParts.length, bParts.length);
      for(int i = 0; i < length; i++) {
        int aPart = (i < aParts.length)
          ? parseVersionPart(aParts[i])
          : 0
        ;
        int bPart = (i < bParts.length)
          ? parseVersionPart(bParts[i])
          : 0
        ;
        if(aPart < bPart)
          return -1;
        if(aPart > bPart)
          return 1;
      }
      return 0;
    }

    public void run() {
      int updated = 0;
      int checked = 0;
      try {
        Script[] scripts = (scriptStore == null) ? null : scriptStore.getAll();
        if (scripts == null) scripts = new Script[0];
        for (int i=0; i < scripts.length; i++) {
          try {
            Script old_script = scripts[i];
            if (old_script == null) continue;
            String url = null;
            if (url == null) url = old_script.getUpdateurl();
            if (url == null) url = old_script.getDownloadurl();
            if (url == null) url = old_script.getInstallurl();
            if (url == null) continue;
            checked++;
            String scriptStr = DownloadHelper.downloadScript(url);
            if (scriptStr == null) continue;
            Script new_script = Script.parse(scriptStr, url);
            if (new_script == null) continue;
            boolean versionChanged =
              (compareVersions(old_script.getVersion(), new_script.getVersion()) != 0)
              || ((old_script.getVersion() == null) != (new_script.getVersion() == null));
            if (versionChanged) {
              boolean wasEnabled = old_script.isEnabled();
              scriptStore.add(new_script);
              if (!wasEnabled) {
                scriptStore.disable(new ScriptId(new_script.getName(), new_script.getNamespace()));
              }
              updated++;
            }
          } catch (Exception e) {
            // skip this script and continue with the rest
          }
        }
      } catch (Exception e) {
        // fall through to the completion toast below
      }

      final int finalUpdated = updated;
      final int finalChecked = checked;
      final Context finalContext = context;
      new Handler(Looper.getMainLooper()).post(new Runnable() {
        @Override
        public void run() {
          if (finalContext == null) return;
          Toast.makeText(finalContext,
            finalContext.getString(R.string.scripts_updated_count, finalUpdated),
            Toast.LENGTH_SHORT).show();
        }
      });
    }
  }

  // --------------------

  private static long MS_PER_DAY = 86400000;  // (1000 ms/sec)(60 sec/min)(60 min/hr)(24 hr/day)

  public static void run_check_now(final Context context, ScriptStore scriptStore) {
    long thisUpdate = System.currentTimeMillis();

    SettingsUtils.setLastUpdateTimestamp(context, thisUpdate);

    if (context instanceof android.app.Activity) {
      ((android.app.Activity) context).runOnUiThread(new Runnable() {
        @Override
        public void run() {
          Toast.makeText(context, R.string.scripts_checking, Toast.LENGTH_SHORT).show();
        }
      });
    }

    WmScriptUpdateRunner runner = new WmScriptUpdateRunner(context, scriptStore);
    new Thread(runner).start();
  }

  public static void run_check_interval(Context context, ScriptStore scriptStore) {
    int intervalDays = SettingsUtils.getUpdateIntervalDays(context);
    if (intervalDays <= 0) return;

    long intervalMs = (long) intervalDays * MS_PER_DAY;
    long lastUpdate = SettingsUtils.getLastUpdateTimestamp(context);
    long thisUpdate = System.currentTimeMillis();
    if (thisUpdate <= (lastUpdate + intervalMs)) return;

    run_check_now(context, scriptStore);
  }

}
