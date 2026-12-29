package com.carpet.fzy.warehouse;

import net.minecraft.core.BlockPos;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class WarehouseContainerRegistry {
    private static final Set<Long> CONTAINERS = ConcurrentHashMap.newKeySet();

    public static void clear() { CONTAINERS.clear(); }
    public static void add(BlockPos pos) { CONTAINERS.add(pos.asLong()); }
    public static boolean isWarehouseContainer(BlockPos pos) { return CONTAINERS.contains(pos.asLong()); }
}