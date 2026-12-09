package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Provenance;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoomMenu.class)
abstract class LoomMixin {
    @Shadow @Final private Container inputContainer;
    @Shadow @Final private Container outputContainer;
    @Inject(method = "setupResultSlot", at = @At("HEAD"), cancellable = true)
    private void tmu$rejectGeneratedMaterial(net.minecraft.core.Holder<net.minecraft.world.level.block.entity.BannerPattern> pattern, CallbackInfo callback) {
        if (Provenance.containsGenerated(inputContainer)) {
            outputContainer.setItem(0, ItemStack.EMPTY);
            ((LoomMenu) (Object) this).broadcastChanges();
            callback.cancel();
        }
    }
}
