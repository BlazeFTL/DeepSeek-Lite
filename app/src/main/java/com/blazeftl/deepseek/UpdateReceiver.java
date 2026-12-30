package com.blazeftl.deepseek;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.Toast;

public class UpdateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;
        SharedPreferences prefs = context.getSharedPreferences(Updater.PREFS, Context.MODE_PRIVATE);
        long at = prefs.getLong(Updater.KEY_RELAUNCH, 0);
        prefs.edit().remove(Updater.KEY_RELAUNCH).apply();
        if (System.currentTimeMillis() - at > 10 * 60 * 1000L) return;
        Toast.makeText(context, "DeepSeek Lite updated to v" + BuildConfig.VERSION_NAME, Toast.LENGTH_SHORT).show();
        //Android 10+ blocks background starts. There the installer's Open button reopens the app.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return;
        Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (open != null) context.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
