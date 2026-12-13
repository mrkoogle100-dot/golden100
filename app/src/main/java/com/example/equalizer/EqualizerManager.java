package com.example.equalizer;

import android.content.Context;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.Virtualizer;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.UserSettingsDao;
import com.example.data.database.entity.UserSettingsEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages device-compatible Android AudioEffect Equalizer, BassBoost,
 * 3D Virtualizer, and LoudnessEnhancer attached to the active ExoPlayer audio session ID.
 */
public class EqualizerManager {

    public static final List<String> BUILT_IN_PRESETS = Arrays.asList(
        "Flat", "Bass Boost", "Pop", "Rock", "Jazz", "Classical", "Vocal"
    );

    public static class EqState {
        public final boolean supported;
        public final boolean enabled;
        public final boolean loudnessEnabled;
        public final boolean bassBoostSupported;
        public final int bassBoostStrength;
        public final boolean virtualizerSupported;
        public final int virtualizerStrength;
        public final String activePreset;
        public final short minLevelMb;
        public final short maxLevelMb;
        public final int[] centerFreqHz;
        public final short[] bandLevelsMb;
        public final int audioSessionId;

        public EqState(boolean supported, boolean enabled, boolean loudnessEnabled,
                       boolean bassBoostSupported, int bassBoostStrength,
                       boolean virtualizerSupported, int virtualizerStrength,
                       @NonNull String activePreset, short minLevelMb, short maxLevelMb,
                       @NonNull int[] centerFreqHz, @NonNull short[] bandLevelsMb, int audioSessionId) {
            this.supported = supported;
            this.enabled = enabled;
            this.loudnessEnabled = loudnessEnabled;
            this.bassBoostSupported = bassBoostSupported;
            this.bassBoostStrength = bassBoostStrength;
            this.virtualizerSupported = virtualizerSupported;
            this.virtualizerStrength = virtualizerStrength;
            this.activePreset = activePreset;
            this.minLevelMb = minLevelMb;
            this.maxLevelMb = maxLevelMb;
            this.centerFreqHz = centerFreqHz;
            this.bandLevelsMb = bandLevelsMb;
            this.audioSessionId = audioSessionId;
        }
    }

    private final UserSettingsDao settingsDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<EqState> eqState = new MutableLiveData<>(
        new EqState(false, false, false, false, 0, false, 0,
            "Flat", (short) -1500, (short) 1500, new int[0], new short[0], 0)
    );

    private Equalizer equalizer;
    private LoudnessEnhancer loudnessEnhancer;
    private BassBoost bassBoost;
    private Virtualizer virtualizer;
    private int currentSessionId = 0;

    public EqualizerManager(@NonNull Context context, @NonNull AurumDatabase database) {
        this.settingsDao = database.userSettingsDao();
    }

    public LiveData<EqState> observeEqState() {
        return eqState;
    }

    public synchronized void attachToAudioSession(int audioSessionId) {
        if (audioSessionId <= 0) {
            release();
            return;
        }
        if (audioSessionId == currentSessionId && equalizer != null) {
            return;
        }
        releaseInternal();
        currentSessionId = audioSessionId;

        try {
            Equalizer eq = new Equalizer(0, audioSessionId);
            short bands = eq.getNumberOfBands();
            short[] range = eq.getBandLevelRange();
            if (bands <= 0 || range == null || range.length < 2) {
                eq.release();
                postUnsupported(audioSessionId);
                return;
            }
            equalizer = eq;
            try {
                loudnessEnhancer = new LoudnessEnhancer(audioSessionId);
            } catch (Throwable ignored) {
                loudnessEnhancer = null;
            }
            try {
                BassBoost bb = new BassBoost(0, audioSessionId);
                if (bb.getStrengthSupported()) {
                    bassBoost = bb;
                } else {
                    bb.release();
                    bassBoost = null;
                }
            } catch (Throwable ignored) {
                bassBoost = null;
            }
            try {
                Virtualizer vz = new Virtualizer(0, audioSessionId);
                if (vz.getStrengthSupported()) {
                    virtualizer = vz;
                } else {
                    vz.release();
                    virtualizer = null;
                }
            } catch (Throwable ignored) {
                virtualizer = null;
            }

            final boolean bbSupported = bassBoost != null;
            final boolean vzSupported = virtualizer != null;
            final short minMb = range[0];
            final short maxMb = range[1];
            final int[] freqs = new int[bands];
            for (short i = 0; i < bands; i++) {
                freqs[i] = eq.getCenterFreq(i) / 1000;
            }

            executor.execute(() -> {
                UserSettingsEntity settings = getOrCreateSettings();
                short[] savedLevels = parseBands(settings.equalizerBandsCsv, bands, minMb, maxMb);
                if (savedLevels == null) {
                    savedLevels = computePresetLevels(settings.equalizerPreset, bands, minMb, maxMb);
                }
                int clampedBass = Math.max(0, Math.min(1000, settings.bassBoostStrength));
                int clampedVirt = Math.max(0, Math.min(1000, settings.virtualizerStrength));
                applyToHardware(settings.equalizerEnabled, settings.loudnessEnabled,
                    clampedBass, clampedVirt, savedLevels);
                eqState.postValue(new EqState(
                    true, settings.equalizerEnabled, settings.loudnessEnabled,
                    bbSupported, clampedBass, vzSupported, clampedVirt,
                    settings.equalizerPreset, minMb, maxMb, freqs, savedLevels, audioSessionId
                ));
            });
        } catch (Throwable t) {
            postUnsupported(audioSessionId);
        }
    }

