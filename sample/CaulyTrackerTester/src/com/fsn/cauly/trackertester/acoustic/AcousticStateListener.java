package com.fsn.cauly.trackertester.acoustic;

/**
 * 음향효과 시스템의 상태 변경을 통보받는 콜백 인터페이스.
 */
public interface AcousticStateListener {

    /** 마스터 스위치가 변경되었을 때. */
    void onMasterSwitchChanged(boolean enabled);

    /** 기기 발열 단계가 변경되었을 때. */
    void onThermalLevelChanged(ThermalLevel oldLevel, ThermalLevel newLevel);

    /**
     * 발열로 인해 특정 효과가 자동으로 비활성화되었을 때.
     * 사용자가 켜놓은 효과가 발열 정책에 의해 꺼지면 호출된다.
     */
    void onEffectAutoDisabled(AcousticEffectType effectType, ThermalLevel thermalLevel);

    /** 개별 효과의 실제 활성 상태가 변경되었을 때. */
    void onEffectStateChanged(AcousticEffectType effectType, boolean enabled);
}
