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
 * Client flavor entry point: no EventHelper, no Bukkit, no protection checks.
 * <p>
 * All the fixes that do not need a Bukkit server (dupe fixes, crash fixes, config,
 * performance options) keep working, machines simply act as the stock BuildCraft fake
 * player.
 */
public final class Bootstrap
{
	private static final String CLIENT_BUILD_MARKER = "client";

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
		if (FMLCommonHandler.instance().getSide().isServer())
			Protection.LOGGER.error("BuildCraft client build ('{}') was installed on a dedicated server! "
					+ "Region protection (WorldGuard/GriefPrevention) is NOT active - use the server build instead.", CLIENT_BUILD_MARKER);

		if (Loader.isModLoaded("EventHelper"))
			Protection.LOGGER.warn("EventHelper is installed but the BuildCraft client build cannot use it. Use the server build to get protection support.");

		requireCoFH();

		EventConfig.init();
	}
}
