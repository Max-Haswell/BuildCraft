package buildcraft.core.lib.utils;

import java.util.Map;

import buildcraft.core.lib.network.ChannelHandler;
import buildcraft.core.lib.network.Packet;
import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public final class ThreadSafeUtils {

    private ThreadSafeUtils() {}

    /**
     * Builds a ready to send packet for the given channel. This is called from the BuildCraft packet sender thread, so
     * it must not touch the Netty pipeline: the discriminator of every registered packet class is published on the
     * channel as an attribute when the handler is added.
     */
    public static net.minecraft.network.Packet generatePacketFrom(Packet packet, FMLEmbeddedChannel channel) {
        Map<Class<? extends Packet>, Byte> discriminators = channel.attr(ChannelHandler.DISCRIMINATORS).get();
        Byte discriminator = discriminators == null ? null : discriminators.get(packet.getClass());

        if (discriminator == null) {
            throw new IllegalArgumentException(
                    "Packet class is not registered on this channel: " + packet.getClass().getName());
        }

        ByteBuf data = Unpooled.buffer();
        data.writeByte(discriminator);
        packet.writeData(data);
        return new FMLProxyPacket(data.copy(), channel.attr(NetworkRegistry.FML_CHANNEL).get());
    }
}
