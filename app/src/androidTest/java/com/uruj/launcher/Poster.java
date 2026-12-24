package com.uruj.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Another app that gets a message, without opening anything. */
public class Poster extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        // a shell may not switch single parts of an app on, but the app itself may
        if (i.hasExtra("front")) { c.getPackageManager().setComponentEnabledSetting(new android.content.ComponentName(c, "com.uruj.launcher.Front"), i.getBooleanExtra("front", false) ? android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED : android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP); return; }
        NotificationManager m = c.getSystemService(NotificationManager.class); String ch = i.getBooleanExtra("quiet", false) ? "quiet" : "loud"; m.createNotificationChannel(new NotificationChannel(ch, ch, "quiet".equals(ch) ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_HIGH));
        if (i.getBooleanExtra("clear", false)) { m.cancelAll(); return; }
        android.app.PendingIntent page = i.getBooleanExtra("page", false) ? Typer.page(c) : null; for (int k = 0; k < i.getIntExtra("times", 1); k++) m.notify(i.getIntExtra("id", 1), new Notification.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle("Secret name").setContentText("Secret words").setColor(i.getIntExtra("color", 0xff22cc88)).setAutoCancel(true).setContentIntent(page).build());
    }
}
