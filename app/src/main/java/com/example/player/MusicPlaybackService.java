package com.example.player;

import android.app.PendingIntent;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.CommandButton;
import androidx.media3.session.DefaultMediaNotificationProvider;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;

import com.example.AurumApplication;
import com.example.MainActivity;
import com.example.R;
import com.example.equalizer.EqualizerManager;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

/**
 * Single owner of the ExoPlayer instance and Media3 MediaSession.
 * Handles background playback, audio focus, headset unplugging, Shake-to-Skip sensor,
 * notification sync, and explicit Stop Playback teardown.
 */
public class MusicPlaybackService extends MediaSessionService implements SensorEventListener {

    public static final String ACTION_STOP_PLAYBACK = "com.example.aurum.ACTION_STOP_PLAYBACK";
    public static final String ACTION_UPDATE_PLAYBACK_PREFS = "com.example.aurum.ACTION_UPDATE_PLAYBACK_PREFS";
    public static final String EXTRA_OPEN_NOW_PLAYING = "extra_open_now_playing";
    public static final String EXTRA_PAUSE_ON_NOISY = "extra_pause_on_noisy";
    public static final String EXTRA_GAPLESS = "extra_gapless";
    public static final String EXTRA_SHAKE_TO_SKIP = "extra_shake_to_skip";

    private ExoPlayer player;
    private MediaSession mediaSession;
    private EqualizerManager equalizerManager;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private boolean shakeToSkipEnabled = false;
    private boolean sensorRegistered = false;
    private long lastShakeMs = 0L;

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onAudioSessionIdChanged(int audioSessionId) {
            if (equalizerManager != null) {
                equalizerManager.attachToAudioSession(audioSessionId);
            }
        }

        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            updateShakeSensorRegistration();
        }

        @Override
        public void onPlayerError(@NonNull PlaybackException error) {
            if (player != null && player.hasNextMediaItem()) {
                player.seekToNextMediaItem();
                player.prepare();
            }
        }
    };

    @OptIn(markerClass = UnstableApi.class)
    @Override
    public void onCreate() {
        super.onCreate();
        AurumApplication app = (AurumApplication) getApplication();
        equalizerManager = app.getEqualizerManager();
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }

        AudioAttributes audioAttributes = new AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build();

        player = new ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build();

        player.addListener(playerListener);

        if (player.getAudioSessionId() != C.AUDIO_SESSION_ID_UNSET) {
            equalizerManager.attachToAudioSession(player.getAudioSessionId());
        }

        Intent launchIntent = new Intent(this, MainActivity.class);
        launchIntent.putExtra(EXTRA_OPEN_NOW_PLAYING, true);
        PendingIntent sessionActivity = PendingIntent.getActivity(
            this,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        SessionCommand stopCommand = new SessionCommand(ACTION_STOP_PLAYBACK, Bundle.EMPTY);
        SessionCommand updatePrefsCommand = new SessionCommand(ACTION_UPDATE_PLAYBACK_PREFS, Bundle.EMPTY);
        CommandButton stopButton = new CommandButton.Builder(CommandButton.ICON_STOP)
            .setDisplayName(getString(R.string.stop_playback))
            .setSessionCommand(stopCommand)
            .build();

        mediaSession = new MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setMediaButtonPreferences(ImmutableList.of(stopButton))
            .setCallback(new MediaSession.Callback() {
                @NonNull
                @Override
                public MediaSession.ConnectionResult onConnect(
                    @NonNull MediaSession session,
                    @NonNull MediaSession.ControllerInfo controller) {
                    var sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                        .buildUpon()
                        .add(stopCommand)
                        .add(updatePrefsCommand)
                        .build();
                    return new MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .build();
                }

                @NonNull
                @Override
                public ListenableFuture<SessionResult> onCustomCommand(
                    @NonNull MediaSession session,
                    @NonNull MediaSession.ControllerInfo controller,
                    @NonNull SessionCommand customCommand,
                    @NonNull Bundle args) {
                    if (ACTION_STOP_PLAYBACK.equals(customCommand.customAction)) {
                        stopPlaybackAndShutdown();
                        return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                    } else if (ACTION_UPDATE_PLAYBACK_PREFS.equals(customCommand.customAction)) {
                        applyPlaybackPrefs(args);
                        return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                    }
                    return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED));
                }
            })
            .build();

        DefaultMediaNotificationProvider notificationProvider =
            new DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("aurum_music_playback")
                .setChannelName(R.string.app_name)
                .build();
        notificationProvider.setSmallIcon(R.drawable.ic_music_note_gold);
        setMediaNotificationProvider(notificationProvider);
    }

    private void applyPlaybackPrefs(@NonNull Bundle args) {
        boolean pauseOnNoisy = args.getBoolean(EXTRA_PAUSE_ON_NOISY, true);
        boolean gapless = args.getBoolean(EXTRA_GAPLESS, true);
        shakeToSkipEnabled = args.getBoolean(EXTRA_SHAKE_TO_SKIP, false);
        if (player != null) {
            player.setHandleAudioBecomingNoisy(pauseOnNoisy);
            player.setPauseAtEndOfMediaItems(!gapless);
        }
        updateShakeSensorRegistration();
    }

    private void updateShakeSensorRegistration() {
        boolean shouldListen = shakeToSkipEnabled && player != null && player.isPlaying()
            && sensorManager != null && accelerometer != null;
        if (shouldListen && !sensorRegistered) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
            sensorRegistered = true;
        } else if (!shouldListen && sensorRegistered && sensorManager != null) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!shakeToSkipEnabled || event == null || event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        float gX = event.values[0] / SensorManager.GRAVITY_EARTH;
        float gY = event.values[1] / SensorManager.GRAVITY_EARTH;
        float gZ = event.values[2] / SensorManager.GRAVITY_EARTH;
        double gForce = Math.sqrt(gX * gX + gY * gY + gZ * gZ);
        if (gForce > 2.45) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastShakeMs > 1200L) {
                lastShakeMs = now;
                if (player != null && player.isPlaying()) {
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem();
                    } else if (player.getRepeatMode() == Player.REPEAT_MODE_ALL && player.getMediaItemCount() > 0) {
                        player.seekTo(0, 0L);
                    }
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    public void stopPlaybackAndShutdown() {
        if (player != null) {
            AurumApplication app = (AurumApplication) getApplication();
            app.getPlaybackController().persistCurrentPositionNow();
            player.stop();
            player.clearMediaItems();
        }
        updateShakeSensorRegistration();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Nullable
    @Override
    public MediaSession onGetSession(@NonNull MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onTaskRemoved(@Nullable Intent rootIntent) {
        if (player == null || !player.getPlayWhenReady() || player.getPlaybackState() == Player.STATE_IDLE) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        if (sensorRegistered && sensorManager != null) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
        }
        if (equalizerManager != null) {
            equalizerManager.release();
        }
        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }
        if (player != null) {
            player.removeListener(playerListener);
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
