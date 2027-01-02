package buildcraft.core.tablet.utils;

import java.io.InputStream;
import java.util.HashMap;

import buildcraft.api.core.BCLog;

public class TabletFontManager {

    public static final TabletFontManager INSTANCE = new TabletFontManager();

    public HashMap<String, TabletFont> fonts = new HashMap<>();

    public TabletFont register(String name, InputStream stream) {
        // TabletFont reads the stream to its end but does not own it, so close it here
        try (InputStream in = stream) {
            fonts.put(name, new TabletFont(in));
        } catch (Exception e) {
            BCLog.logger.error("Unexpected exception in TabletFontManager", e);
        }
        return get(name);
    }

    public TabletFont get(String font) {
        return fonts.get(font);
    }
}
