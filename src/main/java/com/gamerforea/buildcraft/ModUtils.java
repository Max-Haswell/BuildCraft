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
