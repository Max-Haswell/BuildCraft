/**
 * Copyright (c) 2011-2017, SpaceToad and the BuildCraft Team http://www.mod-buildcraft.com
 * <p/>
 * BuildCraft is distributed under the terms of the Minecraft Mod Public License 1.0, or MMPL. Please check the contents
 * of the license located in http://www.mod-buildcraft.com/MMPL-1.0.txt
 */
package buildcraft.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.command.ICommandSender;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.common.config.Property;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import buildcraft.BuildCraftCore;
import buildcraft.api.core.BCLog;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.event.FMLInterModComms;

public class Version implements Runnable {

    public enum EnumUpdateState {
        CURRENT,
        OUTDATED,
        CONNECTION_ERROR
    }

    public static final String VERSION = "GRADLETOKEN_VERSION";

    /** Latest release of the fork this build comes from. */
    private static final String UPDATE_URL = "https://api.github.com/repos/GTNewHorizons/BuildCraft/releases/latest";

    /** Used only when the user explicitly asks for a changelog that is not bundled with the jar. */
    private static final String REMOTE_CHANGELOG_ROOT = "https://raw.githubusercontent.com/GTNewHorizons/BuildCraft/master/src/main/resources/changelog/";

    private static final String LOCAL_CHANGELOG_ROOT = "/changelog/";

    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 5000;

    /** Hard cap for anything downloaded; the mod never needs more than this. */
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;

    public static EnumUpdateState currentVersion = EnumUpdateState.CURRENT;

    private static final AtomicBoolean CHECK_STARTED = new AtomicBoolean(false);

    private static String recommendedVersion;
    private static String[] cachedChangelog;

    private static boolean sentIMCOutdatedMessage = false;

    public static String getVersion() {
        return VERSION;
    }

    public static boolean isOutdated() {
        return currentVersion == EnumUpdateState.OUTDATED;
    }

    public static boolean needsUpdateNoticeAndMarkAsSeen() {
        if (!isOutdated() || sentIMCOutdatedMessage) {
            return false;
        }

        Property property = BuildCraftCore.mainConfiguration.get("vars", "version.seen", VERSION);
        property.comment = "indicates the last version the user has been informed about and will suppress further notices on it.";
        String seenVersion = property.getString();

        if (recommendedVersion == null || recommendedVersion.equals(seenVersion)) {
            return false;
        }

        property.set(recommendedVersion);
        BuildCraftCore.mainConfiguration.save();
        return true;
    }

    public static String getRecommendedVersion() {
        return recommendedVersion;
    }

    public static String[] getChangelog() {
        if (cachedChangelog == null) {
            cachedChangelog = grabChangelog(recommendedVersion != null ? recommendedVersion : VERSION);
        }

        return cachedChangelog;
    }

    private static String[] noChangelog(String version) {
        return new String[] { String.format("No changelog is available for %s %s", DefaultProps.MOD, version) };
    }

    /**
     * Reads the changelog bundled with the jar. Only if it is not bundled (for example because the user asked for the
     * changelog of a newer release) the file is downloaded - with timeouts, a size limit and closed streams.
     */
    public static String[] grabChangelog(String version) {
        if (version == null || version.isEmpty()) {
            return noChangelog(String.valueOf(version));
        }

        String[] local = readChangelogFromJar(version);
        if (local != null) {
            return local;
        }

        String[] remote = readChangelogFromUrl(REMOTE_CHANGELOG_ROOT + version);
        if (remote != null) {
            return remote;
        }

        return noChangelog(version);
    }

    private static String[] readChangelogFromJar(String version) {
        try (InputStream in = Version.class.getResourceAsStream(LOCAL_CHANGELOG_ROOT + version)) {
            if (in == null) {
                return null;
            }
            return readLines(in, Integer.MAX_VALUE);
        } catch (IOException e) {
            BCLog.logger.warn("Could not read the bundled changelog for " + version, e);
            return null;
        }
    }

    private static String[] readChangelogFromUrl(String location) {
        HttpURLConnection conn = null;

        try {
            conn = (HttpURLConnection) new URL(location).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "BuildCraft/" + VERSION);
            conn.setRequestProperty("Accept", "text/plain");

            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                BCLog.logger.warn("Could not read the changelog from {} (HTTP {})", location, code);
                return null;
            }

