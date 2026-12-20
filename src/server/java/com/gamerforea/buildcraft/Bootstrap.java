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

	/**
	 * BuildCraft 7.2.x no longer shades {@code cofh.api} into its jar (7.1.x did), so the
	 * energy interfaces have to come from CoFH Core. Without it the first BuildCraft tile
	 * that implements {@code IEnergyHandler} dies with a bare {@code NoClassDefFoundError}.
	 */
	private static void requireCoFH()
	{
		try
		{
			Class.forName("cofh.api.energy.IEnergyHandler", false, Bootstrap.class.getClassLoader());
		}
		catch (ClassNotFoundException ignored)
		{
			throw new IllegalStateException("BuildCraft 7.2.x needs the CoFH Core mod (cofh.api), "
					+ "but it is not installed! Add CoFH Core to mods/, or use the 7.1.23 build.");
		}
	}


	public static void init()
	{
		if (FMLCommonHandler.instance().getSide().isClient())
			throw new IllegalStateException("The BuildCraft server build (FakePlayers) cannot be used on a client! "
					+ "Use the -client jar (BuildCraft-v<GTNH version>-GTNH-v<N>-client.jar) on the client, "
					+ "and the -server jar only on a (hybrid) server together with the EventHelper mod.");

		if (!Loader.isModLoaded(EVENT_HELPER))
			throw new IllegalStateException("BuildCraft server build (FakePlayers) requires the " + EVENT_HELPER + " mod, "
					+ "but it is not loaded! Install https://github.com/Max-Haswell/EventHelper or use the -client build.");

		requireCoFH();

		EventConfig.init();
		Protection.install(new EventHelperProtection());

		Protection.LOGGER.info("BuildCraft server flavor enabled: region protection through {}{}",
				EVENT_HELPER, EventConfig.protectionDenyUnattributed ? ", unattributed machines are denied" : "");
	}
}
