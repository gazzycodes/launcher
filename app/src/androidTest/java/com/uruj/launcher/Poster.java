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
        if (i.hasExtra("cancel")) { m.cancel(i.getIntExtra("cancel", 0)); if (!i.hasExtra("plain")) return; }
        // the many ways apps post: one, in a group, only the heading of a group, one that says how many it stands for, one that stays, one that only says that something runs
        if (i.hasExtra("plain")) { int from = i.getIntExtra("plain", 1); for (int k = 0; k < i.getIntExtra("times", 1); k++) { Notification.Builder n = new Notification.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle(i.getStringExtra("title") != null ? i.getStringExtra("title") : "Message " + (from + k)).setContentText("Words " + (from + k)).setContentIntent(Typer.page(c));
            if (i.getStringExtra("group") != null) n.setGroup(i.getStringExtra("group")).setGroupSummary(i.getBooleanExtra("heading", false)); if (i.hasExtra("number")) n.setNumber(i.getIntExtra("number", 0)); if (i.getStringExtra("cat") != null) n.setCategory(i.getStringExtra("cat")); if (i.getBooleanExtra("stays", false)) n.setOngoing(true); if (i.hasExtra("part")) n.setProgress(100, i.getIntExtra("part", 0), false);
            Notification x = n.build(); if (i.getBooleanExtra("stuck", false)) x.flags |= Notification.FLAG_NO_CLEAR; m.notify(from + k, x); } return; }
        android.os.Bundle said = android.app.RemoteInput.getResultsFromIntent(i);
        if (said != null || i.getBooleanExtra("reply", false)) { Notification.Builder n = new Notification.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle("Asha").setContentText(said != null ? "said " + said.getCharSequence("words") : "Are you coming?").setContentIntent(Typer.page(c));
            android.app.PendingIntent back = android.app.PendingIntent.getBroadcast(c, 7, new Intent(c, Poster.class), android.app.PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? android.app.PendingIntent.FLAG_MUTABLE : 0)); n.addAction(new Notification.Action.Builder(null, "Answer", back).addRemoteInput(new android.app.RemoteInput.Builder("words").setLabel("Answer").build()).build()).addAction(new Notification.Action.Builder(null, "Later", back).build()); m.notify(1, n.build()); return; }
        if (i.getBooleanExtra("chat", false)) { Notification.MessagingStyle st = new Notification.MessagingStyle("Me").setConversationTitle("Weekend plan"); st.addMessage("Are we still on for Saturday?", 1, "Asha").addMessage("Yes, the train leaves at 9:40, so let's meet at the station by nine", 2, "Ravi").addMessage("Perfect, bringing coffee", 3, "Asha"); m.notify(1, new Notification.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_email).setStyle(st).setContentIntent(Typer.page(c)).build()); return; }
        android.app.PendingIntent page = i.getBooleanExtra("page", false) ? Typer.page(c) : null; for (int k = 0; k < i.getIntExtra("times", 1); k++) m.notify(i.getIntExtra("id", i.getStringExtra("say") != null ? 5 : i.getBooleanExtra("secret", false) ? 6 : 1), new Notification.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle("Secret name").setContentText(i.getStringExtra("say") != null ? i.getStringExtra("say") : i.getBooleanExtra("secret", false) ? "Nobody should see this" : "Secret words").setVisibility(i.getBooleanExtra("secret", false) ? Notification.VISIBILITY_SECRET : Notification.VISIBILITY_PRIVATE).setColor(i.getIntExtra("color", 0xff22cc88)).setAutoCancel(true).setContentIntent(page).build());
    }
}
