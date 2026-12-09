package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Prices;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MerchantOffer.class)
abstract class MerchantOfferMixin {
    @Inject(method = "satisfiedBy", at = @At("HEAD"), cancellable = true)
    private void tmu$rejectGeneratedCurrency(ItemStack first, ItemStack second, CallbackInfoReturnable<Boolean> result) {
        if (Prices.generated(first) || Prices.generated(second)) result.setReturnValue(false);
    }
}
