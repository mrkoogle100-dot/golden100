package com.example.ui.equalizer;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.example.AurumApplication;
import com.example.R;
import com.example.databinding.FragmentEqualizerBinding;
import com.example.databinding.ItemEqBandBinding;
import com.example.equalizer.EqualizerManager;
import com.example.ui.utils.FormatUtils;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Device-compatible Equalizer, Bass Boost, 3D Virtualizer & Loudness Enhancer
 * bound to active ExoPlayer audio session ID.
 */
public class EqualizerFragment extends DialogFragment {

    public static void show(@NonNull FragmentManager fm) {
        if (fm.findFragmentByTag("equalizer_fragment") == null) {
            new EqualizerFragment().show(fm, "equalizer_fragment");
        }
    }

    private FragmentEqualizerBinding binding;
    private EqualizerManager eqManager;
    private boolean builtControls = false;
    private int builtBandCount = -1;
    private final List<ItemEqBandBinding> bandViews = new ArrayList<>();
    private boolean updatingUi = false;

    @Override
    public int getTheme() {
        return R.style.Theme_AurumMusic_FullScreenDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentEqualizerBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        eqManager = app.getEqualizerManager();

        binding.btnEqBack.setOnClickListener(v -> dismiss());

        binding.switchEqEnable.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!updatingUi) eqManager.setEnabled(isChecked);
        });

        binding.switchLoudness.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!updatingUi) eqManager.setLoudnessEnabled(isChecked);
        });

        binding.sliderEqBassBoost.addOnChangeListener((slider, value, fromUser) -> {
            int val = Math.round(value);
            binding.txtEqBassLabel.setText("Bass Boost: " + (val / 10) + "%");
            if (fromUser && !updatingUi) {
                eqManager.setBassBoostStrength(val);
            }
        });

        binding.sliderEqVirtualizer.addOnChangeListener((slider, value, fromUser) -> {
            int val = Math.round(value);
            binding.txtEqVirtualizerLabel.setText("3D Virtualizer Surround: " + (val / 10) + "%");
            if (fromUser && !updatingUi) {
                eqManager.setVirtualizerStrength(val);
            }
        });

        binding.btnEqReset.setOnClickListener(v -> {
            eqManager.resetToFlat();
            eqManager.setBassBoostStrength(0);
            eqManager.setVirtualizerStrength(0);
        });
        binding.btnEqSaveCustom.setOnClickListener(v -> {
            eqManager.saveCustomPreset();
            Toast.makeText(requireContext(), "Custom preset saved", Toast.LENGTH_SHORT).show();
        });

        eqManager.observeEqState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            if (!state.supported || state.bandLevelsMb.length == 0) {
                binding.cardEqUnsupported.setVisibility(View.VISIBLE);
                binding.layoutEqControls.setVisibility(View.GONE);
                binding.switchEqEnable.setEnabled(false);
                return;
            }

            binding.cardEqUnsupported.setVisibility(View.GONE);
            binding.layoutEqControls.setVisibility(View.VISIBLE);
            binding.switchEqEnable.setEnabled(true);

            updatingUi = true;
            binding.switchEqEnable.setChecked(state.enabled);
            binding.switchLoudness.setChecked(state.loudnessEnabled);

            int bassSnapped = Math.max(0, Math.min(1000, (state.bassBoostStrength / 50) * 50));
            binding.sliderEqBassBoost.setValue(bassSnapped);
            binding.sliderEqBassBoost.setEnabled(state.enabled && state.bassBoostSupported);
            binding.txtEqBassLabel.setText(state.bassBoostSupported
                ? "Bass Boost: " + (bassSnapped / 10) + "%"
                : "Bass Boost: Not supported on device");

            int virtSnapped = Math.max(0, Math.min(1000, (state.virtualizerStrength / 50) * 50));
            binding.sliderEqVirtualizer.setValue(virtSnapped);
            binding.sliderEqVirtualizer.setEnabled(state.enabled && state.virtualizerSupported);
            binding.txtEqVirtualizerLabel.setText(state.virtualizerSupported
                ? "3D Virtualizer Surround: " + (virtSnapped / 10) + "%"
                : "3D Virtualizer: Not supported on device");

            if (!builtControls || builtBandCount != state.bandLevelsMb.length) {
                buildPresetsAndBands(state);
            }

            for (int i = 0; i < binding.chipGroupPresets.getChildCount(); i++) {
                Chip chip = (Chip) binding.chipGroupPresets.getChildAt(i);
                chip.setChecked(chip.getText().toString().equals(state.activePreset));
            }

            for (int i = 0; i < bandViews.size() && i < state.bandLevelsMb.length; i++) {
                ItemEqBandBinding bandBinding = bandViews.get(i);
                short levelMb = state.bandLevelsMb[i];
                bandBinding.sliderBandGain.setValue(levelMb);
                bandBinding.sliderBandGain.setEnabled(state.enabled);
                bandBinding.txtBandDb.setText(String.format(Locale.US, "%+.1f dB", levelMb / 100.0f));
            }
            updatingUi = false;
        });
    }

    private void buildPresetsAndBands(@NonNull EqualizerManager.EqState state) {
        builtControls = true;
        builtBandCount = state.bandLevelsMb.length;

        binding.chipGroupPresets.removeAllViews();
        List<String> presets = new ArrayList<>(EqualizerManager.BUILT_IN_PRESETS);
        presets.add("Custom");
        for (String name : presets) {
            Chip chip = new Chip(requireContext());
            chip.setText(name);
            chip.setCheckable(true);
            chip.setOnClickListener(v -> {
                if (!updatingUi) eqManager.applyPreset(name);
            });
            binding.chipGroupPresets.addView(chip);
        }

        binding.bandsContainer.removeAllViews();
        bandViews.clear();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < state.bandLevelsMb.length; i++) {
            final int bandIdx = i;
            ItemEqBandBinding b = ItemEqBandBinding.inflate(inflater, binding.bandsContainer, false);
            b.txtBandFreq.setText(FormatUtils.formatFrequencyHz(state.centerFreqHz[i]));
            b.sliderBandGain.setValueFrom(state.minLevelMb);
            b.sliderBandGain.setValueTo(state.maxLevelMb);
            b.sliderBandGain.setValue(state.bandLevelsMb[i]);
            b.sliderBandGain.addOnChangeListener((slider, value, fromUser) -> {
                if (fromUser && !updatingUi) {
                    short val = (short) Math.round(value);
                    b.txtBandDb.setText(String.format(Locale.US, "%+.1f dB", val / 100.0f));
                    eqManager.setBandLevel(bandIdx, val);
                }
            });
            binding.bandsContainer.addView(b.getRoot());
            bandViews.add(b);
        }
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
