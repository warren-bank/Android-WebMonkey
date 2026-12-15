package com.github.warren_bank.webmonkey.util;

import at.pardus.android.webview.gm.store.ScriptStoreSQLite;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class BackupRestoreHelper {

  private static final String TAG = "BackupRestoreHelper";
  private static int backupRequestCode  = 1;
  private static int restoreRequestCode = 2;

  public static void chooseBackupFile(Activity activity, String fileName) {
    Log.d(TAG, "chooseBackupFile: " + fileName);
    chooseFile(activity, fileName, backupRequestCode, Intent.ACTION_CREATE_DOCUMENT);
  }

  public static void chooseRestoreFile(Activity activity, String fileName) {
    Log.d(TAG, "chooseRestoreFile: " + fileName);
    chooseFile(activity, fileName, restoreRequestCode, Intent.ACTION_OPEN_DOCUMENT);
  }

  private static void chooseFile(Activity activity, String fileName, int requestCode, String action) {
    if (Build.VERSION.SDK_INT < 19) {
      Log.e(TAG, "SDK < 19, cannot use SAF");
      return;
    }

    Intent intent = new Intent(action);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("application/octet-stream");
    intent.putExtra(Intent.EXTRA_TITLE, fileName);

    try {
      activity.startActivityForResult(intent, requestCode);
      Log.d(TAG, "Started picker with requestCode=" + requestCode);
    } catch (Exception e) {
      Log.e(TAG, "Failed to start picker", e);
    }
  }

  public static boolean onActivityResult(Context context, ScriptStoreSQLite scriptStore, int requestCode, int resultCode, Intent data) {
    Log.d(TAG, "onActivityResult requestCode=" + requestCode + " resultCode=" + resultCode + " data=" + data);
    boolean handled = false;

    if (requestCode == backupRequestCode) {
      handled = true;
      Log.d(TAG, "Backup request handled");

      if ((resultCode == Activity.RESULT_OK) && (data != null)) {
        Uri uri = data.getData();
        Log.d(TAG, "Backup Uri: " + uri);

        if (uri != null) {
          boolean OK = false;

          if ((context != null) && (scriptStore != null)) {
            OK = doBackup(context, scriptStore, uri);
            Log.d(TAG, "doBackup result: " + OK);
          } else {
            Log.e(TAG, "context or scriptStore is null");
          }

          if (!OK && (context != null)) {
            // remove new file for failed backup
            context.getContentResolver().delete(uri, null, null);
          }
        } else {
          Log.e(TAG, "Backup Uri is null");
        }
      } else {
        Log.d(TAG, "Backup cancelled or no data");
      }
    }

    if (requestCode == restoreRequestCode) {
      handled = true;
      Log.d(TAG, "Restore request handled");

      if ((resultCode == Activity.RESULT_OK) && (data != null)) {
        Uri uri = data.getData();
        Log.d(TAG, "Restore Uri: " + uri);

        if (uri != null) {
          boolean OK = false;

          if ((context != null) && (scriptStore != null)) {
            OK = doRestore(context, scriptStore, uri);
            Log.d(TAG, "doRestore result: " + OK);
          } else {
            Log.e(TAG, "context or scriptStore is null");
          }
        } else {
          Log.e(TAG, "Restore Uri is null");
        }
      } else {
        Log.d(TAG, "Restore cancelled or no data");
      }
    }

    return handled;
  }

  private static boolean doBackup(Context context, ScriptStoreSQLite scriptStore, Uri uri) {
    boolean OK = false;

    try {
      scriptStore.open();
      String filepath = scriptStore.getDbPath();
      Log.d(TAG, "doBackup filepath: " + filepath);
      if (filepath == null) throw new Exception("filepath is null");
      scriptStore.close();

      InputStream  in  = new FileInputStream(filepath);
      OutputStream out = context.getContentResolver().openOutputStream(uri);
      OK = copy(in, out);
      Log.d(TAG, "doBackup copy result: " + OK);
    }
    catch(Exception e) {
      Log.e(TAG, "doBackup failed", e);
      OK = false;
    }
    finally {
      scriptStore.open();
    }
    return OK;
  }

  private static boolean doRestore(Context context, ScriptStoreSQLite scriptStore, Uri uri) {
    boolean OK = false;

    try {
      scriptStore.open();
      String filepath = scriptStore.getDbPath();
      Log.d(TAG, "doRestore filepath: " + filepath);
      if (filepath == null) throw new Exception("filepath is null");
      scriptStore.close();

      InputStream  in  = context.getContentResolver().openInputStream(uri);
      OutputStream out = new FileOutputStream(filepath);
      OK = copy(in, out);
      Log.d(TAG, "doRestore copy result: " + OK);
    }
    catch(Exception e) {
      Log.e(TAG, "doRestore failed", e);
      OK = false;
    }
    finally {
      scriptStore.open();
    }
    return OK;
  }

  private static boolean copy(InputStream in, OutputStream out) {
    boolean OK = false;
    byte[] buffer = new byte[1024];
    int bytesRead;

    try {
      while((bytesRead = in.read(buffer)) != -1) {
        out.write(buffer, 0, bytesRead);
        out.flush();
      }
      OK = true;
    }
    catch(Exception e) {
      OK = false;
    }
    try {  in.close(); } catch(Exception e) {}
    try { out.close(); } catch(Exception e) {}
    return OK;
  }

}
