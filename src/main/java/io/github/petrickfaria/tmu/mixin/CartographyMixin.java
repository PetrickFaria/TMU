package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Provenance;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CartographyTableMenu.class)
abstract class CartographyMixin {
    @Shadow @Final public Container container;
    @Shadow @Final private ResultContainer resultContainer;
    @Inject(method = "setupResultSlot", at = @At("HEAD"), cancellable = true)
    private void tmu$rejectGeneratedMaterial(ItemStack first, ItemStack second, ItemStack previous, CallbackInfo callback) {
        if (Provenance.containsGenerated(container)) {
            resultContainer.setItem(0, ItemStack.EMPTY);
            ((CartographyTableMenu) (Object) this).broadcastChanges();
            callback.cancel();
        }
    }
}
