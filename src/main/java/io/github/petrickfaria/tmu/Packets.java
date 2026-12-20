package io.github.petrickfaria.tmu;

import io.github.petrickfaria.tmu.client.ClientPackets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Packets {
    private static final String VERSION = "10";
    private static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(Tmu.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Packets() {}

    public enum Action {
        OPEN_CATALOG, BACK, SELECT, ORDER, TOGGLE_FAVORITE, SET_CATALOG_ORDER, SET_DISCOVERY_MODE, UNLOCK;

        boolean hasQuantity() { return this == ORDER || this == SET_CATALOG_ORDER || this == SET_DISCOVERY_MODE; }
        boolean hasExpectedCost() { return this == ORDER || this == UNLOCK; }

        boolean hasItem() {
            return this == SELECT || this == ORDER || this == TOGGLE_FAVORITE || this == UNLOCK;
        }
    }

    public record Entry(ResourceLocation id, long cost, boolean favorite, boolean locked) {
        public Entry(ResourceLocation id, long cost, boolean favorite) {
            this(id, cost, favorite, false);
        }
    }
    record Request(int menuId, UUID session, long sequence, Action action, ResourceLocation item, int quantity,
                   long expectedCost) {
        Request(int menuId, UUID session, long sequence, Action action, ResourceLocation item, int quantity) {
            this(menuId, session, sequence, action, item, quantity, 0);
        }

        static Request read(FriendlyByteBuf buffer) {
            int menuId = buffer.readVarInt();
            UUID session = buffer.readUUID();
            long sequence = buffer.readVarLong();
            Action action = buffer.readEnum(Action.class);
            ResourceLocation item = action.hasItem() ? buffer.readResourceLocation() : null;
            int quantity = action.hasQuantity() ? buffer.readUnsignedByte() : 0;
            long expectedCost = action.hasExpectedCost() ? buffer.readVarLong() : 0;
            return new Request(menuId, session, sequence, action, item, quantity, expectedCost);
        }
        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(menuId);
            buffer.writeUUID(session);
            buffer.writeVarLong(sequence);
            buffer.writeEnum(action);
            if (action.hasItem()) buffer.writeResourceLocation(item);
            if (action.hasQuantity()) buffer.writeByte(quantity);
            if (action.hasExpectedCost()) buffer.writeVarLong(expectedCost);
        }
    }

    public record Snapshot(int menuId, UUID session, long balance, ResourceLocation selected, int catalogOrder, boolean paidDiscovery, List<Entry> catalog) {
        static Snapshot read(FriendlyByteBuf buffer) {
            int menuId = buffer.readVarInt();
            UUID session = buffer.readUUID();
            long balance = buffer.readVarLong();
            ResourceLocation selected = buffer.readBoolean() ? buffer.readResourceLocation() : null;
            int catalogOrder = buffer.readUnsignedByte();
            boolean paidDiscovery = buffer.readBoolean();
            int count = buffer.readVarInt();
            if (count < 0 || count > 65536) throw new IllegalArgumentException("Invalid TMU catalog length");
            var entries = new ArrayList<Entry>(count);
            for (int i = 0; i < count; i++) entries.add(new Entry(buffer.readResourceLocation(), buffer.readVarLong(), buffer.readBoolean(), buffer.readBoolean()));
            return new Snapshot(menuId, session, balance, selected, catalogOrder, paidDiscovery, List.copyOf(entries));
        }
        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(menuId);
            buffer.writeUUID(session);
            buffer.writeVarLong(balance);
            buffer.writeBoolean(selected != null);
            if (selected != null) buffer.writeResourceLocation(selected);
            buffer.writeByte(catalogOrder);
            buffer.writeBoolean(paidDiscovery);
            buffer.writeVarInt(catalog.size());
            for (Entry entry : catalog) {
                buffer.writeResourceLocation(entry.id());
                buffer.writeVarLong(entry.cost());
                buffer.writeBoolean(entry.favorite());
                buffer.writeBoolean(entry.locked());
            }
        }
    }

    public record PriceSheet(Map<ResourceLocation, Long> prices) {
        static PriceSheet read(FriendlyByteBuf buffer) {
            int count = buffer.readVarInt();
            if (count < 0 || count > 65536) throw new IllegalArgumentException("Invalid TMU price list length");
            var values = new HashMap<ResourceLocation, Long>();
            for (int i = 0; i < count; i++) values.put(buffer.readResourceLocation(), buffer.readVarLong());
            return new PriceSheet(Map.copyOf(values));
        }

        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(prices.size());
            prices.forEach((id, units) -> {
                buffer.writeResourceLocation(id);
                buffer.writeVarLong(units);
            });
        }
    }

    record Balance(long wholeTmu) {
        static Balance read(FriendlyByteBuf buffer) { return new Balance(buffer.readVarLong()); }
        void write(FriendlyByteBuf buffer) { buffer.writeVarLong(wholeTmu); }
    }

    public record ArcaneStrike(ResourceLocation dimension, Vec3 impact, long seed) {
        static ArcaneStrike read(FriendlyByteBuf buffer) {
            return new ArcaneStrike(buffer.readResourceLocation(),
                    new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readLong());
        }

        void write(FriendlyByteBuf buffer) {
            buffer.writeResourceLocation(dimension);
            buffer.writeDouble(impact.x);
            buffer.writeDouble(impact.y);
            buffer.writeDouble(impact.z);
            buffer.writeLong(seed);
        }
    }

    static void register() {
        CHANNEL.messageBuilder(Request.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Request::write).decoder(Request::read)
                .consumerMainThread((request, context) -> {
                    ServerPlayer sender = context.get().getSender();
                    if (sender != null && sender.containerMenu instanceof TmuMenu menu && menu.handle(request, sender)) {
                        menu.broadcastChanges();
                    }
                }).add();
        CHANNEL.messageBuilder(Snapshot.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::write).decoder(Snapshot::read)
                .consumerMainThread((snapshot, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.receive(snapshot))).add();
        CHANNEL.messageBuilder(PriceSheet.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PriceSheet::write).decoder(PriceSheet::read)
                .consumerMainThread((sheet, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.receivePrices(sheet))).add();
        CHANNEL.messageBuilder(Balance.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Balance::write).decoder(Balance::read)
                .consumerMainThread((balance, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.receiveBalance(balance.wholeTmu()))).add();
        CHANNEL.messageBuilder(ArcaneStrike.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ArcaneStrike::write).decoder(ArcaneStrike::read)
                .consumerMainThread((strike, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.receiveStrike(strike))).add();
    }

    static void sendPrices(ServerPlayer player, PriceSheet sheet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), sheet);
    }

    static void broadcastPrices(PlayerList players) {
        var sheet = new PriceSheet(Prices.table());
        for (var player : players.getPlayers()) {
            sendPrices(player, sheet);
            if (player.containerMenu instanceof TmuMenu menu) menu.broadcastChanges();
        }
    }

    static void sendBalance(ServerPlayer player, long amount) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Balance(amount));
    }

    static void sendArcaneStrike(ServerLevel level, Vec3 impact) {
        if (level.players().isEmpty()) return;
        var target = new PacketDistributor.TargetPoint(impact.x, impact.y, impact.z, 64, level.dimension());
        CHANNEL.send(PacketDistributor.NEAR.with(() -> target),
                new ArcaneStrike(level.dimension().location(), impact, level.random.nextLong()));
    }

    static void send(ServerPlayer player, Snapshot snapshot) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), snapshot);
    }

    static void request(Request request) { CHANNEL.sendToServer(request); }
}
