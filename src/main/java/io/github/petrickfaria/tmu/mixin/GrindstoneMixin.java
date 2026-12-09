package io.github.petrickfaria.tmu.mixin;

import io.github.petrickfaria.tmu.Provenance;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMixin {
    @Shadow @Final Container repairSlots;
    @Shadow @Final private Container resultSlots;
    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void tmu$rejectGeneratedMaterial(CallbackInfo callback) {
        if (Provenance.containsGenerated(repairSlots)) {
            resultSlots.setItem(0, ItemStack.EMPTY);
            ((GrindstoneMenu) (Object) this).broadcastChanges();
            callback.cancel();
        }
    }
}
