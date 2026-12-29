package com.carpet.fzy.warehouse.ui;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;

public final class WarehouseMenuType {
    public static final MenuType<WarehouseMenu> WAREHOUSE_MENU =
            new ExtendedMenuType<>(
                    (syncId, inventory, data) -> new WarehouseMenu(syncId, inventory, data),
                    WarehouseMenu.STREAM_CODEC);

    public static void register() {
        Registry.register(
                BuiltInRegistries.MENU,
                Identifier.fromNamespaceAndPath("carpet-fzy-addition", "warehouse"),
                WAREHOUSE_MENU);
    }

    private WarehouseMenuType() {}
}
