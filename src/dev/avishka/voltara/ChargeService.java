package dev.avishka.voltara;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.Locale;

/**
 * Foreground service that shows a live charging notification (current in mA)
 * ONLY while the charger is connected. It stops itself and removes the
 * notification as soon as the charger is unplugged or the user turns the
 * toggle off in the app menu.
 */
public class ChargeService extends Service {
    static final String PREFS = "voltara";
    static final String KEY_NOTIF = "charging_notification";
    private static final String CHANNEL_ID = "voltara_charging";
    private static final int NOTIF_ID = 1001;

    static volatile boolean running = false;

    private Handler handler = new Handler(Looper.getMainLooper());
    private BatteryManager bm;
    private boolean foregroundStarted = false;
    private final CurrentReader currentReader = new CurrentReader();

    static boolean isEnabled(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_NOTIF, true);
    }

    static void setEnabled(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_NOTIF, on).apply();
    }

    /** Start the service if the toggle is on and a charger is connected. */
    static void startIfCharging(Context c) {
        if (!isEnabled(c)) return;
        Intent i = c.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return;
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (plugged == 0) return;
        Intent svc = new Intent(c, ChargeService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(svc);
            else c.startService(svc);
        } catch (Exception ignored) {
            // Background-start restrictions on some Android versions/OEMs:
            // the in-app check will start it next time Voltara is opened.
        }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, ChargeService.class));
    }

    @Override public void onCreate() {
        super.onCreate();
        running = true;
        bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!isEnabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        // Must call startForeground promptly after startForegroundService().
        startForeground(NOTIF_ID, buildNotification(0, -1, 0, 0, 0, false));
        foregroundStarted = true;
        handler.removeCallbacksAndMessages(null);
        tick();
        return START_STICKY;
    }

    private void tick() {
        if (!update()) return; // unplugged / disabled: service stopped itself
        handler.postDelayed(new Runnable() {
            public void run() { tick(); }
        }, 2000);
    }

    /** Returns false when the service has stopped itself. */
    private boolean update() {
        if (!isEnabled(this)) {
            shutdown();
            return false;
        }
        Intent i = registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return true;
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (plugged == 0) {
            // Charger removed: notification goes away with the service.
            shutdown();
            return false;
        }
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int pct = scale > 0 ? level * 100 / scale : -1;
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int voltageMv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        int tempTenths = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        boolean full = status == BatteryManager.BATTERY_STATUS_FULL;

        float mA = readMilliAmps(status, plugged);
        float watts = Math.abs(mA) / 1000f * (voltageMv / 1000f);

        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildNotification(
                    mA, pct, watts, voltageMv, tempTenths, full));
        }
        return true;
    }

    // Shared reader: same value as the main screen, with charge-counter
    // fallback and glitch smoothing for broader device support.
    private float readMilliAmps(int status, int plugged) {
        return currentReader.readMilliAmps(bm, status, plugged);
    }

    private Notification buildNotification(float mA, int pct, float watts,
                                           int voltageMv, int tempTenths,
                                           boolean full) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);

        String title;
        if (full) {
            title = String.format(Locale.US, "⚡ Full · %d%%", pct);
        } else if (pct >= 0) {
            title = String.format(Locale.US, "⚡ %s%.0f mA · %d%%",
                    mA > 0 ? "+" : "", mA, pct);
        } else {
            title = "⚡ Charging…";
        }
        String text = String.format(Locale.US,
                "%s · %.2f W · %.2f V · %.1f °C",
                full ? "Charger connected" : "Charging",
                watts, voltageMv / 1000f, tempTenths / 10f);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
        }
        return b.setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText("Voltara")
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                "Charging", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Live charging current (mA), shown only while charging");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private void shutdown() {
        handler.removeCallbacksAndMessages(null);
        if (foregroundStarted) {
            stopForeground(true);
            foregroundStarted = false;
        }
        stopSelf();
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        running = false;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
