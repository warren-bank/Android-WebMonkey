package com.github.warren_bank.webmonkey.settings;

import com.github.warren_bank.webmonkey.R;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

public class SettingsFragment_Base extends PreferenceFragment implements SharedPreferences.OnSharedPreferenceChangeListener {

  private PreferenceCategory prefsCategory;

  private Preference customHomePagePref;
  private Preference customUserAgentPref;

  private boolean isVisible_customHomePagePref;
  private boolean isVisible_customUserAgentPref;

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    addPreferences();

    prefsCategory       = (PreferenceCategory) findPreference(getString(R.string.pref_settings_key));

    customHomePagePref  = findPreference(getString(R.string.pref_custom_homepage_key));
    customUserAgentPref = findPreference(getString(R.string.pref_custom_useragent_key));

    isVisible_customHomePagePref  = true;
    isVisible_customUserAgentPref = true;

    initCustomPrefs();

    setupClearPreferences();

    getPrefs().registerOnSharedPreferenceChangeListener(this);
  }

  @Override
  public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
    View view = super.onCreateView(inflater, container, savedInstanceState);

    // fix for Android 15+ edge-to-edge layout enforcement
    if ((view != null) && (Build.VERSION.SDK_INT >= 14))
      view.setFitsSystemWindows(true);

    return view;
  }

  @Override
  public void onDestroyView() {
    super.onDestroyView();

    getPrefs().unregisterOnSharedPreferenceChangeListener(this);
  }

  protected void addPreferences() {
    addPreferencesFromResource(R.xml.preferences);
  }

  private void initCustomPrefs() {
    SharedPreferences prefs = getPrefs();

    updateVisibilityOf_customHomePagePref(prefs);
    updateVisibilityOf_customUserAgentPref(prefs);
  }

  private void setupClearPreferences() {
    Preference clearCache = findPreference(getString(R.string.pref_clearcache_key));
    if (clearCache != null) {
      clearCache.setOnPreferenceClickListener(pref -> {
        WebViewSettingsMgr.notifyClearCache();
        return true;
      });
    }

    Preference clearHistory = findPreference(getString(R.string.pref_clearhistory_key));
    if (clearHistory != null) {
      clearHistory.setOnPreferenceClickListener(pref -> {
        WebViewSettingsMgr.notifyClearHistory();
        return true;
      });
    }

    Preference clearCookies = findPreference(getString(R.string.pref_clearecookies_key));
    if (clearCookies != null) {
      clearCookies.setOnPreferenceClickListener(pref -> {
        WebViewSettingsMgr.notifyClearCookies();
        return true;
      });
    }
  }

  private SharedPreferences getPrefs() {
    return getPreferenceManager().getSharedPreferences();
  }

  private void updateVisibilityOf_customHomePagePref(SharedPreferences prefs) {
    String pref_value = SettingsUtils.getUnresolvedHomePageValue(getApplicationContext(), prefs);

    if (pref_value.equals(getString(R.string.pref_custom_homepage_key))) {
      // ensure that Custom URL text preference is: visible

      if (!isVisible_customHomePagePref) {
        prefsCategory.addPreference(customHomePagePref);
        isVisible_customHomePagePref = true;
      }
    }
    else {
      // ensure that Custom URL text preference is: hidden

      if (isVisible_customHomePagePref) {
        prefsCategory.removePreference(customHomePagePref);
        isVisible_customHomePagePref = false;
      }
    }
  }

  private void updateVisibilityOf_customUserAgentPref(SharedPreferences prefs) {
    String pref_value = SettingsUtils.getUnresolvedUserAgentValue(getApplicationContext(), prefs);

    if (pref_value.equals(getString(R.string.pref_custom_useragent_key))) {
      // ensure that Custom User Agent text preference is: visible

      if (!isVisible_customUserAgentPref) {
        prefsCategory.addPreference(customUserAgentPref);
        isVisible_customUserAgentPref = true;
      }
    }
    else {
      // ensure that Custom User Agent text preference is: hidden

      if (isVisible_customUserAgentPref) {
        prefsCategory.removePreference(customUserAgentPref);
        isVisible_customUserAgentPref = false;
      }
    }
  }

  private Context getApplicationContext() {
    return getActivity().getApplicationContext();
  }

  // -------------------------------------------------------
  // implementation:
  //   SharedPreferences.OnSharedPreferenceChangeListener
  // -------------------------------------------------------

  @Override
  public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
    if ((key == null) || key.isEmpty()) return;

    if (key.equals(getString(R.string.pref_homepage_key))) {
      updateVisibilityOf_customHomePagePref(prefs);
      return;
    }

    if (key.equals(getString(R.string.pref_useragent_key))) {
      updateVisibilityOf_customUserAgentPref(prefs);
      WebViewSettingsMgr.updateUserAgent();
      return;
    }

    if (key.equals(getString(R.string.pref_custom_useragent_key))) {
      WebViewSettingsMgr.updateUserAgent();
      return;
    }

    if (key.equals(getString(R.string.pref_enableremotedebugger_key))) {
      WebViewSettingsMgr.updateRemoteDebugger();
      return;
    }

    if (key.equals(getString(R.string.pref_loadimages_key))) {
      WebViewSettingsMgr.notifyImagesChanged(
        SettingsUtils.getLoadImages(getApplicationContext()));
      return;
    }

    if (key.equals(getString(R.string.pref_enablejavascript_key))) {
      WebViewSettingsMgr.notifyJavaScriptChanged(
        SettingsUtils.getEnableJavaScript(getApplicationContext()));
      return;
    }
  }
}
