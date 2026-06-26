package com.fsn.cauly.tracker.sound;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.SparseIntArray;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages short sound effect playback with built-in overheating prevention.
 *
 * Overheating prevention strategies employed:
 *   1. SoundPool instead of MediaPlayer — sounds are pre-decoded once and
 *      reused, eliminating per-play decoding CPU spikes.
 *   2. maxStreams cap — bounds simultaneous audio mixing work.
 *   3. Thermal throttling — playback is gated by ThermalMonitor; sounds are
 *      silenced automatically when the device heats up and resume when it cools.
 *   4. Per-sound cooldown — prevents the same sound from firing in a tight loop.
 *   5. Lifecycle hooks — SoundPool is released when the host pauses, removing
 *      all audio threads and buffers from memory.
 *
 * Usage:
 * <pre>
 *   SoundEffectConfig cfg = SoundEffectConfig.builder()
 *       .maxStreams(3)
 *       .thermalThreshold(SoundEffectConfig.ThermalThreshold.MODERATE)
 *       .build();
 *
 *   SoundEffectManager mgr = new SoundEffectManager(context, cfg);
 *   mgr.start();
 *   int soundId = mgr.load(R.raw.click);
 *   mgr.play(soundId);
 *   // …
 *   mgr.stop();  // call from onDestroy / onPause
 * </pre>
 */
public class SoundEffectManager implements ThermalMonitor.ThermalListener {

    private static final String TAG = "SoundEffectManager";

    private final Context context;
    private final SoundEffectConfig config;
    private final ThermalMonitor thermalMonitor;

    private SoundPool soundPool;
    private final AtomicBoolean poolReady = new AtomicBoolean(false);
    private final AtomicBoolean throttled = new AtomicBoolean(false);

    /**
     * Maps raw resource id → SoundPool sound id.
     * Load is done once; subsequent play() calls reuse the decoded buffer.
     */
    private final Map<Integer, Integer> resourceToSoundId = new HashMap<>();

