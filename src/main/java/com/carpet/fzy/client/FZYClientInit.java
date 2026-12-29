package com.carpet.fzy.client;

import com.carpet.fzy.warehouse.ui.WarehouseMenuType;
import com.carpet.fzy.warehouse.ui.WarehouseScreen;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.screens.MenuScreens;

public class FZYClientInit implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(WarehouseMenuType.WAREHOUSE_MENU, WarehouseScreen::new);
    }
}