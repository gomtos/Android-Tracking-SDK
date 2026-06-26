package com.fsn.cauly.tracker.sound;

/**
 * Configuration for the SoundEffectManager.
 *
 * Thermal thresholds map to Android's ThermalStatus constants (API 29+).
 * On older devices the battery temperature is used as a proxy:
 *   LIGHT     → >38°C, MODERATE → >42°C, SEVERE → >46°C
 */
public class SoundEffectConfig {

    /** Maximum simultaneous streams in the SoundPool. Lower = less CPU heat. */
    private int maxStreams;

    /** Master switch. False bypasses all audio work entirely. */
    private boolean enabled;

    /**
     * Device-heat level at which sound playback is paused.
     * Sounds resume automatically once the device cools below the threshold.
     */
    private ThermalThreshold thermalThreshold;

    /** Minimum milliseconds between repeated plays of the same sound id. */
    private long repeatCooldownMs;

    public enum ThermalThreshold {
        /** Pause only at light throttle or above (most permissive). */
        LIGHT,
        /** Pause at moderate throttle or above (default, balanced). */
        MODERATE,
        /** Pause only at severe throttle or above (most lenient). */
        SEVERE
    }

    private SoundEffectConfig() {}

    public int getMaxStreams() { return maxStreams; }
    public boolean isEnabled() { return enabled; }
    public ThermalThreshold getThermalThreshold() { return thermalThreshold; }
    public long getRepeatCooldownMs() { return repeatCooldownMs; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private int maxStreams = 4;
        private boolean enabled = true;
        private ThermalThreshold thermalThreshold = ThermalThreshold.MODERATE;
        private long repeatCooldownMs = 200L;

        public Builder maxStreams(int maxStreams) {
            if (maxStreams < 1 || maxStreams > 16) {
                throw new IllegalArgumentException("maxStreams must be 1-16");
            }
            this.maxStreams = maxStreams;
            return this;
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder thermalThreshold(ThermalThreshold threshold) {
            this.thermalThreshold = threshold;
            return this;
        }

        public Builder repeatCooldownMs(long ms) {
            this.repeatCooldownMs = ms;
            return this;
        }

        public SoundEffectConfig build() {
            SoundEffectConfig config = new SoundEffectConfig();
            config.maxStreams = maxStreams;
            config.enabled = enabled;
            config.thermalThreshold = thermalThreshold;
            config.repeatCooldownMs = repeatCooldownMs;
            return config;
        }
    }
}
