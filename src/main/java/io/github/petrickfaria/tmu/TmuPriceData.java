package io.github.petrickfaria.tmu;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.registries.ForgeRegistries;

final class TmuPriceData extends SavedData {
    private final Map<ResourceLocation, Long> values = new HashMap<>();

    static TmuPriceData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TmuPriceData::load, TmuPriceData::new, "tmu_prices");
    }

    static TmuPriceData load(CompoundTag tag) {
        var data = new TmuPriceData();
        var prices = tag.getCompound("Prices");
        for (String key : prices.getAllKeys()) {
            var id = ResourceLocation.tryParse(key);
            if (id == null || !prices.contains(key, Tag.TAG_LONG)) continue;
            long units = prices.getLong(key);
            long whole = units / Prices.UNITS_PER_TMU;
            if (units > 0 && units % Prices.UNITS_PER_TMU == 0 && (whole < 10 || whole % 5 == 0)) {
                data.values.put(id, units);
            }
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var prices = new CompoundTag();
        values.forEach((id, units) -> prices.putLong(id.toString(), units));
        tag.put("Prices", prices);
        return tag;
    }

    boolean set(ResourceLocation id, long units) {
        var previous = values.put(id, units);
        if (previous != null && previous == units) return false;
        setDirty();
        return true;
    }

    boolean remove(ResourceLocation id) {
        if (values.remove(id) == null) return false;
        setDirty();
        return true;
    }

    void applyTo(Map<ResourceLocation, Long> table) {
        values.forEach((id, units) -> {
            var item = ForgeRegistries.ITEMS.getValue(id);
            if (item != null && item != Items.AIR) table.put(id, units);
        });
    }
}
