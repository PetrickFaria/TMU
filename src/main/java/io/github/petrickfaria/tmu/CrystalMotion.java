package io.github.petrickfaria.tmu;

import net.minecraft.util.Mth;

public final class CrystalMotion {
    private static final int BAND = 200_000;
    private static final int MAX_BALANCE = BAND * 5;
    private static final float[] BAND_ENERGY = {0, .24f, .42f, .59f, .78f, 1};
    private static final float MAX_DEGREES_PER_TICK = 45;
    private float target;
    private float intensity;
    private float previousIntensity;
    private float angle;
    private float previousAngle;

    public void setBalance(long wholeTmu) {
        int stage = stage(wholeTmu);
        if (stage == 0) {
            target = intensity = previousIntensity = 0;
            previousAngle = angle;
            return;
        }
        if (stage == 6) {
            target = 1;
            return;
        }
        int start = (stage - 1) * BAND;
        float progress = (wholeTmu - start) / (float) BAND;
        if (stage == 1) progress = (float) Math.pow(progress, .55);
        target = Mth.lerp(progress, BAND_ENERGY[stage - 1], BAND_ENERGY[stage]);
    }

    static int stage(long wholeTmu) {
        if (wholeTmu <= 0) return 0;
        if (wholeTmu >= MAX_BALANCE) return 6;
        return 1 + (int) ((wholeTmu - 1) / BAND);
    }

    public void tick() {
        previousIntensity = intensity;
        previousAngle = angle;
        intensity += (target - intensity) * .22f;
        if (Math.abs(target - intensity) < .001f) intensity = target;
        angle += MAX_DEGREES_PER_TICK * (float) Math.pow(intensity, 1.2);
        if (angle >= 360) {
            angle -= 360;
            previousAngle -= 360;
        }
    }

    public float intensity(float partialTick) { return Mth.lerp(partialTick, previousIntensity, intensity); }
    public float angle(float partialTick) { return Mth.lerp(partialTick, previousAngle, angle); }

    public float particleRate() {
        return target == 0 ? 0 : .5f * (float) Math.pow(intensity, 1.8);
    }
}
