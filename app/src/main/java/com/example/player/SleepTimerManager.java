package com.example.player;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Sleep timer supporting fixed/custom durations and End-of-Track trigger.
 */
public class SleepTimerManager {

    public static class SleepTimerState {
        public final boolean active;
        public final boolean endOfTrack;
        public final long remainingMs;
        public final boolean stopPlayback;

        public SleepTimerState(boolean active, boolean endOfTrack, long remainingMs, boolean stopPlayback) {
            this.active = active;
            this.endOfTrack = endOfTrack;
            this.remainingMs = remainingMs;
            this.stopPlayback = stopPlayback;
        }
    }

    public interface TimerExpiredListener {
        void onTimerExpired(boolean stopPlayback);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MutableLiveData<SleepTimerState> state = new MutableLiveData<>(
        new SleepTimerState(false, false, 0L, true)
    );
    private long endElapsedMs = 0L;
    private boolean endOfTrack = false;
    private boolean stopPlayback = true;
    @Nullable
    private TimerExpiredListener listener;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (endOfTrack) return;
            long remaining = endElapsedMs - android.os.SystemClock.elapsedRealtime();
            if (remaining <= 0L) {
                boolean shouldStop = stopPlayback;
                cancel();
                if (listener != null) {
                    listener.onTimerExpired(shouldStop);
                }
            } else {
                state.setValue(new SleepTimerState(true, false, remaining, stopPlayback));
                handler.postDelayed(this, 1000L);
            }
        }
    };

    public void setListener(@Nullable TimerExpiredListener listener) {
        this.listener = listener;
    }

    public LiveData<SleepTimerState> observeState() {
        return state;
    }

    public void startMinutes(int minutes, boolean stopPlaybackOnFinish) {
        handler.removeCallbacks(tickRunnable);
        this.endOfTrack = false;
        this.stopPlayback = stopPlaybackOnFinish;
        long durationMs = Math.max(1, minutes) * 60_000L;
        this.endElapsedMs = android.os.SystemClock.elapsedRealtime() + durationMs;
        state.setValue(new SleepTimerState(true, false, durationMs, stopPlaybackOnFinish));
        handler.postDelayed(tickRunnable, 1000L);
    }

    public void startEndOfTrack(boolean stopPlaybackOnFinish) {
        handler.removeCallbacks(tickRunnable);
        this.endOfTrack = true;
        this.stopPlayback = stopPlaybackOnFinish;
        state.setValue(new SleepTimerState(true, true, 0L, stopPlaybackOnFinish));
    }

    public void notifyTrackTransitioned() {
        if (endOfTrack) {
            boolean shouldStop = stopPlayback;
            cancel();
            if (listener != null) {
                listener.onTimerExpired(shouldStop);
            }
        }
    }

    public void cancel() {
        handler.removeCallbacks(tickRunnable);
        endOfTrack = false;
        endElapsedMs = 0L;
        state.setValue(new SleepTimerState(false, false, 0L, stopPlayback));
    }

    public boolean isEndOfTrackActive() {
        return endOfTrack;
    }
}
