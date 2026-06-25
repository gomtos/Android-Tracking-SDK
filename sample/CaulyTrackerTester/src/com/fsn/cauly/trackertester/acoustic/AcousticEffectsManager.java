package com.fsn.cauly.trackertester.acoustic;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.PresetReverb;
import android.media.audiofx.Virtualizer;
import android.os.Build;
import android.util.Log;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 전체 음향효과 관리자 (싱글톤).
 *
 * ┌─────────────────────────────────────────────────────────────┐
 * │  마스터 스위치 (setMasterEnabled)                            │
 * │   └─ false → 모든 효과 즉시 차단, ThermalMonitor 중지       │
 * │   └─ true  → ThermalMonitor 시작, 정책에 따라 효과 재적용   │
 * │                                                              │
 * │  발열 정책 (AcousticPolicy)                                  │
 * │   └─ ThermalLevel 별 허용 효과 집합 → 자동 활성/비활성      │
 * │   └─ 발열 완화 시 사용자가 켜 놓은 효과 자동 복구           │
 * │                                                              │
 * │  개별 효과 (setEffectEnabled)                               │
 * │   └─ 사용자 의도 저장 → 마스터·발열 조건 충족 시에만 실제 ON│
 * └─────────────────────────────────────────────────────────────┘
 *
 * AudioFX 세션 ID:
 *  - 0번 세션: 시스템 글로벌 출력 믹스에 효과 적용 (기본값)
 *  - 특정 MediaPlayer의 audioSessionId를 initWithAudioSession()으로 전달 가능
 *
 * 발열↔오디오 DSP 발열 연쇄를 끊는 핵심 경로:
 *  ThermalMonitor.onThermalLevelChanged
 *   → applyThermalPolicy (고부하 효과 순서대로 비활성화)
 *   → AudioEffect.setEnabled(false) (DSP 연산 중단 → CPU 클록 하강)
 *   → 기기 온도 안정화
 */
public class AcousticEffectsManager {

    private static final String TAG = "AcousticEffectsMgr";

    private static volatile AcousticEffectsManager instance;

    private final Context context;
    private final AcousticPolicy policy;
    private final ThermalMonitor thermalMonitor;

    // ── 마스터 스위치 ──────────────────────────────────────────
    private volatile boolean masterEnabled = true;

    // ── 사용자 의도 맵 (마스터·발열과 무관하게 "켜고 싶다"는 의사) ──
    private final Map<AcousticEffectType, Boolean> userIntent;

    // ── AudioFX 인스턴스들 ────────────────────────────────────
    private BassBoost        bassBoost;
    private Equalizer        equalizer;
    private PresetReverb     presetReverb;
    private Virtualizer      virtualizer;
    private LoudnessEnhancer loudnessEnhancer; // API 19+

    private int audioSessionId = 0; // 0 = 전역 출력 믹스

    // ── 상태 리스너 ───────────────────────────────────────────
    private final List<AcousticStateListener> listeners = new CopyOnWriteArrayList<>();

    // ── 발열 콜백 ─────────────────────────────────────────────
    private final ThermalMonitor.ThermalCallback thermalCallback =
            new ThermalMonitor.ThermalCallback() {
                @Override
                public void onThermalLevelChanged(ThermalLevel oldLevel, ThermalLevel newLevel) {
                    applyThermalPolicy(oldLevel, newLevel);
                    for (AcousticStateListener l : listeners) {
                        l.onThermalLevelChanged(oldLevel, newLevel);
                    }
                }
            };

    private AcousticEffectsManager(Context context) {
        this.context = context.getApplicationContext();
        this.policy = new AcousticPolicy();
        this.thermalMonitor = new ThermalMonitor(context);

        userIntent = new EnumMap<>(AcousticEffectType.class);
        for (AcousticEffectType t : AcousticEffectType.values()) {
            userIntent.put(t, false);
        }

        thermalMonitor.addCallback(thermalCallback);
    }

