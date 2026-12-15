package at.pardus.android.webview.gm.store.ui;

import at.pardus.android.webview.gm.store.ScriptStore;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter for managing browser tabs in ViewPager2.
 */
public class TabAdapter extends FragmentStateAdapter {

    private final List<TabItem> tabs = new ArrayList<>();
    private ScriptStore scriptStore;
    private BrowserTabFragment.TabCallback tabCallback;
    private ScriptBrowserView.OnWebViewReadyListener webViewReadyListener;
    private boolean defaultLoadImages = true;
    private boolean defaultEnableJavaScript = true;

    public static class TabItem {
        private static final java.util.concurrent.atomic.AtomicLong NEXT_ID =
                new java.util.concurrent.atomic.AtomicLong(1);
        public final long id = NEXT_ID.getAndIncrement();
        public String url;
        public String title;
        public BrowserTabFragment fragment;

        public TabItem(String url, String title) {
            this.url = url;
            this.title = title;
        }
    }

    public TabAdapter(@NonNull FragmentActivity fragmentActivity) {
        super(fragmentActivity);
    }

    public void setScriptStore(ScriptStore scriptStore) {
        this.scriptStore = scriptStore;
        // Update existing fragments
        for (TabItem tab : tabs) {
            if (tab.fragment != null) {
                tab.fragment.setScriptStore(scriptStore);
            }
        }
    }

    public void setOnWebViewReadyListener(ScriptBrowserView.OnWebViewReadyListener listener) {
        this.webViewReadyListener = listener;
        for (TabItem tab : tabs) {
            if (tab.fragment != null) {
                tab.fragment.setOnWebViewReadyListener(listener);
            }
        }
    }

    public void setPageContentSettings(boolean loadImages, boolean enableJavaScript) {
        this.defaultLoadImages = loadImages;
        this.defaultEnableJavaScript = enableJavaScript;
        for (TabItem tab : tabs) {
            if (tab.fragment != null) {
                tab.fragment.setPageContentSettings(loadImages, enableJavaScript);
            }
        }
    }

    public void setTabCallback(BrowserTabFragment.TabCallback callback) {
        this.tabCallback = callback;
        // Update existing fragments
        for (TabItem tab : tabs) {
            if (tab.fragment != null) {
                tab.fragment.setTabCallback(callback);
            }
        }
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
        TabItem tab = tabs.get(position);
        tab.fragment = BrowserTabFragment.newInstance(tab.url, tab.title);
        tab.fragment.setScriptStore(scriptStore);
        tab.fragment.setTabCallback(tabCallback);
        tab.fragment.setOnWebViewReadyListener(webViewReadyListener);
        tab.fragment.setPageContentSettings(defaultLoadImages, defaultEnableJavaScript);
        tab.fragment.setPosition(position);
        return tab.fragment;
    }

    @Override
    public int getItemCount() {
        return tabs.size();
    }

    public void addTab(String url, String title) {
        tabs.add(new TabItem(url, title));
        notifyItemInserted(tabs.size() - 1);
    }

    public void addTab(int position, String url, String title) {
        tabs.add(position, new TabItem(url, title));
        notifyItemInserted(position);
    }

    @Override
    public long getItemId(int position) {
        TabItem tab = getTab(position);
        return (tab != null) ? tab.id : position;
    }

    @Override
    public boolean containsItem(long itemId) {
        for (TabItem tab : tabs) {
            if (tab.id == itemId) return true;
        }
        return false;
    }

    public void removeTab(int position) {
        if (tabs.size() <= 1) return;
        if (position < 0 || position >= tabs.size()) return;

        tabs.remove(position);
        notifyItemRemoved(position);
        // reindex so position->fragment mapping stays correct
        for (int i = 0; i < tabs.size(); i++) {
            TabItem t = tabs.get(i);
            if (t.fragment != null) {
                t.fragment.setPosition(i);
            }
        }
    }

    public TabItem getTab(int position) {
        if (position >= 0 && position < tabs.size()) {
            return tabs.get(position);
        }
        return null;
    }

    public int getTabCount() {
        return tabs.size();
    }

    public List<TabItem> getAllTabs() {
        return new ArrayList<>(tabs);
    }

    public void updateTabTitle(int position, String title) {
        if (position >= 0 && position < tabs.size()) {
            tabs.get(position).title = title;
            // NOTE: intentionally no notifyItemChanged() here. FragmentStateAdapter
            // rebinding on item change is unreliable and the tab strip is updated
            // directly by ScriptBrowserView.updateTabTitle().
        }
    }

    public void updateTabUrl(int position, String url) {
        if (position >= 0 && position < tabs.size()) {
            tabs.get(position).url = url;
        }
    }

    public BrowserTabFragment getFragment(int position) {
        TabItem tab = getTab(position);
        return tab != null ? tab.fragment : null;
    }
}