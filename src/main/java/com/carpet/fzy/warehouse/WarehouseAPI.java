package com.carpet.fzy.warehouse;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

import java.util.Map;

public class WarehouseAPI {
    public static Map<String, Long> getTotals(String warehouseId) {
        return WarehouseManager.getTotals(warehouseId);
    }

    public static boolean hasEnough(String warehouseId, String itemId, long count) {
        return getTotals(warehouseId).getOrDefault(itemId, 0L) >= count;
    }

    public static int requestPickup(String warehouseId, String itemId, long count, ServerPlayer player) {
        if (WarehouseManager.getWarehouse(warehouseId) == null) return -2;
        if (itemById(itemId) == null) return -3;
        if (!hasEnough(warehouseId, itemId, count)) return -1;
        WarehousePickupQueue.enqueue(new WarehousePickupQueue.Task(warehouseId, itemId, count, player));
        return 0;
    }

    public static int requestPickupByName(String name, String dimension,
                                          String itemId, long count, ServerPlayer player) {
        return requestPickup(WarehouseManager.makeId(dimension, name), itemId, count, player);
    }

    public static Item itemById(String itemId) {
        Identifier rl = Identifier.tryParse(itemId);
        if (rl == null) return null;
        return BuiltInRegistries.ITEM.get(rl).map(ref -> ref.value()).orElse(null);
    }
}