    /** Last play timestamp per sound id, for cooldown enforcement. */
    private final SparseIntArray lastPlayTimeMs = new SparseIntArray();

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public SoundEffectManager(Context context, SoundEffectConfig config) {
        this.context = context.getApplicationContext();
        this.config = config;
        this.thermalMonitor = new ThermalMonitor(this.context);
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    /** Call once, e.g. from onCreate. */
    public void start() {
        if (!config.isEnabled()) return;
        buildSoundPool();
        thermalMonitor.addListener(this);
        thermalMonitor.start();
        updateThrottleState(thermalMonitor.getCurrentLevel());
    }

    /**
     * Call from onPause or onDestroy to release all audio resources.
     * Any pending load callbacks are also cancelled.
     */
    public void stop() {
        thermalMonitor.removeListener(this);
        thermalMonitor.stop();
        releaseSoundPool();
    }

    // -------------------------------------------------------------------------
    // Sound loading
    // -------------------------------------------------------------------------

    /**
     * Loads a raw resource into the SoundPool buffer.
     *
     * @param rawResId R.raw.* resource identifier
     * @return opaque sound handle to pass to play(); -1 if not ready
     */
    public int load(int rawResId) {
        if (!config.isEnabled() || soundPool == null) return -1;
        if (resourceToSoundId.containsKey(rawResId)) {
            return resourceToSoundId.get(rawResId);
        }
        int soundId = soundPool.load(context, rawResId, 1);
        resourceToSoundId.put(rawResId, soundId);
        return soundId;
    }

    // -------------------------------------------------------------------------
    // Playback
    // -------------------------------------------------------------------------

    /**
     * Plays a previously loaded sound if thermal conditions allow.
     *
     * @param soundId value returned by {@link #load(int)}
     * @return true if playback was requested, false if blocked
     */
    public boolean play(int soundId) {
        return play(soundId, 1.0f, 0);
    }

    /**
     * @param soundId  value returned by {@link #load(int)}
     * @param volume   0.0–1.0
     * @param loop     0 = no loop, -1 = infinite
     */
    public boolean play(int soundId, float volume, int loop) {
        if (!config.isEnabled()) return false;
        if (soundPool == null || !poolReady.get()) {
            Log.d(TAG, "play() skipped — SoundPool not ready");
            return false;
        }
        if (throttled.get()) {
            Log.d(TAG, "play() skipped — device is thermally throttled");
            return false;
        }
        if (soundId <= 0) return false;
        if (!checkCooldown(soundId)) return false;

        float clampedVol = Math.max(0f, Math.min(1f, volume));
        soundPool.play(soundId, clampedVol, clampedVol, 1, loop, 1.0f);
        recordPlay(soundId);
        return true;
    }

    /** Stops all currently playing streams. */
    public void stopAll() {
        if (soundPool == null) return;
        for (Map.Entry<Integer, Integer> entry : resourceToSoundId.entrySet()) {
            soundPool.stop(entry.getValue());
        }
    }

    // -------------------------------------------------------------------------
    // ThermalMonitor.ThermalListener
    // -------------------------------------------------------------------------

    @Override
    public void onThermalLevelChanged(ThermalMonitor.ThermalLevel level) {
        updateThrottleState(level);
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private void buildSoundPool() {
        if (soundPool != null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            soundPool = new SoundPool.Builder()
                    .setMaxStreams(config.getMaxStreams())
                    .setAudioAttributes(attrs)
                    .build();
        } else {
            //noinspection deprecation
            soundPool = new SoundPool(config.getMaxStreams(),
                    android.media.AudioManager.STREAM_MUSIC, 0);
        }

        soundPool.setOnLoadCompleteListener(
                new SoundPool.OnLoadCompleteListener() {
                    @Override
                    public void onLoadComplete(SoundPool sp, int sampleId, int status) {
                        if (status == 0) {
                            poolReady.set(true);
                        } else {
                            Log.w(TAG, "SoundPool load failed for id=" + sampleId);
                        }
                    }
                });

        poolReady.set(true);
    }

    private void releaseSoundPool() {
        poolReady.set(false);
        if (soundPool != null) {
            soundPool.release();
            soundPool = null;
        }
        resourceToSoundId.clear();
        lastPlayTimeMs.clear();
    }

    private void updateThrottleState(ThermalMonitor.ThermalLevel level) {
        boolean shouldThrottle = isAboveThreshold(level);
        boolean wasThrottled = throttled.getAndSet(shouldThrottle);

        if (shouldThrottle && !wasThrottled) {
            Log.i(TAG, "Thermal throttling engaged at level=" + level + " — sounds paused");
            stopAll();
        } else if (!shouldThrottle && wasThrottled) {
            Log.i(TAG, "Thermal throttling released at level=" + level + " — sounds resumed");
        }
    }

    private boolean isAboveThreshold(ThermalMonitor.ThermalLevel level) {
        switch (config.getThermalThreshold()) {
            case LIGHT:
                return level != ThermalMonitor.ThermalLevel.NONE;
            case MODERATE:
                return level == ThermalMonitor.ThermalLevel.MODERATE
                        || level == ThermalMonitor.ThermalLevel.SEVERE
                        || level == ThermalMonitor.ThermalLevel.CRITICAL
                        || level == ThermalMonitor.ThermalLevel.EMERGENCY
                        || level == ThermalMonitor.ThermalLevel.SHUTDOWN;
            case SEVERE:
                return level == ThermalMonitor.ThermalLevel.SEVERE
                        || level == ThermalMonitor.ThermalLevel.CRITICAL
                        || level == ThermalMonitor.ThermalLevel.EMERGENCY
                        || level == ThermalMonitor.ThermalLevel.SHUTDOWN;
            default:
                return false;
        }
    }

    private boolean checkCooldown(int soundId) {
        if (config.getRepeatCooldownMs() <= 0) return true;
        long now = System.currentTimeMillis();
        int last = lastPlayTimeMs.get(soundId, 0);
        return (now - last) >= config.getRepeatCooldownMs();
    }

    private void recordPlay(int soundId) {
        lastPlayTimeMs.put(soundId, (int) (System.currentTimeMillis() & 0x7FFFFFFF));
    }
}
