/*
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team
 * http://www.mod-buildcraft.com
 *
 * BuildCraft is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package com.gamerforea.buildcraft;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Flavor-neutral facade for every protection (Bukkit event) hook used by the patch.
 * <p>
 * The <b>server</b> flavor installs an implementation backed by EventHelper
 * ({@code com.gamerforea.buildcraft.EventHelperProtection}), the <b>client</b> flavor
 * never installs anything, so every check degrades to "allowed" and BuildCraft keeps
 * working in single player / on a plain client without EventHelper present.
 * <p>
 * No class in the common source set references EventHelper directly: that is what makes
 * the client build possible.
 */
public final class Protection
{
	public static final Logger LOGGER = LogManager.getLogger("BuildCraftFakePlayers");

	/** Owner ("fake player") handle attached to every machine, pipe and robot. */
	public interface FakeOwner
	{
		/**
		 * @return {@code true} if a real owner is known for this object.
		 *         <p>
		 *         This must be checked before {@link #get()} is used to perform a world
		 *         changing action: {@link #get()} falls back to the generic {@code [BuildCraft]}
		 *         fake player, and protection plugins treat that player as trusted, so an
		 *         action performed "as" it silently bypasses region protection.
		 */
		boolean hasOwner();

		/** Player that performs the action: the real owner, or a fake player standing in for it. */
		@Nullable
		EntityPlayer get();

		/** Fake player used for tool simulation (break speed / drops), may be {@code null}. */
		@Nullable
		EntityPlayer getPlayer();

		/** Remember who placed the object (persisted in NBT by the caller). */
		void setOwner(@Nullable EntityLivingBase entity);

		/** @return {@code true} if the action must be cancelled */
		boolean cantBreak(int x, int y, int z);

		/** @return {@code true} if the damage must be cancelled */
		boolean cantDamage(Entity entity);

		void writeToNBT(NBTTagCompound nbt);

		void readFromNBT(NBTTagCompound nbt);
	}

	/** Implemented by the server flavor only. */
	public interface Provider
	{
		boolean cantBreak(EntityPlayer player, int x, int y, int z);

		boolean cantDamage(EntityPlayer player, Entity entity);

		boolean cantInteract(EntityPlayer player, @Nullable ItemStack stack, int x, int y, int z, ForgeDirection side);

		FakeOwner forTile(TileEntity tile);

		FakeOwner forEntity(Entity entity);

		@Nullable
		EntityPlayer modFake(World world);
	}

	private static final FakeOwner NOOP_OWNER = new NoopOwner();
	private static final AtomicLong LAST_WARN = new AtomicLong();

	private static volatile Provider provider;

	private Protection()
	{
	}

	/** @return {@code true} when protection checks are actually performed (server flavor) */
	public static boolean enabled()
	{
		return provider != null;
	}

	public static void install(@Nullable Provider newProvider)
	{
		provider = newProvider;
	}

	public static FakeOwner owner(TileEntity tile)
	{
		Provider p = provider;
		return p == null ? NOOP_OWNER : p.forTile(tile);
	}

	public static FakeOwner owner(Entity entity)
	{
		Provider p = provider;
		return p == null ? NOOP_OWNER : p.forEntity(entity);
	}

	@Nullable
	public static EntityPlayer modFake(World world)
	{
		Provider p = provider;
		return p == null ? null : p.modFake(world);
	}

	public static boolean cantBreak(@Nullable EntityPlayer player, int x, int y, int z)
	{
		Provider p = provider;
		if (p == null)
			return false;
		if (player == null)
			return denyUnattributed(x, y, z);
		return p.cantBreak(player, x, y, z);
	}

	public static boolean cantBreak(@Nullable EntityPlayer player, double x, double y, double z)
	{
		return cantBreak(player, floor(x), floor(y), floor(z));
	}

	public static boolean cantDamage(@Nullable EntityPlayer player, Entity entity)
	{
		Provider p = provider;
		if (p == null)
			return false;
		if (player == null)
			return denyUnattributed(floor(entity.posX), floor(entity.posY), floor(entity.posZ));
		return p.cantDamage(player, entity);
	}

	public static boolean cantInteract(@Nullable EntityPlayer player, @Nullable ItemStack stack, int x, int y, int z, ForgeDirection side)
	{
		Provider p = provider;
		if (p == null)
			return false;
		if (player == null)
			return denyUnattributed(x, y, z);
		return p.cantInteract(player, stack, x, y, z, side);
	}

	/**
	 * Fail-closed decision for objects without a known owner (world generated machines,
	 * machines placed by other mods, objects saved by an older version of the patch).
	 * Controlled by {@code other.protection.denyUnattributedAction}.
	 */
	static boolean denyUnattributed(int x, int y, int z)
	{
		if (!EventConfig.protectionDenyUnattributed)
			return false;

		long now = System.currentTimeMillis();
		long last = LAST_WARN.get();
		if (now - last > 30000L && LAST_WARN.compareAndSet(last, now))
			LOGGER.warn("BuildCraft machine without a known owner tried to modify the world at [{}, {}, {}]. "
					+ "Action denied (other.protection.denyUnattributedAction = true).", x, y, z);
		return true;
	}

	private static int floor(double value)
	{
		int i = (int) value;
		return value < i ? i - 1 : i;
	}

	private static final class NoopOwner implements FakeOwner
	{
		@Override
		public boolean hasOwner()
		{
			return false;
		}

		@Override
		@Nullable
		public EntityPlayer get()
		{
			return null;
		}

		@Override
		@Nullable
		public EntityPlayer getPlayer()
		{
			return null;
		}

		@Override
		public void setOwner(@Nullable EntityLivingBase entity)
		{
		}

		@Override
		public boolean cantBreak(int x, int y, int z)
		{
			return false;
		}

		@Override
		public boolean cantDamage(Entity entity)
		{
			return false;
		}

		@Override
		public void writeToNBT(NBTTagCompound nbt)
		{
		}

		@Override
		public void readFromNBT(NBTTagCompound nbt)
		{
		}
	}
}
