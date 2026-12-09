package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Prices;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BrewingStandBlockEntity.class)
abstract class BrewingMixin {
    @Inject(method = "isBrewable", at = @At("HEAD"), cancellable = true)
    private static void tmu$rejectGeneratedIngredients(NonNullList<ItemStack> items, CallbackInfoReturnable<Boolean> result) {
        if (items.stream().anyMatch(Prices::generated)) result.setReturnValue(false);
    }
}
