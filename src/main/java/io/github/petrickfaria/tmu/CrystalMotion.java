package io.github.petrickfaria.tmu;

import net.minecraft.util.Mth;

public final class CrystalMotion {
    private static final double MAX_BALANCE = 1_000_000;
    private static final float MAX_DEGREES_PER_TICK = 9;
    private float target;
    private float intensity;
    private float previousIntensity;
    private float angle;
    private float previousAngle;

    public void setBalance(long wholeTmu) {
        target = (float) Math.pow(Mth.clamp(wholeTmu / MAX_BALANCE, 0, 1), .36);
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
