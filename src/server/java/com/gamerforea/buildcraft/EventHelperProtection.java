/*
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team
 * http://www.mod-buildcraft.com
 *
 * BuildCraft is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package com.gamerforea.buildcraft;

import com.gamerforea.eventhelper.fake.FakePlayerContainer;
import com.gamerforea.eventhelper.fake.FakePlayerContainerEntity;
import com.gamerforea.eventhelper.fake.FakePlayerContainerTileEntity;
import com.gamerforea.eventhelper.nexus.ModNexus;
import com.gamerforea.eventhelper.nexus.ModNexusFactory;
import com.gamerforea.eventhelper.nexus.NexusUtils;
import com.gamerforea.eventhelper.util.EventUtils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import javax.annotation.Nullable;

/**
 * Server flavor of {@link Protection}: all checks are forwarded to real Bukkit events
 * (BlockBreakEvent / EntityDamageByEntityEvent / PlayerInteractEvent) through EventHelper.
 */
@ModNexus(name = "BuildCraft", uuid = "77456a1f-b9f9-3f84-8863-ddef5b8e2209")
public final class EventHelperProtection implements Protection.Provider
{
	public static final ModNexusFactory NEXUS_FACTORY = NexusUtils.getFactory(EventHelperProtection.class);

	@Override
	public boolean cantBreak(EntityPlayer player, int x, int y, int z)
	{
		return EventUtils.cantBreak(player, x, y, z);
	}

	@Override
	public boolean cantDamage(EntityPlayer player, Entity entity)
	{
		return EventUtils.cantDamage(player, entity);
	}

	@Override
	public boolean cantInteract(EntityPlayer player, @Nullable ItemStack stack, int x, int y, int z, ForgeDirection side)
	{
		return EventUtils.cantInteract(player, stack, x, y, z, side == null ? ForgeDirection.UNKNOWN : side);
	}

	@Override
	public Protection.FakeOwner forTile(TileEntity tile)
	{
		return new ContainerOwner(new FakePlayerContainerTileEntity(NEXUS_FACTORY.getProfile(), tile));
	}

	@Override
	public Protection.FakeOwner forEntity(Entity entity)
	{
		return new ContainerOwner(new FakePlayerContainerEntity(NEXUS_FACTORY.getProfile(), entity));
	}

	@Override
	@Nullable
	public EntityPlayer modFake(World world)
	{
		return NEXUS_FACTORY.getFake(world);
	}

	/**
	 * Adapter around EventHelper's container.
	 * <p>
	 * The important difference to the old code: when no owner is known the action is
	 * denied instead of being silently attributed to the "BuildCraft" mod fake player.
	 */
	private static final class ContainerOwner implements Protection.FakeOwner
	{
		private final FakePlayerContainer container;

		private ContainerOwner(FakePlayerContainer container)
		{
			this.container = container;
		}

		@Override
		public boolean hasOwner()
		{
			return this.container.getProfile() != null;
		}

		@Override
		@Nullable
		public EntityPlayer get()
		{
			return this.container.get();
		}

		@Override
		@Nullable
		public EntityPlayer getPlayer()
		{
			return this.container.getPlayer();
		}

		@Override
		public void setOwner(@Nullable EntityLivingBase entity)
		{
			this.container.setProfile(entity);
		}

		@Override
		public boolean cantBreak(int x, int y, int z)
		{
			if (!this.hasOwner())
				return Protection.denyUnattributed(x, y, z);
			return this.container.cantBreak(x, y, z);
		}

		@Override
		public boolean cantDamage(Entity entity)
		{
			if (!this.hasOwner())
				return Protection.denyUnattributed(MathHelper.floor_double(entity.posX),
						MathHelper.floor_double(entity.posY), MathHelper.floor_double(entity.posZ));
			return this.container.cantDamage(entity);
		}

		@Override
		public void writeToNBT(NBTTagCompound nbt)
		{
			this.container.writeToNBT(nbt);
		}

		@Override
		public void readFromNBT(NBTTagCompound nbt)
		{
			this.container.readFromNBT(nbt);
		}
	}
}
