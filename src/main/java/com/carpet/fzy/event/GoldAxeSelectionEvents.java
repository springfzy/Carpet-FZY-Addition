package com.carpet.fzy.event;

import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.warehouse.WarehouseManager;
import com.carpet.fzy.warehouse.WarehouseSelectionManager;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;

public class GoldAxeSelectionEvents {
    public static void register() {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (world.isClientSide()) return InteractionResult.PASS;
            if (!FZYSettings.WarehouseEnabled) return InteractionResult.PASS;
            if (!player.getMainHandItem().is(Items.GOLDEN_AXE)) return InteractionResult.PASS;
            WarehouseSelectionManager.selectA(player, pos);
            if (player instanceof ServerPlayer sp)
                sp.sendSystemMessage(Component.literal("§a[A] " + pos.toShortString()));
            return InteractionResult.FAIL;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide()) return InteractionResult.PASS;
            if (!FZYSettings.WarehouseEnabled) return InteractionResult.PASS;
            if (!player.getMainHandItem().is(Items.GOLDEN_AXE)) return InteractionResult.PASS;
            var sel = WarehouseSelectionManager.get(player);
            if (sel == null || sel.a == null) return InteractionResult.PASS;

            BlockPos b = hitResult.getBlockPos();
            WarehouseSelectionManager.selectB(player, b);

            String name = WarehouseSelectionManager.getActiveName(player.getUUID());
            String dim = player.level().dimension().identifier().toString();
            WarehouseManager.createOrUpdateWarehouse(name, dim, sel.a, b);
            WarehouseSelectionManager.clear(player);

            if (player instanceof ServerPlayer sp)
                sp.sendSystemMessage(Component.literal(
                        "§a[B] 仓库 §f" + name + " §a@ §f" + dim + " §a已注册"));
            return InteractionResult.FAIL;
        });
    }
}
