package io.github.petrickfaria.tmu;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class TmuEntity extends BlockEntity implements MenuProvider {
    // Kept as a recovery source. The player's credit and the receipt are saved together.
    private TmuAccount legacy;
    private String legacySource = "";

    public TmuEntity(BlockPos pos, BlockState state) { super(Tmu.ENTITY.get(), pos, state); }

    boolean active() {
        return level != null && !level.isClientSide() && !isRemoved() && level.getBlockEntity(worldPosition) == this;
    }

    boolean hasContents() { return legacy != null; }

    void placedFromItem() {
        if (legacy != null && legacySource.isEmpty()) {
            legacySource = UUID.randomUUID().toString();
            setChanged();
        }
    }

    TmuAccount openAccount(Player player) {
        var data = TmuPlayerData.get((ServerLevel) level);
        if (legacy != null && !data.claim(source(), legacy, player.getUUID())) {
            player.displayClientMessage(Component.translatable("screen.tmu.migration_pending"), false);
        }
        return data.account(player.getUUID());
    }

    private String source() {
        if (!legacySource.isEmpty()) return legacySource;
        return level.dimension().identifier() + "/" + worldPosition.asLong();
    }

    @Override protected void saveAdditional(ValueOutput tag) {
        super.saveAdditional(tag);
        if (legacy != null) {
            legacy.save(tag);
            if (level != null || !legacySource.isEmpty()) tag.putString("LegacySource", source());
        }
    }

    @Override protected void loadAdditional(ValueInput tag) {
        super.loadAdditional(tag);
        var previous = new TmuAccount(() -> {});
        previous.load(tag);
        legacy = previous.hasContents() ? previous : null;
        legacySource = tag.getStringOr("LegacySource", "");
    }

    @Override public Component getDisplayName() { return Component.translatable("block.tmu.transmuter"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new TmuMenu(id, inventory, worldPosition, this);
    }
}