            try (InputStream in = conn.getInputStream()) {
                return readLines(in, MAX_RESPONSE_BYTES);
            }
        } catch (IOException e) {
            BCLog.logger.warn("Could not read the changelog from " + location + ": " + e);
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String[] readLines(InputStream in, int maxBytes) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        List<String> lines = new ArrayList<>();
        int total = 0;
        String line;

        while ((line = reader.readLine()) != null) {
            total += line.length() + 1;
            if (total > maxBytes) {
                BCLog.logger.warn("Ignoring the rest of a changelog larger than " + maxBytes + " bytes");
                break;
            }
            if (!line.isEmpty()) {
                lines.add(line);
            }
        }

        return lines.toArray(new String[lines.size()]);
    }

    @Override
    public void run() {
        try {
            String tag = fetchLatestReleaseTag();
            if (tag == null) {
                currentVersion = EnumUpdateState.CONNECTION_ERROR;
                return;
            }

            String latest = normalizeVersion(tag);
            recommendedVersion = latest;
            currentVersion = compareVersions(latest, VERSION) > 0 ? EnumUpdateState.OUTDATED : EnumUpdateState.CURRENT;

            BCLog.logger.info("BuildCraft version check: installed {}, latest {}", VERSION, latest);
        } catch (Exception e) {
            currentVersion = EnumUpdateState.CONNECTION_ERROR;
            BCLog.logger.warn("BuildCraft version check failed: " + e);
        }
    }

    private static String fetchLatestReleaseTag() {
        HttpURLConnection conn = null;

        try {
            conn = (HttpURLConnection) new URL(UPDATE_URL).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "BuildCraft/" + VERSION);
            conn.setRequestProperty("Accept", "application/vnd.github+json");

            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                BCLog.logger.warn("Version check returned HTTP {}", code);
                return null;
            }

            String body;
            try (InputStream in = conn.getInputStream()) {
                String[] lines = readLines(in, MAX_RESPONSE_BYTES);
                StringBuilder sb = new StringBuilder();
                for (String line : lines) {
                    sb.append(line);
                }
                body = sb.toString();
            }

            JsonElement root = new JsonParser().parse(body);
            if (!root.isJsonObject()) {
                return null;
            }

            JsonObject object = root.getAsJsonObject();
            if (!object.has("tag_name") || object.get("tag_name").isJsonNull()) {
                return null;
            }

            return object.get("tag_name").getAsString();
        } catch (Exception e) {
            BCLog.logger.warn("Version check failed: " + e);
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /** "v7.1.24" and "7.1.24" are both normalised to "7.1.24". */
    private static String normalizeVersion(String tag) {
        String version = tag.trim();
        while (version.startsWith("v") || version.startsWith("V")) {
            version = version.substring(1);
        }
        return version;
    }

    /** Compares dot separated numeric versions; anything unparsable is treated as "not newer". */
    static int compareVersions(String a, String b) {
        String[] left = a.split("[.-]");
        String[] right = b.split("[.-]");
        int length = Math.max(left.length, right.length);

        for (int i = 0; i < length; i++) {
            int l = i < left.length ? parseInt(left[i]) : 0;
            int r = i < right.length ? parseInt(right[i]) : 0;
            if (l != r) {
                return l < r ? -1 : 1;
            }
        }

        return 0;
    }

    private static int parseInt(String value) {
        // Git tags are commonly written as "v1.2.3", so tolerate the prefix instead of treating it as zero.
        if (!value.isEmpty() && (value.charAt(0) == 'v' || value.charAt(0) == 'V')) {
            value = value.substring(1);
        }

        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * This is an integration with Dynious Version Checker See http://www.minecraftforum.net/topic/2721902-
     */
    public static void sendIMCOutdatedMessage() {
        if (recommendedVersion == null) {
            return;
        }

        if (Loader.isModLoaded("VersionChecker")) {
            NBTTagCompound compound = new NBTTagCompound();
            compound.setString("modDisplayName", "BuildCraft");
            compound.setString("oldVersion", VERSION);
            compound.setString("newVersion", getRecommendedVersion());

            compound.setString("updateUrl", "https://github.com/GTNewHorizons/BuildCraft/releases");
            compound.setBoolean("isDirectLink", false);

            StringBuilder stringBuilder = new StringBuilder();
            for (String changeLogLine : getChangelog()) {
                stringBuilder.append(changeLogLine).append("\n");
            }
            compound.setString("changeLog", stringBuilder.toString());

            FMLInterModComms.sendRuntimeMessage("BuildCraft|Core", "VersionChecker", "addUpdate", compound);
            sentIMCOutdatedMessage = true;
        }
    }

    public static void displayChangelog(ICommandSender sender) {
        String version = getRecommendedVersion() != null ? getRecommendedVersion() : VERSION;
        sender.addChatMessage(
                new ChatComponentTranslation("command.buildcraft.changelog_header", version)
                        .setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GRAY).setBold(true)));
        for (String updateLine : Version.getChangelog()) {
            EnumChatFormatting format = EnumChatFormatting.BLUE;
            if (updateLine.startsWith("*")) {
                format = EnumChatFormatting.WHITE;
            } else if (updateLine.trim().endsWith(":")) {
                format = EnumChatFormatting.GOLD;
            }
            sender.addChatMessage(new ChatComponentText(updateLine).setChatStyle(new ChatStyle().setColor(format)));
        }
    }

    /**
     * Starts the asynchronous (and optional) update check. Calling this more than once is a no-op, and the worker is a
     * daemon so it can never keep the game alive.
     */
    public static void check() {
        if (!CHECK_STARTED.compareAndSet(false, true)) {
            return;
        }

        Thread thread = new Thread(new Version(), "BuildCraft version check");
        thread.setDaemon(true);
        thread.start();
    }
}
