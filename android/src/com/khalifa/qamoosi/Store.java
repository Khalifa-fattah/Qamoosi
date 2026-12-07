package com.khalifa.qamoosi;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Words database. Each row keeps the whole entry as JSON text. */
final class Store extends SQLiteOpenHelper {
    private static Store instance;

    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context c) {
        super(c, "words.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE words (word TEXT NOT NULL PRIMARY KEY COLLATE NOCASE, data TEXT NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // First version: nothing to migrate yet.
    }

    synchronized String all() {
        StringBuilder out = new StringBuilder("[");
        Cursor c = getReadableDatabase().rawQuery("SELECT data FROM words", null);
        try {
            while (c.moveToNext()) {
                if (out.length() > 1) out.append(',');
                out.append(c.getString(0));
            }
        } finally {
            c.close();
        }
        return out.append(']').toString();
    }

    synchronized String find(String word) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT data FROM words WHERE word = ?", new String[]{word});
        try {
            return c.moveToFirst() ? c.getString(0) : "";
        } finally {
            c.close();
        }
    }

    synchronized boolean save(String word, String data) {
        ContentValues v = new ContentValues();
        v.put("word", word);
        v.put("data", data);
        return getWritableDatabase()
                .insertWithOnConflict("words", null, v, SQLiteDatabase.CONFLICT_REPLACE) != -1;
    }

    synchronized void remove(String word) {
        getWritableDatabase().delete("words", "word = ?", new String[]{word});
    }
}
