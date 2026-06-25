package com.fsn.cauly.trackertester.acoustic;

/**
 * 기기 발열 단계.
 *
 * API 29+: android.os.PowerManager.getCurrentThermalStatus() 반환값과 1:1 대응.
 * API 21-28: 배터리 온도(BatteryManager.EXTRA_TEMPERATURE) 임계값으로 추정.
 *
 * 발열이 높을수록 더 많은 음향효과가 비활성화되어
 * CPU·DAC 부하를 줄이고 추가 발열을 억제한다.
 */
public enum ThermalLevel {

    /** 정상 (배터리 <37°C). 모든 효과 허용. */
    NONE(0, "정상", 0xFF4CAF50),

    /** 경미한 발열 (37~42°C). 고부하 효과 제한. */
    LIGHT(1, "경미", 0xFF8BC34A),

    /** 중간 발열 (42~46°C). 저부하 효과만 허용. */
    MODERATE(2, "보통", 0xFFFFC107),

    /** 심각한 발열 (46~50°C). 음향효과 전부 비활성. */
    SEVERE(3, "심각", 0xFFFF9800),

    /** 임계 발열 (50~55°C). 오디오 출력 축소. */
    CRITICAL(4, "임계", 0xFFF44336),

    /** 비상·종료 임박 (55°C+). 음향 시스템 강제 차단. */
    EMERGENCY(5, "비상", 0xFF9C27B0);

    private final int androidStatus;
    private final String displayName;
    private final int colorArgb;

    ThermalLevel(int androidStatus, String displayName, int colorArgb) {
        this.androidStatus = androidStatus;
        this.displayName = displayName;
        this.colorArgb = colorArgb;
    }

    public int getAndroidStatus() {
        return androidStatus;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** UI 표시용 색상 (ARGB). 초록→빨강→보라 순으로 위험도 표현. */
    public int getColorArgb() {
        return colorArgb;
    }

    /**
     * PowerManager.getCurrentThermalStatus() 반환값을 ThermalLevel로 변환.
     * 알 수 없는 값은 EMERGENCY로 처리한다.
     */
    public static ThermalLevel fromAndroidStatus(int status) {
        for (ThermalLevel level : values()) {
            if (level.androidStatus == status) return level;
        }
        return EMERGENCY;
    }

    /** 이 발열 단계가 지정 단계보다 높은지 확인. */
    public boolean isHigherThan(ThermalLevel other) {
        return this.androidStatus > other.androidStatus;
    }
}
