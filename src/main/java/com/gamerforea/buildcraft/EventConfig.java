/*
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team
 * http://www.mod-buildcraft.com
 *
 * BuildCraft is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package com.gamerforea.buildcraft;

import com.google.common.collect.Sets;
import cpw.mods.fml.common.Loader;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Config of the patch.
 * <p>
 * Previously this class was driven by EventHelper's annotation processor, which made the
 * whole patch impossible to run without EventHelper. It now uses a plain Forge
 * {@link Configuration}, so the client build has a working config too.
 * <p>
 * File location and section names are kept compatible with the old version
 * ({@code config/Events/BuildCraft.cfg}) and old keys are migrated automatically.
 */
public final class EventConfig
{
	private static final String CATEGORY_BLACKLISTS = "blacklists";
	private static final String CATEGORY_OTHER = "other";
	private static final String CATEGORY_OTHER_BUILDER = CATEGORY_OTHER + "." + "builder";
	private static final String CATEGORY_OTHER_LASER = CATEGORY_OTHER + "." + "laser";
	private static final String CATEGORY_OTHER_PROTECTION = CATEGORY_OTHER + "." + "protection";
	private static final String CATEGORY_PERFORMANCE = "performance";
	private static final String OLD_CATEGORY = Configuration.CATEGORY_GENERAL;

	// No sample entry here: the file is generated with comments, and a placeholder such as
	// "modid:block_name@meta" only produced a "not found" warning on every server start.
	private static final List<String> DEFAULT_AUTO_CRAFT_BLACKLIST = Collections.singletonList("minecraft:bedrock");

	public static final ItemBlockList autoCraftBlackList = new ItemBlockList();
	public static final Set<String> builderNbtTagBlackList = Sets.newHashSet();

	public static boolean builderNbtDebug;
	public static boolean builderNbtDisable;
	public static boolean builderRemoveItems;

	public static int maxRecievedLaserEnergyPerTick;
	public static int maxLaserEnergyPerTick = 40;

	public static boolean networkFix = true;

	/** Maximum size (in bytes) of an NBT payload accepted from a client. */
	public static int maxPacketNbtSize = 262144;

	/** Stock BuildCraft's "Cauldron detected" banner. Off by default: see ModUtils#logServer. */
	public static boolean cauldronBanner;

	public static boolean pumpFullQueueCheck;

	/** Deny world modifications of machines that have no known owner (fail closed). */
	public static boolean protectionDenyUnattributed = true;

	/** How many ticks a positive region check may be cached for hot loops (0 = never cache). */
	public static int protectionCacheTicks = 20;

	private static Configuration config;

	private EventConfig()
	{
	}

	public static void init()
	{
		if (config == null)
		{
			File dir = new File(Loader.instance().getConfigDir(), "Events");
			config = new Configuration(new File(dir, "BuildCraft.cfg"));
		}
		load();
	}

