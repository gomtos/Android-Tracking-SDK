package com.fsn.cauly.trackertester.acoustic;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 기기 발열 상태를 모니터링하고 ThermalLevel 변화를 통보한다.
 *
 * 구현 전략:
 *  - API 29+: PowerManager.OnThermalStatusChangedListener (시스템 직접 알림, 저비용)
 *  - API 21~28: 배터리 온도(BatteryManager.EXTRA_TEMPERATURE) 5초 폴링
 *    배터리 온도는 기기 전체 발열의 간접 지표다. CPU 자체 온도보다 느리게 반응하지만
 *    /sys/class/thermal/ 파일 접근은 루트 권한 없이 불가능하므로 배터리를 대리 지표로 사용.
 *
 * 배터리 온도 임계값 근거:
 *  37°C: 화면 장시간 사용 시 도달, 일부 SoC가 클록 하향 시작
 *  42°C: 중부하 게임 30분 이상, 사용자가 불쾌함 느끼기 시작
 *  46°C: Android OEM이 열 경고를 표시하는 일반적 수준
 *  50°C: 배터리 장기 수명에 영향, 고급 SoC 강제 스로틀링
 *  55°C: 긴급 수준, 일부 기기 강제 종료 직전
 */
public class ThermalMonitor {

    private static final String TAG = "ThermalMonitor";

    // 배터리 온도 임계값 (BatteryManager 단위: 0.1°C)
    private static final int TEMP_LIGHT     = 370; // 37.0°C
    private static final int TEMP_MODERATE  = 420; // 42.0°C
    private static final int TEMP_SEVERE    = 460; // 46.0°C
    private static final int TEMP_CRITICAL  = 500; // 50.0°C
    private static final int TEMP_EMERGENCY = 550; // 55.0°C

    private static final long POLL_INTERVAL_MS = 5_000L;

    private final Context context;
    private final Handler mainHandler;
    private volatile ThermalLevel currentLevel = ThermalLevel.NONE;
    private volatile boolean monitoring = false;

    private final List<ThermalCallback> callbacks = new CopyOnWriteArrayList<>();

    // API 29+ 리스너를 Object로 보관해 하위 호환 유지
    private Object api29Listener;

    public interface ThermalCallback {
        void onThermalLevelChanged(ThermalLevel oldLevel, ThermalLevel newLevel);
    }

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!monitoring) return;
            ThermalLevel measured = measureViaBatteryTemperature();
            dispatchIfChanged(measured);
            mainHandler.postDelayed(this, POLL_INTERVAL_MS);
        }
    };

    public ThermalMonitor(Context context) {
        this.context = context.getApplicationContext();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public void addCallback(ThermalCallback cb) {
        callbacks.add(cb);
    }

    public void removeCallback(ThermalCallback cb) {
        callbacks.remove(cb);
    }

    public ThermalLevel getCurrentLevel() {
        return currentLevel;
    }

    /** 현재 배터리 온도를 °C로 반환 (하위 API 전용). */
    public float getCurrentBatteryTemperatureCelsius() {
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent intent = context.registerReceiver(null, filter);
        if (intent == null) return 0f;
        int tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        return tenths / 10.0f;
    }

    public void startMonitoring() {
        if (monitoring) return;
        monitoring = true;
        if (Build.VERSION.SDK_INT >= 29) {
            startApi29();
        } else {
            mainHandler.post(pollTask);
        }
        Log.d(TAG, "발열 모니터링 시작 (API " + Build.VERSION.SDK_INT + ")");
    }

    public void stopMonitoring() {
        if (!monitoring) return;
        monitoring = false;
        if (Build.VERSION.SDK_INT >= 29) {
            stopApi29();
        } else {
            mainHandler.removeCallbacks(pollTask);
        }
        Log.d(TAG, "발열 모니터링 중지");
    }

    @SuppressLint("NewApi")
    private void startApi29() {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;

        PowerManager.OnThermalStatusChangedListener listener =
                new PowerManager.OnThermalStatusChangedListener() {
                    @Override
                    public void onThermalStatusChanged(int status) {
                        ThermalLevel newLevel = ThermalLevel.fromAndroidStatus(status);
                        Log.d(TAG, "열 상태 변경 (API29+): " + status + " → " + newLevel.getDisplayName());
                        dispatchIfChanged(newLevel);
                    }
                };

        api29Listener = listener;
        pm.addThermalStatusListener(listener);
        // 초기 상태 즉시 반영
        currentLevel = ThermalLevel.fromAndroidStatus(pm.getCurrentThermalStatus());
        Log.d(TAG, "초기 발열 상태: " + currentLevel.getDisplayName());
    }

    @SuppressLint("NewApi")
    private void stopApi29() {
        if (api29Listener == null) return;
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            pm.removeThermalStatusListener(
                    (PowerManager.OnThermalStatusChangedListener) api29Listener);
        }
        api29Listener = null;
    }

    private ThermalLevel measureViaBatteryTemperature() {
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent intent = context.registerReceiver(null, filter);
        if (intent == null) return ThermalLevel.NONE;

        int temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        if (temp >= TEMP_EMERGENCY) return ThermalLevel.EMERGENCY;
        if (temp >= TEMP_CRITICAL)  return ThermalLevel.CRITICAL;
        if (temp >= TEMP_SEVERE)    return ThermalLevel.SEVERE;
        if (temp >= TEMP_MODERATE)  return ThermalLevel.MODERATE;
        if (temp >= TEMP_LIGHT)     return ThermalLevel.LIGHT;
        return ThermalLevel.NONE;
    }

    private void dispatchIfChanged(ThermalLevel newLevel) {
        if (newLevel == currentLevel) return;
        ThermalLevel old = currentLevel;
        currentLevel = newLevel;
        Log.i(TAG, "발열 단계: " + old.getDisplayName() + " → " + newLevel.getDisplayName());
        for (ThermalCallback cb : callbacks) {
            cb.onThermalLevelChanged(old, newLevel);
        }
    }
}
