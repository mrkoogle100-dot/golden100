package com.example.ui.settings;

import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.example.AurumApplication;
import com.example.BuildConfig;
import com.example.MainActivity;
import com.example.R;
import com.example.data.backup.BackupManager;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.data.repository.MusicRepository;
import com.example.databinding.FragmentSettingsBinding;
import com.example.equalizer.EqualizerManager;
import com.example.ui.dialogs.SleepTimerDialog;
import com.example.ui.duplicates.DuplicatesFragment;
import com.example.ui.equalizer.EqualizerFragment;
import com.example.ui.utils.FormatUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;

import java.util.concurrent.Executors;

/**
 * Local-only settings covering Appearance, Typography, Playback (Pi Music Player controls),
 * Library, Lyrics, Audio (Bass Boost / Virtualizer / Loudness / Default Speed),
 * Storage & Backup, and About.
 */
public class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;
    private UserSettingsEntity currentSettings = new UserSettingsEntity();
    private boolean bindingData = false;

    private final ActivityResultLauncher<String> exportBackupLauncher =
        registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
            if (uri == null || !isAdded()) return;
            AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
            Executors.newSingleThreadExecutor().execute(() -> {
                try {
                    BackupManager.exportBackup(requireContext(), app.getDatabase(), app.getMusicRepository(), uri);
                    if (isAdded()) {
                        requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), "Local backup saved", Toast.LENGTH_SHORT).show()
                        );
                    }
                } catch (Throwable t) {
                    if (isAdded()) {
                        requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), "Backup failed: " + t.getMessage(), Toast.LENGTH_LONG).show()
                        );
                    }
                }
            });
        });

    private final ActivityResultLauncher<String[]> restoreBackupLauncher =
        registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri == null || !isAdded()) return;
            AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
            Executors.newSingleThreadExecutor().execute(() -> {
                try {
                    String summary = BackupManager.restoreBackup(
                        requireContext(), app.getDatabase(), app.getMusicRepository(), uri
                    );
                    if (isAdded()) {
                        requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), summary, Toast.LENGTH_LONG).show()
                        );
                    }
                } catch (Throwable t) {
                    if (isAdded()) {
                        requireActivity().runOnUiThread(() ->
                            Toast.makeText(requireContext(), "Restore failed: " + t.getMessage(), Toast.LENGTH_LONG).show()
                        );
                    }
                }
            });
        });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        MusicRepository repo = app.getMusicRepository();
        EqualizerManager eqManager = app.getEqualizerManager();

        binding.txtAboutVersion.setText("AnniePlayer v" + BuildConfig.VERSION_NAME + " • Strictly Offline Local Player");
        refreshCacheSize(app);

        repo.observeSettings().observe(getViewLifecycleOwner(), settings -> {
            if (settings == null || binding == null) return;
            currentSettings = settings;
            bindingData = true;

            // 1. Appearance
            if (settings.themeMode == UserSettingsEntity.THEME_GOLDEN_DARK) {
                binding.rbThemeGoldenDark.setChecked(true);
            } else if (settings.themeMode == UserSettingsEntity.THEME_AMOLED_GOLD) {
                binding.rbThemeAmoled.setChecked(true);
            } else if (settings.themeMode == UserSettingsEntity.THEME_FOLLOW_SYSTEM) {
                binding.rbThemeSystem.setChecked(true);
            } else {
                binding.rbThemeSunnyGlass.setChecked(true);
            }
            binding.switchCircularArtwork.setChecked(settings.circularArtwork);
            binding.switchNotificationArtwork.setChecked(settings.showNotificationArtwork);

            // 2. Typography
            binding.chipFontSystem.setChecked(settings.fontFamily == UserSettingsEntity.FONT_SYSTEM);
            binding.chipFontSans.setChecked(settings.fontFamily == UserSettingsEntity.FONT_SANS);
            binding.chipFontSerif.setChecked(settings.fontFamily == UserSettingsEntity.FONT_SERIF);
            float snappedScale = Math.round(Math.max(0.85f, Math.min(1.25f, settings.fontScale)) * 20f) / 20f;
            binding.sliderFontScale.setValue(snappedScale);
            updateTypographyPreview(settings.fontFamily, snappedScale);

            // 3. Playback
            int cf = Math.max(0, Math.min(12, settings.crossfadeSec));
            binding.sliderCrossfade.setValue(cf);
            binding.txtCrossfadeLabel.setText(cf == 0 ? "Crossfade Duration: Off (0s)" : "Crossfade Duration: " + cf + "s");
            binding.switchFadePlayPause.setChecked(settings.fadeOnPlayPause);
            binding.switchGaplessPlayback.setChecked(settings.gaplessPlayback);
            binding.switchShakeToSkip.setChecked(settings.shakeToSkip);
            binding.switchPauseOnNoisy.setChecked(settings.pauseOnNoisy);
            binding.switchRememberSpeed.setChecked(settings.rememberSpeed);
            binding.switchResumePosition.setChecked(settings.resumePosition);
            binding.chipSleep15.setChecked(settings.defaultSleepMinutes == 15);
            binding.chipSleep30.setChecked(settings.defaultSleepMinutes != 15 && settings.defaultSleepMinutes != 60);
            binding.chipSleep60.setChecked(settings.defaultSleepMinutes == 60);
            binding.switchSleepStopDefault.setChecked(settings.sleepStopPlayback);

            // 4. Library
            binding.switchAutoScanLaunch.setChecked(settings.autoScanOnLaunch);
            int minDur = Math.max(0, Math.min(60, (settings.minDurationSec / 5) * 5));
            binding.sliderMinDuration.setValue(minDur);
            binding.txtMinDurationLabel.setText("Minimum Track Duration: " + minDur + "s");

            // 5. Lyrics
            binding.switchLyricsAutoScroll.setChecked(settings.lyricsAutoScroll);
            binding.switchKeepScreenLyrics.setChecked(settings.keepScreenOnLyrics);
            int lyricSp = Math.max(14, Math.min(26, settings.lyricsTextSizeSp));
            binding.sliderLyricsTextSize.setValue(lyricSp);
            binding.txtLyricsSizeLabel.setText("Lyrics Text Size: " + lyricSp + "sp");

            // 6. Audio
            binding.switchSettingsLoudness.setChecked(settings.loudnessEnabled);
            int bass = Math.max(0, Math.min(1000, (settings.bassBoostStrength / 50) * 50));
            binding.sliderSettingsBass.setValue(bass);
            binding.txtSettingsBassLabel.setText("Bass Boost: " + (bass / 10) + "%");
            int virt = Math.max(0, Math.min(1000, (settings.virtualizerStrength / 50) * 50));
            binding.sliderSettingsVirtualizer.setValue(virt);
            binding.txtSettingsVirtLabel.setText("3D Virtualizer Surround: " + (virt / 10) + "%");
            float defSpeed = Math.round(Math.max(0.50f, Math.min(2.00f, settings.defaultPlaybackSpeed)) * 20f) / 20f;
            binding.sliderDefaultSpeed.setValue(defSpeed);
            binding.txtDefaultSpeedLabel.setText("Default Playback Speed: " + FormatUtils.formatSpeed(defSpeed));

            bindingData = false;
        });

        // 1. Appearance listeners
        binding.radioThemeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (bindingData) return;
            int nextTheme = UserSettingsEntity.THEME_SUNNY_GLASS;
            if (checkedId == R.id.rbThemeGoldenDark) nextTheme = UserSettingsEntity.THEME_GOLDEN_DARK;
            else if (checkedId == R.id.rbThemeAmoled) nextTheme = UserSettingsEntity.THEME_AMOLED_GOLD;
            else if (checkedId == R.id.rbThemeSystem) nextTheme = UserSettingsEntity.THEME_FOLLOW_SYSTEM;
            if (nextTheme != currentSettings.themeMode) {
                currentSettings.themeMode = nextTheme;
                FormatUtils.saveAppearancePrefs(
                    requireContext(), currentSettings.themeMode, currentSettings.fontFamily, currentSettings.fontScale
                );
                repo.saveSettings(currentSettings);
                int prevNight = AppCompatDelegate.getDefaultNightMode();
                int nextNight = FormatUtils.nightModeForTheme(nextTheme);
                AppCompatDelegate.setDefaultNightMode(nextNight);
                if (prevNight == nextNight) {
                    requireActivity().recreate();
                }
            }
        });

        binding.switchCircularArtwork.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.circularArtwork = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchNotificationArtwork.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.showNotificationArtwork = checked;
                repo.saveSettings(currentSettings);
            }
        });

        // 2. Typography listeners
        View.OnClickListener fontClick = v -> {
            if (bindingData) return;
            int family = UserSettingsEntity.FONT_SYSTEM;
            if (v.getId() == R.id.chipFontSans) family = UserSettingsEntity.FONT_SANS;
            else if (v.getId() == R.id.chipFontSerif) family = UserSettingsEntity.FONT_SERIF;
            currentSettings.fontFamily = family;
            FormatUtils.saveAppearancePrefs(
                requireContext(), currentSettings.themeMode, currentSettings.fontFamily, currentSettings.fontScale
            );
            repo.saveSettings(currentSettings);
            updateTypographyPreview(family, currentSettings.fontScale);
            requireActivity().recreate();
        };
        binding.chipFontSystem.setOnClickListener(fontClick);
        binding.chipFontSans.setOnClickListener(fontClick);
        binding.chipFontSerif.setOnClickListener(fontClick);

        binding.sliderFontScale.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser) {
                updateTypographyPreview(currentSettings.fontFamily, value);
            }
        });
        binding.sliderFontScale.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override public void onStartTrackingTouch(@NonNull Slider slider) {}
            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                currentSettings.fontScale = slider.getValue();
                FormatUtils.saveAppearancePrefs(
                    requireContext(), currentSettings.themeMode, currentSettings.fontFamily, currentSettings.fontScale
                );
                repo.saveSettings(currentSettings);
                requireActivity().recreate();
            }
        });

        // 3. Playback listeners
        binding.sliderCrossfade.addOnChangeListener((slider, value, fromUser) -> {
            int sec = Math.round(value);
            binding.txtCrossfadeLabel.setText(sec == 0 ? "Crossfade Duration: Off (0s)" : "Crossfade Duration: " + sec + "s");
            if (fromUser && !bindingData) {
                currentSettings.crossfadeSec = sec;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchFadePlayPause.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.fadeOnPlayPause = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchGaplessPlayback.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.gaplessPlayback = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchShakeToSkip.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.shakeToSkip = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchPauseOnNoisy.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.pauseOnNoisy = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchRememberSpeed.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.rememberSpeed = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchResumePosition.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.resumePosition = checked;
                repo.saveSettings(currentSettings);
            }
        });

        View.OnClickListener sleepPresetClick = v -> {
            if (bindingData) return;
            int mins = 30;
            if (v.getId() == R.id.chipSleep15) mins = 15;
            else if (v.getId() == R.id.chipSleep60) mins = 60;
            currentSettings.defaultSleepMinutes = mins;
            repo.saveSettings(currentSettings);
        };
        binding.chipSleep15.setOnClickListener(sleepPresetClick);
        binding.chipSleep30.setOnClickListener(sleepPresetClick);
        binding.chipSleep60.setOnClickListener(sleepPresetClick);

        binding.switchSleepStopDefault.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.sleepStopPlayback = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.btnOpenSleepDefaults.setOnClickListener(v -> SleepTimerDialog.show(getParentFragmentManager()));

        // 4. Library listeners
        binding.switchAutoScanLaunch.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.autoScanOnLaunch = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.sliderMinDuration.addOnChangeListener((slider, value, fromUser) -> {
            int sec = Math.round(value);
            binding.txtMinDurationLabel.setText("Minimum Track Duration: " + sec + "s");
            if (fromUser && !bindingData) {
                currentSettings.minDurationSec = sec;
                repo.saveSettings(currentSettings);
            }
        });

        binding.btnSettingsRescan.setOnClickListener(v -> {
            boolean hasPerm = requireActivity() instanceof MainActivity && ((MainActivity) requireActivity()).hasAudioPermission();
            app.getLibraryScanner().startFullScan(hasPerm);
            Toast.makeText(requireContext(), R.string.scanning_library, Toast.LENGTH_SHORT).show();
        });

        binding.btnSettingsFolders.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToTab(R.id.nav_library);
            }
        });

        binding.btnSettingsDuplicates.setOnClickListener(v -> DuplicatesFragment.show(getParentFragmentManager()));

        // 5. Lyrics listeners
        binding.switchLyricsAutoScroll.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.lyricsAutoScroll = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.switchKeepScreenLyrics.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.keepScreenOnLyrics = checked;
                repo.saveSettings(currentSettings);
            }
        });

        binding.sliderLyricsTextSize.addOnChangeListener((slider, value, fromUser) -> {
            int sp = Math.round(value);
            binding.txtLyricsSizeLabel.setText("Lyrics Text Size: " + sp + "sp");
            if (fromUser && !bindingData) {
                currentSettings.lyricsTextSizeSp = sp;
                repo.saveSettings(currentSettings);
            }
        });

        // 6. Audio listeners
        binding.btnSettingsEqualizer.setOnClickListener(v -> EqualizerFragment.show(getParentFragmentManager()));

        binding.switchSettingsLoudness.setOnCheckedChangeListener((b, checked) -> {
            if (!bindingData) {
                currentSettings.loudnessEnabled = checked;
                repo.saveSettings(currentSettings);
                eqManager.setLoudnessEnabled(checked);
            }
        });

        binding.sliderSettingsBass.addOnChangeListener((slider, value, fromUser) -> {
            int strength = Math.round(value);
            binding.txtSettingsBassLabel.setText("Bass Boost: " + (strength / 10) + "%");
            if (fromUser && !bindingData) {
                currentSettings.bassBoostStrength = strength;
                repo.saveSettings(currentSettings);
                eqManager.setBassBoostStrength(strength);
            }
        });

        binding.sliderSettingsVirtualizer.addOnChangeListener((slider, value, fromUser) -> {
            int strength = Math.round(value);
            binding.txtSettingsVirtLabel.setText("3D Virtualizer Surround: " + (strength / 10) + "%");
            if (fromUser && !bindingData) {
                currentSettings.virtualizerStrength = strength;
                repo.saveSettings(currentSettings);
                eqManager.setVirtualizerStrength(strength);
            }
        });

        binding.sliderDefaultSpeed.addOnChangeListener((slider, value, fromUser) -> {
            float speed = Math.round(value * 20f) / 20f;
            binding.txtDefaultSpeedLabel.setText("Default Playback Speed: " + FormatUtils.formatSpeed(speed));
            if (fromUser && !bindingData) {
                currentSettings.defaultPlaybackSpeed = speed;
                repo.saveSettings(currentSettings);
                app.getPlaybackController().setPlaybackSpeed(speed);
            }
        });

        // 7. Storage & Backup listeners
        binding.btnClearArtworkCache.setOnClickListener(v -> {
            app.getArtworkManager().clearArtworkCache();
            binding.txtArtworkCacheSize.setText("Artwork Cache: 0 B");
            Toast.makeText(requireContext(), "Artwork cache cleared", Toast.LENGTH_SHORT).show();
        });

        binding.btnExportBackup.setOnClickListener(v -> exportBackupLauncher.launch("annieplayer_backup.json"));
        binding.btnRestoreBackup.setOnClickListener(v ->
            restoreBackupLauncher.launch(new String[]{"application/json", "text/plain", "*/*"})
        );

        // 8. About listeners
        binding.btnLicenses.setOnClickListener(v ->
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Open-source Licenses")
                .setMessage(
                    "AnniePlayer uses only offline open-source Android libraries:\n\n" +
                    "• AndroidX Media3 (ExoPlayer & MediaSession) — Apache 2.0\n" +
                    "• AndroidX Room & SQLite FTS — Apache 2.0\n" +
                    "• Material Components for Android — Apache 2.0\n" +
                    "• AndroidX AppCompat, Lifecycle, RecyclerView, ViewPager2 — Apache 2.0\n" +
                    "• Guava Android — Apache 2.0"
                )
                .setPositiveButton("Close", null)
                .show()
        );
    }

    private void updateTypographyPreview(int fontFamily, float scale) {
        if (binding == null) return;
        binding.txtFontScaleLabel.setText("Font Size: " + Math.round(scale * 100) + "%");
        Typeface tf = Typeface.DEFAULT;
        if (fontFamily == UserSettingsEntity.FONT_SERIF) tf = Typeface.SERIF;
        else if (fontFamily == UserSettingsEntity.FONT_SANS) tf = Typeface.SANS_SERIF;
        binding.txtTypographyPreview.setTypeface(tf);
        binding.txtTypographyPreview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale);
    }

    private void refreshCacheSize(@NonNull AurumApplication app) {
        new Thread(() -> {
            long bytes = app.getArtworkManager().getCacheSizeBytes();
            if (isAdded()) {
                requireActivity().runOnUiThread(() -> {
                    if (binding != null) {
                        binding.txtArtworkCacheSize.setText("Artwork Cache: " + FormatUtils.formatFileSize(bytes));
                    }
                });
            }
        }).start();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