    public synchronized void setEnabled(boolean enabled) {
        EqState current = eqState.getValue();
        if (current == null || !current.supported) return;
        applyToHardware(enabled, current.loudnessEnabled, current.bassBoostStrength,
            current.virtualizerStrength, current.bandLevelsMb);
        EqState updated = copyWith(current, enabled, current.loudnessEnabled,
            current.bassBoostStrength, current.virtualizerStrength,
            current.activePreset, current.bandLevelsMb);
        eqState.setValue(updated);
        persistEqSettings(updated, null);
    }

    public synchronized void setLoudnessEnabled(boolean enabled) {
        EqState current = eqState.getValue();
        if (current == null || !current.supported) {
            // Persist user preference even before audio session starts
            executor.execute(() -> {
                UserSettingsEntity s = getOrCreateSettings();
                s.loudnessEnabled = enabled;
                settingsDao.upsertSettings(s);
            });
            return;
        }
        applyToHardware(current.enabled, enabled, current.bassBoostStrength,
            current.virtualizerStrength, current.bandLevelsMb);
        EqState updated = copyWith(current, current.enabled, enabled,
            current.bassBoostStrength, current.virtualizerStrength,
            current.activePreset, current.bandLevelsMb);
        eqState.setValue(updated);
        persistEqSettings(updated, null);
    }

    public synchronized void setBassBoostStrength(int strength) {
        int clamped = Math.max(0, Math.min(1000, strength));
        EqState current = eqState.getValue();
        if (current == null || !current.supported) {
            executor.execute(() -> {
                UserSettingsEntity s = getOrCreateSettings();
                s.bassBoostStrength = clamped;
                settingsDao.upsertSettings(s);
            });
            return;
        }
        applyToHardware(current.enabled, current.loudnessEnabled, clamped,
            current.virtualizerStrength, current.bandLevelsMb);
        EqState updated = copyWith(current, current.enabled, current.loudnessEnabled,
            clamped, current.virtualizerStrength, current.activePreset, current.bandLevelsMb);
        eqState.setValue(updated);
        persistEqSettings(updated, null);
    }

    public synchronized void setVirtualizerStrength(int strength) {
        int clamped = Math.max(0, Math.min(1000, strength));
        EqState current = eqState.getValue();
        if (current == null || !current.supported) {
            executor.execute(() -> {
                UserSettingsEntity s = getOrCreateSettings();
                s.virtualizerStrength = clamped;
                settingsDao.upsertSettings(s);
            });
            return;
        }
        applyToHardware(current.enabled, current.loudnessEnabled, current.bassBoostStrength,
            clamped, current.bandLevelsMb);
        EqState updated = copyWith(current, current.enabled, current.loudnessEnabled,
            current.bassBoostStrength, clamped, current.activePreset, current.bandLevelsMb);
        eqState.setValue(updated);
        persistEqSettings(updated, null);
    }

