package com.carpet.fzy.handler;

import com.carpet.fzy.FZYSettings;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 地狱门怪物合并优化：
 * 同一 tick 内，多只同类怪物穿过地狱门（换维度）时，按“维度+区块+怪物类型”分组，
 * 超过阈值就保留一只，其余删除，并按各自掉落表 + 抢夺直接掉落在传送出口。
 *
 * 支持：史莱姆、岩浆怪、僵尸、溺尸、苦力怕、骷髅、凋零骷髅、僵尸猪灵、守卫者（含远古守卫者）、烈焰人。
 *
 * 26.1 注意：亡灵类（僵尸/骷髅/猪灵等）已不在 world.entity.monster 直接包里，因此用 EntityType 比较；
 * 事件用 ServerEntityLevelChangeEvents.AFTER_ENTITY_CHANGE_LEVEL（26.1 重命名，旧名 ServerEntityWorldChangeEvents）。
 */
public class PortalMobOptimizationHandler {
    private static final Queue<Mob> PENDING = new ConcurrentLinkedQueue<>();
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;

        ServerEntityLevelChangeEvents.AFTER_ENTITY_CHANGE_LEVEL.register((originalEntity, newEntity, origin, destination) -> {
            if (!FZYSettings.PortalMobOptimization) return;
            if (newEntity instanceof Mob mob && isSupported(mob) && mob.isAlive() && !mob.isRemoved()) {
                PENDING.add(mob);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> processPending());
    }

    private static boolean isSupported(Entity entity) {
        if (entity instanceof Slime) return true; // 含岩浆怪

        EntityType<?> t = entity.getType();
        return t == EntityType.ZOMBIE
                || t == EntityType.DROWNED
                || t == EntityType.HUSK
                || t == EntityType.ZOMBIE_VILLAGER
                || t == EntityType.CREEPER
                || t == EntityType.SKELETON
                || t == EntityType.WITHER_SKELETON
                || t == EntityType.STRAY
                || t == EntityType.ZOMBIFIED_PIGLIN
                || t == EntityType.GUARDIAN
                || t == EntityType.ELDER_GUARDIAN
                || t == EntityType.BLAZE;
    }

    private static void processPending() {
        if (PENDING.isEmpty()) return;

        Map<GroupKey, List<Mob>> groups = new HashMap<>();
        Mob mob;
        while ((mob = PENDING.poll()) != null) {
            if (!(mob.level() instanceof ServerLevel level)) continue;
            if (mob.isRemoved() || !mob.isAlive()) continue;
            ChunkPos cp = mob.chunkPosition();
            groups.computeIfAbsent(new GroupKey(level, cp.x(), cp.z(), mob.getType()), k -> new ArrayList<>()).add(mob);
        }

        for (List<Mob> group : groups.values()) {
            mergeGroup(group);
        }
    }

    private static void mergeGroup(List<Mob> group) {
        if (group.size() <= FZYSettings.PortalMergeThreshold) return;

        // 史莱姆类优先保留最大只，其它类型顺序无所谓
        group.sort(Comparator.comparingInt(PortalMobOptimizationHandler::mergePriority).reversed());
        Mob keeper = group.get(0);

        int looting = Math.max(FZYSettings.PortalLooting, detectLooting(keeper));
        Map<Item, Integer> drops = new HashMap<>();

        for (int i = 1; i < group.size(); i++) {
            Mob m = group.get(i);
            if (m == null || m.isRemoved() || !m.isAlive()) continue;
            addDrops(m, looting, m.level().getRandom(), drops);
            m.discard();
        }

        if (!drops.isEmpty()) {
            spawnDrops(keeper.level(), keeper.blockPosition(), drops);
        }
    }

    private static int mergePriority(Mob mob) {
        if (mob instanceof Slime slime) return slime.getSize();
        return 1;
    }

    /** 在传送出口附近找持有“抢夺”武器的玩家，取最高等级。 */
    private static int detectLooting(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) return 0;
        int radius = Math.max(0, FZYSettings.PortalLootingRadius);
        if (radius <= 0) return 0;

        var lootingHolder = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.LOOTING);

