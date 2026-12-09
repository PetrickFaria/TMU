package io.github.petrickfaria.tmu;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class TmuMenu extends AbstractContainerMenu {
    static final int[] QUANTITIES = {1, 5, 10, 25, 50, Integer.MAX_VALUE};
    public static final int WIDTH = 294;
    public static final int HEIGHT = 234;
    public static final int INPUT_X = 51;
    public static final int MACHINE_Y = 113;
    public static final int OUTPUT_X = 160;
    public static final int OUTPUT_SPACING = 21;
    public static final int INVENTORY_X = 67;
    public static final int INVENTORY_Y = 158;
    public static final int HOTBAR_Y = 213;
    static final int PLAYER_START = 1 + TmuEntity.OUTPUTS;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private final Player owner;
    private final BlockPos pos;
    private final TmuEntity machine;
    private final SimpleContainer input = new SimpleContainer(1);
    private final UUID session = UUID.randomUUID();
    private boolean catalogOpen;
    private long lastRequest;
    private long sentRevision = -1;
    private int sentPriceRevision = -1;
    private Packets.Snapshot snapshot;

    TmuMenu(int id, Inventory inventory, BlockPos pos, TmuEntity machine) {
        super(Tmu.MENU.get(), id);
        owner = inventory.player;
        this.machine = machine;
        this.pos = pos;
        addSlot(new Slot(input, 0, INPUT_X, MACHINE_Y) {
            @Override public boolean isActive() { return !catalogOpen; }
            @Override public boolean mayPlace(ItemStack stack) {
                return !catalogOpen && (machine == null || machine.canDeposit(stack));
            }
        });
        var output = machine == null ? new SimpleContainer(TmuEntity.OUTPUTS) : machine.output();
        for (int slot = 0; slot < TmuEntity.OUTPUTS; slot++) {
            addSlot(new Slot(output, slot, OUTPUT_X + slot * OUTPUT_SPACING, MACHINE_Y) {
                @Override public boolean isActive() { return !catalogOpen; }
                @Override public boolean mayPickup(Player player) { return !catalogOpen; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, INVENTORY_X + col * 18, HOTBAR_Y));
        }
    }

    @Override public boolean stillValid(Player player) {
        return player == owner && (machine == null
                ? player.level.getBlockState(pos).is(Tmu.TRANSMUTER.get())
                : machine.active() && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 64);
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (machine != null && !stillValid(player)) return;
        if (catalogOpen && slot >= 0 && slot < PLAYER_START) return;
        if (slot == 0 && (type == ClickType.THROW || type == ClickType.CLONE)) return;
        super.clicked(slot, button, type, player);
        if (machine != null && !catalogOpen && machine.deposit(input.getItem(0))) input.setItem(0, ItemStack.EMPTY);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.isActive(); }

    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) { return slot.isActive(); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index <= 0 || index >= slots.size() || !stillValid(player) || !slots.get(index).isActive()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        ItemStack current = slot.getItem();
        if (current.isEmpty()) return ItemStack.EMPTY;
        ItemStack previous = current.copy();
        if (catalogOpen) {
            boolean moved = index < HOTBAR_START
                    ? moveItemStackTo(current, HOTBAR_START, slots.size(), false)
                    : moveItemStackTo(current, PLAYER_START, HOTBAR_START, false);
            if (!moved) return ItemStack.EMPTY;
        } else if (index >= PLAYER_START) {
            if (machine == null || !machine.deposit(current)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(current, PLAYER_START, slots.size(), true)) {
            return ItemStack.EMPTY;
        }
        if (current.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, current);
        return previous;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (machine != null) clearContainer(player, input);
    }

    UUID session() { return session; }

    // Server-thread only. The per-opening session and incrementing request prevent replay
    // even if vanilla later reuses the same container ID.
    boolean handle(Packets.Request request, Player player) {
        if (machine == null || request.menuId() != containerId || !session.equals(request.session())
                || request.sequence() != lastRequest + 1 || !stillValid(player)) return false;
        lastRequest = request.sequence();
        switch (request.action()) {
            case OPEN_CATALOG -> catalogOpen = true;
            case BACK -> catalogOpen = false;
            case SELECT -> {
                if (!catalogOpen) return false;
                catalogOpen = false;
                if (!machine.select(request.item())) return false;
            }
            case TOGGLE_FAVORITE -> {
                return catalogOpen && machine.toggleFavorite(request.item());
            }
            case ORDER -> {
                if (catalogOpen || request.item() == null || !request.item().equals(machine.selection())) return false;
                return machine.produce(request.item(), request.quantity()) > 0;
            }
        }
        return true;
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (machine == null || !(owner instanceof ServerPlayer player) || !stillValid(player)) return;
        ResourceLocation selected = machine.selection();
        if (machine.revision() == sentRevision && Prices.revision() == sentPriceRevision) return;
        List<Packets.Entry> catalog = machine.discoveries().stream()
                .map(id -> new Packets.Entry(id, Prices.price(id), machine.isFavorite(id)))
                .filter(entry -> entry.cost() > 0).toList();
        Packets.send(player, new Packets.Snapshot(containerId, session, machine.balance(), selected, catalog));
        sentRevision = machine.revision();
        sentPriceRevision = Prices.revision();
    }

    public long balance() { return snapshot == null ? 0 : snapshot.balance(); }
    public ResourceLocation selection() { return snapshot == null ? null : snapshot.selected(); }
    public List<Packets.Entry> catalog() { return snapshot == null ? List.of() : snapshot.catalog(); }
    public void snapshot(Packets.Snapshot update) {
        if (snapshot == null || snapshot.session().equals(update.session())) snapshot = update;
    }

    public boolean request(Packets.Action action, ResourceLocation item, int quantity) {
        if (snapshot == null) return false;
        Packets.request(new Packets.Request(containerId, snapshot.session(), ++lastRequest, action, item, quantity));
        if (action == Packets.Action.OPEN_CATALOG) catalogOpen = true;
        if (action == Packets.Action.SELECT || action == Packets.Action.BACK) catalogOpen = false;
        return true;
    }
}
