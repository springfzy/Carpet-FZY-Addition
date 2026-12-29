package com.carpet.fzy.projection;

import com.carpet.fzy.FZYSettings;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlacementProtocol {
    private static final Map<UUID, Integer> COUNT = new ConcurrentHashMap<>();

    public static boolean tryConsume(ServerPlayer player) {
        if (!FZYSettings.ProjectionPlacementProtocol) return true;
        int max = Math.max(1, FZYSettings.ProjectionPlacementMaxPerTick);
        int used = COUNT.getOrDefault(player.getUUID(), 0);
        if (used >= max) return false;
        COUNT.put(player.getUUID(), used + 1);
        return true;
    }

    public static int getRemaining(ServerPlayer player) {
        if (!FZYSettings.ProjectionPlacementProtocol) return Integer.MAX_VALUE;
        int max = Math.max(1, FZYSettings.ProjectionPlacementMaxPerTick);
        return Math.max(0, max - COUNT.getOrDefault(player.getUUID(), 0));
    }

    public static void tick(MinecraftServer server) { COUNT.clear(); }
}
