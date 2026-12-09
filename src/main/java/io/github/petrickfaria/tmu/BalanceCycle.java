package io.github.petrickfaria.tmu;

public final class BalanceCycle {
    public static final long LENGTH = 1000L * Prices.UNITS_PER_TMU;

    private BalanceCycle() {}

    public static float fill(long balance) {
        if (balance <= 0) return 0;
        long remainder = balance % LENGTH;
        return remainder == 0 ? 1 : (float) remainder / LENGTH;
    }

    public static long index(long balance) {
        return balance <= 0 ? 0 : (balance - 1) / LENGTH;
    }
}
