package com.urujlabs.unplain;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Runs as an app of its own. In Java, because the test package has no Kotlin library beside it when it runs by itself. */
public class Typer extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); String as = String.valueOf(getIntent().getStringExtra("as")); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(40, 200, 40, 0); l.setBackgroundColor(0xffe7f3ea);
        if (as.contains("chat")) { EditText t = new EditText(this); t.setHint("Message"); t.setContentDescription("chat field"); l.addView(t, new LinearLayout.LayoutParams(-1, -2)); t.requestFocus(); } else getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if (as.contains("film")) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (as.contains("side")) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        if (as.contains("call") && Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        if (as.startsWith("player")) play(as);
        android.widget.TextView w = new android.widget.TextView(this); w.setText("page " + as); l.addView(w); setContentView(l);
    }
    static android.media.session.MediaSession tune;
    static android.app.PendingIntent page(android.content.Context c) { return android.app.PendingIntent.getActivity(c, 1, new android.content.Intent(c, Typer.class).setAction("opened").putExtra("as", "opened").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK), android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT); }
    /** A music player: one that names a page of its own, one whose notification does, or one that names none. */
    private void play(String as) {
        if (tune != null) tune.release(); tune = new android.media.session.MediaSession(this, "tune"); tune.setMetadata(new android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE, "A tune").putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "Somebody").build());
        tune.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 1f).build()); if (as.contains("page")) tune.setSessionActivity(page(this)); tune.setActive(!as.contains("over"));
        tune.setCallback(new android.media.session.MediaSession.Callback() { @Override public void onPause() { play(false); } @Override public void onPlay() { play(true); } private void play(boolean on) { tune.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(on ? android.media.session.PlaybackState.STATE_PLAYING : android.media.session.PlaybackState.STATE_PAUSED, 0, on ? 1f : 0f).build()); } });
        android.app.NotificationManager m = getSystemService(android.app.NotificationManager.class); m.createNotificationChannel(new android.app.NotificationChannel("quiet", "quiet", android.app.NotificationManager.IMPORTANCE_LOW)); android.app.Notification.Builder n = new android.app.Notification.Builder(this, "quiet").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("A tune").setContentText("Somebody").setStyle(new android.app.Notification.MediaStyle().setMediaSession(tune.getSessionToken()));
        if (as.contains("note")) n.setContentIntent(page(this)); m.notify(9, n.build());
    }
    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); if (i.getBooleanExtra("end", false)) finish(); }
}
