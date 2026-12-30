package buildcraft.core.lib.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class XorShift128RandomTest {

    @Test
    public void nextIntStaysInsideTheBound() {
        XorShift128Random random = new XorShift128Random();

        for (int i = 0; i < 100_000; i++) {
            int value = random.nextInt(7);
            assertTrue("value " + value + " is out of range", value >= 0 && value < 7);
        }
    }

    @Test
    public void nextIntWithBoundOneIsAlwaysZero() {
        XorShift128Random random = new XorShift128Random();

        for (int i = 0; i < 1_000; i++) {
            assertEquals(0, random.nextInt(1));
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void nextIntRejectsNonPositiveBound() {
        new XorShift128Random().nextInt(0);
    }

    @Test
    public void nextIntIsReasonablyUniform() {
        XorShift128Random random = new XorShift128Random();
        int[] counts = new int[6];
        int samples = 600_000;

        for (int i = 0; i < samples; i++) {
            counts[random.nextInt(6)]++;
        }

        for (int i = 0; i < counts.length; i++) {
            double ratio = counts[i] / (double) samples;
            assertEquals("bucket " + i, 1.0 / 6.0, ratio, 0.01);
        }
    }

    @Test
    public void nextDoubleStaysInsideTheUnitInterval() {
        XorShift128Random random = new XorShift128Random();
        double max = 0.0;

        for (int i = 0; i < 100_000; i++) {
            double value = random.nextDouble();
            assertTrue("value " + value + " is out of range", value >= 0.0 && value < 1.0);
            max = Math.max(max, value);
        }

        // The old implementation masked 51 bits, so every value stayed below 0.25.
        assertTrue("nextDouble never exceeded 0.5 (max " + max + ")", max > 0.5);
    }

    @Test
    public void nextDoubleIsReasonablyUniform() {
        XorShift128Random random = new XorShift128Random();
        int[] buckets = new int[10];
        int samples = 100_000;

        for (int i = 0; i < samples; i++) {
            int bucket = (int) (random.nextDouble() * buckets.length);
            buckets[bucket]++;
        }

        for (int i = 0; i < buckets.length; i++) {
            assertEquals("bucket " + i, 0.1, buckets[i] / (double) samples, 0.01);
        }
    }
}
