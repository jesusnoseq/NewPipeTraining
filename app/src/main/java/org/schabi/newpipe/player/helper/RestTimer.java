package org.schabi.newpipe.player.helper;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Countdown of the rest between two training sets. Videos in the main player can only be played
 * while it is running. It measures real time, so it is not affected by pausing or buffering.
 * <p>
 * There is one instance per process, so that the countdown survives activity recreation (e.g.
 * rotation) and can be started before the player service exists. Only use it on the main thread.
 */
public final class RestTimer {
    private static final long TICK_MILLIS = 1000;

    @Nullable
    private static RestTimer instance;

    private final LongSupplier clock;
    private final Scheduler scheduler;
    private final Runnable tick = this::onTick;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private boolean active = false; // true until listeners have been told the countdown finished
    private long endMillis;
    private int selectedMinutes;

    @VisibleForTesting
    RestTimer(@NonNull final LongSupplier clock, @NonNull final Scheduler scheduler) {
        this.clock = clock;
        this.scheduler = scheduler;
    }

    @NonNull
    public static synchronized RestTimer getInstance() {
        if (instance == null) {
            final Handler handler = new Handler(Looper.getMainLooper());
            instance = new RestTimer(SystemClock::elapsedRealtime, new Scheduler() {
                @Override
                public void schedule(@NonNull final Runnable runnable, final long delayMillis) {
                    handler.postDelayed(runnable, delayMillis);
                }

                @Override
                public void cancel(@NonNull final Runnable runnable) {
                    handler.removeCallbacks(runnable);
                }
            });
        }
        return instance;
    }

    /**
     * Starts the countdown, replacing the current one if there is any.
     *
     * @param minutes how long the rest lasts
     */
    public void start(final int minutes) {
        scheduler.cancel(tick);
        selectedMinutes = minutes;
        endMillis = clock.getAsLong() + TimeUnit.MINUTES.toMillis(minutes);
        active = true;
        onTick();
    }

    public boolean isRunning() {
        return getRemainingMillis() > 0;
    }

    public long getRemainingMillis() {
        return active ? Math.max(0, endMillis - clock.getAsLong()) : 0;
    }

    /**
     * @return the duration of the running countdown, or 0 if there is none
     */
    public int getSelectedMinutes() {
        return isRunning() ? selectedMinutes : 0;
    }

    public void addListener(@NonNull final Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(@NonNull final Listener listener) {
        listeners.remove(listener);
    }

    private void onTick() {
        final long remaining = getRemainingMillis();
        if (remaining > 0) {
            // wake up exactly when the number of remaining seconds changes
            final long untilNextSecond = remaining % TICK_MILLIS;
            scheduler.schedule(tick, untilNextSecond == 0 ? TICK_MILLIS : untilNextSecond);
            listeners.forEach(Listener::onRestTimerTick);
        } else {
            active = false;
            listeners.forEach(Listener::onRestTimerFinished);
        }
    }

    public interface Listener {
        /** Called when the countdown starts, and then every second while it is running. */
        default void onRestTimerTick() {
        }

        /** Called once when the countdown reaches zero. */
        void onRestTimerFinished();
    }

    @VisibleForTesting
    interface Scheduler {
        void schedule(@NonNull Runnable runnable, long delayMillis);

        void cancel(@NonNull Runnable runnable);
    }
}
