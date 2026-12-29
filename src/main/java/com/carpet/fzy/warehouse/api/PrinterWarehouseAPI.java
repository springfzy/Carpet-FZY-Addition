package com.carpet.fzy.warehouse.api;

import com.carpet.fzy.warehouse.WarehouseAPI;
import com.carpet.fzy.warehouse.WarehouseManager;
import com.carpet.fzy.warehouse.WarehouseQueryAPI;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Map;

public final class PrinterWarehouseAPI {
    private PrinterWarehouseAPI() {}

    public static long count(String name, String dimension, String itemId) {
        return WarehouseQueryAPI.countInWarehouse(name, dimension, itemId);
    }

    public static Map<String, Long> countAll(String name, String dimension) {
        return WarehouseQueryAPI.allInWarehouse(name, dimension);
    }

    public static boolean hasEnough(String name, String dimension, String itemId, long count) {
        return count(name, dimension, itemId) >= count;
    }

    public static int requestPickup(String name, String dimension,
                                    String itemId, long count, ServerPlayer player) {
        return WarehouseAPI.requestPickupByName(name, dimension, itemId, count, player);
    }

    public static Map<String, Long> requestPickupBatch(String name, String dimension,
                                                       Map<String, Long> items, ServerPlayer player) {
        Map<String, Long> missing = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : items.entrySet()) {
            int r = requestPickup(name, dimension, e.getKey(), e.getValue(), player);
            if (r != 0) missing.put(e.getKey(), e.getValue());
        }
        return missing;
    }

    public static String makeId(String name, String dimension) {
        return WarehouseManager.makeId(dimension, name);
    }
}