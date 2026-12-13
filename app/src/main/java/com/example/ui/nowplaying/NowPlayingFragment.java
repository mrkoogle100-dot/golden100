package com.example.ui.nowplaying;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.media3.common.Player;

import com.example.AurumApplication;
import com.example.R;
import com.example.data.database.entity.SongEntity;
import com.example.data.media.ArtworkManager;
import com.example.databinding.FragmentNowPlayingBinding;
import com.example.player.PlaybackController;
import com.example.ui.dialogs.SleepTimerDialog;
import com.example.ui.dialogs.SongActionHelper;
import com.example.ui.dialogs.SpeedControlDialog;
import com.example.ui.equalizer.EqualizerFragment;
import com.example.ui.lyrics.LyricsFragment;
import com.example.ui.queue.QueueFragment;
import com.example.ui.utils.FormatUtils;

/**
 * Full-screen golden Now Playing modal synced to MediaController.
 */
public class NowPlayingFragment extends DialogFragment {

    public static void show(@NonNull FragmentManager fm) {
        if (fm.findFragmentByTag("now_playing") == null) {
            new NowPlayingFragment().show(fm, "now_playing");
        }
    }

    private FragmentNowPlayingBinding binding;
    private boolean userSeeking = false;
    private long activeSongId = -1L;
    private SongEntity activeSong;
    private boolean isFavorite = false;

