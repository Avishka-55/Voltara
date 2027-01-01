package dev.avishka.voltara;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Starts the charging notification when the charger is plugged in (even if
 * Voltara is not open) and stops it when unplugged. Respects the in-app
 * menu toggle. Note: if the user force-stops Voltara, Android will not
 * deliver these broadcasts until the app is opened again.
 */
public class PowerReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        if (Intent.ACTION_POWER_CONNECTED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            ChargeService.startIfCharging(context);
        } else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
            ChargeService.stop(context);
        }
    }
}
