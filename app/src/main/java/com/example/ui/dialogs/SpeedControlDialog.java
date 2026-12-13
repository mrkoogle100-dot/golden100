package com.example.ui.dialogs;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.example.AurumApplication;
import com.example.R;
import com.example.databinding.DialogSpeedControlBinding;
import com.example.player.PlaybackController;
import com.example.ui.utils.FormatUtils;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;

public class SpeedControlDialog extends BottomSheetDialogFragment {

    private static final float[] PRESETS = new float[]{0.75f, 1.00f, 1.25f, 1.50f, 2.00f};

    public static void show(@NonNull FragmentManager fm) {
        new SpeedControlDialog().show(fm, "speed_control_dialog");
    }

    private DialogSpeedControlBinding binding;
    private boolean updatingFromObserver = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = DialogSpeedControlBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PlaybackController controller = app.getPlaybackController();

        for (float preset : PRESETS) {
            Chip chip = new Chip(requireContext());
            chip.setText(FormatUtils.formatSpeed(preset));
            chip.setCheckable(true);
            chip.setOnClickListener(v -> controller.setPlaybackSpeed(preset));
            binding.chipGroupSpeedPresets.addView(chip);
        }

        controller.observePlaybackSpeed().observe(getViewLifecycleOwner(), speed -> {
            if (speed == null) return;
            float snapped = Math.round(Math.max(0.50f, Math.min(2.00f, speed)) * 20f) / 20f;
            updatingFromObserver = true;
            binding.sliderSpeed.setValue(snapped);
            binding.txtSpeedValue.setText(FormatUtils.formatSpeed(snapped));
            for (int i = 0; i < binding.chipGroupSpeedPresets.getChildCount(); i++) {
                Chip c = (Chip) binding.chipGroupSpeedPresets.getChildAt(i);
                c.setChecked(Math.abs(PRESETS[i] - snapped) < 0.01f);
            }
            updatingFromObserver = false;
        });

        binding.sliderSpeed.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser && !updatingFromObserver) {
                controller.setPlaybackSpeed(value);
            }
        });

        binding.btnResetSpeed.setOnClickListener(v -> controller.setPlaybackSpeed(1.00f));
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
