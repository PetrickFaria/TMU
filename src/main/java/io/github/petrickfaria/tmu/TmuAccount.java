package io.github.petrickfaria.tmu;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Codec;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

final class TmuAccount {
    static final int OUTPUTS = 5;
    private final Runnable dirty;
    private final LongConsumer balanceChanged;
    // An exact ledger in sixteenths. Its rounded total settles whole TMU and implicitly
    // carries the signed rounding difference across deposits, purchases and saves.
    private long balance;
    private long reserved;
    private long revision;
    private Identifier selected;
    private Integer catalogOrder;
    private Boolean paidDiscovery;
    private final LinkedHashSet<Identifier> discoveries = new LinkedHashSet<>();
    private final LinkedHashSet<Identifier> favorites = new LinkedHashSet<>();
    private final SimpleContainer output = new SimpleContainer(OUTPUTS) {
        @Override public void setChanged() { dirty.run(); }
    };

    TmuAccount(Runnable dirty) { this(dirty, amount -> {}); }

    TmuAccount(Runnable dirty, LongConsumer balanceChanged) {
        this.dirty = dirty;
        this.balanceChanged = balanceChanged;
    }

    long balance() { return balance; }
    long wholeBalance() { return Prices.wholeTmu(balance); }
    long revision() { return revision; }
    int catalogOrder() { return catalogOrder == null ? TmuMenu.DEFAULT_CATALOG_ORDER : catalogOrder; }
    boolean paidDiscovery() { return paidDiscovery == null || paidDiscovery; }

    void setPaidDiscovery(boolean enabled) {
        if (paidDiscovery == null || paidDiscovery != enabled) {
            paidDiscovery = enabled;
            changed();
        }
    }

    boolean setCatalogOrder(int order) {
        if (order < 0 || order >= 6) return false;
        if (catalogOrder == null || order != catalogOrder) {
            catalogOrder = order;
            changed();
        }
        return true;
    }

    List<Identifier> discoveries() { return List.copyOf(discoveries); }
    boolean isUnlocked(Identifier item) { return discoveries.contains(item); }
    boolean isFavorite(Identifier item) { return favorites.contains(item); }

    boolean toggleFavorite(Identifier item) {
        if (!available(item)) return false;
        if (!favorites.remove(item)) favorites.add(item);
        changed();
        return true;
    }

    Identifier selection() {
        if (selected != null && !available(selected)) {
            selected = null;
            changed();
        }
        return selected;
    }
    boolean select(Identifier item) {
        if (!available(item)) return false;
        if (!item.equals(selected)) {
            selected = item;
            changed();
        }
        return true;
    }
    private boolean available(Identifier item) {
        return item != null && discoveries.contains(item) && Prices.price(item) > 0;
    }
    SimpleContainer output() { return output; }
    boolean hasContents() {
        return balance != 0 || selected != null || catalogOrder != null || paidDiscovery != null
                || !discoveries.isEmpty() || !output.isEmpty();
    }

    boolean merge(TmuAccount previous) {
        if (previous.balance > Long.MAX_VALUE - balance) return false;
        var merged = new SimpleContainer(OUTPUTS);
        for (int i = 0; i < OUTPUTS; i++) merged.setItem(i, output.getItem(i).copy());
        for (int i = 0; i < OUTPUTS; i++) {
            ItemStack stack = previous.output.getItem(i);
            if (!stack.isEmpty() && !merged.addItem(stack.copy()).isEmpty()) return false;
        }
        long before = wholeBalance();
        balance += previous.balance;
        discoveries.addAll(previous.discoveries);
        favorites.addAll(previous.favorites);
        if (selected == null) selected = previous.selected;
        if (catalogOrder == null) catalogOrder = previous.catalogOrder;
        if (paidDiscovery == null) paidDiscovery = previous.paidDiscovery;
        for (int i = 0; i < OUTPUTS; i++) output.setItem(i, merged.getItem(i));
        settled(before);
        return true;
    }
    boolean canDeposit(ItemStack stack) {
        long units = Prices.redemption(stack);
        return !stack.isEmpty() && units > 0 && stack.getCount() <= (Long.MAX_VALUE - balance) / units;
    }

