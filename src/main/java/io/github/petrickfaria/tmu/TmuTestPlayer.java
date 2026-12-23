package io.github.petrickfaria.tmu;

import com.mojang.authlib.GameProfile;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

final class TmuTestPlayer {
    private TmuTestPlayer() {}

    static ServerPlayer create(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tmu-test-player"), false);
        var player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        // These tests exercise server actions without joining the player list or negotiating a client session.
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            private final Channel channel = new EmbeddedChannel();

            @Override public Channel channel() { return channel; }
        };
        player.connection = new ServerGamePacketListenerImpl(server, connection, player, cookie) {
            @Override public void send(Packet<?> packet, ChannelFutureListener listener) {}
        };
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }
}
