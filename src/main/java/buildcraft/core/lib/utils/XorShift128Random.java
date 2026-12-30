package buildcraft.core.lib.utils;

import java.util.Random;

/**
 * Based on http://xorshift.di.unimi.it/xorshift128plus.c
 * <p>
 * Instances are shared between the game thread, the render thread and world generation, so every method that touches
 * the state is synchronized. The range methods follow the contract of {@link java.util.Random}.
 */
public class XorShift128Random {

    private static final Random seed = new Random();
    private static final double DOUBLE_UNIT = 0x1.0p-53;
    private final long[] s = new long[2];

    public XorShift128Random() {
        s[0] = seed.nextLong();
        s[1] = seed.nextLong();
    }

    public synchronized long nextLong() {
        long s1 = s[0];
        long s0 = s[1];
        s[0] = s0;
        s1 ^= s1 << 23;
        s[1] = (s1 ^ s0 ^ (s1 >> 17) ^ (s0 >> 26)) + s0;
        return s[1];
    }

    public int nextInt() {
        return (int) nextLong();
    }

    public boolean nextBoolean() {
        return (nextLong() & 0x1) != 0;
    }

    /**
     * Returns a uniformly distributed value in {@code [0, size)}.
     * <p>
     * The previous implementation used a plain {@code %} and a hand written sign fixup, which skewed the distribution.
     * This is the rejection sampling loop used by {@link java.util.Random}, so every value is equally likely.
     */
    public int nextInt(int size) {
        if (size <= 0) {
            throw new IllegalArgumentException("size must be positive, got " + size);
        }

        while (true) {
            int bits = (int) (nextLong() >>> 33);
            int value = bits % size;

            if (bits - value + (size - 1) >= 0) {
                return value;
            }
        }
    }

    /**
     * Returns a uniformly distributed value in {@code [0, 1)}.
     * <p>
     * The previous implementation masked 51 bits instead of 53 and therefore only ever returned values in
     * {@code [0, 0.25)}, which made every probabilistic decision in world generation fire about four times too often.
     */
    public double nextDouble() {
        return (nextLong() >>> 11) * DOUBLE_UNIT;
    }
}