    @Override
    public int getTheme() {
        return R.style.Theme_AurumMusic_FullScreenDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentNowPlayingBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PlaybackController controller = app.getPlaybackController();
        ArtworkManager artworkManager = app.getArtworkManager();

        binding.btnCollapse.setOnClickListener(v -> dismiss());

        binding.btnStopPlayback.setOnClickListener(v -> {
            controller.stopPlaybackExplicitly();
            dismiss();
        });

        binding.btnNowPlayingMore.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(requireContext(), v);
            popup.getMenu().add(0, 1, 0, R.string.sleep_timer);
            if (activeSong != null) {
                popup.getMenu().add(0, 2, 1, "Add to Playlist");
                popup.getMenu().add(0, 5, 2, "Edit Song Tags");
                popup.getMenu().add(0, 3, 3, "Track Details");
            }
            popup.getMenu().add(0, 4, 4, R.string.stop_playback);
            popup.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) {
                    SleepTimerDialog.show(getParentFragmentManager());
                    return true;
                } else if (item.getItemId() == 2 && activeSong != null) {
                    SongActionHelper.showAddToPlaylistDialog(requireContext(), activeSong);
                    return true;
                } else if (item.getItemId() == 5 && activeSong != null) {
                    SongActionHelper.showEditTagsDialog(requireContext(), activeSong);
                    return true;
                } else if (item.getItemId() == 3 && activeSong != null) {
                    SongActionHelper.showTrackDetailsDialog(requireContext(), activeSong);
                    return true;
                } else if (item.getItemId() == 4) {
                    controller.stopPlaybackExplicitly();
                    dismiss();
                    return true;
                }
                return false;
            });
            popup.show();
        });

        app.getMusicRepository().observeSettings().observe(getViewLifecycleOwner(), settings -> {
            if (settings == null || binding == null) return;
            int shapeStyle = settings.circularArtwork
                ? R.style.AurumCircularArtwork
                : R.style.AurumRoundedArtworkLarge;
            com.google.android.material.shape.ShapeAppearanceModel model =
                com.google.android.material.shape.ShapeAppearanceModel.builder(requireContext(), 0, shapeStyle).build();
            binding.imgNowPlayingArtwork.setShapeAppearanceModel(model);
            binding.cardArtwork.setShapeAppearanceModel(model);
        });

        binding.fabPlayPause.setOnClickListener(v -> controller.togglePlayPause());
        binding.btnNext.setOnClickListener(v -> controller.next());
        binding.btnPrevious.setOnClickListener(v -> controller.previous());
        binding.btnShuffle.setOnClickListener(v -> controller.toggleShuffle());
        binding.btnRepeat.setOnClickListener(v -> controller.cycleRepeatMode());

        binding.btnFavorite.setOnClickListener(v -> {
            if (activeSongId > 0 || activeSong != null) {
                app.getMusicRepository().toggleFavorite(activeSongId);
            }
        });

        binding.actionLyrics.setOnClickListener(v -> {
            if (activeSong != null) {
                LyricsFragment.showForSong(getParentFragmentManager(), activeSong.songId);
            }
        });
        binding.actionQueue.setOnClickListener(v -> QueueFragment.show(getParentFragmentManager()));
        binding.actionSpeed.setOnClickListener(v -> SpeedControlDialog.show(getParentFragmentManager()));
        binding.actionEqualizer.setOnClickListener(v -> EqualizerFragment.show(getParentFragmentManager()));

        binding.sliderSeek.addOnSliderTouchListener(new com.google.android.material.slider.Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull com.google.android.material.slider.Slider slider) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull com.google.android.material.slider.Slider slider) {
                userSeeking = false;
                controller.seekTo((long) slider.getValue());
            }
        });

        binding.sliderSeek.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser) {
                binding.txtElapsed.setText(FormatUtils.formatDuration((long) value));
            }
        });

        controller.observeCurrentSong().observe(getViewLifecycleOwner(), song -> {
            activeSong = song;
            if (song == null) {
                activeSongId = -1L;
                binding.txtNowTitle.setText(R.string.nothing_playing);
                binding.txtNowSubtitle.setText(R.string.tap_song_to_play);
                binding.imgNowPlayingArtwork.setImageResource(R.drawable.ic_music_note_gold);
                return;
            }
            activeSongId = song.songId;
            binding.txtNowTitle.setText(song.title);
            binding.txtNowTitle.setSelected(true);
            binding.txtNowSubtitle.setText(song.artist + " • " + song.album);
            int artPx = FormatUtils.dpToPx(requireContext(), 340);
            artworkManager.loadArtwork(binding.imgNowPlayingArtwork, song.contentUri, song.albumId, artPx);
            app.getLyricsManager().loadOrDiscoverLyrics(song);
        });

        app.getMusicRepository().observeFavoriteIds().observe(getViewLifecycleOwner(), favIds -> {
            isFavorite = favIds != null && favIds.contains(activeSongId);
            binding.btnFavorite.setImageResource(isFavorite ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        });

        controller.observeIsPlaying().observe(getViewLifecycleOwner(), playing -> {
            boolean p = Boolean.TRUE.equals(playing);
            binding.fabPlayPause.setImageResource(p ? R.drawable.ic_pause : R.drawable.ic_play);
        });

        controller.observeDurationMs().observe(getViewLifecycleOwner(), dur -> {
            long d = dur != null && dur > 0L ? dur : 1L;
            binding.sliderSeek.setValueTo((float) d);
            binding.txtTotalDuration.setText(FormatUtils.formatDuration(dur != null ? dur : 0L));
        });

        controller.observePositionMs().observe(getViewLifecycleOwner(), pos -> {
            if (!userSeeking && pos != null) {
                float max = binding.sliderSeek.getValueTo();
                float clamped = Math.max(0f, Math.min(max, (float) pos));
                binding.sliderSeek.setValue(clamped);
                binding.txtElapsed.setText(FormatUtils.formatDuration(pos));
            }
        });

        controller.observeShuffleEnabled().observe(getViewLifecycleOwner(), enabled -> {
            boolean on = Boolean.TRUE.equals(enabled);
            binding.btnShuffle.setColorFilter(FormatUtils.resolveThemeColor(
                requireContext(), on ? R.attr.aurumGold : R.attr.aurumTextSecondary
            ));
        });

        controller.observeRepeatMode().observe(getViewLifecycleOwner(), mode -> {
            int m = mode != null ? mode : Player.REPEAT_MODE_OFF;
            binding.btnRepeat.setImageResource(m == Player.REPEAT_MODE_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
            binding.btnRepeat.setColorFilter(FormatUtils.resolveThemeColor(
                requireContext(), m != Player.REPEAT_MODE_OFF ? R.attr.aurumGold : R.attr.aurumTextSecondary
            ));
        });

        controller.observePlaybackSpeed().observe(getViewLifecycleOwner(), speed -> {
            float s = speed != null ? speed : 1.0f;
            binding.txtSpeedLabel.setText(FormatUtils.formatSpeed(s));
        });
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
