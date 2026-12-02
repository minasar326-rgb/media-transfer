package com.mina.mediatransfer;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Size;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public class Uploader {
    static final String CLOUD = "https://veepeydlhkajchgdamvs.supabase.co";
    String base() { return sp.getString("base", CLOUD); }
    boolean isLocal() { return !base().equals(CLOUD); }
    long chunk() { return isLocal() ? 1024L * 1024 * 1024 : CHUNK; }
    static final String KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InZlZXBleWRsaGthamNoZ2RhbXZzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU4MDM0MDAsImV4cCI6MjExMTM3OTQwMH0.df0r7SNRqkZnIdWcFsTd9Sk9WfHtqYVeqOM85D7yQJM";
    static final String BUCKET = "transfers";
    static final long CHUNK = 40L * 1024 * 1024;
    static final long QUOTA = 1024L * 1024 * 1024;
    static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    interface Cb { void progress(int done, int total, String name); boolean cancelled(); }

    static class Item { long id; Uri uri; String name, mime; long size; boolean video; }
    static class Http extends IOException { int code; Http(int c, String m) { super("http " + c + " " + m); code = c; } }

    final Context ctx;
    final SharedPreferences sp;
    Uploader(Context c) { ctx = c.getApplicationContext(); sp = ctx.getSharedPreferences("mt", Context.MODE_PRIVATE); }

    static String room(Context c) { return c.getSharedPreferences("mt", 0).getString("room", ""); }

    String deviceId() {
        String d = sp.getString("dev", null);
        if (d == null) { d = UUID.randomUUID().toString().replace("-", "").substring(0, 16); sp.edit().putString("dev", d).apply(); }
        return d;
    }
    String deviceName() {
        String custom = sp.getString("devname", ""); if (custom.trim().length() > 0) return custom.trim();
        String m = Build.MODEL == null ? "Android" : Build.MODEL;
        String mf = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
        return (m.toLowerCase().startsWith(mf.toLowerCase()) ? m : mf + " " + m).trim();
    }

    // ---- done-set persisted in a file
    File doneFile() { return new File(ctx.getFilesDir(), "done.txt"); }
    Set<Long> loadDone() {
        Set<Long> s = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new FileReader(doneFile()))) {
            String l; while ((l = r.readLine()) != null) { try { s.add(Long.parseLong(l.trim())); } catch (Exception e) {} }
        } catch (IOException e) { }
        return s;
    }
    void markDone(long id) {
        try (FileWriter w = new FileWriter(doneFile(), true)) { w.write(id + "\n"); } catch (IOException e) { }
    }

    boolean wifiOk() {
        if (!sp.getBoolean("wifiOnly", true)) return true;
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        return cm.getActiveNetworkInfo() != null && cm.getActiveNetworkInfo().isConnected() && !cm.isActiveNetworkMetered();
    }
    boolean netOk() {
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        return cm.getActiveNetworkInfo() != null && cm.getActiveNetworkInfo().isConnected();
    }

    List<Item> queryMedia() {
        List<Item> out = new ArrayList<>();
        Uri files = MediaStore.Files.getContentUri("external");
        String[] proj = { MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME, MediaStore.Files.FileColumns.MIME_TYPE, MediaStore.Files.FileColumns.SIZE, MediaStore.Files.FileColumns.MEDIA_TYPE };
        String sel = MediaStore.Files.FileColumns.MEDIA_TYPE + "=? OR " + MediaStore.Files.FileColumns.MEDIA_TYPE + "=?";
        String[] args = { String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE), String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) };
        try (Cursor c = ctx.getContentResolver().query(files, proj, sel, args, MediaStore.Files.FileColumns.DATE_ADDED + " DESC")) {
            if (c == null) return out;
            while (c.moveToNext()) {
                Item it = new Item();
                it.id = c.getLong(0); it.name = c.getString(1); it.mime = c.getString(2); it.size = c.getLong(3);
                it.video = c.getInt(4) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO;
                if (it.size <= 0) continue;
                if (it.name == null) it.name = "media-" + it.id;
                if (it.mime == null) it.mime = it.video ? "video/mp4" : "image/jpeg";
                it.uri = ContentUris.withAppendedId(it.video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it.id);
                out.add(it);
            }
        } catch (SecurityException e) { }
        return out;
    }

    String fileId(Item it) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest((room(ctx) + ":" + deviceId() + ":" + it.id).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    // ---- HTTP
    String rpc(String fn, String json) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(base() + "/rest/v1/rpc/" + fn).openConnection();
        h.setConnectTimeout(20000); h.setReadTimeout(60000); h.setRequestMethod("POST"); h.setDoOutput(true);
        h.setRequestProperty("apikey", KEY); h.setRequestProperty("Authorization", "Bearer " + KEY); h.setRequestProperty("Content-Type", "application/json");
        byte[] b = json.getBytes("UTF-8"); h.setFixedLengthStreamingMode(b.length);
        try (OutputStream o = h.getOutputStream()) { o.write(b); }
        int code = h.getResponseCode();
        String body = read(code >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (code >= 300) throw new Http(code, body);
        return body;
    }
    static String read(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close(); return o.toString("UTF-8");
    }
    static String q(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            if (ch == '"' || ch == '\\') sb.append('\\').append(ch);
            else if (ch < 32) sb.append(' ');
            else sb.append(ch);
        }
        return sb.append('"').toString();
    }

    /** Upload len bytes from stream (already positioned) to a storage path. */
    void post(String path, InputStream in, long len, String mime) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(base() + "/storage/v1/object/" + BUCKET + "/" + path).openConnection();
        h.setConnectTimeout(20000); h.setReadTimeout(180000); h.setRequestMethod("POST"); h.setDoOutput(true);
        h.setRequestProperty("apikey", KEY); h.setRequestProperty("Authorization", "Bearer " + KEY);
        h.setRequestProperty("Content-Type", mime); h.setRequestProperty("x-upsert", "false"); h.setRequestProperty("cache-control", "max-age=31536000");
        h.setFixedLengthStreamingMode(len);
        try (OutputStream o = h.getOutputStream()) {
            byte[] buf = new byte[64 * 1024]; long left = len;
            while (left > 0) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) throw new IOException("short read");
                o.write(buf, 0, n); left -= n;
            }
        }
        int code = h.getResponseCode();
        String body = read(code >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (code >= 200 && code < 300) return;
        if ((code == 400 || code == 409) && (body.contains("Duplicate") || body.contains("already exists"))) return;
        throw new Http(code, body.length() > 150 ? body.substring(0, 150) : body);
    }

    byte[] thumb(Item it) {
        try {
            Bitmap bm = null;
            if (Build.VERSION.SDK_INT >= 29) bm = ctx.getContentResolver().loadThumbnail(it.uri, new Size(320, 320), null);
            else if (it.video) bm = MediaStore.Video.Thumbnails.getThumbnail(ctx.getContentResolver(), it.id, MediaStore.Video.Thumbnails.MINI_KIND, null);
            else {
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 8;
                try (InputStream in = ctx.getContentResolver().openInputStream(it.uri)) { bm = BitmapFactory.decodeStream(in, null, o); }
            }
            if (bm == null) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 70, bo);
            return bo.toByteArray();
        } catch (Throwable e) { return null; }
    }

    void uploadItem(Item it) throws IOException {
        String r = room(ctx), fid = fileId(it);
        long CH = chunk();
        int parts = (int) Math.max(1, (it.size + CH - 1) / CH);
        boolean hasThumb = false;
        byte[] tb = thumb(it);
        if (tb != null) {
            try { post(r + "/" + fid + ".t", new ByteArrayInputStream(tb), tb.length, "image/jpeg"); hasThumb = true; }
            catch (Http e) { if (e.code == 403 || e.code == 413) throw e; } catch (IOException e) { throw e; }
        }
        for (int i = 0; i < parts; i++) {
            long off = i * CH, len = Math.min(CH, it.size - off);
            IOException last = null;
            for (int a = 0; a < 3; a++) {
                try (InputStream in = ctx.getContentResolver().openInputStream(it.uri)) {
                    if (in == null) throw new FileNotFoundException();
                    long skipped = 0;
                    while (skipped < off) { long s = in.skip(off - skipped); if (s <= 0) throw new IOException("skip"); skipped += s; }
                    post(r + "/" + fid + "." + i, in, len, parts == 1 ? it.mime : "application/octet-stream");
                    last = null; break;
                } catch (Http e) { if (e.code == 403 || e.code == 413) throw e; last = e; }
                catch (IOException e) { last = e; }
                try { Thread.sleep(2000L * (a + 1)); } catch (InterruptedException e) { throw new IOException("interrupted"); }
            }
            if (last != null) throw last;
        }
        rpc("tf_add", "{\"p_room\":" + q(r) + ",\"p_id\":" + q(fid) + ",\"p_name\":" + q(it.name) + ",\"p_size\":" + it.size + ",\"p_mime\":" + q(it.mime) + ",\"p_parts\":" + parts + ",\"p_thumb\":" + hasThumb + ",\"p_device\":" + q(deviceId()) + "}");
    }

    void hello(String state, int done, int total) {
        try {
            rpc("tf_device_hello", "{\"p_room\":" + q(room(ctx)) + ",\"p_device\":" + q(deviceId()) + ",\"p_name\":" + q(deviceName()) + ",\"p_state\":" + q(state) + ",\"p_done\":" + done + ",\"p_total\":" + total + "}");
        } catch (Exception e) { }
    }

    void status(String s) { sp.edit().putString("status", s).putLong("statusAt", System.currentTimeMillis()).apply(); }

    /** Uploads everything not yet done, newest first. Returns true if fully caught up. */
    boolean runAll(Cb cb) {
        if (!RUNNING.compareAndSet(false, true)) return false;
        try {
            String r = room(ctx);
            if (r.length() != 8) { status("no_room"); return false; }
            if (!(r + "@" + base()).equals(sp.getString("doneRoom", ""))) { doneFile().delete(); sp.edit().putString("doneRoom", r + "@" + base()).apply(); }
            List<Item> all = queryMedia();
            Set<Long> done = loadDone();
            List<Item> todo = new ArrayList<>();
            for (Item it : all) if (!done.contains(it.id)) todo.add(it);
            int total = all.size(), n = total - todo.size();
            sp.edit().putInt("total", total).putInt("done", n).apply();
            hello(todo.isEmpty() ? "idle" : "uploading", n, total);
            if (todo.isEmpty()) { status("idle"); return true; }
            int fails = 0;
            for (Item it : todo) {
                if (cb != null && cb.cancelled()) { status("paused"); return false; }
                if (!wifiOk()) { status(netOk() ? "wait_wifi" : "offline"); hello("waiting", n, total); return false; }
                try {
                    long used = Long.parseLong(rpc("tf_usage", "{}").trim());
                    if (!isLocal() && used + it.size > QUOTA) { status("full"); hello("full", n, total); return false; }
                } catch (Exception e) { status("offline"); return false; }
                if (cb != null) cb.progress(n, total, it.name);
                status("uploading");
                try {
                    uploadItem(it); markDone(it.id); n++; fails = 0;
                    sp.edit().putInt("done", n).apply();
                    if (n % 5 == 0) hello("uploading", n, total);
                } catch (Http e) {
                    if (e.code == 403 || e.code == 413) { status("full"); hello("full", n, total); return false; }
                    if (++fails >= 3) { status("error"); return false; }
                } catch (IOException e) {
                    if (!netOk()) { status("offline"); return false; }
                    if (++fails >= 3) { status("error"); return false; }
                } catch (SecurityException e) { status("no_permission"); return false; }
            }
            hello("idle", n, total); status("idle");
            return n >= total;
        } finally { RUNNING.set(false); }
    }
}
