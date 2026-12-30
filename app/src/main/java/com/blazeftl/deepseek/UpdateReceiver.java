package com.blazeftl.deepseek;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.util.Log;
import android.widget.Toast;

public class UpdateReceiver extends BroadcastReceiver {
    static final String ACTION_STATUS = "com.blazeftl.deepseek.INSTALL_STATUS";

    @Override
    public void onReceive(Context context, Intent intent) {
        SharedPreferences prefs = context.getSharedPreferences(Updater.PREFS, Context.MODE_PRIVATE);
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            long at = prefs.getLong(Updater.KEY_RELAUNCH, 0);
            prefs.edit().remove(Updater.KEY_RELAUNCH).apply();
            if (System.currentTimeMillis() - at > 10 * 60 * 1000L) return;
            Toast.makeText(context, "DeepSeek Lite updated to v" + BuildConfig.VERSION_NAME, Toast.LENGTH_SHORT).show();
            Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (open != null) start(context, open);
            return;
        }
        if (!ACTION_STATUS.equals(intent.getAction())) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) start(context, confirm);
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            prefs.edit().remove(Updater.KEY_RELAUNCH).apply();
            Updater.installFailed(status == PackageInstaller.STATUS_FAILURE_ABORTED
                    ? "cancelled" : intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        }
    }

    private static void start(Context context, Intent intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Log.w("DeepSeekLiteUpdate", "cannot start activity", e);
        }
    }
}
