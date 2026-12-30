package buildcraft.core.tablet.manager;

import buildcraft.api.core.BCLog;
import buildcraft.core.tablet.TabletClient;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

public class TabletManagerClient {

    public static final TabletManagerClient INSTANCE = new TabletManagerClient();

    private TabletClient currentTablet;
    private TabletThread currentTabletThread;
    private Thread currentThread;

    public synchronized TabletThread get() {
        if (currentTabletThread == null || !currentTabletThread.isRunning()) {
            currentTablet = new TabletClient();
            currentTabletThread = new TabletThread(currentTablet);
            currentThread = new Thread(currentTabletThread, "BuildCraft tablet (client)");
            currentThread.setDaemon(true);
            currentThread.start();
        }
        return currentTabletThread;
    }

    public synchronized boolean isActive() {
        return currentTabletThread != null && currentTabletThread.isRunning();
    }

    public void onServerStopping() {
        stopTablet();
    }

    @SubscribeEvent
    public void playerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        stopTablet();
    }

    private synchronized void stopTablet() {
        if (currentTabletThread != null) {
            currentTabletThread.stop();
            currentTabletThread = null;
        }

        if (currentThread != null) {
            currentThread.interrupt();
            currentThread = null;
        }

        if (currentTablet != null) {
            BCLog.logger.debug("Stopped the client tablet");
            currentTablet = null;
        }
    }
}
