package com.carpet.fzy.handler;

import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.access.FZYBoatAccess;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BoatOptimizationHandler {
    private static final Map<String, Set<UUID>> CHUNK_BOATS = new ConcurrentHashMap<>();
    private static final Map<UUID, AbstractBoat> BOATS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> UUID_CHUNK = new ConcurrentHashMap<>();
    private static String lastRuleKey = "";
    private static int ruleCheckCounter = 0;
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof AbstractBoat boat) {
                registerBoat(boat);
            }
        });

        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof AbstractBoat boat) {
                unregisterBoat(boat);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ruleCheckCounter < 100) return;
            ruleCheckCounter = 0;
            String key = FZYSettings.BoatOptimization + "|" + FZYSettings.BoatMaxActivePerChunk;
            if (!key.equals(lastRuleKey)) {
                lastRuleKey = key;
                rebuildAll(server);
            }
        });
    }

    public static void rebuildAll(MinecraftServer server) {
        for (AbstractBoat boat : BOATS.values()) {
            if (boat instanceof FZYBoatAccess acc) acc.fzySetFrozen(false);
        }
        CHUNK_BOATS.clear();
        BOATS.clear();
        UUID_CHUNK.clear();

        if (!FZYSettings.BoatOptimization) {
            lastRuleKey = FZYSettings.BoatOptimization + "|" + FZYSettings.BoatMaxActivePerChunk;
            return;
        }

        for (ServerLevel level : server.getAllLevels()) {
            AABB box = new AABB(-30000000, level.getMinY(), -30000000,
                    30000000, level.getMaxY(), 30000000);
            for (AbstractBoat boat : level.getEntitiesOfClass(AbstractBoat.class, box)) {
                registerBoat(boat);
            }
        }
        lastRuleKey = FZYSettings.BoatOptimization + "|" + FZYSettings.BoatMaxActivePerChunk;
    }

    private static void registerBoat(AbstractBoat boat) {
        if (!FZYSettings.BoatOptimization) return;

        String key = chunkKey(boat);
        UUID id = boat.getUUID();

        BOATS.put(id, boat);
        UUID_CHUNK.put(id, key);
        CHUNK_BOATS.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(id);
        evaluateChunk(key);
    }

    private static void unregisterBoat(AbstractBoat boat) {
        UUID id = boat.getUUID();
        String key = UUID_CHUNK.remove(id);
        BOATS.remove(id);

        if (boat instanceof FZYBoatAccess acc) {
            acc.fzySetFrozen(false);
        }

        if (key != null) {
            Set<UUID> set = CHUNK_BOATS.get(key);
            if (set != null) {
                set.remove(id);
                if (set.isEmpty()) CHUNK_BOATS.remove(key);
            }
            evaluateChunk(key);
        }
    }

    private static void evaluateChunk(String key) {
        Set<UUID> set = CHUNK_BOATS.get(key);
        if (set == null) return;

        boolean over = FZYSettings.BoatOptimization
                && set.size() > FZYSettings.BoatMaxActivePerChunk;

        for (UUID id : set) {
            AbstractBoat boat = BOATS.get(id);
            if (boat instanceof FZYBoatAccess acc) {
                acc.fzySetFrozen(over);
            }
        }
    }

    private static String chunkKey(AbstractBoat boat) {
        ChunkPos p = boat.chunkPosition();
        return boat.level().dimension().identifier() + ":" + p.x() + ":" + p.z();
    }

    public static void clear() {
        for (AbstractBoat boat : BOATS.values()) {
            if (boat instanceof FZYBoatAccess acc) acc.fzySetFrozen(false);
        }
        CHUNK_BOATS.clear();
        BOATS.clear();
        UUID_CHUNK.clear();
    }
}