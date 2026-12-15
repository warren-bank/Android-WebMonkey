package com.github.warren_bank.webmonkey;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import at.pardus.android.webview.gm.demo.WebViewGmImpl;
import at.pardus.android.webview.gm.store.BookmarkStore;

import java.util.List;

public class BookmarksActivity extends AppCompatActivity {

    private BookmarkStore bookmarkStore;
    private ListView bookmarkList;
    private BookmarkAdapter bookmarkAdapter;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bookmarks);

        bookmarkStore = new BookmarkStore(this);
        bookmarkList = findViewById(R.id.bookmark_list);

        Button clearButton = findViewById(R.id.btn_clear_bookmarks);
        clearButton.setOnClickListener(v -> {
            new AlertDialog.Builder(BookmarksActivity.this)
                .setTitle(R.string.clear_bookmarks_title)
                .setMessage(R.string.clear_bookmarks_message)
                .setPositiveButton(R.string.clear_bookmarks_confirm, (dialog, which) -> {
                    List<BookmarkStore.Bookmark> all = bookmarkStore.getAllBookmarks();
                    for (BookmarkStore.Bookmark b : all) {
                        bookmarkStore.deleteBookmark(b.id);
                    }
                    refreshBookmarks();
                    Toast.makeText(BookmarksActivity.this, R.string.bookmarks_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        });

        refreshBookmarks();

        bookmarkList.setOnItemClickListener((parent, view, position, id) -> {
            BookmarkStore.Bookmark bookmark = bookmarkAdapter.getItem(position);
            if (bookmark != null) {
                openBookmark(bookmark);
            }
        });
    }

    private void refreshBookmarks() {
        List<BookmarkStore.Bookmark> bookmarks = bookmarkStore.getAllBookmarks();
        if (bookmarkAdapter == null) {
            bookmarkAdapter = new BookmarkAdapter(this, bookmarks);
            bookmarkList.setAdapter(bookmarkAdapter);
        } else {
            bookmarkAdapter.clear();
            bookmarkAdapter.addAll(bookmarks);
            bookmarkAdapter.notifyDataSetChanged();
        }
    }

    private void openBookmark(BookmarkStore.Bookmark bookmark) {
        Intent result = new Intent();
        result.putExtra(WebViewGmImpl.EXTRA_OPEN_URL, bookmark.url);
        setResult(RESULT_OK, result);
        finish();
    }

    private void editBookmark(BookmarkStore.Bookmark bookmark) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.edit_bookmark);

        EditText nameInput = new EditText(this);
        nameInput.setHint(R.string.bookmark_name);
        nameInput.setText(bookmark.title);

        EditText urlInput = new EditText(this);
        urlInput.setHint(R.string.bookmark_url);
        urlInput.setText(bookmark.url);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.addView(nameInput);
        container.addView(urlInput);
        builder.setView(container);

        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String name = nameInput.getText().toString().trim();
            String url = urlInput.getText().toString().trim();
            if (!name.isEmpty() && !url.isEmpty()) {
                bookmarkStore.updateBookmark(bookmark.id, name, url);
                refreshBookmarks();
                Toast.makeText(this, R.string.bookmark_updated, Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private void deleteBookmark(BookmarkStore.Bookmark bookmark) {
        bookmarkStore.deleteBookmark(bookmark.id);
        refreshBookmarks();
        Toast.makeText(this, R.string.bookmark_deleted, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bookmarkStore != null) {
            bookmarkStore.close();
        }
    }

    private static class BookmarkAdapter extends ArrayAdapter<BookmarkStore.Bookmark> {

        private final BookmarksActivity activity;

        public BookmarkAdapter(@NonNull BookmarksActivity context, List<BookmarkStore.Bookmark> items) {
            super(context, R.layout.item_bookmark, items);
            this.activity = context;
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_bookmark, parent, false);
            }

            BookmarkStore.Bookmark item = getItem(position);
            if (item == null) return convertView;

            TextView titleView = convertView.findViewById(R.id.bookmark_title);
            TextView urlView = convertView.findViewById(R.id.bookmark_url);
            ImageButton openButton = convertView.findViewById(R.id.btn_open_bookmark);
            ImageButton editButton = convertView.findViewById(R.id.btn_edit_bookmark);
            ImageButton deleteButton = convertView.findViewById(R.id.btn_delete_bookmark);

            titleView.setText(item.title != null ? item.title : item.url);
            urlView.setText(item.url);

            openButton.setOnClickListener(v -> activity.openBookmark(item));
            editButton.setOnClickListener(v -> activity.editBookmark(item));
            deleteButton.setOnClickListener(v -> activity.deleteBookmark(item));

            return convertView;
        }
    }
}