    public static AcousticEffectsManager getInstance(Context context) {
        if (instance == null) {
            synchronized (AcousticEffectsManager.class) {
                if (instance == null) {
                    instance = new AcousticEffectsManager(context);
                }
            }
        }
        return instance;
    }

    // ═══════════════════════════════════════════════════════════
    //  마스터 스위치
    // ═══════════════════════════════════════════════════════════

    /**
     * 전체 음향효과 마스터 스위치.
     * false: 모든 AudioFX 즉시 비활성화, 발열 모니터링도 중지.
     * true : 발열 모니터링 재개, 현재 발열 수준에 맞게 효과 복원.
     */
    public void setMasterEnabled(boolean enabled) {
        if (masterEnabled == enabled) return;
        masterEnabled = enabled;
        Log.i(TAG, "마스터 스위치: " + (enabled ? "ON" : "OFF"));

        if (enabled) {
            thermalMonitor.startMonitoring();
            reapplyAllEffects();
        } else {
            forceDisableAll();
            thermalMonitor.stopMonitoring();
        }

        for (AcousticStateListener l : listeners) {
            l.onMasterSwitchChanged(enabled);
        }
    }

    public boolean isMasterEnabled() {
        return masterEnabled;
    }

    // ═══════════════════════════════════════════════════════════
    //  오디오 세션 초기화
    // ═══════════════════════════════════════════════════════════

    /**
     * 특정 MediaPlayer / AudioTrack의 세션 ID로 초기화.
     * 이미 초기화된 경우 기존 효과를 해제하고 재초기화한다.
     */
    public void initWithAudioSession(int sessionId) {
        if (this.audioSessionId != 0) releaseEffects();
        this.audioSessionId = sessionId;
        Log.d(TAG, "AudioSession 설정: " + sessionId);
        if (masterEnabled) reapplyAllEffects();
    }

    /** 전역 출력 믹스(세션 0)로 초기화. 별도 MediaPlayer 없이 사용 가능. */
    public void initGlobal() {
        initWithAudioSession(0);
    }

    /** 발열 모니터링을 시작한다. 마스터 ON 상태에서 호출 권장. */
    public void startThermalMonitoring() {
        thermalMonitor.startMonitoring();
    }

    /** 발열 모니터링을 중지한다. */
    public void stopThermalMonitoring() {
        thermalMonitor.stopMonitoring();
    }

    // ═══════════════════════════════════════════════════════════
    //  개별 효과 제어
    // ═══════════════════════════════════════════════════════════

    /**
     * 특정 효과를 켜거나 끈다.
     * 사용자 의도는 항상 기록되며, 마스터 ON + 발열 허용 시에만 실제 적용된다.
     */
    public void setEffectEnabled(AcousticEffectType type, boolean enable) {
        userIntent.put(type, enable);

        if (!masterEnabled) {
            Log.d(TAG, "마스터 OFF → 의도만 저장: " + type.getDisplayName() + "=" + enable);
            return;
        }

        ThermalLevel level = thermalMonitor.getCurrentLevel();
        boolean allowed = policy.isEffectAllowed(level, type);
        boolean actual  = enable && allowed;
        applyEffect(type, actual);

        if (enable && !allowed) {
            Log.w(TAG, type.getDisplayName() + " 활성화 거부 (발열=" + level.getDisplayName() + ")");
        }

        for (AcousticStateListener l : listeners) {
            l.onEffectStateChanged(type, actual);
        }
    }

    /** 효과가 실제로 활성화되어 있는지 반환. */
    public boolean isEffectActive(AcousticEffectType type) {
        if (!masterEnabled) return false;
        return Boolean.TRUE.equals(userIntent.get(type))
                && policy.isEffectAllowed(thermalMonitor.getCurrentLevel(), type);
    }

    /** 사용자가 해당 효과를 켜고 싶다고 설정했는지 반환 (발열/마스터 무관). */
    public boolean isEffectDesiredByUser(AcousticEffectType type) {
        return Boolean.TRUE.equals(userIntent.get(type));
    }

