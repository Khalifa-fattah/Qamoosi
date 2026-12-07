package com.khalifa.qamoosi;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Minimal HTTPS client for the Gemini API. */
final class Gemini {
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/";

    static final class Result {
        final int status;
        final String body;

        Result(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }

    /** body == null means GET. status 0 means the request never got an answer. */
    static Result call(String path, String body, String key) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(BASE + path).openConnection();
            con.setConnectTimeout(20000);
            con.setReadTimeout(60000);
            con.setRequestProperty("x-goog-api-key", key);
            if (body != null) {
                con.setRequestMethod("POST");
                con.setDoOutput(true);
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                OutputStream os = con.getOutputStream();
                try {
                    os.write(body.getBytes("UTF-8"));
                } finally {
                    os.close();
                }
            }
            int status = con.getResponseCode();
            InputStream in = status < 400 ? con.getInputStream() : con.getErrorStream();
            return new Result(status, in == null ? "" : read(in));
        } catch (Exception e) {
            return new Result(0, String.valueOf(e.getMessage()));
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Plain GET (used for the free translation services). */
    static Result get(String url) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(12000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11) Qamoosi");
            int status = con.getResponseCode();
            InputStream in = status < 400 ? con.getInputStream() : con.getErrorStream();
            return new Result(status, in == null ? "" : read(in));
        } catch (Exception e) {
            return new Result(0, String.valueOf(e.getMessage()));
        } finally {
            if (con != null) con.disconnect();
        }
    }

    static String read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                if (out.size() > 20 * 1024 * 1024) throw new IOException("file too large");
            }
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }
}
