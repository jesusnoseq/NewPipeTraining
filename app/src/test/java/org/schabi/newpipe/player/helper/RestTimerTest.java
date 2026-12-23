package org.schabi.newpipe.player.helper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;

import org.junit.Before;
import org.junit.Test;

public class RestTimerTest {
    private long now = 5_000;
    private Runnable pending;
    private long pendingAt;
    private int ticks;
    private int finished;
    private RestTimer timer;

    @Before
    public void setUp() {
        timer = new RestTimer(() -> now, new RestTimer.Scheduler() {
            @Override
            public void schedule(@NonNull final Runnable runnable, final long delayMillis) {
                pending = runnable;
                pendingAt = now + delayMillis;
            }

            @Override
            public void cancel(@NonNull final Runnable runnable) {
                pending = null;
            }
        });
        timer.addListener(new RestTimer.Listener() {
            @Override
            public void onRestTimerTick() {
                ticks++;
            }

            @Override
            public void onRestTimerFinished() {
                finished++;
            }
        });
    }

    private void advance(final long millis) {
        final long target = now + millis;
        while (pending != null && pendingAt <= target) {
            final Runnable runnable = pending;
            pending = null;
            now = pendingAt;
            runnable.run();
        }
        now = target;
    }

    @Test
    public void notRunningInitially() {
        assertFalse(timer.isRunning());
        assertEquals(0, timer.getRemainingMillis());
        assertEquals(0, timer.getSelectedMinutes());
    }

    @Test
    public void countsDownAndFinishesOnce() {
        timer.start(1);
        assertEquals(1, timer.getSelectedMinutes());
        advance(18_000);
        assertEquals(42_000, timer.getRemainingMillis());
        advance(41_999);
        assertTrue(timer.isRunning());
        assertEquals(0, finished);
        advance(1);
        assertFalse(timer.isRunning());
        assertEquals(60, ticks);
        advance(120_000);
        assertEquals(1, finished);
    }

    @Test
    public void restartReplacesCountdown() {
        timer.start(1);
        advance(30_500);
        timer.start(3);
        assertEquals(3, timer.getSelectedMinutes());
        assertEquals(180_000, timer.getRemainingMillis());
        advance(179_999);
        assertEquals(0, finished);
        advance(1);
        assertEquals(1, finished);
    }

    @Test
    public void lateTickDoesNotExtendRest() {
        timer.start(2);
        now += 120_000; // no tick was delivered in the meantime
        assertFalse(timer.isRunning());
        assertEquals(0, timer.getSelectedMinutes());
        pending.run();
        assertEquals(1, finished);
    }
}
