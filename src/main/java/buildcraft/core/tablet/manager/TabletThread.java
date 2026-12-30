package buildcraft.core.tablet.manager;

import buildcraft.api.core.BCLog;
import buildcraft.core.tablet.TabletBase;

/**
 * Runs the logic of a single tablet in its own thread. The tablet itself is ticked at (roughly) 20 tps, driven by
 * {@link #tick(float)} calls coming from the game thread, so a stuck tablet program cannot block the server thread.
 */
public class TabletThread implements Runnable {

    /** Never let the accumulated time grow without bound if the worker cannot keep up. */
    private static final float MAX_PENDING_TICKS = 1.0F;

    private static final long IDLE_SLEEP_MS = 5L;

    private final TabletBase tablet;

    private long begunTickDate;
    private volatile long lastTickReceivedDate;
    private volatile float ticksLeft = 0.0F;
    private volatile boolean isRunning = true;

    public TabletThread(TabletBase tablet) {
        this.tablet = tablet;
        lastTickReceivedDate = begunTickDate = System.currentTimeMillis();
    }

    public TabletBase getTablet() {
        return tablet;
    }

    public boolean isRunning() {
        return isRunning;
    }

    @Override
    public void run() {
        while (isRunning) {
            final float ticks = ticksLeft;
            if (ticks > 0.0F) {
                begunTickDate = System.currentTimeMillis();
                try {
                    tablet.tick(ticks);
                } catch (Exception e) {
                    // A broken tablet program must not silently kill the worker thread.
                    BCLog.logger.error("Tablet tick failed, stopping this tablet", e);
                    isRunning = false;
                    break;
                }

                float timeElapsed = (float) (System.currentTimeMillis() - begunTickDate) / 1000.0F;
                if (timeElapsed > 0) {
                    ticksLeft = Math.max(0.0F, ticks - timeElapsed);
                }
            } else {
                try {
                    Thread.sleep(IDLE_SLEEP_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    /**
     * Requests a cooperative shutdown. The owning manager must also interrupt the worker thread so that an idle
     * {@link Thread#sleep(long)} returns immediately. {@code Thread.stop()} used to be called here, which could tear
     * the tablet state apart mid-tick.
     */
    public void stop() {
        isRunning = false;
    }

    public void tick(float time) {
        final float ticks = ticksLeft;
        ticksLeft = Math.min(ticks + time, MAX_PENDING_TICKS);
        lastTickReceivedDate = System.currentTimeMillis();
    }
}
