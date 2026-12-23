package io.github.petrickfaria.tmu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Packets {
    private Packets() {}

    public enum Action {
        OPEN_CATALOG, BACK, SELECT, ORDER, TOGGLE_FAVORITE, SET_CATALOG_ORDER, SET_DISCOVERY_MODE, UNLOCK;

        boolean hasQuantity() { return this == ORDER || this == SET_CATALOG_ORDER || this == SET_DISCOVERY_MODE; }
        boolean hasExpectedCost() { return this == ORDER || this == UNLOCK; }

        boolean hasItem() {
            return this == SELECT || this == ORDER || this == TOGGLE_FAVORITE || this == UNLOCK;
        }
    }

    public record Entry(Identifier id, long cost, boolean favorite, boolean locked) {
        public Entry(Identifier id, long cost, boolean favorite) {
            this(id, cost, favorite, false);
        }
    }
    record Request(int menuId, UUID session, long sequence, Action action, Identifier item, int quantity,
                   long expectedCost) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Tmu.id("request"));
        static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.ofMember(Request::write, Request::read);
        @Override public Type<Request> type() { return TYPE; }

        Request(int menuId, UUID session, long sequence, Action action, Identifier item, int quantity) {
            this(menuId, session, sequence, action, item, quantity, 0);
        }

        static Request read(FriendlyByteBuf buffer) {
            int menuId = buffer.readVarInt();
            UUID session = buffer.readUUID();
            long sequence = buffer.readVarLong();
            Action action = buffer.readEnum(Action.class);
            Identifier item = action.hasItem() ? buffer.readIdentifier() : null;
            int quantity = action.hasQuantity() ? buffer.readUnsignedByte() : 0;
            long expectedCost = action.hasExpectedCost() ? buffer.readVarLong() : 0;
            return new Request(menuId, session, sequence, action, item, quantity, expectedCost);
        }
        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(menuId);
            buffer.writeUUID(session);
            buffer.writeVarLong(sequence);
            buffer.writeEnum(action);
            if (action.hasItem()) buffer.writeIdentifier(item);
            if (action.hasQuantity()) buffer.writeByte(quantity);
            if (action.hasExpectedCost()) buffer.writeVarLong(expectedCost);
        }
    }

    public record Snapshot(int menuId, UUID session, long balance, Identifier selected, int catalogOrder, boolean paidDiscovery, List<Entry> catalog) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(Tmu.id("snapshot"));
        static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC = StreamCodec.ofMember(Snapshot::write, Snapshot::read);
        @Override public Type<Snapshot> type() { return TYPE; }

        static Snapshot read(FriendlyByteBuf buffer) {
            int menuId = buffer.readVarInt();
            UUID session = buffer.readUUID();
            long balance = buffer.readVarLong();
            Identifier selected = buffer.readBoolean() ? buffer.readIdentifier() : null;
            int catalogOrder = buffer.readUnsignedByte();
            boolean paidDiscovery = buffer.readBoolean();
            int count = buffer.readVarInt();
            if (count < 0 || count > 65536) throw new IllegalArgumentException("Invalid TMU catalog length");
            var entries = new ArrayList<Entry>(count);
            for (int i = 0; i < count; i++) entries.add(new Entry(buffer.readIdentifier(), buffer.readVarLong(), buffer.readBoolean(), buffer.readBoolean()));
            return new Snapshot(menuId, session, balance, selected, catalogOrder, paidDiscovery, List.copyOf(entries));
        }
        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(menuId);
            buffer.writeUUID(session);
            buffer.writeVarLong(balance);
            buffer.writeBoolean(selected != null);
            if (selected != null) buffer.writeIdentifier(selected);
            buffer.writeByte(catalogOrder);
            buffer.writeBoolean(paidDiscovery);
            buffer.writeVarInt(catalog.size());
            for (Entry entry : catalog) {
                buffer.writeIdentifier(entry.id());
                buffer.writeVarLong(entry.cost());
                buffer.writeBoolean(entry.favorite());
                buffer.writeBoolean(entry.locked());
            }
        }
    }

    public record PriceSheet(Map<Identifier, Long> prices) implements CustomPacketPayload {
        public static final Type<PriceSheet> TYPE = new Type<>(Tmu.id("prices"));
        static final StreamCodec<FriendlyByteBuf, PriceSheet> CODEC = StreamCodec.ofMember(PriceSheet::write, PriceSheet::read);
        @Override public Type<PriceSheet> type() { return TYPE; }

        static PriceSheet read(FriendlyByteBuf buffer) {
            int count = buffer.readVarInt();
            if (count < 0 || count > 65536) throw new IllegalArgumentException("Invalid TMU price list length");
            var values = new HashMap<Identifier, Long>();
            for (int i = 0; i < count; i++) values.put(buffer.readIdentifier(), buffer.readVarLong());
            return new PriceSheet(Map.copyOf(values));
        }

        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(prices.size());
            prices.forEach((id, units) -> {
                buffer.writeIdentifier(id);
                buffer.writeVarLong(units);
            });
        }
    }

    public record Balance(long wholeTmu) implements CustomPacketPayload {
        public static final Type<Balance> TYPE = new Type<>(Tmu.id("balance"));
        static final StreamCodec<FriendlyByteBuf, Balance> CODEC = StreamCodec.ofMember(Balance::write, Balance::read);
        @Override public Type<Balance> type() { return TYPE; }

        static Balance read(FriendlyByteBuf buffer) { return new Balance(buffer.readVarLong()); }
        void write(FriendlyByteBuf buffer) { buffer.writeVarLong(wholeTmu); }
    }

    public record ArcaneStrike(Identifier dimension, int entityId, Vec3 impact, long seed) implements CustomPacketPayload {
        public static final Type<ArcaneStrike> TYPE = new Type<>(Tmu.id("arcane_strike"));
        static final StreamCodec<FriendlyByteBuf, ArcaneStrike> CODEC = StreamCodec.ofMember(ArcaneStrike::write, ArcaneStrike::read);
        @Override public Type<ArcaneStrike> type() { return TYPE; }

        static ArcaneStrike read(FriendlyByteBuf buffer) {
            return new ArcaneStrike(buffer.readIdentifier(), buffer.readVarInt(),
                    new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readLong());
        }

        void write(FriendlyByteBuf buffer) {
            buffer.writeIdentifier(dimension);
            buffer.writeVarInt(entityId);
            buffer.writeDouble(impact.x);
            buffer.writeDouble(impact.y);
            buffer.writeDouble(impact.z);
            buffer.writeLong(seed);
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Request.TYPE, Request.CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer sender && sender.containerMenu instanceof TmuMenu menu
                    && menu.handle(request, sender)) {
                menu.broadcastChanges();
            }
        });
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC);
        registrar.playToClient(PriceSheet.TYPE, PriceSheet.CODEC);
        registrar.playToClient(Balance.TYPE, Balance.CODEC);
        registrar.playToClient(ArcaneStrike.TYPE, ArcaneStrike.CODEC);
    }

    static void sendPrices(ServerPlayer player, PriceSheet sheet) {
        PacketDistributor.sendToPlayer(player, sheet);
    }

    static void broadcastPrices(PlayerList players) {
        var sheet = new PriceSheet(Prices.table());
        for (var player : players.getPlayers()) {
            sendPrices(player, sheet);
            if (player.containerMenu instanceof TmuMenu menu) menu.broadcastChanges();
        }
    }

    static void sendBalance(ServerPlayer player, long amount) {
        PacketDistributor.sendToPlayer(player, new Balance(amount));
    }

    static void sendArcaneStrike(ServerLevel level, int entityId, Vec3 impact) {
        if (level.players().isEmpty()) return;
        PacketDistributor.sendToPlayersNear(level, null, impact.x, impact.y, impact.z, 64,
                new ArcaneStrike(level.dimension().identifier(), entityId, impact, level.getRandom().nextLong()));
    }

    static void send(ServerPlayer player, Snapshot snapshot) {
        PacketDistributor.sendToPlayer(player, snapshot);
    }

    static void request(Request request) { ClientPacketDistributor.sendToServer(request); }
}
