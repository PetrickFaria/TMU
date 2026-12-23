package io.github.petrickfaria.tmu;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import java.util.function.Function;

final class TmuSavedData {
    private TmuSavedData() {}

    static <T extends SavedData> T get(MinecraftServer server, SavedDataType<T> type, Function<CompoundTag, T> decode) {
        var storage = server.overworld().getDataStorage();
        var existing = storage.get(type);
        if (existing != null) return existing;

        var folder = server.getWorldPath(LevelResource.ROOT).resolve("data");
        var current = folder.resolve(type.id() + ".dat");
        if (Files.exists(current)) throw new IllegalStateException("Cannot read TMU data " + current);
        var legacy = folder.resolve(Tmu.ID).resolve(type.id() + ".dat");
        if (!Files.exists(legacy)) return storage.computeIfAbsent(type);
        try {
            var root = NbtIo.readCompressed(legacy, NbtAccounter.unlimitedHeap());
            var data = decode.apply(root.getCompound("data").orElseThrow(() -> new IOException("Missing data tag")));
            storage.set(type, data);
            LogUtils.getLogger().info("Migrated legacy TMU data from {}", legacy);
            return data;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read legacy TMU data " + legacy, exception);
        }
    }
}
