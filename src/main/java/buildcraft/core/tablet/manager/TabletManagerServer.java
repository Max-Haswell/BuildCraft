package buildcraft.core.tablet.manager;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import net.minecraft.entity.player.EntityPlayer;

import buildcraft.api.core.BCLog;
import buildcraft.core.tablet.TabletServer;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Keeps one tablet per player. Both the network threads (packet handling) and the server thread (ticking, logout)
 * touch this map, so it has to be concurrent and every worker thread has to be shut down cooperatively.
 */
public class TabletManagerServer {

    public static final TabletManagerServer INSTANCE = new TabletManagerServer();

    private final ConcurrentMap<EntityPlayer, TabletThread> tablets = new ConcurrentHashMap<>();
    private final ConcurrentMap<EntityPlayer, Thread> workers = new ConcurrentHashMap<>();

    public TabletThread getIfPresent(EntityPlayer player) {
        return tablets.get(player);
    }

    public TabletServer get(EntityPlayer player) {
        TabletThread tabletThread = tablets.get(player);

        if (tabletThread == null) {
            TabletThread created = new TabletThread(new TabletServer(player));

            // putIfAbsent: two network threads may race for the same player.
            tabletThread = tablets.putIfAbsent(player, created);
            if (tabletThread == null) {
                tabletThread = created;
                Thread worker = new Thread(created, "BuildCraft tablet (" + player.getCommandSenderName() + ")");
                worker.setDaemon(true);
                workers.put(player, worker);
                worker.start();
            }
        }

        return (TabletServer) tabletThread.getTablet();
    }

    public void onServerStopping() {
        for (Map.Entry<EntityPlayer, TabletThread> entry : tablets.entrySet()) {
            stop(entry.getKey());
        }
        tablets.clear();
        workers.clear();
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        for (TabletThread thread : tablets.values()) {
            thread.tick(0.05F);
        }
    }

    @SubscribeEvent
    public void playerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        stop(event.player);
    }

    private void stop(EntityPlayer player) {
        TabletThread thread = tablets.remove(player);
        if (thread != null) {
            thread.stop();
        }

        Thread worker = workers.remove(player);
        if (worker != null) {
            worker.interrupt();
        }

        if (thread != null || worker != null) {
            BCLog.logger.debug("Stopped the tablet of {}", player.getCommandSenderName());
        }
    }
}
