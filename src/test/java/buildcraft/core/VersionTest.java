package buildcraft.core;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class VersionTest {

    @Test
    public void comparesNumericParts() {
        assertTrue(Version.compareVersions("7.1.10", "7.1.9") > 0);
        assertTrue(Version.compareVersions("7.1.9", "7.1.10") < 0);
        assertEquals(0, Version.compareVersions("7.1.24", "7.1.24"));
    }

    @Test
    public void treatsMissingPartsAsZero() {
        assertEquals(0, Version.compareVersions("7.1.24.0", "7.1.24"));
        assertTrue(Version.compareVersions("7.1", "7.0.9") > 0);
        assertTrue(Version.compareVersions("8", "7.1.24") > 0);
    }

    @Test
    public void toleratesTheVPrefix() {
        assertEquals(0, Version.compareVersions("v1.0.0", "1.0.0"));
        assertTrue(Version.compareVersions("v1.10.0", "v1.9.0") > 0);
    }

    @Test
    public void doesNotBlowUpOnSuffixes() {
        // "7.1.24-pre1" style tags are still comparable, unknown parts count as zero.
        assertEquals(0, Version.compareVersions("7.1.x", "7.1.0"));
        assertTrue(Version.compareVersions("7.2.0-pre1", "7.1.24") > 0);
    }
}
