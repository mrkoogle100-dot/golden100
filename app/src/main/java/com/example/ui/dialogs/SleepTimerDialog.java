package com.example.ui.dialogs;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.example.AurumApplication;
import com.example.R;
import com.example.databinding.DialogSleepTimerBinding;
import com.example.player.SleepTimerManager;
import com.example.ui.utils.FormatUtils;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

public class SleepTimerDialog extends BottomSheetDialogFragment {

    public static void show(@NonNull FragmentManager fm) {
        new SleepTimerDialog().show(fm, "sleep_timer_dialog");
    }

    private DialogSleepTimerBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = DialogSleepTimerBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        SleepTimerManager manager = app.getSleepTimerManager();

        app.getMusicRepository().observeSettings().observe(getViewLifecycleOwner(), settings -> {
            if (settings == null || binding == null) return;
            binding.switchSleepStop.setChecked(settings.sleepStopPlayback);
            if (settings.defaultSleepMinutes == 15) {
                binding.rb15Min.setChecked(true);
            } else if (settings.defaultSleepMinutes == 60) {
                binding.rb60Min.setChecked(true);
            } else {
                binding.rb30Min.setChecked(true);
            }
        });

        binding.radioSleepGroup.setOnCheckedChangeListener((group, checkedId) ->
            binding.layoutCustomMinutes.setVisibility(checkedId == R.id.rbCustomMin ? View.VISIBLE : View.GONE)
        );

        manager.observeState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || !state.active) {
                binding.txtSleepRemaining.setText("Inactive");
            } else if (state.endOfTrack) {
                binding.txtSleepRemaining.setText("Active: Ends after current track");
            } else {
                binding.txtSleepRemaining.setText("Remaining: " + FormatUtils.formatDuration(state.remainingMs));
            }
        });

        binding.btnStartSleep.setOnClickListener(v -> {
            boolean stopPlayback = binding.switchSleepStop.isChecked();
            int checkedId = binding.radioSleepGroup.getCheckedRadioButtonId();
            if (checkedId == R.id.rb15Min) {
                manager.startMinutes(15, stopPlayback);
            } else if (checkedId == R.id.rb30Min) {
                manager.startMinutes(30, stopPlayback);
            } else if (checkedId == R.id.rb60Min) {
                manager.startMinutes(60, stopPlayback);
            } else if (checkedId == R.id.rbEndOfTrack) {
                manager.startEndOfTrack(stopPlayback);
            } else if (checkedId == R.id.rbCustomMin) {
                int mins = 30;
                try {
                    mins = Integer.parseInt(String.valueOf(binding.editCustomMinutes.getText()).trim());
                } catch (NumberFormatException ignored) {}
                mins = Math.max(1, Math.min(480, mins));
                manager.startMinutes(mins, stopPlayback);
            }
            Toast.makeText(requireContext(), "Sleep timer started", Toast.LENGTH_SHORT).show();
            dismiss();
        });

        binding.btnCancelSleep.setOnClickListener(v -> {
            manager.cancel();
            Toast.makeText(requireContext(), "Sleep timer cancelled", Toast.LENGTH_SHORT).show();
            dismiss();
        });
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
