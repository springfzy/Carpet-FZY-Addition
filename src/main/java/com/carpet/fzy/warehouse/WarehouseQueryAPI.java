package com.carpet.fzy.warehouse;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class WarehouseQueryAPI {
    private WarehouseQueryAPI() {}

    public static long countInWarehouse(String name, String dimension, String itemId) {
        WarehouseStorage.Root root = WarehouseManager.getWarehouseByName(name, dimension);
        if (root == null) return 0;
        return WarehouseManager.getTotals(root.point.id).getOrDefault(itemId, 0L);
    }

    public static Map<String, Long> allInWarehouse(String name, String dimension) {
        WarehouseStorage.Root root = WarehouseManager.getWarehouseByName(name, dimension);
        if (root == null) return Map.of();
        return WarehouseManager.getTotals(root.point.id);
    }

    public static long countInDimension(String dimension, String itemId) {
        return WarehouseManager.getTotalsByDimension(dimension).getOrDefault(itemId, 0L);
    }

    public static Map<String, Long> allInDimension(String dimension) {
        return WarehouseManager.getTotalsByDimension(dimension);
    }

    public static long countGlobal(String itemId) {
        return WarehouseManager.getGlobalTotals().getOrDefault(itemId, 0L);
    }

    public static Map<String, Long> allGlobal() { return WarehouseManager.getGlobalTotals(); }

    public static Map<String, Long> missingForProjection(String name, String dimension,
                                                         Map<String, Long> requirement) {
        Map<String, Long> have = allInWarehouse(name, dimension);
        Map<String, Long> missing = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : requirement.entrySet()) {
            long h = have.getOrDefault(e.getKey(), 0L);
            if (h < e.getValue()) missing.put(e.getKey(), e.getValue() - h);
        }
        return missing;
    }

    public static boolean canSatisfyProjection(String name, String dimension,
                                               Map<String, Long> requirement) {
        return missingForProjection(name, dimension, requirement).isEmpty();
    }

    public static List<WarehouseInfo> listWarehouses() {
        List<WarehouseInfo> list = new ArrayList<>();
        for (WarehouseStorage.Root root : WarehouseManager.getAllWarehouses()) {
            list.add(buildInfo(root));
        }
        return list;
    }

    public static WarehouseInfo getWarehouseInfo(String name, String dimension) {
        WarehouseStorage.Root root = WarehouseManager.getWarehouseByName(name, dimension);
        return root == null ? null : buildInfo(root);
    }

    private static WarehouseInfo buildInfo(WarehouseStorage.Root root) {
        WarehouseInfo info = new WarehouseInfo();
        info.id = root.point.id;
        info.name = root.point.name;
        info.dimension = root.point.dimension;
        info.containerCount = root.entries.size();
        long total = 0;
        int types = 0;
        for (WarehouseEntry e : root.entries.values()) {
            for (Map.Entry<String, Long> it : e.items.entrySet()) {
                total += it.getValue();
                types++;
            }
        }
        info.totalItems = total;
        info.itemTypes = types;
        return info;
    }

    public static BlockPos findContainer(String name, String dimension, String itemId) {
        WarehouseStorage.Root root = WarehouseManager.getWarehouseByName(name, dimension);
        if (root == null) return null;
        for (WarehouseEntry e : root.entries.values()) {
            if (e.items.getOrDefault(itemId, 0L) > 0) return e.pos();
        }
        return null;
    }
}
