package com.carpet.fzy.warehouse.api;

import com.carpet.fzy.warehouse.WarehouseManager;
import com.carpet.fzy.warehouse.WarehouseQueryAPI;
import com.carpet.fzy.warehouse.ui.WarehouseMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class WarehouseTakeAPI {
    private WarehouseTakeAPI() {}

    public static void openUI(ServerPlayer player, String name, String dimension) {
        if (WarehouseManager.getWarehouseByName(name, dimension) == null) {
            player.sendSystemMessage(Component.literal("§c仓库不存在: " + name));
            return;
        }
        WarehouseManager.requestScan();
        player.openMenu(new WarehouseMenu.Provider(name, dimension));
    }

    public static int requestTake(ServerPlayer player, String name, String dimension,
                                  String itemId, long count) {
        long taken = WarehouseMenu.takeImmediate(player, name, dimension, itemId, count);
        if (taken <= 0) return -1;
        WarehouseMenu.giveToPlayer(player, itemId, (int) taken);
        return 0;
    }

    public static long count(String name, String dimension, String itemId) {
        return WarehouseQueryAPI.countInWarehouse(name, dimension, itemId);
    }
}