    boolean deposit(ItemStack stack) {
        if (!canDeposit(stack)) return false;
        long before = wholeBalance();
        balance += Prices.redemption(stack) * stack.getCount();
        if (!paidDiscovery()) discoveries.add(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        stack.setCount(0);
        settled(before);
        return true;
    }

    boolean spendIfSuccessful(long cost, BooleanSupplier operation) {
        if (cost <= 0 || availableBalance() < cost) return false;
        // Insertion posts Forge events synchronously. Reserve the funds across those callbacks.
        reserved += cost;
        try {
            if (!operation.getAsBoolean()) return false;
        } finally {
            reserved -= cost;
        }
        long before = wholeBalance();
        balance -= cost;
        settled(before);
        return true;
    }

    private long availableBalance() { return balance - reserved; }

    boolean unlock(Identifier id, long expectedCost) {
        if (!paidDiscovery() || isUnlocked(id)) return false;
        long cost = Prices.unlockPrice(id);
        long before = wholeBalance();
        if (cost <= 0 || cost != expectedCost || purchase(id, cost, 1) != 1) return false;
        discoveries.add(id);
        settled(before);
        return true;
    }

    int produce(Identifier id, int button) {
        if (!isUnlocked(id) || button < 0 || button >= TmuMenu.QUANTITIES.length) return 0;
        long cost = Prices.price(id);
        if (cost <= 0) return 0;
        long before = wholeBalance();
        int fulfilled = purchase(id, cost, TmuMenu.QUANTITIES[button]);
        if (fulfilled > 0) settled(before);
        return fulfilled;
    }

    static ItemStack generatedStack(Identifier id) {
        var item = BuiltInRegistries.ITEM.getValue(id);
        if (item == null || Prices.restrictedItem(item)) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        if (!stack.isEmpty()) Prices.markGenerated(stack);
        return stack;
    }

    static int room(ItemStack exemplar, ItemStack current, int slotLimit) {
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, exemplar)) return 0;
        return Math.max(0, Math.min(exemplar.getMaxStackSize(), slotLimit) - current.getCount());
    }

    // Called only on the server thread. Deliver to the existing output before updating the account.
    private int purchase(Identifier id, long cost, int quantity) {
        long available = availableBalance();
        if (available < cost) return 0;
        ItemStack exemplar = generatedStack(id);
        if (exemplar.isEmpty()) return 0;
        int remaining = (int) Math.min(available / cost, quantity);
        int fulfilled = 0;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int slot = 0; slot < OUTPUTS && remaining > 0; slot++) {
                ItemStack current = output.getItem(slot);
                if (current.isEmpty() != (pass == 1)) continue;
                int added = Math.min(room(exemplar, current, output.getMaxStackSize()), remaining);
                if (added == 0) continue;
                ItemStack replacement = exemplar.copy();
                replacement.setCount(current.getCount() + added);
                output.setItem(slot, replacement);
                fulfilled += added;
                remaining -= added;
            }
        }
        balance -= cost * fulfilled;
        return fulfilled;
    }

    private void changed() {
        revision++;
        dirty.run();
    }

    private void settled(long before) {
        changed();
        long amount = wholeBalance();
        if (amount != before) balanceChanged.accept(amount);
    }

    static RegistryAccess builtInAccess() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    CompoundTag save(CompoundTag tag) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, builtInAccess());
        save(output);
        return tag.merge(output.buildResult());
    }

    void save(ValueOutput tag) {
        tag.putLong("Balance", balance);
        if (catalogOrder != null) tag.putInt("CatalogOrder", catalogOrder);
        if (paidDiscovery != null) tag.putBoolean("PaidDiscovery", paidDiscovery);
        tag.store("Discoveries", Identifier.CODEC.listOf(), List.copyOf(discoveries));
        tag.store("Favorites", Identifier.CODEC.listOf(), List.copyOf(favorites));
        if (selected != null) tag.store("Selection", Identifier.CODEC, selected);
        NonNullList<ItemStack> stacks = NonNullList.withSize(OUTPUTS, ItemStack.EMPTY);
        for (int i = 0; i < OUTPUTS; i++) stacks.set(i, output.getItem(i));
        ContainerHelper.saveAllItems(tag, stacks, false);
    }

    void load(CompoundTag tag) {
        load(TagValueInput.create(ProblemReporter.DISCARDING, builtInAccess(), tag));
    }

    void load(ValueInput tag) {
        balance = Math.max(0, tag.getLongOr("Balance", 0));
        int order = tag.getIntOr("CatalogOrder", -1);
        catalogOrder = order >= 0 && order < 6 ? order : null;
        paidDiscovery = tag.read("PaidDiscovery", Codec.BOOL).orElse(null);
        discoveries.clear();
        favorites.clear();
        tag.listOrEmpty("Discoveries", Identifier.CODEC).forEach(discoveries::add);
        tag.listOrEmpty("Favorites", Identifier.CODEC).forEach(id -> {
            if (discoveries.contains(id)) favorites.add(id);
        });
        selected = tag.read("Selection", Identifier.CODEC).orElse(null);
        NonNullList<ItemStack> stacks = NonNullList.withSize(OUTPUTS, ItemStack.EMPTY);
        for (var item : tag.listOrEmpty("Items", CompoundTag.CODEC)) {
            int slot = item.getIntOr("Slot", -1);
            if (slot < 0 || slot >= OUTPUTS) continue;
            var inputs = tag.lookup().createSerializationContext(NbtOps.INSTANCE);
            net.minecraft.nbt.Tag payload = item;
            if (item.contains("Count")) {
                payload = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, item),
                        3120, SharedConstants.getCurrentVersion().dataVersion().version()).getValue();
            }
            var parsed = ItemStack.CODEC.parse(inputs, payload);
            var stack = parsed.result().orElseThrow(() -> new IllegalStateException(
                    "Unable to recover TMU output slot " + slot + ": " + parsed.error().orElseThrow().message()));
            stacks.set(slot, stack);
        }
        for (int i = 0; i < OUTPUTS; i++) output.setItem(i, stacks.get(i));
        revision++;
    }
}
