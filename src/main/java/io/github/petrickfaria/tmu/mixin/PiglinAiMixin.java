package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Prices;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PiglinAi.class)
abstract class PiglinAiMixin {
    @Inject(method = "wantsToPickup", at = @At("HEAD"), cancellable = true)
    private static void tmu$ignoreGeneratedLoot(Piglin piglin, ItemStack stack, CallbackInfoReturnable<Boolean> result) {
        if (Prices.generated(stack)) result.setReturnValue(false);
    }

    @ModifyVariable(method = "stopHoldingOffHandItem", at = @At("HEAD"), argsOnly = true)
    private static boolean tmu$neverBarterGenerated(boolean barter, Piglin piglin, boolean ignored) {
        return barter && !Prices.generated(piglin.getOffhandItem());
    }
}
