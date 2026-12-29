package com.carpet.fzy;

import com.carpet.fzy.handler.FZYQueueHandler;
import com.carpet.fzy.virtual.FZYVillagerManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

public class FZYChunkHandler {
    public static void register() {
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (FZYExtension.isFull()) {
                scanAndQueue(level, chunk.getPos());
            }
        });
    }

    public static void scanAndQueue(ServerLevel level, ChunkPos pos) {
        if (!FZYExtension.isFull()) return;

        FZYPointManager.scanChunkAndRegister(level, pos, FZYSettings.VillagerThreshold);

        FZYPoint point = FZYPointManager.getPointByChunk(pos);
        if (point == null || !point.isOptimized) return;

        AABB chunkBox = new AABB(
                pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(),
                pos.getMaxBlockX() + 1, level.getMaxY(), pos.getMaxBlockZ() + 1
        );

        for (Villager villager : level.getEntitiesOfClass(Villager.class, chunkBox)) {
            if (FZYVillagerManager.isVirtualized(villager)) {
                villager.discard();
                continue;
            }
            if (villager.getBlockY() >= point.topY - FZYSettings.KeepHeight) continue;

            boolean playerNear = level.getNearestPlayer(
                    villager.getX(), villager.getY(), villager.getZ(),
                    FZYSettings.PlayerProtectRadius, false
            ) != null;

            if (!playerNear) FZYQueueHandler.addToQueue(villager);
        }
    }
}