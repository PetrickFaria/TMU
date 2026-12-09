package io.github.petrickfaria.tmu.mixin;

import com.mojang.datafixers.util.Pair;
import io.github.petrickfaria.tmu.Provenance;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipeManager.class)
abstract class RecipeManagerMixin {
    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true)
    private <C extends Container, T extends Recipe<C>> void tmu$blockTransform(RecipeType<T> type, C container,
            Level level, CallbackInfoReturnable<Optional<T>> result) {
        if (Provenance.containsGenerated(container)) result.setReturnValue(Optional.empty());
    }

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true)
    private <C extends Container, T extends Recipe<C>> void tmu$blockCachedTransform(RecipeType<T> type, C container,
            Level level, ResourceLocation hint, CallbackInfoReturnable<Optional<Pair<ResourceLocation, T>>> result) {
        if (Provenance.containsGenerated(container)) result.setReturnValue(Optional.empty());
    }

    @Inject(method = "getRecipesFor", at = @At("HEAD"), cancellable = true)
    private <C extends Container, T extends Recipe<C>> void tmu$blockRecipeList(RecipeType<T> type, C container,
            Level level, CallbackInfoReturnable<List<T>> result) {
        if (Provenance.containsGenerated(container)) result.setReturnValue(List.of());
    }
}
