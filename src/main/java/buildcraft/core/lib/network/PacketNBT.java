/**
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team http://www.mod-buildcraft.com
 * <p/>
 * BuildCraft is distributed under the terms of the Minecraft Mod Public License 1.0, or MMPL. Please check the contents
 * of the license located in http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package buildcraft.core.lib.network;

import java.io.IOException;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;

import buildcraft.api.core.BCLog;
import io.netty.buffer.ByteBuf;

public class PacketNBT extends PacketCoordinates {

    /**
     * Sanity limit for NBT read from the network. Anything bigger is rejected instead of being allocated.
     */
    private static final int MAX_NBT_BYTES = 16 * 1024 * 1024;

    private NBTTagCompound nbttagcompound;

    public PacketNBT() {}

    public PacketNBT(int id, NBTTagCompound nbttagcompound, int xCoord, int yCoord, int zCoord) {
        super(id, xCoord, yCoord, zCoord);
        this.nbttagcompound = nbttagcompound;
    }

    @Override
    public void writeData(ByteBuf data) {
        super.writeData(data);

        if (nbttagcompound == null) {
            data.writeInt(0);
            return;
        }

        byte[] compressed;
        try {
            compressed = CompressedStreamTools.compress(nbttagcompound);
        } catch (IOException e) {
            BCLog.logger.error("Could not compress NBT for a packet, sending an empty one instead", e);
            data.writeInt(0);
            return;
        }

        if (compressed.length > MAX_NBT_BYTES) {
            // Writing the length as a short used to silently truncate the payload and corrupt the packet.
            BCLog.logger.error(
                    "Refusing to send NBT of {} bytes (limit {}); sending an empty one instead",
                    compressed.length,
                    MAX_NBT_BYTES);
            data.writeInt(0);
            return;
        }

        data.writeInt(compressed.length);
        data.writeBytes(compressed);
    }

    @Override
    public void readData(ByteBuf data) {
        super.readData(data);

        int length = data.readInt();
        if (length < 0 || length > MAX_NBT_BYTES || data.readableBytes() < length) {
            throw new IllegalArgumentException(
                    "Invalid NBT payload length " + length + " (buffer has " + data.readableBytes() + " bytes)");
        }
        if (length == 0) {
            this.nbttagcompound = null;
            return;
        }

        byte[] compressed = new byte[length];
        data.readBytes(compressed);

        try {
            this.nbttagcompound = CompressedStreamTools.func_152457_a(compressed, NBTSizeTracker.field_152451_a);
        } catch (IOException e) {
            BCLog.logger.error("Could not read NBT from a packet", e);
        }
    }

    public NBTTagCompound getTagCompound() {
        return this.nbttagcompound;
    }
}
