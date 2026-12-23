package com.uruj.launcher;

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
        setContentView(l);
    }
    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); if (i.getBooleanExtra("end", false)) finish(); }
}
