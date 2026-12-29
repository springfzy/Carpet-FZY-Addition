package com.carpet.fzy.handler;

import com.carpet.fzy.FZYChunkHandler;
import com.carpet.fzy.FZYExtension;
import com.carpet.fzy.FZYPoint;
import com.carpet.fzy.FZYPointManager;
import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.virtual.FZYVillagerManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;

import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class FZYQueueHandler {
    private static final Queue<Villager> QUEUE = new ConcurrentLinkedQueue<>();
    private static final Set<UUID> PENDING = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<ChunkPos, Long> LAST_SCAN = new ConcurrentHashMap<>();
    private static final int BATCH_SIZE = 12;
    private static int tickCounter = 0;
    private static int pointSaveCounter = 0;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (FZYSettings.RestoreVillagers) {
                FZYSettings.RestoreVillagers = false;
                int totalRestored = 0;
                for (ServerLevel level : server.getAllLevels()) {
                    totalRestored += FZYVillagerManager.restoreAll(level);
                }
                System.out.println("[carpet-FZY] 根据 Carpet 开关，恢复了 " + totalRestored + " 个隐藏村民。");
            }

            int processed = 0;
            while (processed < BATCH_SIZE && !QUEUE.isEmpty()) {
                Villager villager = QUEUE.poll();
                if (villager != null) {
                    PENDING.remove(villager.getUUID());
                    if (villager.isAlive() && !villager.isRemoved()
                            && villager.level() instanceof ServerLevel) {
                        FZYPoint point = FZYPointManager.getPointByVillager(villager.getUUID());
                        if (point != null && point.isOptimized
                                && !FZYVillagerManager.isVirtualized(villager)) {
                            FZYVillagerManager.virtualizeNow(villager, point);
                        }
                    }
                    processed++;
                }
            }

            if (++pointSaveCounter >= 1200) {
                pointSaveCounter = 0;
                FZYPointManager.saveIfDirty(server);
                LAST_SCAN.clear();
            }

            if (++tickCounter >= 20) {
                tickCounter = 0;
                server.getAllLevels().forEach(FZYPointManager::tickPoints);

                if (FZYExtension.isFull()) {
                    long now = server.getTickCount();
                    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        if (player.level() instanceof ServerLevel level) {
                            ChunkPos center = player.chunkPosition();
                            for (int dx = -1; dx <= 1; dx++) {
                                for (int dz = -1; dz <= 1; dz++) {
                                    ChunkPos targetPos = new ChunkPos(center.x() + dx, center.z() + dz);
                                    Long last = LAST_SCAN.get(targetPos);
                                    if (last != null && now - last < 100) continue;
                                    LAST_SCAN.put(targetPos, now);

                                    FZYPointManager.scanChunkAndRegister(
                                            level, targetPos, FZYSettings.VillagerThreshold);
                                    FZYPoint point = FZYPointManager.getPointByChunk(targetPos);
                                    if (point != null && point.isOptimized) {
                                        FZYChunkHandler.scanAndQueue(level, targetPos);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        });
    }

    public static void addToQueue(Villager villager) {
        if (villager.isRemoved() || !villager.isAlive()) return;
        if (!PENDING.add(villager.getUUID())) return;
        QUEUE.add(villager);
    }

    public static void clear() {
        QUEUE.clear();
        PENDING.clear();
        LAST_SCAN.clear();
    }
}