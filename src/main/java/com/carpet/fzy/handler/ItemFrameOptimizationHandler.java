package com.carpet.fzy.handler;

import com.carpet.fzy.FZYSettings;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.AABB;

import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class ItemFrameOptimizationHandler {
    private static final Set<ItemFrame> FRAMES = ConcurrentHashMap.newKeySet();
    private static final Queue<ItemFrame> QUEUE = new ConcurrentLinkedQueue<>();
    private static int tickCounter = 0;
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof ItemFrame frame) {
                FRAMES.add(frame);
                QUEUE.add(frame);
            }
        });

        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof ItemFrame frame) {
                FRAMES.remove(frame);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!FZYSettings.ItemFrameOptimization || !FZYSettings.ItemFramePeriodicCheck) return;

            int interval = Math.max(20, FZYSettings.ItemFrameCheckInterval);
            if (++tickCounter < interval) return;
            tickCounter = 0;

            int batch = Math.max(1, FZYSettings.ItemFrameCheckBatch);
            for (int i = 0; i < batch; i++) {
                ItemFrame frame = QUEUE.poll();
                if (frame == null) break;
                if (!frame.isAlive() || frame.isRemoved() || !FRAMES.contains(frame)) continue;

                frame.tick();
                if (frame.isAlive() && !frame.isRemoved()) {
                    QUEUE.add(frame);
                }
            }
        });
    }

    public static void onInteract(ItemFrame frame) {
        if (!FZYSettings.ItemFrameOptimization || !FZYSettings.ItemFrameTickOnInteract) return;
        if (!(frame.level() instanceof ServerLevel)) return;
        if (frame.isAlive() && !frame.isRemoved()) {
            frame.tick();
        }
    }

    public static void rebuildAll(MinecraftServer server) {
        FRAMES.clear();
        QUEUE.clear();
        if (!FZYSettings.ItemFrameOptimization) return;

        for (ServerLevel level : server.getAllLevels()) {
            AABB box = new AABB(-30000000, level.getMinY(), -30000000,
                    30000000, level.getMaxY(), 30000000);
            for (ItemFrame frame : level.getEntitiesOfClass(ItemFrame.class, box)) {
                FRAMES.add(frame);
                QUEUE.add(frame);
            }
        }
    }

    public static void clear() {
        FRAMES.clear();
        QUEUE.clear();
    }
}