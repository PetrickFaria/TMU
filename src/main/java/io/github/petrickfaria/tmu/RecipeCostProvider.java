package io.github.petrickfaria.tmu;

import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;

/**
 * Optional integration for custom recipes. Return a cost only for a deterministic operation
 * in which all listed inputs are consumed and there are no other outputs or returned items.
 * Each inner list contains alternatives for one consumed input. Counts are per operation.
 * Include every irreplaceable item cost. Recipes with variable results, reusable tools, or
 * non-item costs that cannot be described by these inputs should return an empty optional.
 */
public interface RecipeCostProvider {
    Optional<Cost> tmuRecipeCost();

    record Cost(List<List<ItemStack>> inputs, ItemStack result) {}
}
