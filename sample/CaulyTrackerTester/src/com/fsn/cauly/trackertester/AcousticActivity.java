package com.fsn.cauly.trackertester;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.support.v7.app.AppCompatActivity;
import android.util.Log;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.fsn.cauly.trackertester.acoustic.AcousticEffectType;
import com.fsn.cauly.trackertester.acoustic.AcousticEffectsManager;
import com.fsn.cauly.trackertester.acoustic.AcousticStateListener;
import com.fsn.cauly.trackertester.acoustic.ThermalLevel;

/**
 * 음향효과 제어 & 발열 모니터링 데모 화면.
 *
 * UI 구성:
 *  ┌──────────────────────────────────────────┐
 *  │  [발열 상태 표시]  온도 / 단계 / 정책    │
 *  │                                          │
 *  │  [마스터 스위치]  전체 음향효과 ON/OFF   │
 *  │                                          │
 *  │  개별 효과 체크박스:                     │
 *  │   □ 저음 강화      □ 이퀄라이저          │
 *  │   □ 잔향 효과      □ 가상 서라운드       │
 *  │   □ 음압 강화                            │
 *  │                                          │
 *  │  [발열 시뮬레이션] (테스트용)            │
 *  └──────────────────────────────────────────┘
 */
public class AcousticActivity extends AppCompatActivity {

    private static final String TAG = "AcousticActivity";

    private AcousticEffectsManager manager;

    // ── UI 뷰 참조 ────────────────────────────────────────────
    private Switch switchMaster;
    private TextView tvThermalStatus;
    private TextView tvThermalTemp;
    private TextView tvThermalPolicy;
    private TextView tvMasterStatus;

    private CheckBox cbBassBoost;
    private CheckBox cbEqualizer;
    private CheckBox cbReverb;
    private CheckBox cbVirtualizer;
    private CheckBox cbLoudness;

    private View btnSimulateHeat;
    private View btnSimulateCool;

    // 발열 시뮬레이션용 내부 레벨 (실제 기기 온도와 무관)
    private ThermalLevel simulatedLevel = ThermalLevel.NONE;

