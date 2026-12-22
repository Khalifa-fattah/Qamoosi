package com.khalifa.qamoosi;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.Locale;

/** Shared base: a local WebView page plus the "Android" object the page talks to. */
public abstract class WebActivity extends Activity {
    protected WebView web;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String waitingSpeech;
    private boolean destroyed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowContentAccess(false);
        web.setWebChromeClient(new WebChromeClient()); // enables confirm() dialogs
        web.setWebViewClient(new WebViewClient() {
            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true; // only the bundled pages are ever shown
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (tts != null) tts.shutdown();
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /** Runs JavaScript in the page; safe to call from any thread. */
    protected void js(final String code) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!destroyed) web.evaluateJavascript(code, null);
            }
        });
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    private void speakNow(String text) {
        if (tts == null) {
            waitingSpeech = text;
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int status) {
                    if (destroyed) return;
                    int lang = status == TextToSpeech.SUCCESS
                            ? tts.setLanguage(Locale.US) : TextToSpeech.LANG_NOT_SUPPORTED;
                    if (lang < 0) {
                        Toast.makeText(WebActivity.this,
                                "النطق غير متاح: ثبّت صوتاً إنجليزياً من إعدادات تحويل النص إلى كلام",
                                Toast.LENGTH_LONG).show();
                        if (tts != null) tts.shutdown(); // null if this ran inside the constructor
                        tts = null;
                        return;
                    }
                    ttsReady = true;
                    tts.speak(waitingSpeech, TextToSpeech.QUEUE_FLUSH, null, "w");
                }
            });
        } else if (ttsReady) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "w");
        } else {
            waitingSpeech = text;
        }
    }

    // Hooks implemented by the two screens.
    void pageReady() { }
    void close() { finish(); }
    void exportBackup(String name, String data) { }
    void importBackup() { }

    public final class Bridge {
        @JavascriptInterface
        public String allWords() {
            return Store.get(WebActivity.this).all();
        }

        @JavascriptInterface
        public String findWord(String word) {
            return Store.get(WebActivity.this).find(word);
        }

        @JavascriptInterface
        public boolean saveWord(String word, String data) {
            return Store.get(WebActivity.this).save(word, data);
        }

        @JavascriptInterface
        public void deleteWord(String word) {
            Store.get(WebActivity.this).remove(word);
        }

        @JavascriptInterface
        public boolean hasKey() {
            return prefs().getString("key", "").length() > 0;
        }

        @JavascriptInterface
        public void setKey(String key) {
            prefs().edit().putString("key", key.trim()).apply();
        }

        @JavascriptInterface
        public String getModel() {
            return prefs().getString("model", "");
        }

        @JavascriptInterface
        public void setModel(String model) {
            prefs().edit().putString("model", model.trim()).apply();
        }

        /** Sends a Gemini request in the background, answers through window.onNative(). */
        @JavascriptInterface
        public void request(final String id, final String path, final String body) {
            final String key = prefs().getString("key", "");
            new Thread() {
                @Override
                public void run() {
                    Gemini.Result r = Gemini.call(path, body.length() == 0 ? null : body, key);
                    js("window.onNative(" + JSONObject.quote(id) + "," + r.status + ","
                            + JSONObject.quote(r.body) + ")");
                }
            }.start();
        }

        @JavascriptInterface
        public String getPref(String key) {
            return prefs().getString("p_" + key, "");
        }

        @JavascriptInterface
        public void setPref(String key, String value) {
            prefs().edit().putString("p_" + key, value).apply();
        }

        @JavascriptInterface
        public boolean isFloatingButtonEnabled() {
            return prefs().getBoolean("floatingButton", false);
        }

        @JavascriptInterface
        public void toggleFloatingButton() {
            final boolean enabled = !prefs().getBoolean("floatingButton", false);
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                    && !Settings.canDrawOverlays(WebActivity.this)) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                        i.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                        Toast.makeText(WebActivity.this,
                                "امنح إذن الظهور فوق التطبيقات ثم عُد واضغط تشغيل الزر العائم",
                                Toast.LENGTH_LONG).show();
                    }
                });
                return;
            }
            FloatingButtonService.setEnabled(WebActivity.this, enabled);
            js("if(window.onFloatingButtonChanged)window.onFloatingButtonChanged("
                    + enabled + ")");
        }

        @JavascriptInterface
        public String getMode() {
            return prefs().getString("mode", "fast");
        }

        @JavascriptInterface
        public void setMode(String mode) {
            prefs().edit().putString("mode", mode).apply();
        }

        /** GET for the free translation services only; answers through window.onNative(). */
        @JavascriptInterface
        public void fetch(final String id, final String url) {
            new Thread() {
                @Override
                public void run() {
                    Gemini.Result r;
                    if (url.startsWith("https://translate.googleapis.com/")
                            || url.startsWith("https://api.dictionaryapi.dev/")) {
                        r = Gemini.get(url);
                    } else {
                        r = new Gemini.Result(0, "blocked");
                    }
                    js("window.onNative(" + JSONObject.quote(id) + "," + r.status + ","
                            + JSONObject.quote(r.body) + ")");
                }
            }.start();
        }

        @JavascriptInterface
        public void speak(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!destroyed) speakNow(text);
                }
            });
        }

        @JavascriptInterface
        public void toast(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public void ready() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    pageReady();
                }
            });
        }

        @JavascriptInterface
        public void closeScreen() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    close();
                }
            });
        }

        @JavascriptInterface
        public void openApp(final String tab) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Intent i = new Intent(WebActivity.this, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    i.putExtra("tab", tab);
                    startActivity(i);
                    finish();
                }
            });
        }

        @JavascriptInterface
        public void exportData(final String name, final String data) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    exportBackup(name, data);
                }
            });
        }

        @JavascriptInterface
        public void importData() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    importBackup();
                }
            });
        }
    }
}
