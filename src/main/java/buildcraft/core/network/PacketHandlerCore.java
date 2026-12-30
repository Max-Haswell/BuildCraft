package buildcraft.core.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.INetHandler;

import buildcraft.api.core.BCLog;
import buildcraft.core.lib.network.Packet;
import buildcraft.core.lib.network.PacketHandler;
import buildcraft.core.proxy.CoreProxy;
import buildcraft.core.tablet.PacketTabletMessage;
import buildcraft.core.tablet.TabletBase;
import buildcraft.core.tablet.manager.TabletManagerClient;
import buildcraft.core.tablet.manager.TabletManagerServer;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.relauncher.Side;
import io.netty.channel.ChannelHandlerContext;

public class PacketHandlerCore extends PacketHandler {

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Packet packet) {
        super.channelRead0(ctx, packet);

        INetHandler netHandler = ctx.channel().attr(NetworkRegistry.NET_HANDLER).get();
        EntityPlayer player = netHandler == null ? null : CoreProxy.proxy.getPlayerFromNetHandler(netHandler);
        if (player == null || player.worldObj == null) {
            return;
        }

        if (packet.getID() == PacketIds.TABLET_MESSAGE) {
            // CHANNEL_SOURCE is the side of *this* channel: when we are the client the message comes from the
            // server and has to drive the tablet GUI, and vice versa. The check used to be inverted.
            if (ctx.channel().attr(NetworkRegistry.CHANNEL_SOURCE).get() == Side.CLIENT) {
                handleTabletClient((PacketTabletMessage) packet);
            } else {
                handleTabletServer(player, (PacketTabletMessage) packet);
            }
        }
    }

    private void handleTabletClient(PacketTabletMessage packet) {
        // Only accept tablet messages while a client tablet is actually running (i.e. the GUI was opened).
        if (!TabletManagerClient.INSTANCE.isActive()) {
            return;
        }

        TabletBase tablet = TabletManagerClient.INSTANCE.get().getTablet();
        if (tablet != null) {
            tablet.receiveMessage(packet.getTag());
        }
    }

    private void handleTabletServer(EntityPlayer player, PacketTabletMessage packet) {
        // The tablet is created when the item is used, so a message without a tablet is forged.
        if (TabletManagerServer.INSTANCE.getIfPresent(player) == null) {
            BCLog.logger.debug("Ignored a tablet message from {} (no tablet in use)", player.getCommandSenderName());
            return;
        }

        TabletBase tablet = TabletManagerServer.INSTANCE.get(player);
        if (tablet != null) {
            tablet.receiveMessage(packet.getTag());
        }
    }
}
