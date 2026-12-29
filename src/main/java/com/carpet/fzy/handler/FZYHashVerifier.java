package com.carpet.fzy.handler;

import com.carpet.fzy.virtual.FZYVillagerManager;
import com.carpet.fzy.virtual.FZYVillagerStorage;
import com.carpet.fzy.virtual.FZYVirtualVillager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

public class FZYHashVerifier {
    private static int tick;
    private static final int HASH_INTERVAL = 6000;
    private static final int SAVE_INTERVAL = 1200;
    private static final AtomicBoolean SAVING = new AtomicBoolean(false);
    private static volatile boolean stopped = false;

    public static void register() {
        stopped = false;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++tick % HASH_INTERVAL == 0) verify();
            if (tick % SAVE_INTERVAL == 0) asyncSave(server);
        });
    }

    public static void stop() {
        stopped = true;
    }

    private static void verify() {
        if (stopped) return;
        boolean changed = false;
        for (FZYVirtualVillager vv : FZYVillagerManager.snapshot()) {
            int cur = FZYVirtualVillager.computeStateHash(vv.entityNbt);
            if (cur != vv.stateHash32) {
                vv.stateHash32 = cur;
                changed = true;
            }
        }
        if (changed) FZYVillagerManager.markDirty();
    }

    private static void asyncSave(MinecraftServer server) {
        if (stopped) return;
        if (!SAVING.compareAndSet(false, true)) return;
        if (!FZYVillagerManager.consumeDirty()) {
            SAVING.set(false);
            return;
        }

        List<FZYVirtualVillager> snap = FZYVillagerManager.snapshot();
        var path = server.getWorldPath(LevelResource.ROOT)
                .resolve("carpet-fzy-addition/virtual_villagers.nbt");

        CompletableFuture.runAsync(() -> {
            try {
                FZYVillagerStorage.save(path, snap);
            } finally {
                SAVING.set(false);
            }
        });
    }
}