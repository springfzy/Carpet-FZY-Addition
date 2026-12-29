package com.carpet.fzy.warehouse;

import com.carpet.fzy.FZYSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

public class WarehouseManager {
    private static final Map<String, WarehouseStorage.Root> WAREHOUSES = new ConcurrentHashMap<>();
    private static final Map<String, Queue<BlockPos>> PENDING_CONTAINERS = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, Long>> TOTALS_BY_WAREHOUSE = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, Long>> TOTALS_BY_DIMENSION = new ConcurrentHashMap<>();
    private static final Map<String, Long> GLOBAL_TOTALS = new ConcurrentHashMap<>();
    private static final Map<String, Set<BlockPos>> ITEM_LOCATIONS = new ConcurrentHashMap<>();

    private static volatile MinecraftServer currentServer;
    private static int livePollIndex = 0;

    private static final ExecutorService BG = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "FZY-Warehouse-BG");
        t.setDaemon(true);
        return t;
    });

    private static int scanCounter = 0;
    private static int saveCounter = 0;
    private static boolean forceScan = false;
    private static volatile boolean dirtySave = false;

    public static void requestScan() {
        forceScan = true;
    }

    public static void init(MinecraftServer server) {
        currentServer = server;
        WAREHOUSES.clear();
        PENDING_CONTAINERS.clear();
        TOTALS_BY_WAREHOUSE.clear();
        TOTALS_BY_DIMENSION.clear();
        GLOBAL_TOTALS.clear();
        ITEM_LOCATIONS.clear();
        WarehouseContainerRegistry.clear();
        scanCounter = 0;
        saveCounter = 0;
        forceScan = false;
        dirtySave = false;
        livePollIndex = 0;
        WarehouseStorage.loadAll(server);
    }

    public static void registerLoaded(WarehouseStorage.Root root) {
        if (root == null || root.point == null) return;
        String id = root.point.id;
        WAREHOUSES.put(id, root);
        TOTALS_BY_WAREHOUSE.put(id, new ConcurrentHashMap<>());
        TOTALS_BY_DIMENSION.computeIfAbsent(root.point.dimension, k -> new ConcurrentHashMap<>());
        for (WarehouseEntry e : root.entries.values()) {
            WarehouseContainerRegistry.add(e.pos());
            applyEntryTotals(id, root.point.dimension, e, true);
            BlockPos p = e.pos();
            for (String itemId : e.items.keySet()) {
                ITEM_LOCATIONS.computeIfAbsent(itemId, k -> ConcurrentHashMap.newKeySet()).add(p);
            }
        }
    }

    public static String makeId(String dimension, String name) { return dimension + "|" + name; }
    public static WarehouseStorage.Root getWarehouse(String warehouseId) { return WAREHOUSES.get(warehouseId); }
    public static WarehouseStorage.Root getWarehouseByName(String name, String dimension) {
        return WAREHOUSES.get(makeId(dimension, name));
    }
    public static List<WarehouseStorage.Root> getAllWarehouses() { return new ArrayList<>(WAREHOUSES.values()); }

    public static WarehouseStorage.Root createOrUpdateWarehouse(String name, String dimension, BlockPos a, BlockPos b) {
        String id = makeId(dimension, name);
        WarehouseStorage.Root root = WAREHOUSES.get(id);
        if (root == null) {
            root = new WarehouseStorage.Root();
            root.point = WarehousePoint.of(name, dimension, a, b);
            WAREHOUSES.put(id, root);
            TOTALS_BY_WAREHOUSE.put(id, new ConcurrentHashMap<>());
            TOTALS_BY_DIMENSION.computeIfAbsent(dimension, k -> new ConcurrentHashMap<>());
        } else {
            root.point = WarehousePoint.of(name, dimension, a, b);
        }
        dirtySave = true;
        forceScan = true;
        return root;
    }

    public static boolean deleteWarehouse(String warehouseId) {
        WarehouseStorage.Root root = WAREHOUSES.remove(warehouseId);
        if (root == null) return false;
        if (root.point != null) {
            for (WarehouseEntry e : root.entries.values()) {
                applyEntryTotals(warehouseId, root.point.dimension, e, false);
                BlockPos p = e.pos();
                for (String itemId : e.items.keySet()) {
                    Set<BlockPos> locs = ITEM_LOCATIONS.get(itemId);
                    if (locs != null) locs.remove(p);
                }
            }
        }
        TOTALS_BY_WAREHOUSE.remove(warehouseId);
        try {
            Path dir = WarehouseStorage.dir(currentServer, warehouseId);
            if (Files.exists(dir)) deleteRecursive(dir);
        } catch (Exception ignored) {}
        dirtySave = true;
        return true;
    }

    private static void deleteRecursive(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (var s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.delete(p); } catch (IOException ignored) {}
            });
        }
    }

    public static boolean renameWarehouse(String warehouseId, String newName, String newDimension) {
        WarehouseStorage.Root root = WAREHOUSES.remove(warehouseId);
        if (root == null) return false;
        String oldDim = root.point.dimension;
        for (WarehouseEntry e : root.entries.values()) applyEntryTotals(warehouseId, oldDim, e, false);
        TOTALS_BY_WAREHOUSE.remove(warehouseId);
        try {
            Path oldDir = WarehouseStorage.dir(currentServer, warehouseId);
            if (Files.exists(oldDir)) deleteRecursive(oldDir);
        } catch (Exception ignored) {}
        root.point = WarehousePoint.of(newName, newDimension, root.point.min(), root.point.max());
        String newId = root.point.id;
        WAREHOUSES.put(newId, root);
        TOTALS_BY_WAREHOUSE.put(newId, new ConcurrentHashMap<>());
        TOTALS_BY_DIMENSION.computeIfAbsent(newDimension, k -> new ConcurrentHashMap<>());
        for (WarehouseEntry e : root.entries.values()) applyEntryTotals(newId, newDimension, e, true);
        dirtySave = true;
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (!FZYSettings.WarehouseEnabled) return;
        if (forceScan || ++scanCounter >= FZYSettings.WarehouseScanIntervalTicks) {
            scanCounter = 0;
            forceScan = false;
            collectContainers(server);
        }
        processQueues(server);
        if (++saveCounter >= FZYSettings.WarehouseSaveIntervalTicks) {
            saveCounter = 0;
            flushAsync(server);
        }
    }

    /** UI 打开时轮询刷新一批容器，保证放入物品很快显示 */
    public static void pollWarehouseLive(String name, String dimension) {
        WarehouseStorage.Root root = getWarehouseByName(name, dimension);
        if (root == null || root.point == null || currentServer == null) return;
        ServerLevel level = levelFor(currentServer, root);
        if (level == null) return;

        List<WarehouseEntry> entries;
        synchronized (root) {
            entries = new ArrayList<>(root.entries.values());
        }
        if (entries.isEmpty()) {
            requestScan();
            return;
        }
        int budget = Math.min(entries.size(), Math.max(16, FZYSettings.WarehouseScanBatchPerTick * 4));
        for (int i = 0; i < budget; i++) {
            int idx = Math.floorMod(livePollIndex++, entries.size());
            BlockPos pos = entries.get(idx).pos();
            if (level.isLoaded(pos)) {
                refreshEntryNow(level, root, pos);
            }
        }
    }

    private static void collectContainers(MinecraftServer server) {
        for (Map.Entry<String, WarehouseStorage.Root> e : WAREHOUSES.entrySet()) {
            String id = e.getKey();
            WarehouseStorage.Root root = e.getValue();
            if (root.point == null) continue;
            ServerLevel level = levelFor(server, root);
            if (level == null) continue;

            BlockPos min = root.point.min();
            BlockPos max = root.point.max();
            Queue<BlockPos> queue = new ConcurrentLinkedQueue<>();
            int limit = Math.max(1, FZYSettings.WarehouseMaxContainers);
            int count = 0;
            for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                if (level.getBlockEntity(pos) instanceof Container) {
                    BlockPos imm = pos.immutable();
                    queue.add(imm);
                    WarehouseContainerRegistry.add(imm);
                    if (++count >= limit) break;
                }
            }
            PENDING_CONTAINERS.put(id, queue);
        }
    }

    private static void processQueues(MinecraftServer server) {
        int budgetBase = Math.max(1, FZYSettings.WarehouseScanBatchPerTick);
        for (Map.Entry<String, Queue<BlockPos>> e : PENDING_CONTAINERS.entrySet()) {
            String id = e.getKey();
            Queue<BlockPos> queue = e.getValue();
            WarehouseStorage.Root root = WAREHOUSES.get(id);
            if (root == null) continue;
            ServerLevel level = levelFor(server, root);
            if (level == null) { PENDING_CONTAINERS.remove(id); continue; }

            int budget = budgetBase;
            List<Map.Entry<BlockPos, Map<String, Long>>> batch = new ArrayList<>();
            while (budget-- > 0 && !queue.isEmpty()) {
                BlockPos pos = queue.poll();
                Map<String, Long> snap = snapshotContainer(level, pos);
                if (snap != null) batch.add(new AbstractMap.SimpleImmutableEntry<>(pos, snap));
            }
            if (!batch.isEmpty()) BG.submit(() -> applyBatch(id, root, batch));
            if (queue.isEmpty()) PENDING_CONTAINERS.remove(id);
        }
    }

    private static Map<String, Long> snapshotContainer(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof Container container)) return null;
        Map<String, Long> map = new HashMap<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) continue;
            map.merge(WarehouseKey.itemId(stack), (long) stack.getCount(), Long::sum);
        }
        return map;
    }

    /** 取货/修改容器后立即更新单个容器的缓存与总量 */
    public static void refreshEntryNow(ServerLevel level, WarehouseStorage.Root root, BlockPos pos) {
        if (root == null || root.point == null) return;
        String warehouseId = root.point.id;
        String dim = root.point.dimension;
        Map<String, Long> snap = snapshotContainer(level, pos);
        if (snap == null) snap = new HashMap<>();

        String key = pos.toShortString();
        synchronized (root) {
            WarehouseEntry entry = root.entries.get(key);
            if (entry == null) {
                entry = new WarehouseEntry(pos);
                root.entries.put(key, entry);
            }
            applyEntryTotals(warehouseId, dim, entry, false);
            for (String oldItem : entry.items.keySet()) {
                Set<BlockPos> locs = ITEM_LOCATIONS.get(oldItem);
                if (locs != null) locs.remove(pos);
            }
            entry.items = new LinkedHashMap<>(snap);
            applyEntryTotals(warehouseId, dim, entry, true);
            for (String newItem : entry.items.keySet()) {
                ITEM_LOCATIONS.computeIfAbsent(newItem, k -> ConcurrentHashMap.newKeySet()).add(pos);
            }
            entry.lastScanTick = System.currentTimeMillis() / 50;
            root.dirtyRegions.add(entry.regionKey());
        }
        dirtySave = true;
    }

    private static void applyBatch(String warehouseId, WarehouseStorage.Root root,
                                   List<Map.Entry<BlockPos, Map<String, Long>>> batch) {
        boolean changed = false;
        String dim = root.point.dimension;
        synchronized (root) {
            for (Map.Entry<BlockPos, Map<String, Long>> e : batch) {
                BlockPos pos = e.getKey();
                Map<String, Long> snap = e.getValue();
                String key = pos.toShortString();
                WarehouseEntry entry = root.entries.get(key);
                if (entry == null) {
                    entry = new WarehouseEntry(pos);
                    root.entries.put(key, entry);
                    changed = true;
                }
                if (!entry.items.equals(snap)) {
                    applyEntryTotals(warehouseId, dim, entry, false);
                    BlockPos p = entry.pos();
                    for (String oldItem : entry.items.keySet()) {
                        Set<BlockPos> locs = ITEM_LOCATIONS.get(oldItem);
                        if (locs != null) locs.remove(p);
                    }
                    entry.items = new LinkedHashMap<>(snap);
                    applyEntryTotals(warehouseId, dim, entry, true);
                    for (String newItem : entry.items.keySet()) {
                        ITEM_LOCATIONS.computeIfAbsent(newItem, k -> ConcurrentHashMap.newKeySet()).add(p);
                    }
                    changed = true;
                }
                entry.lastScanTick = System.currentTimeMillis() / 50;
                root.dirtyRegions.add(entry.regionKey());
            }
        }
        if (changed) dirtySave = true;
    }

    private static void applyEntryTotals(String warehouseId, String dimension,
                                         WarehouseEntry entry, boolean add) {
        Map<String, Long> whMap = TOTALS_BY_WAREHOUSE
                .computeIfAbsent(warehouseId, k -> new ConcurrentHashMap<>());
        Map<String, Long> dimMap = TOTALS_BY_DIMENSION
                .computeIfAbsent(dimension, k -> new ConcurrentHashMap<>());
        for (Map.Entry<String, Long> e : entry.items.entrySet()) {
            long delta = add ? e.getValue() : -e.getValue();
            mergeAndClean(whMap, e.getKey(), delta);
            mergeAndClean(dimMap, e.getKey(), delta);
            mergeAndClean(GLOBAL_TOTALS, e.getKey(), delta);
        }
    }

    private static void mergeAndClean(Map<String, Long> map, String key, long delta) {
        long v = map.getOrDefault(key, 0L) + delta;
        if (v <= 0) map.remove(key);
        else map.put(key, v);
    }

    public static Map<String, Long> getTotals(String warehouseId) {
        return TOTALS_BY_WAREHOUSE.getOrDefault(warehouseId, Map.of());
    }

    public static Map<String, Long> getTotalsByDimension(String dimension) {
        return TOTALS_BY_DIMENSION.getOrDefault(dimension, Map.of());
    }

    public static Map<String, Long> getGlobalTotals() { return GLOBAL_TOTALS; }

    public static Set<BlockPos> getItemLocations(String itemId) {
        return ITEM_LOCATIONS.getOrDefault(itemId, Set.of());
    }

    /**
     * 把物品存入仓库。遍历已登记的容器：优先填到已有同类堆叠，再放入空格。
     * 返回实际存入的数量；每个被改动的容器都会立即刷新缓存。
     */
    public static long depositItem(ServerLevel level, WarehouseStorage.Root root, Item item, long count) {
        if (level == null || root == null || root.point == null || item == null || count <= 0) return 0;
        long remaining = count;

        List<BlockPos> positions;
        synchronized (root) {
            positions = new ArrayList<>();
            for (WarehouseEntry e : root.entries.values()) positions.add(e.pos());
        }

        for (BlockPos pos : positions) {
            if (remaining <= 0) break;
            if (!level.isLoaded(pos)) continue;
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof Container container)) continue;

            boolean changed = false;
            int maxStack = container.getMaxStackSize();
            for (int i = 0; i < container.getContainerSize() && remaining > 0; i++) {
                ItemStack stack = container.getItem(i);
                if (stack.isEmpty()) {
                    int add = (int) Math.min(remaining, maxStack);
                    container.setItem(i, new ItemStack(item, add));
                    remaining -= add;
                    changed = true;
                } else if (stack.is(item) && stack.getCount() < stack.getMaxStackSize()) {
                    int add = (int) Math.min(remaining, (long) stack.getMaxStackSize() - stack.getCount());
                    stack.grow(add);
                    remaining -= add;
                    changed = true;
                }
            }
            if (changed) {
                container.setChanged();
                refreshEntryNow(level, root, pos);
            }
        }
        return count - remaining;
    }

    public static ServerLevel levelFor(MinecraftServer server, WarehouseStorage.Root root) {
        if (root == null || root.point == null) return null;
        Identifier rl = Identifier.tryParse(root.point.dimension);
        if (rl == null) return null;
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, rl);
        return server.getLevel(key);
    }

    private static void flushAsync(MinecraftServer server) {
        if (!dirtySave) return;
        dirtySave = false;
        BG.submit(() -> {
            for (Map.Entry<String, WarehouseStorage.Root> e : WAREHOUSES.entrySet()) {
                synchronized (e.getValue()) {
                    WarehouseStorage.saveMeta(server, e.getKey(), e.getValue());
                    WarehouseStorage.saveDirtyRegions(server, e.getKey(), e.getValue());
                }
            }
        });
    }

    public static void saveAll(MinecraftServer server) {
        for (Map.Entry<String, WarehouseStorage.Root> e : WAREHOUSES.entrySet()) {
            synchronized (e.getValue()) {
                WarehouseStorage.saveMeta(server, e.getKey(), e.getValue());
                WarehouseStorage.saveDirtyRegions(server, e.getKey(), e.getValue());
            }
        }
        dirtySave = false;
    }
}