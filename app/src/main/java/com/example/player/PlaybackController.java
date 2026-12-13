package com.example.player;

import android.content.ComponentName;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionToken;

import com.example.data.database.AurumDatabase;
import com.example.data.database.entity.SongEntity;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.data.media.ArtworkManager;
import com.example.data.repository.MusicRepository;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Central UI-facing playback controller communicating with MusicPlaybackService
 * exclusively through Media3 MediaController.
 */
public class PlaybackController {

    private final Context appContext;
    private final MusicRepository repository;
    private final ArtworkManager artworkManager;
    private final QueueManager queueManager = new QueueManager();
    private final PlaybackStateManager stateManager;
    private final SleepTimerManager sleepTimerManager;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<SongEntity> currentSong = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> isPlaying = new MutableLiveData<>(false);
    private final MutableLiveData<Long> positionMs = new MutableLiveData<>(0L);
    private final MutableLiveData<Long> durationMs = new MutableLiveData<>(0L);
    private final MutableLiveData<Integer> repeatMode = new MutableLiveData<>(Player.REPEAT_MODE_OFF);
    private final MutableLiveData<Boolean> shuffleEnabled = new MutableLiveData<>(false);
    private final MutableLiveData<Float> playbackSpeed = new MutableLiveData<>(1.0f);
    private final MutableLiveData<List<SongEntity>> queue = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Integer> currentQueueIndex = new MutableLiveData<>(-1);
    private final MutableLiveData<String> playbackError = new MutableLiveData<>(null);

    private ListenableFuture<MediaController> controllerFuture;
    @Nullable
    private MediaController mediaController;
    private boolean sessionRestored = false;
    private long lastPersistTimeMs = 0L;

    // Pi Music Player live preferences
    private volatile boolean showNotificationArtwork = true;
    private volatile boolean fadeOnPlayPause = true;
    private volatile int crossfadeSec = 0;
    private volatile boolean pauseOnNoisy = true;
    private volatile boolean gaplessPlayback = true;
    private volatile boolean shakeToSkip = false;
    private volatile float defaultPlaybackSpeed = 1.0f;

    private final Runnable fadeOutPauseRunnable = new Runnable() {
        @Override
        public void run() {
            MediaController mc = mediaController;
            if (mc != null && mc.isPlaying()) {
                mc.pause();
                mc.setVolume(1.0f);
            }
        }
    };

    private final Observer<UserSettingsEntity> settingsObserver = settings -> {
        if (settings != null) {
            showNotificationArtwork = settings.showNotificationArtwork;
            fadeOnPlayPause = settings.fadeOnPlayPause;
            crossfadeSec = Math.max(0, Math.min(12, settings.crossfadeSec));
            pauseOnNoisy = settings.pauseOnNoisy;
            gaplessPlayback = settings.gaplessPlayback;
            shakeToSkip = settings.shakeToSkip;
            defaultPlaybackSpeed = settings.defaultPlaybackSpeed;
            pushServicePrefs();
        }
    };

    private final Runnable positionPollRunnable = new Runnable() {
        @Override
        public void run() {
            MediaController mc = mediaController;
            if (mc != null) {
                long pos = Math.max(0L, mc.getCurrentPosition());
                long dur = Math.max(0L, mc.getDuration());
                positionMs.setValue(pos);
                if (dur > 0L) {
                    durationMs.setValue(dur);
                }
                if (mc.isPlaying()) {
                    applyCrossfadeEnvelope(mc, pos, dur);
                    long now = System.currentTimeMillis();
                    if (now - lastPersistTimeMs > 5000L) {
                        lastPersistTimeMs = now;
                        persistCurrentPositionNow();
                    }
                    mainHandler.postDelayed(this, 200L);
                    return;
                }
            }
            mainHandler.postDelayed(this, 600L);
        }
    };

