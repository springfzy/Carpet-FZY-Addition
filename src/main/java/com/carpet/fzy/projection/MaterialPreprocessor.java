package com.carpet.fzy.projection;

import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.warehouse.api.PrinterWarehouseAPI;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MaterialPreprocessor {
    private static final Map<UUID, Map<String, Long>> REQUIRED = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<String, Long>> IN_FLIGHT = new ConcurrentHashMap<>();
    private static int tickCounter = 0;

    /** 累加式登记（/warehouse projection add 用）。 */
    public static void addRequirement(ServerPlayer player, String itemId, long count) {
        REQUIRED.computeIfAbsent(player.getUUID(), u -> new ConcurrentHashMap<>())
                .merge(itemId, count, Long::sum);
    }

    /**
     * 整表替换（投影桥接用）。
     * 每次收到新的材料清单时调用：整体替换旧清单，并清空在途计数，
     * 避免旧清单/旧在途残留导致“只补第一次”。
     */
    public static void setRequirements(ServerPlayer player, Map<String, Long> requirements) {
        UUID id = player.getUUID();
        if (requirements == null || requirements.isEmpty()) {
            REQUIRED.remove(id);
            IN_FLIGHT.remove(id);
            return;
        }
        REQUIRED.put(id, new ConcurrentHashMap<>(requirements));
        IN_FLIGHT.remove(id);
    }

    public static void clear(UUID playerId) {
        REQUIRED.remove(playerId);
        IN_FLIGHT.remove(playerId);
    }

    public static boolean canSatisfy(ServerPlayer player) {
        Map<String, Long> req = REQUIRED.get(player.getUUID());
        if (req == null) return true;
        String dim = player.level().dimension().identifier().toString();
        String wh = FZYSettings.ProjectionWarehouseName;
        for (Map.Entry<String, Long> e : req.entrySet()) {
            if (!PrinterWarehouseAPI.hasEnough(wh, dim, e.getKey(), e.getValue())) return false;
        }
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (!FZYSettings.ProjectionMaterialPreprocess) return;
        if (++tickCounter < 20) return;
        tickCounter = 0;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Map<String, Long> req = REQUIRED.get(player.getUUID());
            if (req == null || req.isEmpty()) continue;

            String dim = player.level().dimension().identifier().toString();
            String wh = FZYSettings.ProjectionWarehouseName;

            Map<String, Long> inflight = IN_FLIGHT.computeIfAbsent(
                    player.getUUID(), u -> new ConcurrentHashMap<>());
            for (Map.Entry<String, Long> e : req.entrySet()) {
                String itemId = e.getKey();
                long need = e.getValue();
                long have = countInInventory(player, itemId);
                long already = inflight.getOrDefault(itemId, 0L);
                long missing = need - have - already;
                if (missing > 0 && PrinterWarehouseAPI.hasEnough(wh, dim, itemId, missing)) {
                    if (PrinterWarehouseAPI.requestPickup(wh, dim, itemId, missing, player) == 0) {
                        inflight.merge(itemId, missing, Long::sum);
                    }
                }
            }
        }
    }

    private static long countInInventory(ServerPlayer player, String itemId) {
        Identifier rl = Identifier.tryParse(itemId);
        if (rl == null) return 0;
        Item item = BuiltInRegistries.ITEM.get(rl).map(ref -> ref.value()).orElse(null);
        if (item == null) return 0;
        long count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(item)) count += stack.getCount();
        }
        return count;
    }
}
