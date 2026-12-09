package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Provenance;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemCombinerMenu.class)
abstract class CombineMixin {
    @Shadow @Final protected Container inputSlots;
    @Shadow @Final protected ResultContainer resultSlots;
    @Inject(method = "slotsChanged", at = @At("HEAD"), cancellable = true)
    private void tmu$rejectGeneratedMaterial(Container changed, CallbackInfo callback) {
        if (Provenance.containsGenerated(inputSlots)) {
            resultSlots.setItem(0, ItemStack.EMPTY);
            ((ItemCombinerMenu) (Object) this).broadcastChanges();
            callback.cancel();
        }
    }
}
