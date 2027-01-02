/**
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team http://www.mod-buildcraft.com
 *
 * The BuildCraft API is distributed under the terms of the MIT License. Please check the contents of the license, which
 * should be located as "LICENSE.API" in the BuildCraft source code distribution.
 */
package buildcraft.api.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class BCLog {

    public static final Logger logger = LogManager.getLogger("BuildCraft");

    /** Last time each throttled message was written, keyed by the caller supplied key. */
    private static final Map<String, Long> throttledTimes = new ConcurrentHashMap<>();
    public static final long DEFAULT_THROTTLE_MS = 60_000L;

    private BCLog() {}

    /**
     * Writes a warning at most once per {@code intervalMs} for the given key.
     * <p>
     * Some messages come from code that runs thousands of times per tick (a broken pipe event handler, a client
     * spamming GUI packets, a glitched travelling item) and a single broken state must not be able to fill the log
     * file and the disk.
     *
     * @return true if the message was written, false if it was suppressed
     */
    public static boolean logThrottledWarn(String key, String message, long intervalMs) {
        return logThrottled(key, Level.WARN, message, null, intervalMs);
    }

    /** See {@link #logThrottledWarn(String, String, long)}. */
    public static boolean logThrottledError(String key, String message, Throwable error, long intervalMs) {
        return logThrottled(key, Level.ERROR, message, error, intervalMs);
    }

    private static boolean logThrottled(String key, Level level, String message, Throwable error, long intervalMs) {
        long now = System.currentTimeMillis();
        Long last = throttledTimes.get(key);

        if (last != null && now - last < intervalMs) {
            return false;
        }

        throttledTimes.put(key, now);

        if (error != null) {
            logger.log(level, message, error);
        } else {
            logger.log(level, message);
        }

        return true;
    }

    @Deprecated
    public static void logErrorAPI(String mod, Throwable error, Class<?> classFile) {
        logErrorAPI(error, classFile);
    }

    public static void logErrorAPI(Throwable error, Class<?> classFile) {
        StringBuilder msg = new StringBuilder("API error! Please update your mods. Error: ");
        msg.append(error);
        StackTraceElement[] stackTrace = error.getStackTrace();
        if (stackTrace.length > 0) {
            msg.append(", ").append(stackTrace[0]);
        }

        logger.log(Level.ERROR, msg.toString());

        if (classFile != null) {
            msg.append("API error: ").append(classFile.getSimpleName()).append(" is loaded from ")
                    .append(classFile.getProtectionDomain().getCodeSource().getLocation());
            logger.log(Level.ERROR, msg.toString());
        }
    }

    @Deprecated
    public static String getVersion() {
        return BuildCraftAPI.getVersion();
    }
}
