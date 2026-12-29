package com.carpet.fzy.warehouse;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class WarehouseSelectionManager {
    public static class Selection {
        public BlockPos a;
        public BlockPos b;
    }

    private static final Map<UUID, Selection> SEL = new ConcurrentHashMap<>();
    private static final Map<UUID, String> ACTIVE_NAME = new ConcurrentHashMap<>();

    public static void selectA(Player p, BlockPos pos) {
        SEL.computeIfAbsent(p.getUUID(), u -> new Selection()).a = pos.immutable();
    }

    public static void selectB(Player p, BlockPos pos) {
        SEL.computeIfAbsent(p.getUUID(), u -> new Selection()).b = pos.immutable();
    }

    public static Selection get(Player p) { return SEL.get(p.getUUID()); }
    public static void clear(Player p) { SEL.remove(p.getUUID()); }

    public static String getActiveName(UUID player) {
        return ACTIVE_NAME.getOrDefault(player, "default");
    }

    public static void setActiveName(UUID player, String name) {
        if (name == null || name.isBlank()) ACTIVE_NAME.remove(player);
        else ACTIVE_NAME.put(player, name);
    }
}