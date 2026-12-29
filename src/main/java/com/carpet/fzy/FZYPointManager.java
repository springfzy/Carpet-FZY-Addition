package com.carpet.fzy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.carpet.fzy.virtual.FZYVillagerManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class FZYPointManager {
    private static final Map<ChunkPos, FZYPoint> CHUNK_TO_POINT = new HashMap<>();
    private static final Map<String, FZYPoint> POINTS = new HashMap<>();
    private static final Map<UUID, String> VILLAGER_TO_POINT = new HashMap<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final int MAX_RECORDED_SPAWNS = 512;
    private static final int MIN_KEEP_VILLAGERS = 3;       // 固化后至少保留的真实村民数，保证原版机制能兜底
    private static final int GOLEM_SPAWN_COOLDOWN_TICKS = 20; // 每个生成点各自的冷却（防同一点刷爆）

    private static Path savePath;
    private static volatile boolean dirty = false;
    private static boolean eventsRegistered = false;

    public static void init(MinecraftServer server) {
        POINTS.clear();
        CHUNK_TO_POINT.clear();
        VILLAGER_TO_POINT.clear();

        savePath = server.getWorldPath(LevelResource.ROOT).resolve("carpet-fzy-addition/points.json");
        load();
        register();
        System.out.println("[carpet-FZY] 初始化点位系统，JSON路径: " + savePath);
    }
    private static void register() {
        if (eventsRegistered) return;
        eventsRegistered = true;

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (FZYSettings.VillagerOptimization == FZYSettings.Mode.OFF) return;
            if (!(entity instanceof IronGolem golem)) return;
            if (!(world instanceof ServerLevel level)) return;

            recordGolemSpawn(level, golem.blockPosition());
        });
    }
    private static void recordGolemSpawn(ServerLevel level, BlockPos pos) {
        for (FZYPoint point : POINTS.values()) {
            if (point.recordedSpawns.size() >= MAX_RECORDED_SPAWNS) continue;

            AABB area = getPointAABB(point, level);
            if (!area.contains(pos.getX(), pos.getY(), pos.getZ())) continue;

            long key = FZYPoint.spawnKey(pos.getX(), pos.getY(), pos.getZ());
            if (point.recordedSpawnKeys.add(key)) {
                point.recordedSpawns.add(new int[]{pos.getX(), pos.getY(), pos.getZ()});
                markDirty();
            }
        }
    }

    public static void markDirty() {
        dirty = true;
    }

    public static void saveIfDirty(MinecraftServer server) {
        if (!dirty) return;
        save(server);
    }

    public static void save(MinecraftServer server) {
        if (savePath == null) return;
        try {
            Files.createDirectories(savePath.getParent());
            List<FZYPoint> list = new ArrayList<>(POINTS.values());
            Files.writeString(savePath, GSON.toJson(list));
            dirty = false;
        } catch (IOException e) {
            System.out.println("[carpet-FZY] 保存 JSON 失败: " + e.getMessage());
        }
    }

    private static void load() {
        dirty = false;
        if (Files.notExists(savePath)) return;

        try {
            Type type = new TypeToken<List<FZYPoint>>() {}.getType();
            List<FZYPoint> loaded = GSON.fromJson(Files.readString(savePath), type);
            if (loaded == null) return;

            for (FZYPoint point : loaded) {
                if (point.chunks == null) point.chunks = new HashSet<>();
                if (point.villagerUUIDs == null) point.villagerUUIDs = new HashSet<>();
                if (point.recordedSpawns == null) point.recordedSpawns = new ArrayList<>();
                if (point.layerCounts == null) point.layerCounts = new HashMap<>();
                point.recordedSpawnKeys = new HashSet<>();
                point.spawnPointCooldowns = new HashMap<>();
                point.spawnCursor = 0;
                point.golemCredit = 0;

                for (int[] p : point.recordedSpawns) {
                    point.recordedSpawnKeys.add(FZYPoint.spawnKey(p[0], p[1], p[2]));
                }

                POINTS.put(point.id, point);
                for (long chunkLong : point.chunks) {
                    CHUNK_TO_POINT.put(chunkFromLong(chunkLong), point);
                }
                for (String uuidStr : point.villagerUUIDs) {
                    try {
                        VILLAGER_TO_POINT.put(UUID.fromString(uuidStr), point.id);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static FZYPoint getPointByChunk(ChunkPos pos) {
        return CHUNK_TO_POINT.get(pos);
    }

    public static FZYPoint getPointByVillager(UUID uuid) {
        String pointId = VILLAGER_TO_POINT.get(uuid);
        return pointId == null ? null : POINTS.get(pointId);
    }

    public static void tickPoints(ServerLevel level) {
        if (!FZYExtension.isFull()) return;

        long currentTick = level.getGameTime();

        for (FZYPoint point : POINTS.values()) {
            AABB farmArea = getPointAABB(point, level);
            List<Villager> villagers = level.getEntitiesOfClass(Villager.class, farmArea);
            if (villagers.isEmpty() && !point.isOptimized) continue;

            boolean isScared = !level.getEntitiesOfClass(
                    LivingEntity.class,
                    farmArea.inflate(16.0),
                    e -> e instanceof Enemy
            ).isEmpty();

            if (isScared) point.lastHostileTime = currentTick;

            if (!point.isOptimized) {
                if (point.lastHostileTime > 0
                        && currentTick - point.lastHostileTime > FZYSettings.FinalizeCooldown
                        && !point.recordedSpawns.isEmpty()) {
                    finalizePoint(point, villagers, level);
                }
            } else if (isScared) {
                produceGolems(point, villagers, level);
            }
        }
    }

    private static void finalizePoint(FZYPoint point, List<Villager> villagers, ServerLevel level) {
        int highestVillagerY = -999;
        for (Villager v : villagers) {
            if (v.getBlockY() > highestVillagerY) highestVillagerY = v.getBlockY();
        }
        point.topY = highestVillagerY > -999 ? highestVillagerY : level.getMaxY();

        System.out.println("[carpet-FZY] 固化！点位: " + point.id + " 最高村民层 Y: " + point.topY);

        // 低于 topY-KeepHeight 的村民才会被虚拟化
        List<Villager> toVirtualize = new ArrayList<>();
        int keepCount = 0;
        for (Villager v : villagers) {
            if (v.getBlockY() < point.topY - FZYSettings.KeepHeight) {
                toVirtualize.add(v);
            } else {
                keepCount++;
            }
        }
        toVirtualize.sort(Comparator.comparingInt(Villager::getBlockY).reversed());
        int needKeep = Math.max(0, MIN_KEEP_VILLAGERS - keepCount);

        int removed = 0;
        for (Villager v : toVirtualize) {
            if (needKeep > 0) {
                needKeep--;
                continue;
            }
            FZYVillagerManager.virtualizeNow(v, point);
            removed++;
        }

        point.isOptimized = true;
        System.out.println("[carpet-FZY] 已虚拟化 " + removed + " 个底层村民。");
        markDirty();
    }
    private static void produceGolems(FZYPoint point, List<Villager> villagers, ServerLevel level) {
        int total = villagers.size() + FZYVillagerManager.countVirtualForPoint(point.id);
        if (total <= 0) return;

        int interval = Math.max(1, FZYSettings.GolemSpawnIntervalTicks);
        long cost = interval;
        point.golemCredit += (long) total * 20L;

        while (point.golemCredit >= cost) {
            if (spawnOneGolem(point, level)) {
                point.golemCredit -= cost;
            } else {
                // 所有生成点都在冷却/被占：保留 1 个的额度，等有空位立即补
                point.golemCredit = Math.min(point.golemCredit, cost);
                break;
            }
        }
    }
    private static boolean spawnOneGolem(FZYPoint point, ServerLevel level) {
        if (point.recordedSpawns == null || point.recordedSpawns.isEmpty()) return false;

        long now = level.getGameTime();
        int radius = Math.max(1, FZYSettings.GolemCheckRadius);
        List<int[]> candidates = point.recordedSpawns;
        int n = candidates.size();
        int start = Math.floorMod(point.spawnCursor, n);

        for (int i = 0; i < n; i++) {
            int idx = (start + i) % n;
            int[] pos = candidates.get(idx);

            long key = FZYPoint.spawnKey(pos[0], pos[1], pos[2]);
            long last = point.spawnPointCooldowns.getOrDefault(key, 0L);
            if (now - last < GOLEM_SPAWN_COOLDOWN_TICKS) continue;

            AABB near = new AABB(
                    pos[0] - radius, pos[1] - 4, pos[2] - radius,
                    pos[0] + radius, pos[1] + 4, pos[2] + radius);
            if (!level.getEntitiesOfClass(IronGolem.class, near).isEmpty()) continue;

            Mob golem = EntityType.IRON_GOLEM.create(level, EntitySpawnReason.EVENT);
            if (golem != null) {
                golem.setPos(pos[0] + 0.5, pos[1], pos[2] + 0.5);
                level.addFreshEntity(golem);
                point.spawnPointCooldowns.put(key, now);
                point.spawnCursor = idx + 1;
                return true;
            }
        }
        return false;
    }

    private static AABB getPointAABB(FZYPoint point, ServerLevel level) {
        if (point.chunks == null || point.chunks.isEmpty()) {
            return new AABB(0, 0, 0, 0, 0, 0);
        }

        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (long l : point.chunks) {
            ChunkPos p = chunkFromLong(l);
            minX = Math.min(minX, p.getMinBlockX());
            minZ = Math.min(minZ, p.getMinBlockZ());
            maxX = Math.max(maxX, p.getMaxBlockX() + 1);
            maxZ = Math.max(maxZ, p.getMaxBlockZ() + 1);
        }

        return new AABB(minX - 16, level.getMinY(), minZ - 16,
                maxX + 16, level.getMaxY(), maxZ + 16);
    }

    public static void scanChunkAndRegister(ServerLevel level, ChunkPos pos, int threshold) {
        if (!FZYExtension.isFull()) return;
        if (CHUNK_TO_POINT.containsKey(pos)) return;

        AABB chunkBox = new AABB(
                pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(),
                pos.getMaxBlockX() + 1, level.getMaxY(), pos.getMaxBlockZ() + 1
        );
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class, chunkBox);
        if (villagers.size() <= threshold) return;

        long chunkLong = ((long) pos.x() << 32) | (pos.z() & 0xFFFFFFFFL);

        FZYPoint existing = null;
        for (int dx = -2; dx <= 2 && existing == null; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                existing = CHUNK_TO_POINT.get(new ChunkPos(pos.x() + dx, pos.z() + dz));
                if (existing != null) break;
            }
        }

        if (existing != null) {
            if (existing.chunks.add(chunkLong)) {
                CHUNK_TO_POINT.put(pos, existing);
            }
            for (Villager villager : villagers) {
                String uuid = villager.getUUID().toString();
                if (existing.villagerUUIDs.add(uuid)) {
                    VILLAGER_TO_POINT.put(villager.getUUID(), existing.id);
                    existing.villagerCount++;
                    int y = villager.getBlockY();
                    existing.layerCounts.put(y, existing.layerCounts.getOrDefault(y, 0) + 1);
                }
            }
            markDirty();
            return;
        }

        String pointId = "fzy_farm_" + pos.x() + "_" + pos.z();
        FZYPoint point = new FZYPoint(pointId);
        point.chunks.add(chunkLong);
        CHUNK_TO_POINT.put(pos, point);
        POINTS.put(pointId, point);

        for (Villager villager : villagers) {
            point.villagerUUIDs.add(villager.getUUID().toString());
            VILLAGER_TO_POINT.put(villager.getUUID(), pointId);
            int y = villager.getBlockY();
            point.layerCounts.put(y, point.layerCounts.getOrDefault(y, 0) + 1);
        }
        point.villagerCount = villagers.size();
        System.out.println("[carpet-FZY] 发现刷铁机点位！村民数: " + villagers.size());
        markDirty();
    }

    public static int forceFinalizeNearby(ServerLevel level, ChunkPos center) {
        int count = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                FZYPoint point = getPointByChunk(new ChunkPos(center.x() + dx, center.z() + dz));
                if (point != null && !point.isOptimized && !point.recordedSpawns.isEmpty()) {
                    AABB farmArea = getPointAABB(point, level);
                    List<Villager> villagers = level.getEntitiesOfClass(Villager.class, farmArea);
                    if (!villagers.isEmpty()) {
                        finalizePoint(point, villagers, level);
                        count++;
                    }
                }
            }
        }
        if (count > 0) save(level.getServer());
        return count;
    }

    private static ChunkPos chunkFromLong(long l) {
        int x = (int) (l >> 32);
        int z = (int) l;
        return new ChunkPos(x, z);
    }
}
