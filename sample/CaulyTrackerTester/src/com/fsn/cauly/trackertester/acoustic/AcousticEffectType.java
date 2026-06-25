package com.fsn.cauly.trackertester.acoustic;

/**
 * Android AudioFX가 제공하는 음향 효과 종류.
 * 각 효과는 발열 정책에 의해 선택적으로 허용된다.
 *
 * CPU 부하 순서(높음→낮음):
 *   PRESET_REVERB ≈ VIRTUALIZER > LOUDNESS_ENHANCER > BASS_BOOST > EQUALIZER
 */
public enum AcousticEffectType {

    BASS_BOOST("저음 강화", "android.media.audiofx.BassBoost", 2),
    EQUALIZER("이퀄라이저", "android.media.audiofx.Equalizer", 1),
    PRESET_REVERB("잔향 효과", "android.media.audiofx.PresetReverb", 5),
    VIRTUALIZER("가상 서라운드", "android.media.audiofx.Virtualizer", 4),
    LOUDNESS_ENHANCER("음압 강화", "android.media.audiofx.LoudnessEnhancer", 3);

    /** 사용자에게 표시되는 이름 */
    private final String displayName;

    /** 대응하는 Android AudioFX 클래스 이름 */
    private final String audioFxClassName;

    /**
     * CPU 부하 지수 (1=최소 ~ 5=최대).
     * 발열 정책에서 허용 여부 결정에 사용된다.
     */
    private final int cpuLoadIndex;

    AcousticEffectType(String displayName, String audioFxClassName, int cpuLoadIndex) {
        this.displayName = displayName;
        this.audioFxClassName = audioFxClassName;
        this.cpuLoadIndex = cpuLoadIndex;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getAudioFxClassName() {
        return audioFxClassName;
    }

    public int getCpuLoadIndex() {
        return cpuLoadIndex;
    }
}
