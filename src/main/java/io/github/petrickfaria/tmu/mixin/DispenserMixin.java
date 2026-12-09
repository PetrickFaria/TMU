package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Prices;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DispenserBlock.class)
abstract class DispenserMixin {
    @Unique private static final DispenseItemBehavior TMU_EJECT = new DefaultDispenseItemBehavior();

    @Inject(method = "getDispenseMethod", at = @At("HEAD"), cancellable = true)
    private void tmu$ejectGenerated(ItemStack stack, CallbackInfoReturnable<DispenseItemBehavior> result) {
        if (Prices.generated(stack)) result.setReturnValue(TMU_EJECT);
    }
}
