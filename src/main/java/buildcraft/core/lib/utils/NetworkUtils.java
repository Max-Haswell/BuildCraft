package buildcraft.core.lib.utils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;

import buildcraft.api.core.BCLog;
import io.netty.buffer.ByteBuf;

public final class NetworkUtils {

    /**
     * Size limits for everything read from a network buffer. All lengths are supplied by the remote side, so they must
     * be validated before being used for an allocation.
     */
    private static final int MAX_STRING_BYTES = 64 * 1024;

    private static final int MAX_NBT_BYTES = 16 * 1024 * 1024;

    private static final int MAX_BYTE_ARRAY_BYTES = 64 * 1024 * 1024;

    private NetworkUtils() {}

    private static int readLength(ByteBuf data, String what, int max) {
        int length = data.readInt();
        if (length < 0 || length > max) {
            throw new IllegalArgumentException("Invalid " + what + " length " + length + " (allowed 0.." + max + ")");
        }
        if (data.readableBytes() < length) {
            throw new IllegalArgumentException(
                    "Truncated " + what + ": declared " + length + " bytes, only " + data.readableBytes() + " left");
        }
        return length;
    }

    public static void writeUTF(ByteBuf data, String str) {
        if (str == null) {
            data.writeInt(0);
            return;
        }
        byte[] b = str.getBytes(StandardCharsets.UTF_8);
        data.writeInt(b.length);
        data.writeBytes(b);
    }

    public static String readUTF(ByteBuf data) {
        int len = readLength(data, "string", MAX_STRING_BYTES);
        if (len == 0) {
            return "";
        }
        byte[] b = new byte[len];
        data.readBytes(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    public static void writeNBT(ByteBuf data, NBTTagCompound nbt) {
        try {
            byte[] compressed = CompressedStreamTools.compress(nbt);
            data.writeInt(compressed.length);
            data.writeBytes(compressed);
        } catch (IOException e) {
            BCLog.logger.error("Could not write NBT to a packet, sending an empty one instead", e);
            data.writeInt(0);
        }
    }

    public static NBTTagCompound readNBT(ByteBuf data) {
        int length = readLength(data, "nbt", MAX_NBT_BYTES);
        if (length == 0) {
            return null;
        }
        byte[] compressed = new byte[length];
        data.readBytes(compressed);
        try {
            return CompressedStreamTools.func_152457_a(compressed, NBTSizeTracker.field_152451_a);
        } catch (IOException e) {
            BCLog.logger.error("Could not read NBT from a packet", e);
            return null;
        }
    }

    public static void writeStack(ByteBuf data, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize < 0) {
            data.writeByte(0);
        } else {
            // ItemStacks generally shouldn't have a stackSize above 64,
            // so we use this "trick" to save bandwidth by storing it in the first byte.
            data.writeByte((MathUtils.clamp(stack.stackSize + 1, 0, 64) & 0x7F) | (stack.hasTagCompound() ? 128 : 0));
            data.writeShort(Item.getIdFromItem(stack.getItem()));
            data.writeShort(stack.getItemDamage());
            if (stack.hasTagCompound()) {
                writeNBT(data, stack.getTagCompound());
            }
        }
    }

    public static ItemStack readStack(ByteBuf data) {
        int flags = data.readUnsignedByte();
        if (flags == 0) {
            return null;
        } else {
            boolean hasCompound = (flags & 0x80) != 0;
            int stackSize = (flags & 0x7F) - 1;
            int itemId = data.readUnsignedShort();
            int itemDamage = data.readShort();
            ItemStack stack = new ItemStack(Item.getItemById(itemId), stackSize, itemDamage);
            if (hasCompound) {
                stack.setTagCompound(readNBT(data));
            }
            return stack;
        }
    }

    public static void writeByteArray(ByteBuf stream, byte[] data) {
        stream.writeInt(data.length);
        stream.writeBytes(data);
    }

    public static byte[] readByteArray(ByteBuf stream) {
        int length = readLength(stream, "byte array", MAX_BYTE_ARRAY_BYTES);
        byte[] data = new byte[length];
        stream.readBytes(data, 0, data.length);
        return data;
    }
}