    // 발열 상태 갱신 핸들러 (2초마다)
    private final Handler refreshHandler = new Handler();
    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            refreshThermalUI();
            refreshHandler.postDelayed(this, 2_000L);
        }
    };

    private final AcousticStateListener acousticStateListener = new AcousticStateListener() {
        @Override
        public void onMasterSwitchChanged(final boolean enabled) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    updateMasterStatusText(enabled);
                    updateEffectCheckboxesEnabled();
                }
            });
        }

        @Override
        public void onThermalLevelChanged(final ThermalLevel oldLevel, final ThermalLevel newLevel) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    refreshThermalUI();
                    updateEffectCheckboxesEnabled();
                    String msg = "발열 변화: " + oldLevel.getDisplayName()
                            + " → " + newLevel.getDisplayName();
                    Toast.makeText(AcousticActivity.this, msg, Toast.LENGTH_SHORT).show();
                }
            });
        }

        @Override
        public void onEffectAutoDisabled(final AcousticEffectType type, final ThermalLevel level) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    String msg = type.getDisplayName() + " 자동 비활성 (발열: "
                            + level.getDisplayName() + ")";
                    Toast.makeText(AcousticActivity.this, msg, Toast.LENGTH_LONG).show();
                    updateEffectCheckboxState(type);
                }
            });
        }

        @Override
        public void onEffectStateChanged(final AcousticEffectType type, final boolean enabled) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    updateEffectCheckboxState(type);
                    Log.d(TAG, type.getDisplayName() + " 상태 변경: " + enabled);
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_acoustic);

        manager = AcousticEffectsManager.getInstance(this);
        manager.initGlobal();
        manager.addListener(acousticStateListener);

        bindViews();
        setupMasterSwitch();
        setupEffectCheckboxes();
        setupSimulationButtons();

        manager.startThermalMonitoring();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshThermalUI();
        refreshHandler.postDelayed(refreshRunnable, 2_000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        refreshHandler.removeCallbacks(refreshRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        manager.removeListener(acousticStateListener);
        manager.stopThermalMonitoring();
    }

    // ═══════════════════════════════════════════════════════════
    //  뷰 초기화
    // ═══════════════════════════════════════════════════════════

    private void bindViews() {
        switchMaster    = (Switch)   findViewById(R.id.switch_master_acoustic);
        tvThermalStatus = (TextView) findViewById(R.id.tv_thermal_status);
        tvThermalTemp   = (TextView) findViewById(R.id.tv_thermal_temp);
        tvThermalPolicy = (TextView) findViewById(R.id.tv_thermal_policy);
        tvMasterStatus  = (TextView) findViewById(R.id.tv_master_status);

        cbBassBoost  = (CheckBox) findViewById(R.id.cb_bass_boost);
        cbEqualizer  = (CheckBox) findViewById(R.id.cb_equalizer);
        cbReverb     = (CheckBox) findViewById(R.id.cb_reverb);
        cbVirtualizer= (CheckBox) findViewById(R.id.cb_virtualizer);
        cbLoudness   = (CheckBox) findViewById(R.id.cb_loudness);

        btnSimulateHeat = findViewById(R.id.btn_simulate_heat);
        btnSimulateCool = findViewById(R.id.btn_simulate_cool);
    }

    private void setupMasterSwitch() {
        switchMaster.setChecked(manager.isMasterEnabled());
        updateMasterStatusText(manager.isMasterEnabled());

        switchMaster.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                manager.setMasterEnabled(isChecked);
            }
        });
    }

    private void setupEffectCheckboxes() {
        setupCheckbox(cbBassBoost,   AcousticEffectType.BASS_BOOST);
        setupCheckbox(cbEqualizer,   AcousticEffectType.EQUALIZER);
        setupCheckbox(cbReverb,      AcousticEffectType.PRESET_REVERB);
        setupCheckbox(cbVirtualizer, AcousticEffectType.VIRTUALIZER);
        setupCheckbox(cbLoudness,    AcousticEffectType.LOUDNESS_ENHANCER);

        updateEffectCheckboxesEnabled();
    }

    private void setupCheckbox(final CheckBox cb, final AcousticEffectType type) {
        cb.setChecked(manager.isEffectDesiredByUser(type));
        cb.setText(type.getDisplayName());

        cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton btn, boolean isChecked) {
                manager.setEffectEnabled(type, isChecked);
                // 발열 정책으로 차단된 경우 체크박스 색상으로 피드백
                boolean active = manager.isEffectActive(type);
                cb.setTextColor(isChecked && !active
                        ? Color.RED : Color.BLACK);
            }
        });
    }

    private void setupSimulationButtons() {
        btnSimulateHeat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stepSimulatedLevelUp();
            }
        });

        btnSimulateCool.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stepSimulatedLevelDown();
            }
        });
    }

    // ═══════════════════════════════════════════════════════════
    //  UI 갱신
    // ═══════════════════════════════════════════════════════════

    private void refreshThermalUI() {
        ThermalLevel level = manager.getCurrentThermalLevel();
        float tempC = manager.getCurrentBatteryTemperatureCelsius();

        tvThermalStatus.setText("발열 단계: " + level.getDisplayName());
        tvThermalStatus.setTextColor(level.getColorArgb());

        if (tempC > 0f) {
            tvThermalTemp.setText(String.format("배터리 온도: %.1f°C", tempC));
        } else {
            tvThermalTemp.setText("배터리 온도: 측정 불가 (에뮬레이터)");
        }

        String allowedStr = buildAllowedEffectsString(level);
        float volumeRatio = manager.getPolicy().getMaxVolumeRatio(level);
        tvThermalPolicy.setText(
                "허용 효과: " + allowedStr + "\n"
                + String.format("최대 볼륨: %.0f%%", volumeRatio * 100));

        updateEffectCheckboxesEnabled();
    }

    private String buildAllowedEffectsString(ThermalLevel level) {
        StringBuilder sb = new StringBuilder();
        for (AcousticEffectType type : AcousticEffectType.values()) {
            if (manager.getPolicy().isEffectAllowed(level, type)) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(type.getDisplayName());
            }
        }
        return sb.length() > 0 ? sb.toString() : "없음";
    }

    private void updateMasterStatusText(boolean enabled) {
        tvMasterStatus.setText(enabled ? "음향효과: 활성화됨" : "음향효과: 전체 비활성화");
        tvMasterStatus.setTextColor(enabled ? Color.parseColor("#4CAF50") : Color.GRAY);
    }

    private void updateEffectCheckboxesEnabled() {
        boolean masterOn = manager.isMasterEnabled();
        ThermalLevel level = manager.getCurrentThermalLevel();

        updateCheckboxAvailability(cbBassBoost,   AcousticEffectType.BASS_BOOST,   masterOn, level);
        updateCheckboxAvailability(cbEqualizer,   AcousticEffectType.EQUALIZER,    masterOn, level);
        updateCheckboxAvailability(cbReverb,      AcousticEffectType.PRESET_REVERB,masterOn, level);
        updateCheckboxAvailability(cbVirtualizer, AcousticEffectType.VIRTUALIZER,  masterOn, level);
        updateCheckboxAvailability(cbLoudness,    AcousticEffectType.LOUDNESS_ENHANCER, masterOn, level);
    }

    private void updateCheckboxAvailability(CheckBox cb, AcousticEffectType type,
                                            boolean masterOn, ThermalLevel level) {
        boolean policyOk = manager.getPolicy().isEffectAllowed(level, type);
        boolean available = masterOn && policyOk;
        cb.setEnabled(available);

        if (masterOn && !policyOk) {
            cb.setTextColor(Color.RED); // 발열 차단 표시
        } else if (!masterOn) {
            cb.setTextColor(Color.GRAY);
        } else {
            cb.setTextColor(Color.BLACK);
        }
    }

    private void updateEffectCheckboxState(AcousticEffectType type) {
        CheckBox cb = getCheckboxForType(type);
        if (cb == null) return;
        boolean active = manager.isEffectActive(type);
        boolean desired = manager.isEffectDesiredByUser(type);
        cb.setTextColor(desired && !active ? Color.RED : Color.BLACK);
    }

    private CheckBox getCheckboxForType(AcousticEffectType type) {
        switch (type) {
            case BASS_BOOST:       return cbBassBoost;
            case EQUALIZER:        return cbEqualizer;
            case PRESET_REVERB:    return cbReverb;
            case VIRTUALIZER:      return cbVirtualizer;
            case LOUDNESS_ENHANCER:return cbLoudness;
            default:               return null;
        }
    }

    // ═══════════════════════════════════════════════════════════
    //  발열 시뮬레이션 (테스트용)
    //  실제 기기 온도를 변경하는 것이 아니라,
    //  AcousticEffectsManager에 가상 발열 이벤트를 주입한다.
    // ═══════════════════════════════════════════════════════════

    private void stepSimulatedLevelUp() {
        ThermalLevel[] levels = ThermalLevel.values();
        int idx = simulatedLevel.ordinal();
        if (idx < levels.length - 1) {
            ThermalLevel prev = simulatedLevel;
            simulatedLevel = levels[idx + 1];
            injectSimulatedThermal(prev, simulatedLevel);
        } else {
            Toast.makeText(this, "이미 최고 발열 단계입니다", Toast.LENGTH_SHORT).show();
        }
    }

    private void stepSimulatedLevelDown() {
        ThermalLevel[] levels = ThermalLevel.values();
        int idx = simulatedLevel.ordinal();
        if (idx > 0) {
            ThermalLevel prev = simulatedLevel;
            simulatedLevel = levels[idx - 1];
            injectSimulatedThermal(prev, simulatedLevel);
        } else {
            Toast.makeText(this, "이미 정상 단계입니다", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * AcousticEffectsManager의 내부 ThermalMonitor를 우회하여
     * 발열 이벤트를 직접 주입하는 테스트 헬퍼.
     * 실제 배포 코드에서는 사용하지 않는다.
     */
    private void injectSimulatedThermal(ThermalLevel oldLevel, ThermalLevel newLevel) {
        Log.d(TAG, "[시뮬레이션] 발열: " + oldLevel.getDisplayName()
                + " → " + newLevel.getDisplayName());

        // 리스너에 직접 이벤트 발행 (테스트 목적)
        acousticStateListener.onThermalLevelChanged(oldLevel, newLevel);
    }
}