    public synchronized void applyPreset(@NonNull String presetName) {
        EqState current = eqState.getValue();
        if (current == null || !current.supported) return;
        int bands = current.bandLevelsMb.length;
        short[] levels;
        if ("Custom".equals(presetName)) {
            executor.execute(() -> {
                UserSettingsEntity s = getOrCreateSettings();
                short[] custom = parseBands(s.customPresetBandsCsv, bands, current.minLevelMb, current.maxLevelMb);
                if (custom == null) custom = current.bandLevelsMb.clone();
                applyLevelsInternal(current, "Custom", custom, null);
            });
            return;
        }
        levels = computePresetLevels(presetName, bands, current.minLevelMb, current.maxLevelMb);
        applyLevelsInternal(current, presetName, levels, null);
    }

    public synchronized void setBandLevel(int bandIndex, short levelMb) {
        EqState current = eqState.getValue();
        if (current == null || !current.supported) return;
        if (bandIndex < 0 || bandIndex >= current.bandLevelsMb.length) return;

        short clamped = (short) Math.max(current.minLevelMb, Math.min(current.maxLevelMb, levelMb));
        short[] nextLevels = current.bandLevelsMb.clone();
        nextLevels[bandIndex] = clamped;

        if (equalizer != null) {
            try {
                equalizer.setBandLevel((short) bandIndex, clamped);
            } catch (Throwable ignored) {}
        }
        EqState updated = copyWith(current, current.enabled, current.loudnessEnabled,
            current.bassBoostStrength, current.virtualizerStrength, "Custom", nextLevels);
        eqState.setValue(updated);
        persistEqSettings(updated, null);
    }

    public synchronized void saveCustomPreset() {
        EqState current = eqState.getValue();
        if (current == null || !current.supported) return;
        EqState updated = copyWith(current, current.enabled, current.loudnessEnabled,
            current.bassBoostStrength, current.virtualizerStrength, "Custom", current.bandLevelsMb);
        eqState.setValue(updated);
        persistEqSettings(updated, serializeBands(current.bandLevelsMb));
    }

    public synchronized void resetToFlat() {
        applyPreset("Flat");
    }

    @NonNull
    private EqState copyWith(@NonNull EqState base, boolean enabled, boolean loudness,
                             int bassStrength, int virtStrength,
                             @NonNull String preset, @NonNull short[] bands) {
        return new EqState(
            base.supported, enabled, loudness,
            base.bassBoostSupported, bassStrength,
            base.virtualizerSupported, virtStrength,
            preset, base.minLevelMb, base.maxLevelMb, base.centerFreqHz, bands, base.audioSessionId
        );
    }

    private void applyLevelsInternal(@NonNull EqState current, @NonNull String presetName,
                                     @NonNull short[] levels, String customCsv) {
        applyToHardware(current.enabled, current.loudnessEnabled,
            current.bassBoostStrength, current.virtualizerStrength, levels);
        EqState updated = copyWith(current, current.enabled, current.loudnessEnabled,
            current.bassBoostStrength, current.virtualizerStrength, presetName, levels);
        eqState.postValue(updated);
        persistEqSettings(updated, customCsv);
    }

    private synchronized void applyToHardware(boolean enabled, boolean loudnessEnabled,
                                              int bassStrength, int virtStrength,
                                              @NonNull short[] levels) {
        if (equalizer != null) {
            try {
                equalizer.setEnabled(enabled);
                short bands = equalizer.getNumberOfBands();
                for (short i = 0; i < bands && i < levels.length; i++) {
                    equalizer.setBandLevel(i, levels[i]);
                }
            } catch (Throwable ignored) {}
        }
        if (loudnessEnhancer != null) {
            try {
                loudnessEnhancer.setEnabled(enabled && loudnessEnabled);
                loudnessEnhancer.setTargetGain(enabled && loudnessEnabled ? 450 : 0);
            } catch (Throwable ignored) {}
        }
        if (bassBoost != null) {
            try {
                boolean active = enabled && bassStrength > 0;
                bassBoost.setEnabled(active);
                if (active) {
                    bassBoost.setStrength((short) Math.max(0, Math.min(1000, bassStrength)));
                }
            } catch (Throwable ignored) {}
        }
        if (virtualizer != null) {
            try {
                boolean active = enabled && virtStrength > 0;
                virtualizer.setEnabled(active);
                if (active) {
                    virtualizer.setStrength((short) Math.max(0, Math.min(1000, virtStrength)));
                }
            } catch (Throwable ignored) {}
        }
    }

