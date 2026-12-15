package com.github.warren_bank.webmonkey;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class HistoryStore {
    private static final String DATABASE_NAME = "history.db";
    private static final int DATABASE_VERSION = 1;
    private static final String TABLE_HISTORY = "history";
    private static final String COLUMN_ID = "_id";
    private static final String COLUMN_URL = "url";
    private static final String COLUMN_TITLE = "title";
    private static final String COLUMN_VISITED = "visited";
    private final SQLiteOpenHelper dbHelper;

    public HistoryStore(Context context) {
        dbHelper = new DatabaseHelper(context);
    }

    private static class DatabaseHelper extends SQLiteOpenHelper {
        public DatabaseHelper(Context context) {
            super(context, DATABASE_NAME, null, DATABASE_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            String createTable = "CREATE TABLE " + TABLE_HISTORY + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_URL + " TEXT NOT NULL, " +
                    COLUMN_TITLE + " TEXT, " +
                    COLUMN_VISITED + " INTEGER NOT NULL" + ")";
            db.execSQL(createTable);
            db.execSQL("CREATE INDEX idx_history_url ON " + TABLE_HISTORY + "(" + COLUMN_URL + ")");
            db.execSQL("CREATE INDEX idx_history_visited ON " + TABLE_HISTORY + "(" + COLUMN_VISITED + " DESC)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_HISTORY);
            onCreate(db);
        }
    }

    public void addVisit(String url, String title) {
        if (url == null || url.isEmpty() || url.equals("about:blank")) return;

        SQLiteDatabase db = dbHelper.getWritableDatabase();

        // Remove existing entry for same URL to avoid duplicates
        db.delete(TABLE_HISTORY, COLUMN_URL + " = ?", new String[]{url});

        ContentValues values = new ContentValues();
        values.put(COLUMN_URL, url);
        values.put(COLUMN_TITLE, title != null ? title : url);
        values.put(COLUMN_VISITED, System.currentTimeMillis());
        db.insert(TABLE_HISTORY, null, values);
    }

    public List<HistoryItem> getAllHistory() {
        List<HistoryItem> history = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(TABLE_HISTORY, null, null, null, null, null, COLUMN_VISITED + " DESC");
        if (cursor.moveToFirst()) {
            do {
                history.add(cursorToHistoryItem(cursor));
            } while (cursor.moveToNext());
        }
        cursor.close();
        return history;
    }

    public void clearHistory() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(TABLE_HISTORY, null, null);
    }

    public void close() {
        dbHelper.close();
    }

    private HistoryItem cursorToHistoryItem(Cursor cursor) {
        HistoryItem item = new HistoryItem();
        item.id = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID));
        item.url = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_URL));
        item.title = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TITLE));
        item.visited = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_VISITED));
        return item;
    }

    public static class HistoryItem {
        public long id;
        public String url;
        public String title;
        public long visited;
    }
}
