/**
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team http://www.mod-buildcraft.com
 *
 * The BuildCraft API is distributed under the terms of the MIT License. Please check the contents of the license, which
 * should be located as "LICENSE.API" in the BuildCraft source code distribution.
 */
package buildcraft.api.core;

import java.util.Arrays;

public final class JavaTools {

    private JavaTools() {}

    public static <T> T[] concat(T[] first, T[] second) {
        T[] result = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    public static int[] concat(int[] first, int[] second) {
        int[] result = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    public static float[] concat(float[] first, float[] second) {
        float[] result = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    public static String surroundWithQuotes(String stringToSurroundWithQuotes) {
        return String.format("\"%s\"", stringToSurroundWithQuotes);
    }

    public static String stripSurroundingQuotes(String stringToStripQuotes) {
        return stringToStripQuotes.replaceAll("^\"|\"$", "");
    }

    /**
     * Returns the enum constant with the given id, or {@code fallback} when the id is out of the valid range.
     * <p>
     * Ordinals and ids read from NBT, block metadata or network packets cannot be trusted: a single bad value used to
     * throw {@link ArrayIndexOutOfBoundsException}, which for example broke world loading.
     */
    public static <T extends Enum<T>> T enumFromId(Class<T> type, int id, T fallback) {
        T[] values = type.getEnumConstants();
        if (values == null || id < 0 || id >= values.length) {
            return fallback;
        }
        return values[id];
    }
}