    private final Player.Listener controllerListener = new Player.Listener() {
        @Override
        public void onIsPlayingChanged(boolean playing) {
            isPlaying.setValue(playing);
            if (!playing) {
                persistCurrentPositionNow();
            }
        }

        @Override
        public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
            syncCurrentIndexFromController();
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                sleepTimerManager.notifyTrackTransitioned();
            }
            MediaController mc = mediaController;
            if (mc != null && crossfadeSec > 0 && mc.isPlaying()) {
                animateVolumeRamp(mc, 0.25f, 1.0f, 350L);
            }
            persistCurrentPositionNow();
        }

        @Override
        public void onRepeatModeChanged(int mode) {
            repeatMode.setValue(mode);
            queueManager.setRepeatMode(mode);
            persistCurrentPositionNow();
        }

        @Override
        public void onShuffleModeEnabledChanged(boolean shuffle) {
            shuffleEnabled.setValue(shuffle);
            queueManager.setShuffleEnabled(shuffle);
            persistCurrentPositionNow();
        }

        @Override
        public void onPlaybackParametersChanged(@NonNull PlaybackParameters parameters) {
            playbackSpeed.setValue(parameters.speed);
        }

        @Override
        public void onPlayerError(@NonNull PlaybackException error) {
            playbackError.setValue("Unable to play local audio file (" + error.getErrorCodeName() + ").");
        }
    };

    public PlaybackController(@NonNull Context context,
                              @NonNull AurumDatabase database,
                              @NonNull MusicRepository repository,
                              @NonNull SleepTimerManager sleepTimerManager) {
        this.appContext = context.getApplicationContext();
        this.repository = repository;
        this.artworkManager = ArtworkManager.getInstance(appContext);
        this.stateManager = new PlaybackStateManager(database);
        this.sleepTimerManager = sleepTimerManager;

        this.sleepTimerManager.setListener(stopPlayback -> {
            if (stopPlayback) {
                stopPlaybackExplicitly();
            } else {
                pause();
            }
        });
        mainHandler.post(() -> repository.observeSettings().observeForever(settingsObserver));
    }

    private void pushServicePrefs() {
        MediaController mc = mediaController;
        if (mc == null) return;
        Bundle args = new Bundle();
        args.putBoolean(MusicPlaybackService.EXTRA_PAUSE_ON_NOISY, pauseOnNoisy);
        args.putBoolean(MusicPlaybackService.EXTRA_GAPLESS, gaplessPlayback);
        args.putBoolean(MusicPlaybackService.EXTRA_SHAKE_TO_SKIP, shakeToSkip);
        mc.sendCustomCommand(
            new SessionCommand(MusicPlaybackService.ACTION_UPDATE_PLAYBACK_PREFS, Bundle.EMPTY),
            args
        );
    }

    private void applyCrossfadeEnvelope(@NonNull MediaController mc, long posMs, long durMs) {
        int cfSec = crossfadeSec;
        if (cfSec <= 0 || durMs <= cfSec * 1500L) {
            return;
        }
        long cfMs = cfSec * 1000L;
        long remaining = durMs - posMs;
        if (remaining > 0L && remaining <= cfMs && mc.hasNextMediaItem()) {
            float vol = Math.max(0.15f, Math.min(1.0f, (float) remaining / (float) cfMs));
            mc.setVolume(vol);
        } else if (posMs < Math.min(cfMs, 1500L)) {
            float vol = Math.max(0.25f, Math.min(1.0f, (float) posMs / 1500f));
            mc.setVolume(vol);
        } else {
            mc.setVolume(1.0f);
        }
    }

    private void animateVolumeRamp(@NonNull MediaController mc, float from, float to, long durationMs) {
        final int steps = 5;
        final long stepMs = Math.max(30L, durationMs / steps);
        for (int i = 0; i <= steps; i++) {
            final float frac = (float) i / steps;
            final float vol = from + (to - from) * frac;
            mainHandler.postDelayed(() -> {
                if (mediaController == mc) {
                    mc.setVolume(vol);
                }
            }, i * stepMs);
        }
    }

    public void connect() {
        if (controllerFuture != null) return;
        SessionToken token = new SessionToken(appContext, new ComponentName(appContext, MusicPlaybackService.class));
        controllerFuture = new MediaController.Builder(appContext, token).buildAsync();
        controllerFuture.addListener(() -> {
            try {
                MediaController controller = controllerFuture.get();
                mediaController = controller;
                controller.addListener(controllerListener);
                pushServicePrefs();
                mainHandler.removeCallbacks(positionPollRunnable);
                mainHandler.post(positionPollRunnable);
                restorePreviousSessionIfNeeded();
            } catch (Throwable t) {
                playbackError.postValue("Playback service unavailable.");
            }
        }, MoreExecutors.directExecutor());
    }

    public void disconnect() {
        mainHandler.removeCallbacks(positionPollRunnable);
        mainHandler.removeCallbacks(fadeOutPauseRunnable);
        if (mediaController != null) {
            mediaController.removeListener(controllerListener);
            mediaController = null;
        }
        if (controllerFuture != null) {
            MediaController.releaseFuture(controllerFuture);
            controllerFuture = null;
        }
    }

    private void restorePreviousSessionIfNeeded() {
        if (sessionRestored) return;
        sessionRestored = true;
        MediaController mc = mediaController;
        if (mc != null && mc.getMediaItemCount() > 0) {
            syncFromActiveController(mc);
            return;
        }
        executor.execute(() -> {
            UserSettingsEntity settings = repository.getSettingsOrDefaultSync();
            showNotificationArtwork = settings.showNotificationArtwork;
            fadeOnPlayPause = settings.fadeOnPlayPause;
            crossfadeSec = settings.crossfadeSec;
            pauseOnNoisy = settings.pauseOnNoisy;
            gaplessPlayback = settings.gaplessPlayback;
            shakeToSkip = settings.shakeToSkip;
            defaultPlaybackSpeed = settings.defaultPlaybackSpeed;

            PlaybackStateManager.RestoredSession restored = stateManager.restoreSessionSync(
                this::isLocalUriAccessible,
                settings.resumePosition,
                settings.rememberSpeed
            );
            if (restored == null || restored.songs.isEmpty()) return;

            float initialSpeed = settings.rememberSpeed ? restored.playbackSpeed : settings.defaultPlaybackSpeed;
            List<MediaItem> items = buildMediaItems(restored.songs);
            mainHandler.post(() -> {
                MediaController controller = mediaController;
                if (controller == null) return;
                pushServicePrefs();
                queueManager.setQueue(restored.songs, restored.queueIndex, restored.shuffleEnabled);
                queueManager.restoreHistoryFromCsv(restored.shuffleHistoryCsv);
                queueManager.setRepeatMode(restored.repeatMode);

                controller.setMediaItems(items, restored.queueIndex, restored.positionMs);
                controller.setRepeatMode(restored.repeatMode);
                controller.setShuffleModeEnabled(restored.shuffleEnabled);
                controller.setPlaybackParameters(new PlaybackParameters(initialSpeed, 1.0f));
                controller.prepare();

                publishQueueState();
                positionMs.setValue(restored.positionMs);
                repeatMode.setValue(restored.repeatMode);
                shuffleEnabled.setValue(restored.shuffleEnabled);
                playbackSpeed.setValue(initialSpeed);
                SongEntity active = queueManager.getCurrentSong();
                if (active != null) {
                    durationMs.setValue(active.durationMs);
                }
            });
        });
    }

    private void syncFromActiveController(@NonNull MediaController mc) {
        isPlaying.setValue(mc.isPlaying());
        repeatMode.setValue(mc.getRepeatMode());
        shuffleEnabled.setValue(mc.getShuffleModeEnabled());
        playbackSpeed.setValue(mc.getPlaybackParameters().speed);
        positionMs.setValue(Math.max(0L, mc.getCurrentPosition()));
        syncCurrentIndexFromController();
    }

    public void playSongs(@NonNull List<SongEntity> songs, int startIndex, boolean shuffle) {
        if (songs.isEmpty()) return;
        MediaController mc = mediaController;
        if (mc == null) {
            connect();
            mainHandler.postDelayed(() -> playSongs(songs, startIndex, shuffle), 250L);
            return;
        }
        int safeIndex = Math.max(0, Math.min(startIndex, songs.size() - 1));
        queueManager.setQueue(songs, safeIndex, shuffle);
        publishQueueState();

        executor.execute(() -> {
            List<MediaItem> items = buildMediaItems(songs);
            mainHandler.post(() -> {
                MediaController controller = mediaController;
                if (controller == null) return;
                controller.setVolume(fadeOnPlayPause ? 0.1f : 1.0f);
                controller.setShuffleModeEnabled(shuffle);
                controller.setMediaItems(items, safeIndex, 0L);
                controller.prepare();
                controller.play();
                if (fadeOnPlayPause) {
                    animateVolumeRamp(controller, 0.1f, 1.0f, 240L);
                }
                shuffleEnabled.setValue(shuffle);
                persistCurrentPositionNow();
            });
        });
    }

    public void playNext(@NonNull SongEntity song) {
        MediaController mc = mediaController;
        if (mc == null || queueManager.getQueueSnapshot().isEmpty()) {
            List<SongEntity> single = new ArrayList<>();
            single.add(song);
            playSongs(single, 0, false);
            return;
        }
        int insertIndex = queueManager.playNext(song);
        publishQueueState();
        executor.execute(() -> {
            MediaItem item = buildMediaItem(song);
            mainHandler.post(() -> {
                if (mediaController != null) {
                    mediaController.addMediaItem(insertIndex, item);
                    persistCurrentPositionNow();
                }
            });
        });
    }

    public void addToQueue(@NonNull SongEntity song) {
        MediaController mc = mediaController;
        if (mc == null || queueManager.getQueueSnapshot().isEmpty()) {
            List<SongEntity> single = new ArrayList<>();
            single.add(song);
            playSongs(single, 0, false);
            return;
        }
        queueManager.addToQueue(song);
        publishQueueState();
        executor.execute(() -> {
            MediaItem item = buildMediaItem(song);
            mainHandler.post(() -> {
                if (mediaController != null) {
                    mediaController.addMediaItem(item);
                    persistCurrentPositionNow();
                }
            });
        });
    }

    public void moveQueueItem(int fromIndex, int toIndex) {
        if (!queueManager.moveItem(fromIndex, toIndex)) return;
        publishQueueState();
        if (mediaController != null) {
            mediaController.moveMediaItem(fromIndex, toIndex);
        }
        persistCurrentPositionNow();
    }

    public void removeQueueItem(int index) {
        int prevCurrent = queueManager.getCurrentIndex();
        if (!queueManager.removeAt(index)) return;
        publishQueueState();
        if (mediaController != null) {
            mediaController.removeMediaItem(index);
            if (index == prevCurrent && mediaController.getMediaItemCount() == 0) {
                isPlaying.setValue(false);
            }
        }
        persistCurrentPositionNow();
    }

    public void clearUpcoming() {
        int currentIdx = queueManager.getCurrentIndex();
        int total = queueManager.getQueueSnapshot().size();
        if (currentIdx < 0 || currentIdx >= total - 1) return;
        queueManager.clearUpcoming();
        publishQueueState();
        if (mediaController != null) {
            mediaController.removeMediaItems(currentIdx + 1, total);
        }
        persistCurrentPositionNow();
    }

    public void jumpToQueueIndex(int index) {
        MediaController mc = mediaController;
        if (mc == null || index < 0 || index >= queueManager.getQueueSnapshot().size()) return;
        queueManager.setCurrentIndex(index);
        publishQueueState();
        mc.setVolume(1.0f);
        mc.seekTo(index, 0L);
        mc.prepare();
        mc.play();
    }

    public void togglePlayPause() {
        MediaController mc = mediaController;
        if (mc == null) return;
        mainHandler.removeCallbacks(fadeOutPauseRunnable);
        if (mc.isPlaying()) {
            pause();
        } else {
            if (mc.getPlaybackState() == Player.STATE_IDLE && mc.getMediaItemCount() > 0) {
                mc.prepare();
            }
            if (fadeOnPlayPause) {
                mc.setVolume(0.1f);
                mc.play();
                animateVolumeRamp(mc, 0.1f, 1.0f, 240L);
            } else {
                mc.setVolume(1.0f);
                mc.play();
            }
        }
    }

    public void pause() {
        MediaController mc = mediaController;
        if (mc != null && mc.isPlaying()) {
            mainHandler.removeCallbacks(fadeOutPauseRunnable);
            if (fadeOnPlayPause) {
                animateVolumeRamp(mc, 1.0f, 0.05f, 200L);
                mainHandler.postDelayed(fadeOutPauseRunnable, 210L);
            } else {
                mc.pause();
            }
        }
    }

    public void next() {
        if (mediaController != null) {
            mediaController.setVolume(1.0f);
            if (mediaController.hasNextMediaItem()) {
                mediaController.seekToNextMediaItem();
            } else if (mediaController.getRepeatMode() == Player.REPEAT_MODE_ALL && mediaController.getMediaItemCount() > 0) {
                mediaController.seekTo(0, 0L);
            }
        }
    }

    public void previous() {
        if (mediaController != null) {
            mediaController.setVolume(1.0f);
            if (mediaController.getCurrentPosition() > 3500L) {
                mediaController.seekTo(0L);
            } else if (mediaController.hasPreviousMediaItem()) {
                mediaController.seekToPreviousMediaItem();
            } else {
                mediaController.seekTo(0L);
            }
        }
    }

    public void seekTo(long posMs) {
        if (mediaController != null) {
            mediaController.seekTo(Math.max(0L, posMs));
            positionMs.setValue(Math.max(0L, posMs));
        }
    }

    public void toggleShuffle() {
        if (mediaController != null) {
            boolean next = !mediaController.getShuffleModeEnabled();
            mediaController.setShuffleModeEnabled(next);
        }
    }

    public void cycleRepeatMode() {
        if (mediaController == null) return;
        int current = mediaController.getRepeatMode();
        int next;
        if (current == Player.REPEAT_MODE_OFF) {
            next = Player.REPEAT_MODE_ALL;
        } else if (current == Player.REPEAT_MODE_ALL) {
            next = Player.REPEAT_MODE_ONE;
        } else {
            next = Player.REPEAT_MODE_OFF;
        }
        mediaController.setRepeatMode(next);
    }

    public void setPlaybackSpeed(float speed) {
        float clamped = Math.round(Math.max(0.50f, Math.min(2.00f, speed)) * 20f) / 20f;
        playbackSpeed.setValue(clamped);
        if (mediaController != null) {
            mediaController.setPlaybackParameters(new PlaybackParameters(clamped, 1.0f));
        }
        persistCurrentPositionNow();
    }

    public void stopPlaybackExplicitly() {
        persistCurrentPositionNow();
        sleepTimerManager.cancel();
        if (mediaController != null) {
            mediaController.sendCustomCommand(
                new SessionCommand(MusicPlaybackService.ACTION_STOP_PLAYBACK, Bundle.EMPTY),
                Bundle.EMPTY
            );
            mediaController.stop();
        }
        isPlaying.setValue(false);
    }

    public void persistCurrentPositionNow() {
        MediaController mc = mediaController;
        long pos = mc != null ? Math.max(0L, mc.getCurrentPosition()) : 0L;
        float speed = playbackSpeed.getValue() != null ? playbackSpeed.getValue() : defaultPlaybackSpeed;
        stateManager.saveStateAsync(queueManager, pos, speed);
    }

    public void clearPlaybackError() {
        playbackError.setValue(null);
    }

    private void syncCurrentIndexFromController() {
        MediaController mc = mediaController;
        if (mc == null) return;
        int idx = mc.getCurrentMediaItemIndex();
        List<SongEntity> q = queueManager.getQueueSnapshot();
        if (idx >= 0 && idx < q.size()) {
            queueManager.setCurrentIndex(idx);
            publishQueueState();
            long dur = mc.getDuration();
            durationMs.setValue(dur > 0 ? dur : q.get(idx).durationMs);
        }
    }

    private void publishQueueState() {
        queue.setValue(queueManager.getQueueSnapshot());
        currentQueueIndex.setValue(queueManager.getCurrentIndex());
        currentSong.setValue(queueManager.getCurrentSong());
    }

    @NonNull
    private List<MediaItem> buildMediaItems(@NonNull List<SongEntity> songs) {
        List<MediaItem> list = new ArrayList<>(songs.size());
        for (SongEntity s : songs) {
            list.add(buildMediaItem(s));
        }
        return list;
    }

    @NonNull
    private MediaItem buildMediaItem(@NonNull SongEntity song) {
        MediaMetadata.Builder metaBuilder = new MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album);

        if (showNotificationArtwork) {
            Bitmap bmp = artworkManager.loadBitmapSync(song.contentUri, song.albumId, 256);
            if (bmp != null) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos);
                metaBuilder.setArtworkData(baos.toByteArray(), MediaMetadata.PICTURE_TYPE_FRONT_COVER);
            }
        }

        return new MediaItem.Builder()
            .setMediaId(String.valueOf(song.songId))
            .setUri(Uri.parse(song.contentUri))
            .setMediaMetadata(metaBuilder.build())
            .build();
    }

    private boolean isLocalUriAccessible(@NonNull String contentUri) {
        try (AssetFileDescriptor afd = appContext.getContentResolver().openAssetFileDescriptor(Uri.parse(contentUri), "r")) {
            return afd != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public LiveData<SongEntity> observeCurrentSong() { return currentSong; }
    public LiveData<Boolean> observeIsPlaying() { return isPlaying; }
    public LiveData<Long> observePositionMs() { return positionMs; }
    public LiveData<Long> observeDurationMs() { return durationMs; }
    public LiveData<Integer> observeRepeatMode() { return repeatMode; }
    public LiveData<Boolean> observeShuffleEnabled() { return shuffleEnabled; }
    public LiveData<Float> observePlaybackSpeed() { return playbackSpeed; }
    public LiveData<List<SongEntity>> observeQueue() { return queue; }
    public LiveData<Integer> observeCurrentQueueIndex() { return currentQueueIndex; }
    public LiveData<String> observePlaybackError() { return playbackError; }
    @NonNull public QueueManager getQueueManager() { return queueManager; }
}
