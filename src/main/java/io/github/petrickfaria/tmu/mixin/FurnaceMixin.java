package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Prices;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractFurnaceBlockEntity.class)
abstract class FurnaceMixin {
    @Inject(method = "getBurnDuration", at = @At("HEAD"), cancellable = true)
    private void tmu$rejectGeneratedFuel(ItemStack stack, CallbackInfoReturnable<Integer> result) {
        if (Prices.generated(stack)) result.setReturnValue(0);
    }
}
