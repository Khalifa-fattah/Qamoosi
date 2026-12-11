package com.khalifa.qamoosi;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.ValueCallback;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends WebActivity {
    private static final int EXPORT = 1;
    private static final int IMPORT = 2;
    private boolean loaded;
    private boolean initialClipboardChecked;
    private String wantedTab;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        wantedTab = getIntent().getStringExtra("tab");
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        wantedTab = intent.getStringExtra("tab");
        openWantedTab();
    }

    @Override
    void pageReady() {
        loaded = true;
        openWantedTab();
        offerInitialClipboard();
    }

    private void offerInitialClipboard() {
        if (initialClipboardChecked) return;
        initialClipboardChecked = true;
        if (wantedTab != null) return;
        if (!getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getString("p_clipboardAuto", "1").equals("1")) return;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = cm.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence value = clip.getItemAt(0).coerceToText(this);
                if (value != null) {
                    js("window.offerClipboard(" + JSONObject.quote(value.toString()) + ")");
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void openWantedTab() {
        if (loaded && wantedTab != null) {
            js("window.openTab(" + JSONObject.quote(wantedTab) + ")");
            wantedTab = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Words may have been added from the popup while we were in the background.
        if (loaded) js("window.onAppResume()");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.goBack()", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String handled) {
                if (!"true".equals(handled)) finish();
            }
        });
    }

    /** Kept in a file so it survives if Android recreates us while the file picker is open. */
    private File pendingExport() {
        return new File(getCacheDir(), "pending-export.json");
    }

    @Override
    void exportBackup(String name, String data) {
        try {
            OutputStream out = new FileOutputStream(pendingExport());
            try {
                out.write(data.getBytes("UTF-8"));
            } finally {
                out.close();
            }
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, name);
            startActivityForResult(i, EXPORT);
        } catch (Exception e) {
            message("تعذّر التصدير");
        }
    }

    @Override
    void importBackup() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, IMPORT);
        } catch (Exception e) {
            message("تعذّر فتح الملفات");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (request == EXPORT) {
                String text = Gemini.read(new FileInputStream(pendingExport()));
                OutputStream out = getContentResolver().openOutputStream(uri);
                try {
                    out.write(text.getBytes("UTF-8"));
                } finally {
                    out.close();
                }
                message("تم حفظ النسخة الاحتياطية");
            } else if (request == IMPORT) {
                String text = Gemini.read(getContentResolver().openInputStream(uri));
                js("window.onImport(" + JSONObject.quote(text) + ")");
            }
        } catch (Exception e) {
            message("تعذّرت العملية على الملف");
        }
    }

    private void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
