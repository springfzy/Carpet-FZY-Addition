package com.carpet.fzy.virtual;

import com.carpet.fzy.FZYPoint;
import com.carpet.fzy.FZYSettings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class FZYVillagerManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("carpet-fzy-addition");
    private static final Map<UUID, FZYVirtualVillager> VIRTUAL = new HashMap<>();
    private static final Map<String, List<FZYVirtualVillager>> BY_POINT = new HashMap<>();
    private static volatile boolean dirty = false;

    public static void load(net.minecraft.server.MinecraftServer server) {
        VIRTUAL.clear();
        BY_POINT.clear();
        dirty = false;

        Path path = server.getWorldPath(LevelResource.ROOT)
                .resolve("carpet-fzy-addition/virtual_villagers.nbt");
        FZYVillagerStorage.load(path);
    }

    public static boolean isVirtualized(Villager v) {
        return VIRTUAL.containsKey(v.getUUID());
    }

    public static void virtualizeNow(Villager villager, FZYPoint point) {
        if (isVirtualized(villager)) return;

        boolean slept = villager.getBrain().hasMemoryValue(MemoryModuleType.LAST_SLEPT);
        if (FZYSettings.RequireSlept && !slept) return;

        FZYVirtualVillager vv = new FZYVirtualVillager();
        vv.entityUuid = villager.getUUID();
        vv.pointId = point.id;
        vv.x = villager.getX();
        vv.y = villager.getBlockY();
        vv.z = villager.getZ();
        vv.hasSleptRecently = slept;

        try (ProblemReporter.ScopedCollector collector =
                     new ProblemReporter.ScopedCollector(LOGGER)) {
            TagValueOutput output = TagValueOutput.createWithContext(
                    collector, villager.registryAccess());
            // 用 save（带 "id" 字段）而不是 saveWithoutId：
            // 恢复时 EntityType.create 靠 "id" 定位实体类型，没有 id 会静默失败
            villager.save(output);
            vv.entityNbt = output.buildResult();
        } catch (Exception e) {
            LOGGER.error("Failed to serialize villager {}", villager.getUUID(), e);
            return;
        }

        vv.stateHash32 = FZYVirtualVillager.computeStateHash(vv.entityNbt);
        VIRTUAL.put(vv.entityUuid, vv);
        BY_POINT.computeIfAbsent(point.id, k -> new ArrayList<>()).add(vv);

        villager.discard();
        dirty = true;
    }

    public static void devirtualize(String pointId, ServerLevel level) {
        List<FZYVirtualVillager> members = BY_POINT.remove(pointId);
        if (members == null) return;

        for (FZYVirtualVillager vv : members) {
            try (ProblemReporter.ScopedCollector collector =
                         new ProblemReporter.ScopedCollector(LOGGER)) {
                CompoundTag nbt = vv.entityNbt;
                if (nbt == null) {
                    LOGGER.error("Failed to restore villager {}: entity NBT is null", vv.entityUuid);
                    continue;
                }

                // 兜底：旧数据用 saveWithoutId 存的，没有 "id"；补上才能被 EntityType.create 识别
                if (!nbt.contains("id")) {
                    nbt.putString("id", "minecraft:villager");
                }

                ValueInput input = TagValueInput.create(
                        collector, level.registryAccess(), nbt);
                Entity restored = EntityType.create(input, level, EntitySpawnReason.LOAD)
                        .orElse(null);

                if (restored != null) {
                    level.addFreshEntity(restored);
                    VIRTUAL.remove(vv.entityUuid); // 成功才移除，失败保留在缓存可重试
                } else {
                    LOGGER.error("Failed to restore villager {}: EntityType.create returned empty", vv.entityUuid);
                }
            } catch (Exception e) {
                LOGGER.error("Failed to restore villager {}", vv.entityUuid, e);
            }
        }
        dirty = true;
    }

    public static int restoreAll(ServerLevel level) {
        int count = 0;
        List<String> allPoints = new ArrayList<>(BY_POINT.keySet());
        for (String pointId : allPoints) {
            List<FZYVirtualVillager> members = BY_POINT.get(pointId);
            if (members != null) count += members.size();
            devirtualize(pointId, level);
        }
        return count;
    }

    public static void restoreFromStorage(FZYVirtualVillager vv) {
        VIRTUAL.put(vv.entityUuid, vv);
        BY_POINT.computeIfAbsent(vv.pointId, k -> new ArrayList<>()).add(vv);
    }

    public static List<FZYVirtualVillager> snapshot() {
        return new ArrayList<>(VIRTUAL.values());
    }

    /** 某点位被虚拟化的村民数量（用于按村民数计算铁傀儡产量）。 */
    public static int countVirtualForPoint(String pointId) {
        List<FZYVirtualVillager> members = BY_POINT.get(pointId);
        return members == null ? 0 : members.size();
    }

    public static void markDirty() {
        dirty = true;
    }

    public static boolean consumeDirty() {
        if (!dirty) return false;
        dirty = false;
        return true;
    }

    public static void saveNow(net.minecraft.server.MinecraftServer server) {
        if (!dirty) return;
        dirty = false;
        List<FZYVirtualVillager> snap = snapshot();
        Path path = server.getWorldPath(LevelResource.ROOT)
                .resolve("carpet-fzy-addition/virtual_villagers.nbt");
        FZYVillagerStorage.save(path, snap);
    }

    public static void forceSave(net.minecraft.server.MinecraftServer server) {
        dirty = false;
        List<FZYVirtualVillager> snap = snapshot();
        Path path = server.getWorldPath(LevelResource.ROOT)
                .resolve("carpet-fzy-addition/virtual_villagers.nbt");
        FZYVillagerStorage.save(path, snap);
        System.out.println("[carpet-FZY] 已强制保存 " + snap.size() + " 个隐藏村民数据。");
    }

    public static void clear() {
        VIRTUAL.clear();
        BY_POINT.clear();
        dirty = false;
    }
}
