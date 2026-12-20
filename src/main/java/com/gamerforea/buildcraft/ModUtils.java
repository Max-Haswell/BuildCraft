/*
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team
 * http://www.mod-buildcraft.com
 *
 * BuildCraft is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package com.gamerforea.buildcraft;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Flavor-neutral helpers. Nothing here references EventHelper: the real fake players are
 * provided by {@link Protection}.
 */
public final class ModUtils
{
	/**
	 * Player that is currently performing a builder action. Needed because blueprint
	 * schematics have no reference to the machine that places them.
	 */
	public static final ThreadLocal<EntityPlayer> CURRENT_PLAYER = new ThreadLocal<>();

	private ModUtils()
	{
	}

	/**
	 * Reports the environment BuildCraft runs in instead of the stock 18-line "Cauldron has
	 * been detected, we do not support you" banner.
	 * <p>
	 * That banner is printed whenever {@code org.spigotmc.SpigotConfig} is on the classpath,
	 * i.e. on every Cauldron/Thermos/Magma/… fork — including custom cores such as
	 * HaswellCore. For this build the text is doubly wrong: it targets exactly those
	 * servers, and it blames "Cauldron" even when the core is a different fork. So by default
	 * only one line with the real server name is printed; the old banner can be brought back
	 * with {@code other.cauldronBanner = true}.
	 */
	public static void logServer()
	{
		if (EventConfig.cauldronBanner)
		{
			Protection.LOGGER.warn("############################################");
			Protection.LOGGER.warn("#  Hybrid server detected (Cauldron-like). #");
			Protection.LOGGER.warn("#  BuildCraft-FakePlayers is built for such  #");
			Protection.LOGGER.warn("#  servers; region protection goes through #");
			Protection.LOGGER.warn("#  EventHelper. See README if anything is  #");
			Protection.LOGGER.warn("#  not working as described.               #");
			Protection.LOGGER.warn("############################################");
			return;
		}

		String brand = serverBrand();
		Protection.LOGGER.info("[FakePlayers] Hybrid server detected{} — {}",
				brand == null ? "" : ": " + brand,
				Protection.enabled() ? "region protection through EventHelper is active"
						: "client flavor installed, region protection is disabled");
	}

	/**
	 * Asks Bukkit for the server name without linking against it: the common code must stay
	 * loadable on a plain client, so everything goes through reflection.
	 *
	 * @return e.g. {@code "HaswellCore git-HaswellCore-1.7.10-…"}, or {@code null} outside
	 *         of a hybrid server
	 */
	@Nullable
	public static String serverBrand()
	{
		try
		{
			Class<?> bukkit = Class.forName("org.bukkit.Bukkit");
			Object server = bukkit.getMethod("getServer").invoke(null);
			if (server == null)
				return null;

			String name = String.valueOf(server.getClass().getMethod("getName").invoke(server));
			String version = String.valueOf(server.getClass().getMethod("getVersion").invoke(server));
			if ("null".equals(name))
				return null;

			return version == null || "null".equals(version) || version.equals(name) ? name : name + " " + version;
		}
		catch (Throwable ignored)
		{
			return null;
		}
	}

	@Nullable
	public static EntityPlayer getModFake(World world)
	{
		return Protection.modFake(world);
	}

	/**
	 * Removes every item stack stored inside the given NBT structure.
	 * <p>
	 * Unlike the previous implementation (which wrote {@code id=0, Count=0, Damage=0} into
	 * the tag) item compounds are now dropped completely: an emptied compound is resolved
	 * to {@code null} by {@code ItemStack.loadItemStackFromNBT}, while the old "zeroed"
	 * tags produced warnings and broken stacks in some mods.
	 */
	public static void removeItems(@Nullable NBTBase currentNbt)
	{
		if (currentNbt == null)
			return;

		int id = currentNbt.getId();
		if (id == Constants.NBT.TAG_COMPOUND)
		{
			NBTTagCompound nbt = (NBTTagCompound) currentNbt;
			if (nbt.hasNoTags() || isItemStack(nbt))
			{
				clear(nbt);
				return;
			}

			// copy the key set: removeTag() mutates the underlying map
			for (String key : keys(nbt))
			{
				NBTBase subNbt = nbt.getTag(key);
				if (subNbt == null)
					continue;

				int subId = subNbt.getId();
				if (subId == Constants.NBT.TAG_COMPOUND)
				{
					if (isItemStack((NBTTagCompound) subNbt))
						nbt.removeTag(key);
					else
						removeItems(subNbt);
				}
				else if (subId == Constants.NBT.TAG_LIST)
					removeItems(subNbt);
			}
		}
		else if (id == Constants.NBT.TAG_LIST)
		{
			NBTTagList list = (NBTTagList) currentNbt;
			if (list.tagCount() <= 0 || list.func_150303_d() != Constants.NBT.TAG_COMPOUND)
				return;

			for (int i = 0; i < list.tagCount(); i++)
			{
				NBTTagCompound entry = list.getCompoundTagAt(i);
				if (entry != null)
					removeItems(entry);
			}
		}
	}

	private static List<String> keys(NBTTagCompound nbt)
	{
		return new ArrayList<String>(nbt.func_150296_c());
	}

	private static boolean isItemStack(NBTTagCompound nbt)
	{
		return nbt.hasKey("id", Constants.NBT.TAG_SHORT) && nbt.hasKey("Count", Constants.NBT.TAG_BYTE) && nbt.hasKey("Damage", Constants.NBT.TAG_SHORT);
	}

	private static void clear(NBTTagCompound nbt)
	{
		for (String key : keys(nbt))
			nbt.removeTag(key);
	}
}