    // ═══════════════════════════════════════════════════════════
    //  AudioFX 세부 파라미터
    // ═══════════════════════════════════════════════════════════

    /** BassBoost 강도 설정 (0~1000). */
    public void setBassBoostStrength(short strength) {
        if (bassBoost != null && isEffectActive(AcousticEffectType.BASS_BOOST)) {
            try { bassBoost.setStrength(strength); }
            catch (Exception e) { Log.e(TAG, "BassBoost 강도 설정 실패: " + e.getMessage()); }
        }
    }

    /** EQ 밴드 수를 반환. */
    public short getEqualizerBandCount() {
        if (equalizer == null) return 0;
        try { return equalizer.getNumberOfBands(); }
        catch (Exception e) { return 0; }
    }

    /** EQ 밴드 레벨 범위 [min, max] (단위: milliBel). */
    public short[] getEqualizerBandLevelRange() {
        if (equalizer == null) return new short[]{-1500, 1500};
        try { return equalizer.getBandLevelRange(); }
        catch (Exception e) { return new short[]{-1500, 1500}; }
    }

    /** EQ 특정 밴드 레벨 설정. */
    public void setEqualizerBandLevel(short band, short levelMilliBel) {
        if (equalizer != null && isEffectActive(AcousticEffectType.EQUALIZER)) {
            try { equalizer.setBandLevel(band, levelMilliBel); }
            catch (Exception e) { Log.e(TAG, "EQ 밴드 설정 실패: " + e.getMessage()); }
        }
    }

    /** Reverb 프리셋 설정 (PresetReverb.PRESET_* 상수 사용). */
    public void setReverbPreset(short preset) {
        if (presetReverb != null && isEffectActive(AcousticEffectType.PRESET_REVERB)) {
            try { presetReverb.setPreset(preset); }
            catch (Exception e) { Log.e(TAG, "Reverb 프리셋 설정 실패: " + e.getMessage()); }
        }
    }

    /** Virtualizer 강도 설정 (0~1000). */
    public void setVirtualizerStrength(short strength) {
        if (virtualizer != null && isEffectActive(AcousticEffectType.VIRTUALIZER)) {
            try { virtualizer.setStrength(strength); }
            catch (Exception e) { Log.e(TAG, "Virtualizer 강도 설정 실패: " + e.getMessage()); }
        }
    }

    // ═══════════════════════════════════════════════════════════
    //  발열 정보 조회
    // ═══════════════════════════════════════════════════════════

    public ThermalLevel getCurrentThermalLevel() {
        return thermalMonitor.getCurrentLevel();
    }

    public float getCurrentBatteryTemperatureCelsius() {
        return thermalMonitor.getCurrentBatteryTemperatureCelsius();
    }

    public AcousticPolicy getPolicy() {
        return policy;
    }

    // ═══════════════════════════════════════════════════════════
    //  리스너 관리
    // ═══════════════════════════════════════════════════════════

    public void addListener(AcousticStateListener listener) {
        listeners.add(listener);
    }

    public void removeListener(AcousticStateListener listener) {
        listeners.remove(listener);
    }

    // ═══════════════════════════════════════════════════════════
    //  생명주기
    // ═══════════════════════════════════════════════════════════

    /** 리소스를 해제하고 싱글톤 인스턴스를 초기화한다. Activity onDestroy에서 호출. */
    public void release() {
        thermalMonitor.stopMonitoring();
        thermalMonitor.removeCallback(thermalCallback);
        forceDisableAll();
        releaseEffects();
        listeners.clear();
        instance = null;
        Log.d(TAG, "AcousticEffectsManager 해제 완료");
    }

    // ═══════════════════════════════════════════════════════════
    //  내부 구현
    // ═══════════════════════════════════════════════════════════

