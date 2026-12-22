package io.github.petrickfaria.tmu;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.registries.ForgeRegistries;

final class TmuPriceData extends SavedData {
    private static final SavedDataType<TmuPriceData> TYPE = new SavedDataType<>(Tmu.id("tmu_prices"),
            TmuPriceData::new, CompoundTag.CODEC.xmap(TmuPriceData::load, data -> data.save(new CompoundTag())), null);
    private final Map<Identifier, Long> values = new HashMap<>();

    static TmuPriceData get(MinecraftServer server) {
        return TmuSavedData.get(server, TYPE, TmuPriceData::load);
    }

    static TmuPriceData load(CompoundTag tag) {
        var data = new TmuPriceData();
        var prices = tag.getCompoundOrEmpty("Prices");
        for (String key : prices.keySet()) {
            var id = Identifier.tryParse(key);
            if (id == null || !(prices.get(key) instanceof LongTag)) continue;
            long units = prices.getLongOr(key, 0);
            long whole = units / Prices.UNITS_PER_TMU;
            if (units > 0 && units % Prices.UNITS_PER_TMU == 0 && (whole < 10 || whole % 5 == 0)) {
                data.values.put(id, units);
            }
        }
        return data;
    }

    CompoundTag save(CompoundTag tag) {
        var prices = new CompoundTag();
        values.forEach((id, units) -> prices.putLong(id.toString(), units));
        tag.put("Prices", prices);
        return tag;
    }

    boolean set(Identifier id, long units) {
        var previous = values.put(id, units);
        if (previous != null && previous == units) return false;
        setDirty();
        return true;
    }

    boolean remove(Identifier id) {
        if (values.remove(id) == null) return false;
        setDirty();
        return true;
    }

    void applyTo(Map<Identifier, Long> table) {
        values.forEach((id, units) -> {
            var item = ForgeRegistries.ITEMS.getValue(id);
            if (item != null && item != Items.AIR) table.put(id, units);
        });
    }
}
