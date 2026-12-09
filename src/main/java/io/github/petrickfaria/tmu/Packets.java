package io.github.petrickfaria.tmu;

import io.github.petrickfaria.tmu.client.ClientPackets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Packets {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(Tmu.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Packets() {}

    public record Entry(ResourceLocation id, long cost) {}
    record Order(int menuId, ResourceLocation item, int button) {}
    public record Snapshot(int menuId, long balance, List<Entry> catalog) {
        static Snapshot read(FriendlyByteBuf buffer) {
            int menuId = buffer.readVarInt();
            long balance = buffer.readVarLong();
            int count = buffer.readVarInt();
            if (count < 0 || count > 65536) throw new IllegalArgumentException("Invalid TMU catalog length");
            var entries = new ArrayList<Entry>(count);
            for (int i = 0; i < count; i++) entries.add(new Entry(buffer.readResourceLocation(), buffer.readVarLong()));
            return new Snapshot(menuId, balance, List.copyOf(entries));
        }
        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(menuId);
            buffer.writeVarLong(balance);
            buffer.writeVarInt(catalog.size());
            for (Entry entry : catalog) {
                buffer.writeResourceLocation(entry.id());
                buffer.writeVarLong(entry.cost());
            }
        }
    }

    static void register() {
        CHANNEL.messageBuilder(Order.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((request, buf) -> {
                    buf.writeVarInt(request.menuId());
                    buf.writeResourceLocation(request.item());
                    buf.writeByte(request.button());
                }).decoder(buf -> new Order(buf.readVarInt(), buf.readResourceLocation(), buf.readUnsignedByte()))
                .consumerMainThread((request, context) -> {
                    ServerPlayer sender = context.get().getSender();
                    if (sender != null && sender.containerMenu instanceof TmuMenu menu && menu.containerId == request.menuId()) {
                        menu.produce(request.item(), request.button(), sender);
                    }
                }).add();
        CHANNEL.messageBuilder(Snapshot.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::write).decoder(Snapshot::read)
                .consumerMainThread((snapshot, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.receive(snapshot))).add();
    }

    static void send(ServerPlayer player, Snapshot snapshot) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), snapshot);
    }

    public static void order(int menuId, ResourceLocation item, int index) {
        CHANNEL.sendToServer(new Order(menuId, item, index));
    }
}