    private void applyThermalPolicy(ThermalLevel oldLevel, ThermalLevel newLevel) {
        if (!masterEnabled) return;

        for (AcousticEffectType type : AcousticEffectType.values()) {
            boolean desired   = Boolean.TRUE.equals(userIntent.get(type));
            if (!desired) continue;

            boolean wasOk  = policy.isEffectAllowed(oldLevel, type);
            boolean nowOk  = policy.isEffectAllowed(newLevel, type);

            if (wasOk && !nowOk) {
                applyEffect(type, false);
                Log.w(TAG, "발열 자동 비활성: " + type.getDisplayName()
                        + " (발열=" + newLevel.getDisplayName() + ")");
                for (AcousticStateListener l : listeners) {
                    l.onEffectAutoDisabled(type, newLevel);
                }
            } else if (!wasOk && nowOk) {
                applyEffect(type, true);
                Log.i(TAG, "발열 완화 자동 복구: " + type.getDisplayName());
                for (AcousticStateListener l : listeners) {
                    l.onEffectStateChanged(type, true);
                }
            }
        }
    }

    private void reapplyAllEffects() {
        ThermalLevel level = thermalMonitor.getCurrentLevel();
        for (AcousticEffectType type : AcousticEffectType.values()) {
            boolean desired = Boolean.TRUE.equals(userIntent.get(type));
            boolean allowed = policy.isEffectAllowed(level, type);
            applyEffect(type, desired && allowed);
        }
    }

    private void forceDisableAll() {
        for (AcousticEffectType type : AcousticEffectType.values()) {
            applyEffect(type, false);
        }
    }

    @SuppressLint("NewApi")
    private void applyEffect(AcousticEffectType type, boolean enable) {
        try {
            switch (type) {
                case BASS_BOOST:
                    if (enable && bassBoost == null) {
                        bassBoost = new BassBoost(0, audioSessionId);
                        bassBoost.setStrength((short) 500);
                    }
                    if (bassBoost != null) bassBoost.setEnabled(enable);
                    break;

                case EQUALIZER:
                    if (enable && equalizer == null) {
                        equalizer = new Equalizer(0, audioSessionId);
                    }
                    if (equalizer != null) equalizer.setEnabled(enable);
                    break;

                case PRESET_REVERB:
                    if (enable && presetReverb == null) {
                        presetReverb = new PresetReverb(0, audioSessionId);
                        presetReverb.setPreset(PresetReverb.PRESET_SMALLROOM);
                    }
                    if (presetReverb != null) presetReverb.setEnabled(enable);
                    break;

                case VIRTUALIZER:
                    if (enable && virtualizer == null) {
                        virtualizer = new Virtualizer(0, audioSessionId);
                        virtualizer.setStrength((short) 700);
                    }
                    if (virtualizer != null) virtualizer.setEnabled(enable);
                    break;

                case LOUDNESS_ENHANCER:
                    if (Build.VERSION.SDK_INT >= 19) {
                        if (enable && loudnessEnhancer == null) {
                            loudnessEnhancer = new LoudnessEnhancer(audioSessionId);
                            loudnessEnhancer.setTargetGain(500); // +5 dB
                        }
                        if (loudnessEnhancer != null) loudnessEnhancer.setEnabled(enable);
                    }
                    break;
            }
            Log.d(TAG, type.getDisplayName() + " → " + (enable ? "ON" : "OFF"));
        } catch (Exception e) {
            Log.e(TAG, type.getDisplayName() + " 적용 실패: " + e.getMessage());
        }
    }

    private void releaseEffect(android.media.audiofx.AudioEffect effect) {
        if (effect != null) {
            try { effect.release(); } catch (Exception ignored) {}
        }
    }

    private void releaseEffects() {
        releaseEffect(bassBoost);       bassBoost       = null;
        releaseEffect(equalizer);       equalizer       = null;
        releaseEffect(presetReverb);    presetReverb    = null;
        releaseEffect(virtualizer);     virtualizer     = null;
        if (loudnessEnhancer != null) {
            loudnessEnhancer.release(); loudnessEnhancer = null;
        }
    }
}
