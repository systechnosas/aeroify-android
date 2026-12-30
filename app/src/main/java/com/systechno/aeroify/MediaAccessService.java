package com.systechno.aeroify;

import android.service.notification.NotificationListenerService;

/** Permission bridge for Android media sessions. Does not read or store notification contents. */
public final class MediaAccessService extends NotificationListenerService {
    @Override public void onListenerConnected() { super.onListenerConnected(); }
}
