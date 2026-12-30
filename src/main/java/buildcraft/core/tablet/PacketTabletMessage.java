package buildcraft.core.tablet;

import java.io.IOException;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;

import buildcraft.api.core.BCLog;
import buildcraft.core.lib.network.Packet;
import buildcraft.core.network.PacketIds;
import io.netty.buffer.ByteBuf;

public class PacketTabletMessage extends Packet {

    private NBTTagCompound tag;

    public PacketTabletMessage() {
        tag = new NBTTagCompound();
    }

    public PacketTabletMessage(NBTTagCompound tag) {
        this.tag = tag;
    }

    @Override
    public int getID() {
        return PacketIds.TABLET_MESSAGE;
    }

    public NBTTagCompound getTag() {
        return tag;
    }

    @Override
    public void readData(ByteBuf data) {
        int length = data.readUnsignedShort();
        if (length == 0 || data.readableBytes() < length) {
            BCLog.logger.warn("Ignored malformed tablet message ({} bytes declared)", length);
            return;
        }

        byte[] compressed = new byte[length];
        data.readBytes(compressed);

        try {
            this.tag = CompressedStreamTools.func_152457_a(compressed, NBTSizeTracker.field_152451_a);
        } catch (IOException e) {
            BCLog.logger.error("Could not read a tablet message", e);
        }
    }

    @Override
    public void writeData(ByteBuf data) {
        byte[] compressed;
        try {
            compressed = CompressedStreamTools.compress(tag);
        } catch (IOException e) {
            BCLog.logger.error("Could not compress a tablet message", e);
            data.writeShort(0);
            return;
        }

        if (compressed.length > 65535) {
            // writeShort would silently truncate the payload and corrupt the packet.
            BCLog.logger.error(
                    "Refusing to send a tablet message of {} bytes (the packet format allows 65535); dropping it",
                    compressed.length);
            data.writeShort(0);
            return;
        }

        data.writeShort(compressed.length);
        data.writeBytes(compressed);
    }
}
