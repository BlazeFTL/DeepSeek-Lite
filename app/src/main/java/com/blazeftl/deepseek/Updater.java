package com.blazeftl.deepseek;

import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

final class Updater {
    interface Theme {
        boolean dark();
    }

    static final String PREFS = "updater";
    static final String KEY_RELAUNCH = "relaunch";

    private static final String TAG = "DeepSeekLiteUpdate";
    private static final String LATEST = "https://api.github.com/repos/BlazeFTL/DeepSeek-Lite/releases/latest";
    private static final int ACCENT = 0xFF4D6BFE;
    private static final long CHECK_GAP = 30 * 60 * 1000L;

    private static long lastCheck = -CHECK_GAP;
    private static Updater active;

    private final Activity activity;
    private final Theme theme;

    private String version;
    private String notes;
    private String url;
    private String digest;

    private Dialog dialog;
    private ProgressBar bar;
    private TextView status;
    private TextView primary;
    private TextView secondary;

    private File ready;
    private boolean resumed;
    private boolean waiting;
    private boolean overlayAsked;
    private volatile boolean cancelled;

    Updater(Activity activity, Theme theme) {
        this.activity = activity;
        this.theme = theme;
        active = this;
    }

    void check() {
        if (SystemClock.elapsedRealtime() - lastCheck < CHECK_GAP) return;
        lastCheck = SystemClock.elapsedRealtime();
        new Thread(() -> {
            try {
                new File(activity.getCacheDir(), "update.apk").delete();
                HttpURLConnection c = open(LATEST);
                JSONObject release;
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    copy(in, out);
                    release = new JSONObject(out.toString("UTF-8"));
                } finally {
                    c.disconnect();
                }
                String tag = release.getString("tag_name").replaceFirst("^[vV]", "");
                if (!newer(tag, BuildConfig.VERSION_NAME)) return;
                JSONArray assets = release.getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    if (!asset.getString("name").endsWith(".apk")) continue;
                    version = tag;
                    url = asset.getString("browser_download_url");
                    digest = asset.isNull("digest") ? null : asset.optString("digest", null);
                    notes = plain(release.isNull("body") ? "" : release.optString("body"));
                    activity.runOnUiThread(this::show);
                    return;
                }
            } catch (Exception e) {
                Log.w(TAG, "check failed", e);
            }
        }).start();
    }

    void resume() {
        resumed = true;
        if (ready != null) {
            install();
        } else if (waiting) {
            waiting = false;
            if (!needInstallPermission()) next();
        }
    }

    void pause() {
        resumed = false;
    }

    void destroy() {
        cancelled = true;
        if (dialog != null) dialog.dismiss();
        dialog = null;
        if (active == this) active = null;
    }

    static void installFailed(String reason) {
        Updater u = active;
        if (u != null) u.activity.runOnUiThread(() -> u.fail(reason));
    }

    private void show() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        boolean dark = theme.dark();
        int bg = dark ? 0xFF212124 : 0xFFFFFFFF;
        int fg = dark ? 0xFFECECEE : 0xFF18181B;
        int sub = dark ? 0xFFA1A1AA : 0xFF63636E;

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(22), dp(22), dp(16));
        card.setBackground(round(bg, 24));

        TextView title = text("Update available", 20, fg);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView versions = text("v" + BuildConfig.VERSION_NAME + "  \u2192  v" + version, 13, ACCENT);
        versions.setPadding(0, dp(4), 0, dp(12));
        card.addView(versions);

        ScrollView scroll = new ScrollView(activity) {
            @Override
            protected void onMeasure(int width, int height) {
                int max = Math.min(dp(220), getResources().getDisplayMetrics().heightPixels / 3);
                super.onMeasure(width, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST));
            }
        };
        scroll.addView(text(notes, 14, sub));
        card.addView(scroll);

        bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, -2);
        barParams.topMargin = dp(12);
        card.addView(bar, barParams);

        status = text("", 13, fg);
        status.setPadding(0, dp(10), 0, 0);
        status.setVisibility(View.GONE);
        card.addView(status);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setGravity(Gravity.END);
        buttons.setPadding(0, dp(16), 0, 0);
        secondary = text("", 14, sub);
        secondary.setPadding(dp(18), dp(10), dp(18), dp(10));
        primary = text("", 14, 0xFFFFFFFF);
        primary.setTypeface(Typeface.DEFAULT_BOLD);
        primary.setPadding(dp(24), dp(10), dp(24), dp(10));
        primary.setBackground(round(ACCENT, 20));
        buttons.addView(secondary);
        buttons.addView(primary);
        card.addView(buttons);

        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(false);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setGravity(Gravity.BOTTOM);
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.y = dp(16);
        window.setAttributes(lp);
        dialog.show();
        window.setLayout(Math.min(activity.getResources().getDisplayMetrics().widthPixels - dp(32), dp(420)), -2);

        buttons("Update", this::next, "Later", this::close);
    }

    private void next() {
        if (needInstallPermission()) {
            message("Allow installs from DeepSeek Lite, then come back.");
            openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(activity) && !overlayAsked) {
            overlayAsked = true;
            message("To reopen automatically after updating, allow Display over other apps.");
            buttons("Allow", () -> openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION), "Skip", this::download);
            return;
        }
        download();
    }

    private boolean needInstallPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls();
    }

    private void openSettings(String action) {
        waiting = true;
        try {
            activity.startActivity(new Intent(action, Uri.parse("package:" + activity.getPackageName())));
        } catch (RuntimeException e) {
            waiting = false;
            fail("cannot open settings");
        }
    }

    private void download() {
        cancelled = false;
        waiting = false;
        message("Downloading\u2026");
        bar.setIndeterminate(false);
        bar.setProgress(0);
        bar.setVisibility(View.VISIBLE);
        buttons(null, null, "Cancel", () -> {
            cancelled = true;
            close();
        });
        new Thread(() -> {
            File apk = new File(activity.getCacheDir(), "update.apk");
            try {
                HttpURLConnection c = open(url);
                MessageDigest sha = MessageDigest.getInstance("SHA-256");
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(apk)) {
                    long total = c.getContentLength();
                    long done = 0;
                    int shown = -1;
                    byte[] buffer = new byte[16384];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        if (cancelled) throw new IOException("cancelled");
                        out.write(buffer, 0, read);
                        sha.update(buffer, 0, read);
                        done += read;
                        int percent = total > 0 ? (int) (done * 100 / total) : 0;
                        if (percent != shown) {
                            shown = percent;
                            activity.runOnUiThread(() -> {
                                bar.setProgress(percent);
                                message("Downloading\u2026 " + percent + "%");
                            });
                        }
                    }
                } finally {
                    c.disconnect();
                }
                if (digest != null && digest.startsWith("sha256:")) {
                    StringBuilder hex = new StringBuilder("sha256:");
                    for (byte b : sha.digest()) hex.append(String.format(Locale.US, "%02x", b & 0xFF));
                    if (!hex.toString().equalsIgnoreCase(digest)) throw new IOException("checksum mismatch");
                }
                PackageInfo info = activity.getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
                if (info == null || !activity.getPackageName().equals(info.packageName)) {
                    throw new IOException("invalid APK");
                }
                activity.runOnUiThread(() -> {
                    if (cancelled) return;
                    ready = apk;
                    if (resumed) install();
                });
            } catch (Exception e) {
                Log.w(TAG, "download failed", e);
                apk.delete();
                activity.runOnUiThread(() -> {
                    if (!cancelled) fail(e.getMessage());
                });
            }
        }).start();
    }

    private void install() {
        File apk = ready;
        ready = null;
        message("Installing\u2026");
        bar.setIndeterminate(true);
        buttons(null, null, null, null);
        new Thread(() -> {
            PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(activity.getPackageName());
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                }
                id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    try (InputStream in = new FileInputStream(apk);
                         OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                        copy(in, out);
                        session.fsync(out);
                    }
                    Intent result = new Intent(activity, UpdateReceiver.class).setAction(UpdateReceiver.ACTION_STATUS);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT
                            | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0);
                    activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE).edit()
                            .putLong(KEY_RELAUNCH, System.currentTimeMillis()).commit();
                    session.commit(PendingIntent.getBroadcast(activity, id, result, flags).getIntentSender());
                }
            } catch (Exception e) {
                Log.w(TAG, "install failed", e);
                if (id != -1) {
                    try {
                        installer.abandonSession(id);
                    } catch (RuntimeException ignored) {
                    }
                }
                activity.runOnUiThread(() -> fail(e.getMessage()));
            }
        }).start();
    }

    private void fail(String reason) {
        if (dialog == null) return;
        bar.setVisibility(View.GONE);
        message("Update failed" + (reason == null ? "" : ": " + reason));
        buttons("Retry", this::next, "Close", this::close);
    }

    private void close() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    private void message(String value) {
        status.setText(value);
        status.setVisibility(View.VISIBLE);
    }

    private void buttons(String yes, Runnable onYes, String no, Runnable onNo) {
        primary.setVisibility(yes == null ? View.GONE : View.VISIBLE);
        primary.setText(yes);
        primary.setOnClickListener(v -> onYes.run());
        secondary.setVisibility(no == null ? View.GONE : View.VISIBLE);
        secondary.setText(no);
        secondary.setOnClickListener(v -> onNo.run());
        if (dialog != null) dialog.setCancelable(yes != null);
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static HttpURLConnection open(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "DeepSeek-Lite");
        if (c.getResponseCode() != 200) {
            int code = c.getResponseCode();
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        return c;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[16384];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
    }

    private static boolean newer(String remote, String local) {
        String[] a = remote.split("\\.");
        String[] b = local.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i].trim()) : 0;
            int y = i < b.length ? Integer.parseInt(b[i].trim()) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static String plain(String markdown) {
        String out = markdown.replace("\r", "")
                .replaceAll("(?m)^#{1,6}\\s*", "")
                .replaceAll("(?m)^\\s*[-*]\\s+", "\u2022 ")
                .replace("**", "")
                .replace("`", "")
                .trim();
        return out.isEmpty() ? "No changelog." : out;
    }
}
