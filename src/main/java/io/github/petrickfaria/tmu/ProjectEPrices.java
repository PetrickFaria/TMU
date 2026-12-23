package io.github.petrickfaria.tmu;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;
import net.minecraft.core.registries.BuiltInRegistries;

final class ProjectEPrices {
    private ProjectEPrices() {}

    static Map<Item, Long> read() {
        if (!ModList.get().isLoaded("projecte")) return Map.of();
        try {
            // ProjectE is optional. Its public API names are stable in both mapped and production Forge.
            var api = Class.forName("moze_intel.projecte.api.ProjectEAPI");
            var proxyMethod = api.getMethod("getEMCProxy");
            var proxy = proxyMethod.invoke(null);
            var getValue = proxyMethod.getReturnType().getMethod("getValue", Item.class);
            var values = new HashMap<Item, Long>();
            for (Item item : BuiltInRegistries.ITEM) {
                long emc = (long) getValue.invoke(proxy, item);
                if (emc > 0) values.put(item, emc);
            }
            return values;
        } catch (ReflectiveOperationException | LinkageError exception) {
            LogUtils.getLogger().warn("Could not read ProjectE EMC; using the bundled references", exception);
            return Map.of();
        }
    }
}
