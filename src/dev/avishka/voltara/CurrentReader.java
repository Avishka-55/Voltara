package dev.avishka.voltara;

import android.os.BatteryManager;
import java.util.Arrays;

/**
 * Shared charging-current reader used by the main screen and the
 * charging notification, so both always agree.
 *
 * Device quirks handled (behaviour rebuilt from scratch):
 *  - Some OEMs report micro-amps, Huawei reports milli-amps directly:
 *    magnitudes above 12000 are scaled down by 1000 repeatedly.
 *  - Unsupported properties return 0 or Long.MIN_VALUE on some devices.
 *  - When CURRENT_NOW / CURRENT_AVERAGE are unavailable, the current is
 *    estimated from the charge-counter change over time.
 *  - Single-sample sensor glitches are rejected with a median filter.
 */
class CurrentReader {
    private int lastChargeCounter = 0;
    private long lastCcTime = 0;
    private final float[] window = new float[3];
    private int windowCount = 0;
    private float lastGood = 0;
    private boolean haveGood = false;

    /** Returns signed mA: positive while charging, negative on battery. */
    float readMilliAmps(BatteryManager bm, int status, int plugged) {
        long rawNow = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        long rawAvg = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
        long raw = usable(rawNow) ? rawNow : (usable(rawAvg) ? rawAvg : 0);

        float mA = raw;
        while (mA > 12000 || mA < -12000) mA /= 1000f;

        // Fallback: estimate from charge-counter delta when the direct
        // current properties are missing/zero on this device.
        int ccNow = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        long nowMs = System.currentTimeMillis();
        if (mA == 0 && lastChargeCounter > 0 && ccNow > 0 && nowMs > lastCcTime) {
            double dUAh = ccNow - lastChargeCounter;
            double hours = (nowMs - lastCcTime) / 3600000.0;
            if (hours > 0) mA = (float) (dUAh / 1000.0 / hours);
        }
        if (ccNow > 0 && (lastCcTime == 0 || nowMs - lastCcTime >= 30000)) {
            lastChargeCounter = ccNow;
            lastCcTime = nowMs;
        }

        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        // Sign conventions differ by OEM; trust the battery status.
        if (charging && mA < 0) mA = -mA;
        if (!charging && mA > 0 && plugged == 0) mA = -mA;

        return smooth(mA);
    }

    private boolean usable(long v) {
        return v != 0 && v != Long.MIN_VALUE && v != Integer.MIN_VALUE;
    }

    /** Median-of-3 plus a hard jump guard against one-off glitches. */
    private float smooth(float mA) {
        if (windowCount < 3) {
            window[windowCount++] = mA;
        } else {
            window[0] = window[1];
            window[1] = window[2];
            window[2] = mA;
        }
        float result = mA;
        if (windowCount == 3) {
            float[] sorted = window.clone();
            Arrays.sort(sorted);
            result = sorted[1];
        }
        // A jump of more than 4000 mA in one step is a sensor glitch,
        // not a real charger change; hold the last good value once.
        if (haveGood && Math.abs(result - lastGood) > 4000) {
            return lastGood;
        }
        lastGood = result;
        haveGood = true;
        return result;
    }

    void reset() {
        windowCount = 0;
        haveGood = false;
        lastGood = 0;
    }
}