    private void persistEqSettings(@NonNull EqState state, String customCsv) {
        executor.execute(() -> {
            UserSettingsEntity s = getOrCreateSettings();
            s.equalizerEnabled = state.enabled;
            s.loudnessEnabled = state.loudnessEnabled;
            s.bassBoostStrength = state.bassBoostStrength;
            s.virtualizerStrength = state.virtualizerStrength;
            s.equalizerPreset = state.activePreset;
            s.equalizerBandsCsv = serializeBands(state.bandLevelsMb);
            if (customCsv != null) {
                s.customPresetBandsCsv = customCsv;
            }
            settingsDao.upsertSettings(s);
        });
    }

    @NonNull
    private UserSettingsEntity getOrCreateSettings() {
        UserSettingsEntity s = settingsDao.getSettingsSync();
        if (s == null) {
            s = new UserSettingsEntity();
            settingsDao.upsertSettings(s);
        }
        return s;
    }

    private void postUnsupported(int sessionId) {
        eqState.postValue(new EqState(
            false, false, false, false, 0, false, 0,
            "Flat", (short) -1500, (short) 1500, new int[0], new short[0], sessionId
        ));
    }

    public synchronized void release() {
        releaseInternal();
        currentSessionId = 0;
    }

    private void releaseInternal() {
        if (equalizer != null) {
            try { equalizer.release(); } catch (Throwable ignored) {}
            equalizer = null;
        }
        if (loudnessEnhancer != null) {
            try { loudnessEnhancer.release(); } catch (Throwable ignored) {}
            loudnessEnhancer = null;
        }
        if (bassBoost != null) {
            try { bassBoost.release(); } catch (Throwable ignored) {}
            bassBoost = null;
        }
        if (virtualizer != null) {
            try { virtualizer.release(); } catch (Throwable ignored) {}
            virtualizer = null;
        }
    }

    @NonNull
    public static short[] computePresetLevels(@NonNull String preset, int bandCount, short minMb, short maxMb) {
        double[] template;
        switch (preset) {
            case "Bass Boost":
                template = new double[]{0.55, 0.35, 0.0, 0.05, 0.15};
                break;
            case "Pop":
                template = new double[]{-0.1, 0.25, 0.4, 0.2, -0.1};
                break;
            case "Rock":
                template = new double[]{0.45, 0.25, -0.1, 0.3, 0.45};
                break;
            case "Jazz":
                template = new double[]{0.3, 0.15, -0.15, 0.2, 0.35};
                break;
            case "Classical":
                template = new double[]{0.35, 0.2, -0.05, 0.25, 0.4};
                break;
            case "Vocal":
                template = new double[]{-0.2, 0.05, 0.45, 0.35, 0.05};
                break;
            case "Flat":
            default:
                template = new double[]{0.0, 0.0, 0.0, 0.0, 0.0};
                break;
        }
        short[] out = new short[bandCount];
        for (int i = 0; i < bandCount; i++) {
            int tIdx = bandCount <= 1 ? 0 : (int) Math.round((double) i * (template.length - 1) / (bandCount - 1));
            double ratio = template[Math.max(0, Math.min(template.length - 1, tIdx))];
            short val = (short) Math.round(ratio >= 0 ? ratio * maxMb : (-ratio) * minMb);
            out[i] = (short) Math.max(minMb, Math.min(maxMb, val));
        }
        return out;
    }

    private static short[] parseBands(@NonNull String csv, int expectedBands, short minMb, short maxMb) {
        if (csv == null || csv.trim().isEmpty()) return null;
        String[] parts = csv.split(",");
        if (parts.length != expectedBands) return null;
        short[] out = new short[expectedBands];
        try {
            for (int i = 0; i < expectedBands; i++) {
                short v = Short.parseShort(parts[i].trim());
                out[i] = (short) Math.max(minMb, Math.min(maxMb, v));
            }
            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @NonNull
    private static String serializeBands(@NonNull short[] levels) {
        List<String> list = new ArrayList<>(levels.length);
        for (short s : levels) {
            list.add(String.valueOf(s));
        }
        return String.join(",", list);
    }
}
