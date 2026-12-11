package io.github.petrickfaria.tmu;

public final class BalanceCycle {
    private static final long LENGTH = 1000;

    private BalanceCycle() {}

    public static float fill(long balance) {
        long whole = Prices.wholeTmu(balance);
        if (whole == 0) return 0;
        long remainder = whole % LENGTH;
        return remainder == 0 ? 1 : (float) remainder / LENGTH;
    }

    public static long index(long balance) {
        long whole = Prices.wholeTmu(balance);
        return whole == 0 ? 0 : (whole - 1) / LENGTH;
    }
}
