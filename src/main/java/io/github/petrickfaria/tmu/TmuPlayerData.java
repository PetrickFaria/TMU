package io.github.petrickfaria.tmu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

final class TmuPlayerData extends SavedData {
    private final Map<UUID, TmuAccount> accounts = new HashMap<>();
    private final Set<String> claimedSources = new HashSet<>();

    static TmuPlayerData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(TmuPlayerData::load, TmuPlayerData::new, "tmu_players");
    }

    TmuAccount account(UUID player) {
        return accounts.computeIfAbsent(player, ignored -> new TmuAccount(this::setDirty));
    }

    boolean claim(String source, TmuAccount legacy, UUID player) {
        if (claimedSources.contains(source)) return true;
        if (!account(player).merge(legacy)) return false;
        claimedSources.add(source);
        setDirty();
        return true;
    }

    static TmuPlayerData load(CompoundTag tag) {
        var data = new TmuPlayerData();
        for (Tag entry : tag.getList("Players", Tag.TAG_COMPOUND)) {
            var player = (CompoundTag) entry;
            if (player.hasUUID("Player")) data.account(player.getUUID("Player")).load(player);
        }
        for (Tag source : tag.getList("ClaimedSources", Tag.TAG_STRING)) {
            data.claimedSources.add(source.getAsString());
        }
        data.setDirty(false);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var players = new ListTag();
        accounts.forEach((id, account) -> {
            if (!account.hasContents()) return;
            var player = account.save(new CompoundTag());
            player.putUUID("Player", id);
            players.add(player);
        });
        tag.put("Players", players);
        var sources = new ListTag();
        claimedSources.forEach(source -> sources.add(StringTag.valueOf(source)));
        tag.put("ClaimedSources", sources);
        return tag;
    }
}
