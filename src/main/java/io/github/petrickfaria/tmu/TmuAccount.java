package io.github.petrickfaria.tmu;

import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

final class TmuAccount {
    static final int OUTPUTS = 5;
    private final Runnable dirty;
    private long balance;
    private long revision;
    private ResourceLocation selected;
    private int catalogOrder;
    private final LinkedHashSet<ResourceLocation> discoveries = new LinkedHashSet<>();
    private final LinkedHashSet<ResourceLocation> favorites = new LinkedHashSet<>();
    private final SimpleContainer output = new SimpleContainer(OUTPUTS) {
        @Override public void setChanged() { dirty.run(); }
    };

    TmuAccount(Runnable dirty) { this.dirty = dirty; }

    long balance() { return balance; }
    long revision() { return revision; }
    int catalogOrder() { return catalogOrder; }

    boolean setCatalogOrder(int order) {
        if (order < 0 || order >= 6) return false;
        if (order != catalogOrder) {
            catalogOrder = order;
            changed();
        }
        return true;
    }

    List<ResourceLocation> discoveries() { return List.copyOf(discoveries); }
    boolean isFavorite(ResourceLocation item) { return favorites.contains(item); }

    boolean toggleFavorite(ResourceLocation item) {
        if (!available(item)) return false;
        if (!favorites.remove(item)) favorites.add(item);
        changed();
        return true;
    }

    ResourceLocation selection() {
        if (selected != null && !available(selected)) {
            selected = null;
            changed();
        }
        return selected;
    }
    boolean select(ResourceLocation item) {
        if (!available(item)) return false;
        if (!item.equals(selected)) {
            selected = item;
            changed();
        }
        return true;
    }
    private boolean available(ResourceLocation item) {
        return item != null && discoveries.contains(item) && Prices.price(item) > 0;
    }
    SimpleContainer output() { return output; }
    boolean hasContents() {
        return balance != 0 || selected != null || catalogOrder != 0 || !discoveries.isEmpty() || !output.isEmpty();
    }

    boolean merge(TmuAccount previous) {
        if (previous.balance > Long.MAX_VALUE - balance) return false;
        var merged = new SimpleContainer(OUTPUTS);
        for (int i = 0; i < OUTPUTS; i++) merged.setItem(i, output.getItem(i).copy());
        for (int i = 0; i < OUTPUTS; i++) {
            ItemStack stack = previous.output.getItem(i);
            if (!stack.isEmpty() && !merged.addItem(stack.copy()).isEmpty()) return false;
        }
        balance += previous.balance;
        discoveries.addAll(previous.discoveries);
        favorites.addAll(previous.favorites);
        if (selected == null) selected = previous.selected;
        for (int i = 0; i < OUTPUTS; i++) output.setItem(i, merged.getItem(i));
        changed();
        return true;
    }
    boolean canDeposit(ItemStack stack) {
        long units = Prices.redemption(stack);
        return !stack.isEmpty() && units > 0 && stack.getCount() <= (Long.MAX_VALUE - balance) / units;
    }

    boolean deposit(ItemStack stack) {
        if (!canDeposit(stack)) return false;
        balance += Prices.redemption(stack) * stack.getCount();
        discoveries.add(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        stack.setCount(0);
        changed();
        return true;
    }

    int produce(ResourceLocation id, int button) {
        if (!discoveries.contains(id) || button < 0 || button >= TmuMenu.QUANTITIES.length) return 0;
        long cost = Prices.price(id);
        var item = ForgeRegistries.ITEMS.getValue(id);
        if (cost <= 0 || item == null) return 0;
        ItemStack exemplar = new ItemStack(item);
        exemplar.getOrCreateTag().putBoolean(Prices.GENERATED, true);
        int remaining = (int) Math.min(balance / cost, TmuMenu.QUANTITIES[button]);
        int fulfilled = 0;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int slot = 0; slot < OUTPUTS && remaining > 0; slot++) {
                ItemStack current = output.getItem(slot);
                if (pass == 0 ? current.isEmpty() || !ItemStack.isSameItemSameTags(current, exemplar) : !current.isEmpty()) continue;
                int room = Math.min(exemplar.getMaxStackSize(), output.getMaxStackSize()) - current.getCount();
                int added = Math.min(room, remaining);
                if (added <= 0) continue;
                ItemStack replacement = exemplar.copy();
                replacement.setCount(current.getCount() + added);
                output.setItem(slot, replacement);
                fulfilled += added;
                remaining -= added;
            }
        }
        if (fulfilled > 0) {
            balance -= cost * fulfilled;
            changed();
        }
        return fulfilled;
    }

    private void changed() {
        revision++;
        dirty.run();
    }

    CompoundTag save(CompoundTag tag) {
        tag.putLong("Balance", balance);
        if (catalogOrder != 0) tag.putInt("CatalogOrder", catalogOrder);
        ListTag found = new ListTag();
        discoveries.forEach(id -> found.add(StringTag.valueOf(id.toString())));
        tag.put("Discoveries", found);
        ListTag marked = new ListTag();
        favorites.forEach(id -> marked.add(StringTag.valueOf(id.toString())));
        tag.put("Favorites", marked);
        if (selected != null) tag.putString("Selection", selected.toString());
        NonNullList<ItemStack> stacks = NonNullList.withSize(OUTPUTS, ItemStack.EMPTY);
        for (int i = 0; i < OUTPUTS; i++) stacks.set(i, output.getItem(i));
        return ContainerHelper.saveAllItems(tag, stacks, false);
    }

    void load(CompoundTag tag) {
        balance = Math.max(0, tag.getLong("Balance"));
        int order = tag.getInt("CatalogOrder");
        catalogOrder = order >= 0 && order < 6 ? order : 0;
        discoveries.clear();
        for (Tag value : tag.getList("Discoveries", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(value.getAsString());
            if (id != null) discoveries.add(id);
        }
        favorites.clear();
        for (Tag value : tag.getList("Favorites", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(value.getAsString());
            if (id != null && discoveries.contains(id)) favorites.add(id);
        }
        NonNullList<ItemStack> stacks = NonNullList.withSize(OUTPUTS, ItemStack.EMPTY);
        selected = tag.contains("Selection", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("Selection")) : null;
        ContainerHelper.loadAllItems(tag, stacks);
        for (int i = 0; i < OUTPUTS; i++) output.setItem(i, stacks.get(i));
        revision++;
    }
}
