package com.fsn.cauly.trackertester.acoustic;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 발열 단계별로 어떤 음향효과를 허용할지 정의하는 정책 클래스.
 *
 * 설계 원칙:
 *  - 발열이 오를수록 CPU 부하(cpuLoadIndex)가 높은 효과부터 차단한다.
 *  - EQ(cpuLoad=1)는 마지막까지 허용 — DSP 연산이 경량이기 때문이다.
 *  - 각 단계별 허용 볼륨 배율로 DAC 출력 전력도 함께 줄인다.
 *
 * 허용 매트릭스:
 *  NONE     → 모두 허용 (BASS, EQ, REVERB, VIRTUAL, LOUD)
 *  LIGHT    → 고부하 제거: REVERB, VIRTUALIZER 제한 (BASS, EQ, LOUD)
 *  MODERATE → EQ + BASS만 허용
 *  SEVERE   → EQ만 허용
 *  CRITICAL → 전부 차단
 *  EMERGENCY→ 전부 차단
 */
public class AcousticPolicy {

    private final Map<ThermalLevel, Set<AcousticEffectType>> allowedEffects;
    private final Map<ThermalLevel, Float> maxVolumeRatios;

    public AcousticPolicy() {
        allowedEffects = buildDefaultEffectPolicy();
        maxVolumeRatios = buildDefaultVolumePolicy();
    }

    private static Map<ThermalLevel, Set<AcousticEffectType>> buildDefaultEffectPolicy() {
        Map<ThermalLevel, Set<AcousticEffectType>> map = new EnumMap<>(ThermalLevel.class);

        map.put(ThermalLevel.NONE, EnumSet.allOf(AcousticEffectType.class));

        // LIGHT: CPU 부하 4~5인 REVERB, VIRTUALIZER 제거
        map.put(ThermalLevel.LIGHT, EnumSet.of(
                AcousticEffectType.BASS_BOOST,
                AcousticEffectType.EQUALIZER,
                AcousticEffectType.LOUDNESS_ENHANCER
        ));

        // MODERATE: CPU 부하 3이상 제거 → BASS(2), EQ(1)만
        map.put(ThermalLevel.MODERATE, EnumSet.of(
                AcousticEffectType.EQUALIZER,
                AcousticEffectType.BASS_BOOST
        ));

        // SEVERE: 가장 가벼운 EQ만
        map.put(ThermalLevel.SEVERE, EnumSet.of(
                AcousticEffectType.EQUALIZER
        ));

        map.put(ThermalLevel.CRITICAL,  Collections.<AcousticEffectType>emptySet());
        map.put(ThermalLevel.EMERGENCY, Collections.<AcousticEffectType>emptySet());

        return Collections.unmodifiableMap(map);
    }

    private static Map<ThermalLevel, Float> buildDefaultVolumePolicy() {
        Map<ThermalLevel, Float> map = new EnumMap<>(ThermalLevel.class);
        map.put(ThermalLevel.NONE,      1.00f);
        map.put(ThermalLevel.LIGHT,     0.85f);
        map.put(ThermalLevel.MODERATE,  0.65f);
        map.put(ThermalLevel.SEVERE,    0.45f);
        map.put(ThermalLevel.CRITICAL,  0.20f);
        map.put(ThermalLevel.EMERGENCY, 0.00f);
        return Collections.unmodifiableMap(map);
    }

    /** 지정 발열 단계에서 해당 효과가 허용되는지 반환. */
    public boolean isEffectAllowed(ThermalLevel level, AcousticEffectType effectType) {
        Set<AcousticEffectType> allowed = allowedEffects.get(level);
        return allowed != null && allowed.contains(effectType);
    }

    /** 지정 발열 단계에서 허용된 효과 집합을 반환. */
    public Set<AcousticEffectType> getAllowedEffects(ThermalLevel level) {
        Set<AcousticEffectType> allowed = allowedEffects.get(level);
        return allowed != null ? Collections.unmodifiableSet(allowed)
                               : Collections.<AcousticEffectType>emptySet();
    }

    /**
     * 지정 발열 단계에서 권장되는 최대 볼륨 배율 (0.0~1.0).
     * 오디오 출력 전력을 줄여 스피커·DAC 발열을 낮춘다.
     */
    public float getMaxVolumeRatio(ThermalLevel level) {
        Float ratio = maxVolumeRatios.get(level);
        return ratio != null ? ratio : 1.0f;
    }

    /**
     * 발열 단계가 높아질 때 비활성화되어야 할 효과 집합을 계산.
     * (이전 단계에서 허용되었으나 새 단계에서 허용되지 않는 것들)
     */
    public Set<AcousticEffectType> getEffectsToDisable(ThermalLevel oldLevel, ThermalLevel newLevel) {
        Set<AcousticEffectType> wasAllowed = new EnumSet<AcousticEffectType>(
                AcousticEffectType.class) {{ addAll(getAllowedEffects(oldLevel)); }};
        wasAllowed.removeAll(getAllowedEffects(newLevel));
        return Collections.unmodifiableSet(wasAllowed);
    }

    /**
     * 발열 단계가 낮아질 때 재활성화할 수 있는 효과 집합을 계산.
     * (새 단계에서 허용되었으나 이전 단계에서 차단되었던 것들)
     */
    public Set<AcousticEffectType> getEffectsToReEnable(ThermalLevel oldLevel, ThermalLevel newLevel) {
        Set<AcousticEffectType> nowAllowed = new EnumSet<AcousticEffectType>(
                AcousticEffectType.class) {{ addAll(getAllowedEffects(newLevel)); }};
        nowAllowed.removeAll(getAllowedEffects(oldLevel));
        return Collections.unmodifiableSet(nowAllowed);
    }
}
