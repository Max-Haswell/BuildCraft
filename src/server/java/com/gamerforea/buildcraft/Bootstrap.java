/*
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team
 * http://www.mod-buildcraft.com
 *
 * BuildCraft is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package com.gamerforea.buildcraft;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;

/**
 * Server flavor entry point.
 * <p>
 * Fails fast with a readable message when the required environment is missing: the patched
 * classes reference EventHelper directly, so a missing (or side-stripped) EventHelper would
 * otherwise end in an obscure {@code NoClassDefFoundError} somewhere in the middle of the
 * pre-init phase.
 */
public final class Bootstrap
{
	/** EventHelper is {@code @SideOnly(Side.SERVER)} and lives on hybrid (Bukkit) servers only. */
	private static final String EVENT_HELPER = "EventHelper";

	private Bootstrap()
	{
	}

	public static void init()
	{
		if (FMLCommonHandler.instance().getSide().isClient())
			throw new IllegalStateException("BuildCraft server build (FakePlayers) cannot be used on a client! "
					+ "Use BuildCraft-FakePlayers-<version>-client.jar for the client and the -server jar only on a "
					+ "(hybrid) server together with the EventHelper mod.");

		if (!Loader.isModLoaded(EVENT_HELPER))
			throw new IllegalStateException("BuildCraft server build (FakePlayers) requires the " + EVENT_HELPER + " mod, "
					+ "but it is not loaded! Install https://github.com/gamerforEA/EventHelper or use the -client build.");

		EventConfig.init();
		Protection.install(new EventHelperProtection());

		Protection.LOGGER.info("BuildCraft server flavor enabled: region protection through {}{}",
				EVENT_HELPER, EventConfig.protectionDenyUnattributed ? ", unattributed machines are denied" : "");
	}
}
