package at.pardus.android.webview.gm.store;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class BookmarkStore {
    private static final String DATABASE_NAME = "bookmarks.db";
    private static final int DATABASE_VERSION = 1;
    private static final String TABLE_BOOKMARKS = "bookmarks";
    private static final String COLUMN_ID = "_id";
    private static final String COLUMN_TITLE = "title";
    private static final String COLUMN_URL = "url";
    private static final String COLUMN_CREATED = "created";
    private static final String COLUMN_VISITS = "visits";
    private final SQLiteOpenHelper dbHelper;

    public BookmarkStore(Context context) {
        dbHelper = new DatabaseHelper(context);
    }

    private static class DatabaseHelper extends SQLiteOpenHelper {
        public DatabaseHelper(Context context) {
            super(context, DATABASE_NAME, null, DATABASE_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            String createTable = "CREATE TABLE " + TABLE_BOOKMARKS + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_TITLE + " TEXT NOT NULL, " +
                    COLUMN_URL + " TEXT NOT NULL, " +
                    COLUMN_CREATED + " INTEGER NOT NULL, " +
                    COLUMN_VISITS + " INTEGER DEFAULT 0" + ")";
            db.execSQL(createTable);
            db.execSQL("CREATE INDEX idx_bookmarks_url ON " + TABLE_BOOKMARKS + "(" + COLUMN_URL + ")");
            db.execSQL("CREATE INDEX idx_bookmarks_title ON " + TABLE_BOOKMARKS + "(" + COLUMN_TITLE + ")");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_BOOKMARKS);
            onCreate(db);
        }
    }

    public long addBookmark(String title, String url) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_TITLE, title);
        values.put(COLUMN_URL, url);
        values.put(COLUMN_CREATED, System.currentTimeMillis());
        values.put(COLUMN_VISITS, 0);
        return db.insert(TABLE_BOOKMARKS, null, values);
    }

    public int updateBookmark(long id, String title, String url) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_TITLE, title);
        values.put(COLUMN_URL, url);
        return db.update(TABLE_BOOKMARKS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public int deleteBookmark(long id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(TABLE_BOOKMARKS, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public Bookmark getBookmark(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(TABLE_BOOKMARKS, null, COLUMN_ID + " = ?", 
                new String[]{String.valueOf(id)}, null, null, null);
        Bookmark bookmark = null;
        if (cursor.moveToFirst()) {
            bookmark = cursorToBookmark(cursor);
        }
        cursor.close();
        return bookmark;
    }

    public List<Bookmark> getAllBookmarks() {
        List<Bookmark> bookmarks = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(TABLE_BOOKMARKS, null, null, null, null, null, COLUMN_CREATED + " DESC");
        if (cursor.moveToFirst()) {
            do {
                bookmarks.add(cursorToBookmark(cursor));
            } while (cursor.moveToNext());
        }
        cursor.close();
        return bookmarks;
    }

    public List<Bookmark> searchBookmarks(String query) {
        List<Bookmark> bookmarks = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String selection = COLUMN_TITLE + " LIKE ? OR " + COLUMN_URL + " LIKE ?";
        String[] selectionArgs = new String[]{"%" + query + "%", "%" + query + "%"};
        Cursor cursor = db.query(TABLE_BOOKMARKS, null, selection, selectionArgs, null, null, COLUMN_CREATED + " DESC");
        if (cursor.moveToFirst()) {
            do {
                bookmarks.add(cursorToBookmark(cursor));
            } while (cursor.moveToNext());
        }
        cursor.close();
        return bookmarks;
    }

    public boolean isBookmarked(String url) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(TABLE_BOOKMARKS, new String[]{COLUMN_ID}, COLUMN_URL + " = ?", 
                new String[]{url}, null, null, null);
        boolean exists = cursor.getCount() > 0;
        cursor.close();
        return exists;
    }

    public long getBookmarkIdByUrl(String url) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(TABLE_BOOKMARKS, new String[]{COLUMN_ID}, COLUMN_URL + " = ?", 
                new String[]{url}, null, null, null);
        long id = -1;
        if (cursor.moveToFirst()) {
            id = cursor.getLong(0);
        }
        cursor.close();
        return id;
    }

    public void incrementVisits(long id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_VISITS, "visits + 1");
        db.update(TABLE_BOOKMARKS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public void close() {
        dbHelper.close();
    }

    private Bookmark cursorToBookmark(Cursor cursor) {
        Bookmark bookmark = new Bookmark();
        bookmark.id = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID));
        bookmark.title = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TITLE));
        bookmark.url = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_URL));
        bookmark.created = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_CREATED));
        bookmark.visits = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_VISITS));
        return bookmark;
    }

    public static class Bookmark {
        public long id;
        public String title;
        public String url;
        public long created;
        public int visits;
    }
}