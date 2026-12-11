package com.khalifa.qamoosi;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.widget.Toast;

import org.json.JSONObject;

/** Small window shown over the browser: translate the selected / shared / copied text. */
public class AddActivity extends WebActivity {
    private boolean fromClipboard;
    private boolean loaded;
    private boolean delivered;
    private String text;
    private int clipboardAttempts;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setFinishOnTouchOutside(false);
        DisplayMetrics m = getResources().getDisplayMetrics();
        getWindow().setLayout((int) (m.widthPixels * 0.94f), (int) (m.heightPixels * 0.80f));

        Intent i = getIntent();
        if (Intent.ACTION_PROCESS_TEXT.equals(i.getAction())) {
            text = string(i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT));
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            text = string(i.getCharSequenceExtra(Intent.EXTRA_TEXT));
        } else {
            fromClipboard = true; // read later: needs window focus on Android 10+
        }
        if (!fromClipboard) text = cleaned(text);
        if (!fromClipboard && text.length() == 0) { finish(); return; }
        web.loadUrl("file:///android_asset/add.html");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        recreate();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && fromClipboard && text == null) {
            readClipboardWhenFocused();
        }
    }

    @Override
    void pageReady() {
        loaded = true;
        deliver();
    }

    private void deliver() {
        if (loaded && !delivered && text != null) {
            delivered = true;
            js("window.setText(" + JSONObject.quote(text) + ")");
        }
    }

    private void readClipboardWhenFocused() {
        CharSequence value = readClipboard();
        if (value != null) {
            text = cleaned(value);
            if (text.length() == 0) {
                Toast.makeText(this, "انسخ كلمة واحدة فقط، وليس نصاً أو رابطاً", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            deliver();
            return;
        }
        clipboardAttempts++;
        if (clipboardAttempts < 5) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && hasWindowFocus() && fromClipboard && text == null) {
                        readClipboardWhenFocused();
                    }
                }
            }, 180);
        } else {
            Toast.makeText(this, "تعذرت قراءة الحافظة. انسخ الكلمة مجدداً ثم اضغط الزر.", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private String readClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return null;
            CharSequence value = clip.getItemAt(0).coerceToText(this);
            return value == null ? null : value.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private String cleaned(CharSequence raw) {
        if (raw == null) return "";
        String text = raw.toString().trim();
        if (text.length() > 60 || text.split("\\s+").length > 6
                || text.matches("(?s).*https?://.*|.*www\\..*")
                || !text.matches("(?s).*[\\p{L}].*")) return "";
        return text;
    }

    private static String string(CharSequence s) {
        return s == null ? "" : s.toString();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // So the "add copied" icon always starts fresh with the newest clipboard.
        if (fromClipboard && !isChangingConfigurations()) finish();
    }
}
