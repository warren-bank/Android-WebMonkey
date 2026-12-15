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

import at.pardus.android.webview.gm.model.Script;
import at.pardus.android.webview.gm.model.ScriptId;
import at.pardus.android.webview.gm.model.ScriptMetadata;
import at.pardus.android.webview.gm.store.ScriptStore;

import android.annotation.SuppressLint;
import android.content.res.Configuration;
import android.util.TypedValue;
import android.graphics.Color;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemClickListener;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

/**
 * Includes the UI to list, enable/disable and delete scripts.
 */
public class ScriptList {

  private static final String TAG = "ScriptList";

  protected ScriptManagerActivity activity;

  protected ScriptStore scriptStore;

  protected ListView scriptList;

  protected FrameLayout rootLayout;

  protected TextView emptyView;

  protected int rootBgColor = Color.WHITE;

  protected int cardColor = Color.WHITE;

  protected int primaryColor = Color.BLACK;

  protected TextView listHeader;

  private boolean loggedFirstRow = false;

  public View getScriptList() {
    return scriptList;
  }

  /**
   * Returns the view listing all installed scripts.
   * 
   * @return the updated list view
   */
  public View getScriptList(boolean refresh) {
    if (refresh) {
      Script[] scripts = scriptStore.getAll();
      if (scripts == null) scripts = new Script[0];
      Log.d(TAG, "refresh: " + scripts.length + " script(s)"
        + ((scripts.length > 0) ? ", first=" + scripts[0] : ""));
      if (listHeader != null) {
        listHeader.setText(activity.getString(R.string.script_list_header)
          + " (" + scripts.length + ")");
      }
      scriptList.setAdapter(new ArrayAdapter<Script>(activity, R.layout.script_list_item, scripts) {
        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
          View row = convertView;
          if (row == null) {
            row = LayoutInflater.from(activity).inflate(R.layout.script_list_item, parent, false);
          }
          Script script = getItem(position);
          TextView title = (TextView) row.findViewById(R.id.script_item_title);
          TextView subtitle = (TextView) row.findViewById(R.id.script_item_subtitle);
          if (!loggedFirstRow) {
            loggedFirstRow = true;
            Log.d(TAG, "getView pos=" + position + " row=" + row.getClass().getSimpleName()
              + " titleFound=" + (title != null) + " subtitleFound=" + (subtitle != null)
              + " name=" + ((script != null) ? script.getName() : null));
          }
          if (script != null) {
            int titleColor = textColorOn(cardColor);
            int subtitleColor = (titleColor & 0x00FFFFFF) | 0xA6000000;
            if (title != null) {
              title.setText(script.getName());
              title.setTextColor(titleColor);
              title.setAlpha(script.isEnabled() ? 1f : 0.55f);
            } else if (row instanceof TextView) {
              TextView plain = (TextView) row;
              plain.setText(script.getName());
              plain.setTextColor(titleColor);
            }
            if (subtitle != null) {
              subtitle.setText(buildSubtitle(script));
              subtitle.setTextColor(subtitleColor);
              subtitle.setAlpha(script.isEnabled() ? 1f : 0.55f);
            }
            TextView badge = (TextView) row.findViewById(R.id.script_item_badge);
            if (badge != null) {
              String badgeName = script.getName();
              badge.setText((badgeName == null || badgeName.trim().isEmpty())
                  ? "?" : badgeName.trim().substring(0, 1).toUpperCase());
              badge.setTextColor(textColorOn(primaryColor));
            }
            TextView state = (TextView) row.findViewById(R.id.script_item_state);
            if (state != null) {
              String word = script.isEnabled() ? ScriptMetadata.ENABLED : ScriptMetadata.DISABLED;
              if (word == null) {
                word = activity.getString(script.isEnabled() ? R.string.enabled : R.string.disabled);
              }
              state.setText(word);
              state.setBackgroundResource(script.isEnabled()
                  ? R.drawable.script_chip_enabled_bg : R.drawable.script_chip_disabled_bg);
              state.setTextColor(script.isEnabled() ? 0xFF137333 : subtitleColor);
            }
          }
          return row;
        }
      });
      scriptList.setVisibility(View.VISIBLE);
      scriptList.invalidate();
      scriptList.post(new Runnable() {
        @Override
        public void run() {
          Log.d(TAG, "layout listW=" + scriptList.getWidth() + " listH=" + scriptList.getHeight()
            + " children=" + scriptList.getChildCount()
            + ((scriptList.getChildCount() > 0)
                ? " firstChildH=" + scriptList.getChildAt(0).getHeight() : ""));
        }
      });
      if (emptyView != null) {
        emptyView.setVisibility((scripts.length == 0) ? View.VISIBLE : View.GONE);
      }
      if (scripts.length == 0) {
        Toast.makeText(activity, R.string.no_scripts_installed, Toast.LENGTH_SHORT).show();
      }
    }
    return rootLayout;
  }

  /**
   * Returns the ScriptId object for a given position in the list.
   * 
   * @param position
   *            the selected position
   * @return the ScriptId object at that position
   */
  public ScriptId getScriptId(int position) {
    return (ScriptId) scriptList.getItemAtPosition(position);
  }

  public boolean isScriptEnabled(int position) {
    Script script = (Script) scriptList.getItemAtPosition(position);
    return ((script != null) && script.isEnabled());
  }

  private int resolveThemeColor(int attr, int fallback) {
    TypedValue tv = new TypedValue();
    if (activity.getTheme().resolveAttribute(attr, tv, true)
        && (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT)) {
      return tv.data;
    }
    return fallback;
  }

  private Integer resolveColorAttr(int attr) {
    TypedValue tv = new TypedValue();
    if (!activity.getTheme().resolveAttribute(attr, tv, true)) {
      return null;
    }
    if ((tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT)) {
      return tv.data;
    }
    if (tv.type == TypedValue.TYPE_REFERENCE) {
      try {
        return ContextCompat.getColor(activity, tv.resourceId);
      } catch (Exception ignored) {
        return null;
      }
    }
    return null;
  }

  private static int textColorOn(int bgColor) {
    double lum = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor)
        + 0.114 * Color.blue(bgColor)) / 255.0;
    return (lum > 0.6) ? 0xFF202020 : 0xFFFFFFFF;
  }

  private boolean isNightMode() {
    return ((activity.getResources().getConfiguration().uiMode
        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
  }

  private int dp(int value) {
    return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
  }

  private String buildSubtitle(Script script) {
    StringBuilder sb = new StringBuilder();
    String ns = script.getNamespace();
    if ((ns != null) && !ns.trim().isEmpty()) {
      sb.append(ns.trim());
    }
    String version = script.getVersion();
    if ((version != null) && !version.trim().isEmpty()) {
      if (sb.length() > 0) sb.append("  \u2022  ");
      sb.append("v").append(version.trim());
    }
    if (sb.length() > 0) sb.append("  \u2022  ");
    String state = script.isEnabled() ? ScriptMetadata.ENABLED : ScriptMetadata.DISABLED;
    if (state == null) {
      state = activity.getString(script.isEnabled() ? R.string.enabled : R.string.disabled);
    }
    sb.append(state);
    return sb.toString();
  }

  /**
   * Inflates the ListView from XML and registers its OnItemClickListener and
   * context menu.
   */
  @SuppressLint("InflateParams")
  private void init() {
    scriptList = (ListView) activity.getLayoutInflater().inflate(R.layout.script_list, null);
    scriptList.setTextFilterEnabled(true);
    scriptList.setVisibility(View.VISIBLE);
    // Explicit layout params: inflating with a null parent discards the
    // root element's layout_* attributes, and the decor would otherwise
    // assign wrap-content params (a zero-height/black page).
    scriptList.setLayoutParams(new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    Integer bg = resolveColorAttr(com.google.android.material.R.attr.colorSurface);
    if (bg == null) bg = resolveColorAttr(android.R.attr.windowBackground);
    rootBgColor = (bg != null) ? bg.intValue()
        : (isNightMode() ? Color.parseColor("#121212") : Color.WHITE);
    Integer card = resolveColorAttr(com.google.android.material.R.attr.colorSurfaceVariant);
    cardColor = (card != null) ? card.intValue() : rootBgColor;
    Integer primary = resolveColorAttr(com.google.android.material.R.attr.colorPrimary);
    primaryColor = (primary != null) ? primary.intValue() : rootBgColor;
    Log.d(TAG, "init bg=#" + Integer.toHexString(rootBgColor) + " night=" + isNightMode());

    emptyView = new TextView(activity);
    emptyView.setText(R.string.no_scripts_installed);
    emptyView.setGravity(Gravity.CENTER);
    emptyView.setTextSize(18f);
    emptyView.setTextColor(textColorOn(rootBgColor));
    emptyView.setVisibility(View.GONE);
    emptyView.setLayoutParams(new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    rootLayout = new FrameLayout(activity);
    rootLayout.setBackgroundColor(rootBgColor);
    rootLayout.setLayoutParams(new ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    rootLayout.addView(scriptList);
    rootLayout.addView(emptyView);

    listHeader = new TextView(activity);
    listHeader.setText(R.string.script_list_header);
    listHeader.setTextSize(14f);
    listHeader.setTypeface(null, android.graphics.Typeface.BOLD);
    listHeader.setAllCaps(true);
    listHeader.setTextColor((textColorOn(rootBgColor) & 0x00FFFFFF) | 0xB3000000);
    listHeader.setPadding(dp(16), dp(18), dp(16), dp(6));
    scriptList.addHeaderView(listHeader);

    scriptList.setOnItemClickListener(new OnItemClickListener() {
      public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
        activity.openScriptEditor(getScriptId(position));
      }
    });
    activity.registerForContextMenu(scriptList);
  }

  /**
   * Constructor.
   * 
   * @param activity
   *            the application's activity
   * @param scriptStore
   *            the database to use
   */
  public ScriptList(ScriptManagerActivity activity, ScriptStore scriptStore) {
    this.activity = activity;
    this.scriptStore = scriptStore;
    init();
  }

}
