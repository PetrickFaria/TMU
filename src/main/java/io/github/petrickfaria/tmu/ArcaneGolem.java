package io.github.petrickfaria.tmu;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class ArcaneGolem extends IronGolem {
    static final String CREATOR = "tmu_creator";
    private static final float MAX_HEALTH = 500;
    private static final float LEGACY_MAX_HEALTH = 1000;
    private static final DustParticleOptions SPARK = new DustParticleOptions(0xffc238, .68f);
    private int settleTicks;
    private boolean restoreAi;

    public ArcaneGolem(EntityType<? extends IronGolem> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier attributes() {
        return IronGolem.createAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH).build();
    }

    static ArcaneGolem from(IronGolem source, UUID creator) {
        var level = source.level();
        var result = Tmu.ARCANE_GOLEM.get().create(level, EntitySpawnReason.CONVERSION);
        if (result == null) return null;
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        source.saveWithoutId(output);
        var tag = output.buildResult();
        tag.remove("UUID"); // The original must stay present until the replacement is accepted.
        result.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        result.getPersistentData().store(CREATOR, UUIDUtil.CODEC, creator);
        result.getAttribute(Attributes.MAX_HEALTH).setBaseValue(MAX_HEALTH);
        result.setHealth(result.getMaxHealth() * source.getHealth() / source.getMaxHealth());
        result.setYHeadRot(source.getYHeadRot());
        result.yBodyRot = source.yBodyRot;
        result.setDeltaMovement(Vec3.ZERO);
        result.setPersistenceRequired();
        result.restoreAi = !result.isNoAi();
        result.setNoAi(true);
        result.settleTicks = 12;
        return result;
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!level().isClientSide() && settleTicks > 0 && --settleTicks == 0 && restoreAi) setNoAi(false);
        if (level().isClientSide() && tickCount % 6 == 0) {
            double angle = random.nextDouble() * Math.PI * 2;
            level().addParticle(SPARK, getX() + Math.cos(angle) * .85, getY() + .3 + random.nextDouble() * 2.4,
                    getZ() + Math.sin(angle) * .85, 0, .01, 0);
        }
    }

    @Override public void addAdditionalSaveData(ValueOutput tag) {
        super.addAdditionalSaveData(tag);
        if (settleTicks > 0) {
            tag.putInt("TmuSettleTicks", settleTicks);
            tag.putBoolean("TmuRestoreAi", restoreAi);
        }
    }

    @Override public void readAdditionalSaveData(ValueInput tag) {
        super.readAdditionalSaveData(tag);
        if (getPersistentData().read(CREATOR, UUIDUtil.CODEC).isEmpty()) {
            tag.child("ForgeData").flatMap(data -> data.read(CREATOR, UUIDUtil.CODEC))
                    .ifPresent(creator -> getPersistentData().store(CREATOR, UUIDUtil.CODEC, creator));
        }
        var maxHealth = getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth.getBaseValue() == LEGACY_MAX_HEALTH) {
            float fraction = getHealth() / getMaxHealth();
            maxHealth.setBaseValue(MAX_HEALTH);
            setHealth(fraction * getMaxHealth());
        }
        settleTicks = tag.getIntOr("TmuSettleTicks", 0);
        restoreAi = tag.getBooleanOr("TmuRestoreAi", false);
    }
}
