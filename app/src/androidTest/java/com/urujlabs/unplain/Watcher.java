package com.urujlabs.unplain;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Only for trials: writes down why Android says that a notification went. */
public class Watcher extends NotificationListenerService {
    @Override public void onNotificationRemoved(StatusBarNotification s, RankingMap r, int reason) { if (s.getPackageName().equals(getPackageName())) android.util.Log.i("Tour", "WENT " + s.getTag() + "/" + s.getId() + (s.getNotification().getGroup() == null ? "" : " of group " + s.getNotification().getGroup()) + " reason " + reason); }
}
