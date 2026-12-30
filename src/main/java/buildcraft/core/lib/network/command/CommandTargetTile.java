/**
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team http://www.mod-buildcraft.com
 * <p/>
 * BuildCraft is distributed under the terms of the Minecraft Mod Public License 1.0, or MMPL. Please check the contents
 * of the license located in http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package buildcraft.core.lib.network.command;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import buildcraft.api.core.BCLog;
import io.netty.buffer.ByteBuf;

public class CommandTargetTile extends CommandTarget {

    /**
     * A player may only run commands on tiles that are close to them. This prevents a client from using the command
     * protocol to drive machines anywhere in the world (a forged packet used to accept arbitrary coordinates).
     */
    private static final double MAX_DISTANCE_SQ = 64.0 * 64.0;

    @Override
    public Class<?> getHandledClass() {
        return TileEntity.class;
    }

    @Override
    public void write(ByteBuf data, Object target) {
        TileEntity tile = (TileEntity) target;
        data.writeInt(tile.xCoord);
        data.writeShort(tile.yCoord);
        data.writeInt(tile.zCoord);
    }

    @Override
    public ICommandReceiver handle(EntityPlayer player, ByteBuf data, World world) {
        int posX = data.readInt();
        int posY = data.readShort();
        int posZ = data.readInt();
        if (player == null || world == null) {
            return null;
        }
        if (player.getDistanceSq(posX + 0.5D, posY + 0.5D, posZ + 0.5D) > MAX_DISTANCE_SQ) {
            BCLog.logger.warn(
                    "Ignored command from {} for out-of-range tile at {}, {}, {}",
                    player.getGameProfile().getName(),
                    posX,
                    posY,
                    posZ);
            return null;
        }
        if (world.blockExists(posX, posY, posZ)) {
            TileEntity tile = world.getTileEntity(posX, posY, posZ);
            if (tile instanceof ICommandReceiver) {
                return (ICommandReceiver) tile;
            }
        }
        return null;
    }
}