        double r2 = (double) radius * radius;
        int max = 0;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.level() != level) continue;
            if (player.distanceToSqr(mob.getX(), mob.getY(), mob.getZ()) > r2) continue;
            int lvl = EnchantmentHelper.getItemEnchantmentLevel(lootingHolder, player.getMainHandItem());
            if (lvl > max) max = lvl;
        }
        return max;
    }

    /** 按怪物类型计算掉落物（主掉落 + 抢夺；不含极稀有掉落）。 */
    private static void addDrops(Mob mob, int looting, RandomSource random, Map<Item, Integer> out) {
        if (mob instanceof Slime slime) {
            boolean magma = slime instanceof MagmaCube;
            Item item = magma ? Items.MAGMA_CREAM : Items.SLIME_BALL;
            int maxSmall = magma ? 1 : 2;
            add(out, item, simulateSplitDrop(slime.getSize(), looting, random, maxSmall));
            return;
        }

        EntityType<?> t = mob.getType();

        if (t == EntityType.ELDER_GUARDIAN) {
            add(out, Items.PRISMARINE_SHARD, random.nextInt(3) + looting);
            add(out, Items.PRISMARINE_CRYSTALS, random.nextInt(2) + looting);
            add(out, Items.WET_SPONGE, 1);
        } else if (t == EntityType.GUARDIAN) {
            add(out, Items.PRISMARINE_SHARD, random.nextInt(3) + looting);
            add(out, Items.PRISMARINE_CRYSTALS, random.nextInt(2) + looting);
        } else if (t == EntityType.WITHER_SKELETON) {
            add(out, Items.COAL, random.nextInt(2) + looting);
            add(out, Items.BONE, random.nextInt(3));
        } else if (t == EntityType.SKELETON || t == EntityType.STRAY) {
            add(out, Items.BONE, random.nextInt(3) + looting);
            add(out, Items.ARROW, random.nextInt(3) + looting);
        } else if (t == EntityType.CREEPER) {
            add(out, Items.GUNPOWDER, random.nextInt(3) + looting);
        } else if (t == EntityType.DROWNED) {
            add(out, Items.ROTTEN_FLESH, random.nextInt(3) + looting);
        } else if (t == EntityType.ZOMBIFIED_PIGLIN) {
            add(out, Items.ROTTEN_FLESH, random.nextInt(2));
            add(out, Items.GOLD_NUGGET, random.nextInt(2) + looting);
        } else if (t == EntityType.ZOMBIE || t == EntityType.HUSK || t == EntityType.ZOMBIE_VILLAGER) {
            add(out, Items.ROTTEN_FLESH, random.nextInt(3) + looting);
        } else if (t == EntityType.BLAZE) {
            add(out, Items.BLAZE_ROD, random.nextInt(2) + looting);
        }
    }

    /** 模拟史莱姆/岩浆怪的完整分裂链掉落。 */
    private static int simulateSplitDrop(int size, int looting, RandomSource random, int maxSmallDrop) {
        if (size <= 1) {
            return random.nextInt(maxSmallDrop + 1) + looting;
        }
        int children = 2 + random.nextInt(3); // 2-4 只
        int total = 0;
        for (int i = 0; i < children; i++) {
            total += simulateSplitDrop(size / 2, looting, random, maxSmallDrop);
        }
        return total;
    }

    private static void add(Map<Item, Integer> out, Item item, int count) {
        if (count <= 0) return;
        out.merge(item, count, Integer::sum);
    }

    private static void spawnDrops(Level level, BlockPos pos, Map<Item, Integer> drops) {
        for (Map.Entry<Item, Integer> e : drops.entrySet()) {
            spawnItems(level, pos, e.getKey(), e.getValue());
        }
    }

    private static void spawnItems(Level level, BlockPos pos, Item item, int count) {
        while (count > 0) {
            int stack = Math.min(count, 64);
            ItemEntity itemEntity = new ItemEntity(
                    level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    new ItemStack(item, stack));
            level.addFreshEntity(itemEntity);
            count -= stack;
        }
    }

    private record GroupKey(ServerLevel level, int chunkX, int chunkZ, EntityType<?> type) {}

    public static void clear() {
        PENDING.clear();
    }
}
