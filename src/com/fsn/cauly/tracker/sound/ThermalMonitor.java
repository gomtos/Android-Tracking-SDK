package com.fsn.cauly.tracker.sound;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;

/**
 * Monitors device thermal state and notifies listeners when it changes.
 *
 * On API 29+ the authoritative PowerManager.OnThermalStatusChangedListener is
 * used.  On earlier APIs a BatteryManager broadcast is used as a proxy:
 *   battery temp ≥ 38°C  → LIGHT
 *   battery temp ≥ 42°C  → MODERATE
 *   battery temp ≥ 46°C  → SEVERE
 */
public class ThermalMonitor {

    public enum ThermalLevel {
        NONE, LIGHT, MODERATE, SEVERE, CRITICAL, EMERGENCY, SHUTDOWN
    }

    public interface ThermalListener {
        void onThermalLevelChanged(ThermalLevel level);
    }

    private static final float BATTERY_TEMP_LIGHT_C    = 38f;
    private static final float BATTERY_TEMP_MODERATE_C = 42f;
    private static final float BATTERY_TEMP_SEVERE_C   = 46f;

    private final Context context;
    private final List<ThermalListener> listeners = new CopyOnWriteArrayList<>();
    private volatile ThermalLevel currentLevel = ThermalLevel.NONE;
    private boolean started = false;

    // API 29+ path
    private PowerManager.OnThermalStatusChangedListener thermalStatusListener;

    // Pre-API-29 fallback
    private BroadcastReceiver batteryReceiver;

    public ThermalMonitor(Context context) {
        this.context = context.getApplicationContext();
    }

    public void addListener(ThermalListener listener) {
        listeners.add(listener);
    }

    public void removeListener(ThermalListener listener) {
        listeners.remove(listener);
    }

    public ThermalLevel getCurrentLevel() {
        return currentLevel;
    }

    public void start() {
        if (started) return;
        started = true;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startApi29();
        } else {
            startLegacy();
        }
    }

    public void stop() {
        if (!started) return;
        started = false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            stopApi29();
        } else {
            stopLegacy();
        }
    }

    // -------------------------------------------------------------------------
    // API 29+ implementation
    // -------------------------------------------------------------------------

    private void startApi29() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;

        thermalStatusListener = new PowerManager.OnThermalStatusChangedListener() {
            @Override
            public void onThermalStatusChanged(int status) {
                ThermalLevel level = api29StatusToLevel(status);
                updateLevel(level);
            }
        };

        pm.addThermalStatusListener(thermalStatusListener);
        // Seed current level immediately
        updateLevel(api29StatusToLevel(pm.getCurrentThermalStatus()));
    }

    private void stopApi29() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        if (thermalStatusListener == null) return;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            pm.removeThermalStatusListener(thermalStatusListener);
        }
        thermalStatusListener = null;
    }

    private ThermalLevel api29StatusToLevel(int status) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalLevel.NONE;
        switch (status) {
            case PowerManager.THERMAL_STATUS_LIGHT:    return ThermalLevel.LIGHT;
            case PowerManager.THERMAL_STATUS_MODERATE: return ThermalLevel.MODERATE;
            case PowerManager.THERMAL_STATUS_SEVERE:   return ThermalLevel.SEVERE;
            case PowerManager.THERMAL_STATUS_CRITICAL: return ThermalLevel.CRITICAL;
            case PowerManager.THERMAL_STATUS_EMERGENCY:return ThermalLevel.EMERGENCY;
            case PowerManager.THERMAL_STATUS_SHUTDOWN: return ThermalLevel.SHUTDOWN;
            default:                                   return ThermalLevel.NONE;
        }
    }

    // -------------------------------------------------------------------------
    // Pre-API-29 fallback: battery temperature via sticky broadcast
    // -------------------------------------------------------------------------

    private void startLegacy() {
        batteryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (!Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) return;
                int tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                float tempC = tempTenths / 10f;
                updateLevel(batteryTempToLevel(tempC));
            }
        };
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent sticky = context.registerReceiver(batteryReceiver, filter);
        if (sticky != null) {
            int tempTenths = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            updateLevel(batteryTempToLevel(tempTenths / 10f));
        }
    }

    private void stopLegacy() {
        if (batteryReceiver != null) {
            try {
                context.unregisterReceiver(batteryReceiver);
            } catch (IllegalArgumentException ignored) {}
            batteryReceiver = null;
        }
    }

    private ThermalLevel batteryTempToLevel(float tempC) {
        if (tempC >= BATTERY_TEMP_SEVERE_C)   return ThermalLevel.SEVERE;
        if (tempC >= BATTERY_TEMP_MODERATE_C) return ThermalLevel.MODERATE;
        if (tempC >= BATTERY_TEMP_LIGHT_C)    return ThermalLevel.LIGHT;
        return ThermalLevel.NONE;
    }

    // -------------------------------------------------------------------------

    private void updateLevel(ThermalLevel newLevel) {
        if (newLevel == currentLevel) return;
        currentLevel = newLevel;
        for (ThermalListener l : listeners) {
            l.onThermalLevelChanged(newLevel);
        }
    }
}
