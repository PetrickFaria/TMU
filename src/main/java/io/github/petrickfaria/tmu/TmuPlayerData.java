package io.github.petrickfaria.tmu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

final class TmuPlayerData extends SavedData {
    private static final SavedDataType<TmuPlayerData> TYPE = new SavedDataType<>(Tmu.id("tmu_players"),
            TmuPlayerData::new, CompoundTag.CODEC.xmap(TmuPlayerData::pending, data -> data.save(new CompoundTag())), null);
    private MinecraftServer server;
    private CompoundTag pending;
    private final Map<UUID, TmuAccount> accounts = new HashMap<>();
    private final Set<String> claimedSources = new HashSet<>();

    private static TmuPlayerData pending(CompoundTag tag) {
        var data = new TmuPlayerData();
        data.pending = tag;
        return data;
    }

    static TmuPlayerData get(ServerLevel level) {
        var server = level.getServer();
        var data = TmuSavedData.get(server, TYPE, TmuPlayerData::pending);
        if (data.server == null) {
            data.server = server;
            data.readPending();
        }
        return data;
    }

    private void readPending() {
        if (pending == null) return;
        var registries = server == null ? TmuAccount.builtInAccess() : server.registryAccess();
        for (var entry : pending.getListOrEmpty("Players")) {
            var player = entry.asCompound().orElseThrow();
            var id = player.read("Player", UUIDUtil.CODEC).orElseThrow();
            account(id).load(TagValueInput.create(ProblemReporter.DISCARDING, registries, player));
        }
        for (var source : pending.getListOrEmpty("ClaimedSources")) {
            claimedSources.add(source.asString().orElseThrow());
        }
        pending = null;
    }

    TmuAccount account(UUID player) {
        return accounts.computeIfAbsent(player, id -> new TmuAccount(this::setDirty, amount -> {
            if (server != null) {
                var online = server.getPlayerList().getPlayer(id);
                if (online != null && online.connection != null) Packets.sendBalance(online, amount);
            }
        }));
    }

    static void syncBalance(ServerPlayer player) {
        Packets.sendBalance(player, get(player.level()).account(player.getUUID()).wholeBalance());
    }

    boolean claim(String source, TmuAccount legacy, UUID player) {
        if (claimedSources.contains(source)) return true;
        if (!account(player).merge(legacy)) return false;
        claimedSources.add(source);
        setDirty();
        return true;
    }

    static TmuPlayerData load(CompoundTag tag) {
        var data = pending(tag);
        data.readPending();
        return data;
    }

    CompoundTag save(CompoundTag tag) {
        if (pending != null) return pending;
        var registries = server == null ? TmuAccount.builtInAccess() : server.registryAccess();
        var players = new ListTag();
        accounts.forEach((id, account) -> {
            if (!account.hasContents()) return;
            var player = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
            account.save(player);
            player.store("Player", UUIDUtil.CODEC, id);
            players.add(player.buildResult());
        });
        tag.put("Players", players);
        var sources = new ListTag();
        claimedSources.forEach(source -> sources.add(StringTag.valueOf(source)));
        tag.put("ClaimedSources", sources);
        return tag;
    }
}