	public static synchronized void load()
	{
		Configuration cfg = config;
		if (cfg == null)
			return;

		try
		{
			cfg.load();

			Property autoCraft = cfg.get(CATEGORY_BLACKLISTS, "autoCraft", DEFAULT_AUTO_CRAFT_BLACKLIST.toArray(new String[0]),
					"Чёрный список предметов для автокрафта");
			migrate(cfg, "autoCraftBlackList", autoCraft);
			autoCraftBlackList.setRaw(Arrays.asList(autoCraft.getStringList()));

			Property builderNbtTag = cfg.get(CATEGORY_BLACKLISTS, "builderNbtTag", new String[0],
					"Чёрный список NBT тэгов для строителя (поддерживается путь вида tag/subTag/leafTag)");
			migrate(cfg, "builderNbtTagBlackList", builderNbtTag);
			builderNbtTagBlackList.clear();
			builderNbtTagBlackList.addAll(Arrays.asList(builderNbtTag.getStringList()));

			builderNbtDebug = readBoolean(cfg, CATEGORY_OTHER_BUILDER, "nbtDebug", "Вывод NBT тайлов для Строителя", builderNbtDebug, "builderNbtDebug");
			builderNbtDisable = readBoolean(cfg, CATEGORY_OTHER_BUILDER, "nbtDisable", "Выключить перенос NBT тайлов для Строителя", builderNbtDisable, "builderNbtDisable");
			builderRemoveItems = readBoolean(cfg, CATEGORY_OTHER_BUILDER, "removeItems", "Включить удаление предметов из NBT тайлов и мобов для Строителя", builderRemoveItems, "builderRemoveItems");

			maxRecievedLaserEnergyPerTick = readInt(cfg, CATEGORY_OTHER_LASER, "maxRecievedEnergyPerTick",
					"Максимальное количество энергии, принимаемое Сборочным столом в тик (0 - без ограничений)",
					maxRecievedLaserEnergyPerTick, 0, Integer.MAX_VALUE, "maxRecievedLaserEnergyPerTick");
			maxLaserEnergyPerTick = readInt(cfg, CATEGORY_OTHER_LASER, "maxEnergyPerTick",
					"Максимальное количество энергии, передаваемое Лазером в тик",
					maxLaserEnergyPerTick, 1, Integer.MAX_VALUE, "maxLaserEnergyPerTick");

			networkFix = readBoolean(cfg, CATEGORY_OTHER, "networkFix", "Фикс уязвимостей с пакетами", networkFix, null);
			maxPacketNbtSize = readInt(cfg, CATEGORY_OTHER, "maxPacketNbtSize",
					"Максимальный размер NBT (в байтах), принимаемого от клиента (защита от исчерпания памяти)",
					maxPacketNbtSize, 1024, 16777216, null);

			cauldronBanner = readBoolean(cfg, CATEGORY_OTHER, "cauldronBanner",
					"Показывать предупреждение BuildCraft о работе на гибридном (Bukkit/Spigot) сервере. false - только одна строка с названием ядра",
					cauldronBanner, null);

			protectionDenyUnattributed = readBoolean(cfg, CATEGORY_OTHER_PROTECTION, "denyUnattributedAction",
					"Запрещать машинам без известного владельца изменять мир (fail-closed). false - такие машины работают от имени BuildCraft",
					protectionDenyUnattributed, null);

			protectionCacheTicks = readInt(cfg, CATEGORY_PERFORMANCE, "protectionCacheTicks",
					"Сколько тиков можно переиспользовать результат проверки региона в горячих циклах (0 - не кешировать)",
					protectionCacheTicks, 0, 1200, null);

			pumpFullQueueCheck = readBoolean(cfg, CATEGORY_PERFORMANCE, "pumpFullQueueCheck",
					"Проверка всех известных координат жидкостей помпой вместо перестройки очереди (может повысить производительность)",
					pumpFullQueueCheck, null);
		}
		catch (Throwable throwable)
		{
			Protection.LOGGER.error("Failed to load BuildCraft patch config", throwable);
		}
		finally
		{
			if (cfg.hasChanged())
				cfg.save();
		}
	}

	private static boolean readBoolean(Configuration cfg, String category, String name, String comment, boolean defaultValue, String oldName)
	{
		Property property = cfg.get(category, name, defaultValue, comment);
		migrate(cfg, oldName, property);
		return property.getBoolean();
	}

	private static int readInt(Configuration cfg, String category, String name, String comment, int defaultValue, int min, int max, String oldName)
	{
		Property property = cfg.get(category, name, defaultValue, comment, min, max);
		migrate(cfg, oldName, property);
		return property.getInt();
	}

	/**
	 * Moves a value from the old (pre-7.1.23-patch-2) location {@code general.<oldName>}
	 * to the current one. The old key is removed after a successful migration.
	 */
	private static void migrate(Configuration cfg, String oldName, Property target)
	{
		if (oldName == null || target.wasRead() || !cfg.hasKey(OLD_CATEGORY, oldName))
			return;

		Property old = cfg.get(OLD_CATEGORY, oldName, target.getString(), "");
		if (old.wasRead())
		{
			target.set(old.getString());
			Protection.LOGGER.info("Migrated old config key {}.{}", OLD_CATEGORY, oldName);
		}
		cfg.getCategory(OLD_CATEGORY).remove(oldName);
	}
}
