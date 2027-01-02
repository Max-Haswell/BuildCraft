/**
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team http://www.mod-buildcraft.com
 * <p/>
 * BuildCraft is distributed under the terms of the Minecraft Mod Public License 1.0, or MMPL. Please check the contents
 * of the license located in http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package buildcraft.factory;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

import net.minecraftforge.fluids.Fluid;

import buildcraft.api.core.BCLog;

public class PumpDimensionList {

    private List<Entry> entries;

    public PumpDimensionList(String string) {
        entries = new LinkedList<>();

        if (string == null) {
            BCLog.logger.warn("pumping.controlList is missing, pumps will not pump anything");
            entries = new ArrayList<>();
            return;
        }

        for (String entryString : string.trim().split(",")) {
            Entry e = parseEntry(entryString);
            if (e != null) {
                // Entries are checked in order, and the *last* entry of the config wins
                entries.add(0, e);
            }
        }

        if (entries.isEmpty()) {
            BCLog.logger.warn("pumping.controlList contains no valid entry, pumps will not pump anything");
        }

        entries = new ArrayList<>(entries);
    }

    /**
     * Parses a single "&lt;+|-&gt;/&lt;dimension&gt;/&lt;fluid&gt;" entry. A malformed entry is logged and skipped
     * instead of throwing: this runs from the config loading code, so an exception here would break config loading.
     *
     * @return the parsed entry, or null if the entry is malformed
     */
    private static Entry parseEntry(String entryString) {
        String trimmed = entryString.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        Entry e = new Entry();

        if (trimmed.startsWith("+/")) {
            e.isWhitelist = true;
        } else if (trimmed.startsWith("-/")) {
            e.isWhitelist = false;
        } else {
            BCLog.logger.warn(
                    "Ignoring malformed pumping.controlList entry '" + entryString + "' (must start with +/ or -/)");
            return null;
        }

        String secondString = trimmed.substring(2);
        int i = secondString.indexOf('/');

        if (i < 0) {
            BCLog.logger.warn(
                    "Ignoring malformed pumping.controlList entry '" + entryString + "' (missing second /)");
            return null;
        }

        String dimIDString = secondString.substring(0, i).trim();

        if ("*".equals(dimIDString)) {
            e.matchAnyDim = true;
        } else {
            try {
                e.dimID = Integer.parseInt(dimIDString);
            } catch (NumberFormatException ex) {
                BCLog.logger.warn(
                        "Ignoring malformed pumping.controlList entry '" + entryString + "' ('" + dimIDString
                                + "' is not a dimension ID)");
                return null;
            }
        }

        e.fluidName = secondString.substring(i + 1).trim().toLowerCase(Locale.ENGLISH);

        if (e.fluidName.isEmpty()) {
            BCLog.logger.warn(
                    "Ignoring malformed pumping.controlList entry '" + entryString + "' (the fluid name is empty)");
            return null;
        }

        if (e.fluidName.equals("*")) {
            e.matchAnyFluid = true;
        }

        return e;
    }

    private static class Entry {

        boolean isWhitelist;
        String fluidName;
        int dimID;
        boolean matchAnyFluid;
        boolean matchAnyDim;

        boolean matches(Fluid fluid, int dim) {
            if (!matchAnyFluid) {
                if (!fluid.getName().equals(fluidName)) {
                    return false;
                }
            }

            if (!matchAnyDim && dimID != dim) {
                return false;
            }

            return true;
        }
    }

    public boolean isFluidAllowed(Fluid fluid, int dim) {
        for (Entry e : entries) {
            if (e.matches(fluid, dim)) {
                return e.isWhitelist;
            }
        }
        return false;
    }
}
