package com.carpet.fzy.handler;

import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.access.FZYFakePeaceAccess;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FakePeaceHandler {
    private static final Map<String, Set<UUID>> CHUNK_TARGETS = new ConcurrentHashMap<>();
    private static final Map<UUID, Mob> TARGET_MOBS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> UUID_CHUNK = new ConcurrentHashMap<>();
    private static Set<EntityType<?>> cachedTypes = new HashSet<>();
    private static String cachedTypesKey = "";
    private static String lastRuleKey = "";
    private static int ruleCheckCounter = 0;
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof Mob mob && isTargetType(mob.getType())) {
                registerMob(mob);
            }
        });

        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof Mob mob) unregisterMob(mob);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ruleCheckCounter < 100) return;
            ruleCheckCounter = 0;
            String key = buildRuleKey();
            if (!key.equals(lastRuleKey)) {
                lastRuleKey = key;
                rebuildAll(server);
            }
        });
    }

    public static void rebuildAll(MinecraftServer server) {
        for (UUID id : new ArrayList<>(TARGET_MOBS.keySet())) {
            Mob mob = TARGET_MOBS.get(id);
            if (mob instanceof FZYFakePeaceAccess acc) {
                acc.fzySetFakePeaceSkipped(false);
            }
        }
        CHUNK_TARGETS.clear();
        TARGET_MOBS.clear();
        UUID_CHUNK.clear();
        cachedTypes = new HashSet<>();
        cachedTypesKey = "";
        updateTypes();

        if (!FZYSettings.FakePeaceOptimization) {
            lastRuleKey = buildRuleKey();
            return;
        }

        for (ServerLevel level : server.getAllLevels()) {
            AABB box = new AABB(-30000000, level.getMinY(), -30000000,
                    30000000, level.getMaxY(), 30000000);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, box)) {
                if (isTargetType(mob.getType())) {
                    registerMob(mob);
                }
            }
        }
        lastRuleKey = buildRuleKey();
    }

    private static void registerMob(Mob mob) {
        if (!FZYSettings.FakePeaceOptimization) return;

        String key = chunkKey(mob);
        UUID id = mob.getUUID();

        TARGET_MOBS.put(id, mob);
        UUID_CHUNK.put(id, key);
        CHUNK_TARGETS.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(id);
        evaluateChunk(key);
    }

    private static void unregisterMob(Mob mob) {
        UUID id = mob.getUUID();
        String key = UUID_CHUNK.remove(id);
        TARGET_MOBS.remove(id);

        if (mob instanceof FZYFakePeaceAccess acc) {
            acc.fzySetFakePeaceSkipped(false);
        }

        if (key != null) {
            Set<UUID> set = CHUNK_TARGETS.get(key);
            if (set != null) {
                set.remove(id);
                if (set.isEmpty()) CHUNK_TARGETS.remove(key);
            }
            evaluateChunk(key);
        }
    }

    private static void evaluateChunk(String key) {
        Set<UUID> set = CHUNK_TARGETS.get(key);
        if (set == null) return;

        boolean over = FZYSettings.FakePeaceOptimization
                && set.size() > FZYSettings.FakePeaceThreshold;

        for (UUID id : set) {
            Mob mob = TARGET_MOBS.get(id);
            if (mob instanceof FZYFakePeaceAccess acc) {
                acc.fzySetFakePeaceSkipped(over);
            }
        }
    }

    private static String chunkKey(Mob mob) {
        ChunkPos p = mob.chunkPosition();
        return mob.level().dimension().identifier() + ":" + p.x() + ":" + p.z();
    }

    private static boolean isTargetType(EntityType<?> type) {
        updateTypes();
        return cachedTypes.contains(type);
    }

    private static void updateTypes() {
        String key = buildTypesKey();
        if (key.equals(cachedTypesKey)) return;
        cachedTypesKey = key;

        Set<EntityType<?>> types = new HashSet<>();
        if (FZYSettings.FakePeaceWither) types.add(EntityType.WITHER);
        if (FZYSettings.FakePeaceWarden) types.add(EntityType.WARDEN);
        if (FZYSettings.FakePeaceBlaze) types.add(EntityType.BLAZE);
        if (FZYSettings.FakePeaceZombie) types.add(EntityType.ZOMBIE);
        if (FZYSettings.FakePeaceZombieVillager) types.add(EntityType.ZOMBIE_VILLAGER);

        String extra = FZYSettings.FakePeaceExtraMobs;
        if (extra != null && !extra.isBlank()) {
            for (String part : extra.split(",")) {
                String id = part.trim();
                if (id.isEmpty()) continue;
                Identifier rl = Identifier.tryParse(id);
                if (rl != null) {
                    BuiltInRegistries.ENTITY_TYPE.get(rl)
                            .map(ref -> ref.value())
                            .ifPresent(types::add);
                }
            }
        }
        cachedTypes = types;
    }

    private static String buildTypesKey() {
        return FZYSettings.FakePeaceWither + "|"
                + FZYSettings.FakePeaceWarden + "|"
                + FZYSettings.FakePeaceBlaze + "|"
                + FZYSettings.FakePeaceZombie + "|"
                + FZYSettings.FakePeaceZombieVillager + "|"
                + FZYSettings.FakePeaceExtraMobs;
    }

    private static String buildRuleKey() {
        return FZYSettings.FakePeaceOptimization + "|"
                + FZYSettings.FakePeaceThreshold + "|"
                + buildTypesKey();
    }

    public static void clear() {
        for (Mob mob : TARGET_MOBS.values()) {
            if (mob instanceof FZYFakePeaceAccess acc) {
                acc.fzySetFakePeaceSkipped(false);
            }
        }
        CHUNK_TARGETS.clear();
        TARGET_MOBS.clear();
        UUID_CHUNK.clear();
    }
}