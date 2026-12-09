package io.github.petrickfaria.tmu;

import java.util.List;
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
    public static final int WIDTH = 252;
    public static final int HEIGHT = 232;
    public static final int[] OUTPUT_X = {143, 162, 181, 200, 219};
    static final int PLAYER_START = 1 + TmuEntity.OUTPUTS;
    private final Player owner;
    private final BlockPos pos;
    private final TmuEntity machine;
    private final SimpleContainer input = new SimpleContainer(1);
    private long sentRevision = -1;
    private int sentPriceRevision = -1;
    private Packets.Snapshot snapshot;

    TmuMenu(int id, Inventory inventory, BlockPos pos, TmuEntity machine) {
        super(Tmu.MENU.get(), id);
        owner = inventory.player;
        this.machine = machine;
        this.pos = pos;
        addSlot(new Slot(input, 0, 18, 102) {
            @Override public boolean mayPlace(ItemStack stack) { return machine == null || machine.canDeposit(stack); }
        });
        var output = machine == null ? new SimpleContainer(TmuEntity.OUTPUTS) : machine.output();
        for (int slot = 0; slot < TmuEntity.OUTPUTS; slot++) {
            addSlot(new Slot(output, slot, OUTPUT_X[slot], 102) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, 9 + row * 9 + col, 46 + col * 18, 151 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 46 + col * 18, 209));
    }

    @Override public boolean stillValid(Player player) {
        return player == owner && (machine == null
                ? player.level.getBlockState(pos).is(Tmu.TRANSMUTER.get())
                : machine.active() && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 64);
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (machine != null && !stillValid(player)) return;
        if (slot == 0 && (type == ClickType.THROW || type == ClickType.CLONE)) return;
        super.clicked(slot, button, type, player);
        if (machine != null && machine.deposit(input.getItem(0))) input.setItem(0, ItemStack.EMPTY);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index <= 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        ItemStack current = slot.getItem();
        if (current.isEmpty()) return ItemStack.EMPTY;
        ItemStack previous = current.copy();
        if (index >= PLAYER_START) {
            if (machine == null || !machine.deposit(current)) return ItemStack.EMPTY;
        } else {
            if (!moveItemStackTo(current, PLAYER_START, slots.size(), true)) return ItemStack.EMPTY;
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

    void produce(ResourceLocation id, int button, ServerPlayer player) {
        if (machine != null && stillValid(player)) {
            machine.produce(id, button);
            broadcastChanges();
        }
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (machine != null && owner instanceof ServerPlayer player && stillValid(player)
                && (machine.revision() != sentRevision || Prices.revision() != sentPriceRevision)) {
            var catalog = machine.discoveries().stream()
                    .map(id -> new Packets.Entry(id, Prices.price(id))).filter(entry -> entry.cost() > 0).toList();
            Packets.send(player, new Packets.Snapshot(containerId, machine.balance(), catalog));
            sentRevision = machine.revision();
            sentPriceRevision = Prices.revision();
        }
    }

    public long balance() { return snapshot == null ? 0 : snapshot.balance(); }
    public List<Packets.Entry> catalog() { return snapshot == null ? List.of() : snapshot.catalog(); }
    public void snapshot(Packets.Snapshot update) { snapshot = update; }
}
