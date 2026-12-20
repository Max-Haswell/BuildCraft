/*
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team
 * http://www.mod-buildcraft.com
 *
 * BuildCraft is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package com.gamerforea.buildcraft;

import cpw.mods.fml.common.registry.GameData;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Item/block blacklist that does not depend on any external library.
 * The textual format is compatible with the one used by the previous releases:
 * <pre>
 *   minecraft:chest        - any metadata
 *   minecraft:wool@14      - only metadata 14
 * </pre>
 */
public final class ItemBlockList
{
	private static final int ANY_META = -1;

	private final Set<String> raw = new LinkedHashSet<>();
	private Map<String, Set<Integer>> itemCache;
	private Map<String, Set<Integer>> blockCache;

	public void setRaw(Collection<String> values)
	{
		this.raw.clear();
		for (String value : values)
			if (value != null && !value.trim().isEmpty())
				this.raw.add(value.trim());
		this.invalidate();
	}

	public Set<String> getRaw()
	{
		return Collections.unmodifiableSet(this.raw);
	}

	public boolean isEmpty()
	{
		return this.raw.isEmpty();
	}

	public void invalidate()
	{
		this.itemCache = null;
		this.blockCache = null;
	}

	public boolean contains(@Nullable ItemStack stack)
	{
		return stack != null && stack.getItem() != null && this.contains(stack.getItem(), stack.getItemDamage());
	}

	public boolean contains(Item item, int meta)
	{
		if (this.raw.isEmpty() || item == null)
			return false;

		if (item instanceof ItemBlock)
		{
			Block block = ((ItemBlock) item).field_150939_a;
			if (block != null && block != Blocks.air && this.contains(block, meta))
				return true;
		}

		String name = GameData.getItemRegistry().getNameForObject(item);
		return name != null && matches(this.items().get(name), meta);
	}

	public boolean contains(Block block, int meta)
	{
		if (this.raw.isEmpty() || block == null || block == Blocks.air)
			return false;

		String name = GameData.getBlockRegistry().getNameForObject(block);
		return name != null && matches(this.blocks().get(name), meta);
	}

	private static boolean matches(@Nullable Set<Integer> metas, int meta)
	{
		return metas != null && (metas.contains(ANY_META) || metas.contains(meta));
	}

	private Map<String, Set<Integer>> items()
	{
		Map<String, Set<Integer>> cache = this.itemCache;
		if (cache == null)
			this.itemCache = cache = this.parse(true);
		return cache;
	}

	private Map<String, Set<Integer>> blocks()
	{
		Map<String, Set<Integer>> cache = this.blockCache;
		if (cache == null)
			this.blockCache = cache = this.parse(false);
		return cache;
	}

	private Map<String, Set<Integer>> parse(boolean items)
	{
		Map<String, Set<Integer>> result = new HashMap<>();

		for (String entry : this.raw)
		{
			String name = entry;
			int meta = ANY_META;
			int separator = entry.indexOf('@');
			if (separator > 0)
			{
				name = entry.substring(0, separator).trim();
				meta = parseMeta(entry.substring(separator + 1).trim());
			}

			// Entries from the documentation sample ("modid:block_name@meta") are not real
			// registries names; skip them silently instead of warning on every start (the list
			// is parsed twice - once for items, once for blocks).
			if (name.startsWith("modid:"))
				continue;

			boolean known = items ? GameData.getItemRegistry().getObject(name) != null : GameData.getBlockRegistry().getObject(name) != null;
			if (!known)
			{
				if (items)
					Protection.LOGGER.warn("Entry '{}' from config was not found, it is ignored", name);
				continue;
			}

			Set<Integer> metas = result.get(name);
			if (metas == null)
				result.put(name, metas = new LinkedHashSet<>());
			metas.add(meta);
		}

		return result;
	}

	private static int parseMeta(String value)
	{
		try
		{
			return Integer.parseInt(value);
		}
		catch (NumberFormatException ignored)
		{
			return ANY_META;
		}
	}
}
