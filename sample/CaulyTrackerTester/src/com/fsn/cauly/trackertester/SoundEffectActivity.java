package com.fsn.cauly.trackertester;

import android.os.Bundle;
import android.support.v7.app.AppCompatActivity;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import com.fsn.cauly.tracker.sound.SoundEffectConfig;
import com.fsn.cauly.tracker.sound.SoundEffectManager;
import com.fsn.cauly.tracker.sound.ThermalMonitor;

/**
 * Demonstrates SoundEffectManager with overheating prevention.
 *
 * The manager is created in onCreate and torn down in onDestroy.
 * Sound resources would normally be R.raw.* files placed in res/raw/.
 */
public class SoundEffectActivity extends AppCompatActivity {

    private SoundEffectManager soundManager;
    private int clickSoundId;
    private int purchaseSoundId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sound_effect);

        SoundEffectConfig config = SoundEffectConfig.builder()
                .maxStreams(3)
                .enabled(true)
                .thermalThreshold(SoundEffectConfig.ThermalThreshold.MODERATE)
                .repeatCooldownMs(150)
                .build();

        soundManager = new SoundEffectManager(this, config);
        soundManager.start();

        // Pre-load sounds once; decoded buffers are reused on every play().
        // clickSoundId    = soundManager.load(R.raw.click);
        // purchaseSoundId = soundManager.load(R.raw.purchase_success);

        Button btnClick = (Button) findViewById(R.id.btn_play_click);
        btnClick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean played = soundManager.play(clickSoundId);
                if (!played) {
                    Toast.makeText(SoundEffectActivity.this,
                            "Sound skipped (throttled or on cooldown)", Toast.LENGTH_SHORT).show();
                }
            }
        });

        Button btnPurchase = (Button) findViewById(R.id.btn_play_purchase);
        btnPurchase.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                soundManager.play(purchaseSoundId, 0.9f, 0);
            }
        });

        Button btnStop = (Button) findViewById(R.id.btn_stop_all);
        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                soundManager.stopAll();
            }
        });

        ThermalMonitor thermalMonitor = new ThermalMonitor(this);
        thermalMonitor.addListener(new ThermalMonitor.ThermalListener() {
            @Override
            public void onThermalLevelChanged(ThermalMonitor.ThermalLevel level) {
                Toast.makeText(SoundEffectActivity.this,
                        "Thermal level: " + level, Toast.LENGTH_SHORT).show();
            }
        });
        thermalMonitor.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        soundManager.stop();
    }
}
