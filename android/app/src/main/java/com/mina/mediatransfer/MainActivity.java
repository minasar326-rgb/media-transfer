package com.mina.mediatransfer;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    SharedPreferences sp;
    TextView status, sub;
    EditText code;
    Button go, battery;
    ProgressBar bar;
    CheckBox wifi;
    EditText devname;
    final Handler hd = new Handler();
    boolean tried = false;

    static String clean(String s) { return s == null ? "" : s.toUpperCase().replaceAll("[^A-Z2-9]", ""); }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("mt", 0);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.parseColor("#F4F7FB"));
        root.setPadding(dp(20), dp(40), dp(20), dp(20)); root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ScrollView sv = new ScrollView(this); sv.addView(root);

        TextView t = new TextView(this); t.setText("نقل الملفات"); t.setTextSize(26); t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextColor(Color.parseColor("#0F172A"));
        TextView en = new TextView(this); en.setText("Allow media transfer"); en.setTextSize(15); en.setTextColor(Color.parseColor("#64748B")); en.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.addView(t); root.addView(en);

        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable g = new GradientDrawable(); g.setColor(Color.WHITE); g.setCornerRadius(dp(16)); g.setStroke(dp(1), Color.parseColor("#E2E8F0")); card.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(20); root.addView(card, lp);

        status = new TextView(this); status.setTextSize(18); status.setTypeface(Typeface.DEFAULT_BOLD); status.setTextColor(Color.parseColor("#0F172A")); card.addView(status);
        sub = new TextView(this); sub.setTextSize(14); sub.setTextColor(Color.parseColor("#64748B")); card.addView(sub);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(10)); bp.topMargin = dp(12); card.addView(bar, bp);

        TextView lbl = new TextView(this); lbl.setText("كود الاستقبال (بيتملي لوحده لو فتحت من اللينك)"); lbl.setTextSize(13); lbl.setTextColor(Color.parseColor("#64748B"));
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(-2, -2); l2.topMargin = dp(18); card.addView(lbl, l2);
        code = new EditText(this); code.setHint("XXXX-XXXX"); code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS); code.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); code.setTextSize(22); code.setGravity(Gravity.CENTER);
        card.addView(code);
        TextView l5 = new TextView(this); l5.setText("اسم الجهاز (اختياري، بيظهر في الموقع الأساسي)"); l5.setTextSize(13); l5.setTextColor(Color.parseColor("#64748B"));
        LinearLayout.LayoutParams l6 = new LinearLayout.LayoutParams(-2, -2); l6.topMargin = dp(10); card.addView(l5, l6);
        devname = new EditText(this); devname.setHint(Build.MODEL); devname.setText(sp.getString("devname", "")); devname.setSingleLine(true); card.addView(devname);
        wifi = new CheckBox(this); wifi.setText("الرفع على الواي فاي بس (يوفر الباقة)"); wifi.setChecked(sp.getBoolean("wifiOnly", true)); card.addView(wifi);

        go = new Button(this); go.setText("السماح وبدء الرفع"); go.setTextColor(Color.WHITE); go.setTextSize(18);
        GradientDrawable gb = new GradientDrawable(); gb.setColor(Color.parseColor("#2563EB")); gb.setCornerRadius(dp(14)); go.setBackground(gb);
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(-1, dp(58)); l3.topMargin = dp(14); card.addView(go, l3);
        go.setOnClickListener(v -> begin());

        battery = new Button(this); battery.setText("منع النظام من إيقاف الرفع في الخلفية");
        card.addView(battery, new LinearLayout.LayoutParams(-1, -2));
        battery.setOnClickListener(v -> askBattery());

        TextView note = new TextView(this); note.setText("بعد أول مرة وضغطة السماح، مش محتاج تفتح التطبيق تاني: أي صورة أو فيديو جديد بيترفع لوحده.");
        note.setTextSize(13); note.setTextColor(Color.parseColor("#64748B")); LinearLayout.LayoutParams l4 = new LinearLayout.LayoutParams(-1, -2); l4.topMargin = dp(14); root.addView(note, l4);
        setContentView(sv);
        handle(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handle(i); }

    void handle(Intent i) {
        Uri d = i == null ? null : i.getData();
        if (d != null && "mediatransfer".equals(d.getScheme())) {
            String c = clean(d.getLastPathSegment());
            String srv = d.getQueryParameter("s"); if (srv != null && srv.matches("https?://[^\\s]+")) sp.edit().putString("base", srv.replaceAll("/+$", "")).apply();
            if (c.length() == 8) { sp.edit().putString("room", c).apply(); code.setText(c.substring(0, 4) + "-" + c.substring(4)); }
        }
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f && code.getText().length() == 0) {
            String r = sp.getString("room", "");
            if (r.length() == 8) code.setText(r.substring(0, 4) + "-" + r.substring(4));
            else try {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence cs = cm.getPrimaryClip().getItemAt(0).getText();
                    if (cs != null && cs.toString().trim().matches("(?i)[A-Z2-9]{4}-?[A-Z2-9]{4}(\\|https?://\\S+)?")) {
                        String[] pr = cs.toString().trim().split("\\|"); String c = clean(pr[0]); code.setText(c.substring(0, 4) + "-" + c.substring(4));
                        SharedPreferences.Editor ed = sp.edit().putString("room", c);
                        if (pr.length > 1) ed.putString("base", pr[1].replaceAll("/+$", "")); else ed.putString("base", Uploader.CLOUD);
                        ed.apply();
                    }
                }
            } catch (Exception e) { }
        }
        if (f && !tried && sp.getString("room", "").length() == 8) {
            tried = true;
            if (code.getText().length() == 0) { String r = sp.getString("room", ""); code.setText(r.substring(0, 4) + "-" + r.substring(4)); }
            begin();
        }
    }

    boolean hasMedia() {
        if (Build.VERSION.SDK_INT < 23) return true;
        if (Build.VERSION.SDK_INT >= 34 && checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED) return true;
        if (Build.VERSION.SDK_INT >= 33) return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED && checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED;
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    void begin() {
        String c = clean(code.getText().toString());
        if (c.length() != 8) { Toast.makeText(this, "اكتب الكود (8 حروف وأرقام)", Toast.LENGTH_LONG).show(); return; }
        sp.edit().putString("room", c).putBoolean("wifiOnly", wifi.isChecked()).putString("devname", devname.getText().toString().trim()).apply();
        if (hasMedia()) { start(); return; }
        List<String> p = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) { p.add(Manifest.permission.READ_MEDIA_IMAGES); p.add(Manifest.permission.READ_MEDIA_VIDEO); p.add(Manifest.permission.POST_NOTIFICATIONS); if (Build.VERSION.SDK_INT >= 34) p.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED); }
        else p.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(p.toArray(new String[0]), 7);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] ps, int[] rs) {
        if (hasMedia()) start();
        else Toast.makeText(this, "لازم تسمح بالصور والفيديوهات (اختار السماح بالكل)", Toast.LENGTH_LONG).show();
    }

    void start() {
        sp.edit().putBoolean("wifiOnly", wifi.isChecked()).putString("devname", devname.getText().toString().trim()).apply();
        SyncJobService.schedule(this);
        new Thread(() -> new Uploader(this).hello("registered", sp.getInt("done", 0), sp.getInt("total", 0))).start();
        UploadService.start(this);
    }

    void askBattery() {
        try {
            if (Build.VERSION.SDK_INT < 23) { Toast.makeText(this, "مش مطلوب على الإصدار ده", Toast.LENGTH_SHORT).show(); return; }
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm.isIgnoringBatteryOptimizations(getPackageName())) { Toast.makeText(this, "متفعل بالفعل ✓", Toast.LENGTH_SHORT).show(); return; }
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
    }

    final Runnable tick = new Runnable() { public void run() { refresh(); hd.postDelayed(this, 1500); } };
    @Override protected void onResume() { super.onResume(); hd.post(tick); }
    @Override protected void onPause() { super.onPause(); hd.removeCallbacks(tick); }

    void refresh() {
        int done = sp.getInt("done", 0), total = sp.getInt("total", 0);
        String s = sp.getString("status", "");
        String title, d = total > 0 ? done + " من " + total + " اترفع" : "";
        switch (s) {
            case "uploading": title = "بيرفع…"; break;
            case "idle": title = "كله اترفع ✓ وبيراقب الجديد"; break;
            case "wait_wifi": title = "مستني الواي فاي"; break;
            case "offline": title = "مفيش نت، هيكمل لما يرجع"; break;
            case "full": title = "التخزين المجاني اتملى"; d = d + " · فضي مساحة أو كلم مينا"; break;
            case "no_permission": title = "محتاج سماح الصور والفيديوهات"; break;
            case "error": title = "في ملفات فشلت، هيجرب تاني"; break;
            case "no_room": title = "اكتب كود الاستقبال"; break;
            default: title = hasMedia() ? "جاهز" : "محتاج سماح الصور والفيديوهات";
        }
        status.setText(title); sub.setText(d);
        bar.setProgress(total > 0 ? (int) (1000L * done / total) : 0);
    }
}
