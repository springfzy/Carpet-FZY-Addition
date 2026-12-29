package com.carpet.fzy.warehouse;

import com.carpet.fzy.FZYSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

public class WarehousePickupQueue {
    public record Task(String warehouseId, String itemId, long count, ServerPlayer player) {}
    private static final Queue<Task> QUEUE = new ConcurrentLinkedQueue<>();

    public static void enqueue(Task task) { QUEUE.add(task); }

    public static void tick(MinecraftServer server) {
        if (!FZYSettings.WarehouseEnabled) return;
        int budget = 8;
        while (budget-- > 0) {
            Task task = QUEUE.poll();
            if (task == null) break;
            process(server, task);
        }
    }

    private static void process(MinecraftServer server, Task task) {
        WarehouseStorage.Root root = WarehouseManager.getWarehouse(task.warehouseId());
        if (root == null) return;
        ServerLevel level = WarehouseManager.levelFor(server, root);
        if (level == null) return;

        Item item = WarehouseAPI.itemById(task.itemId());
        if (item == null) return;

        long remaining = task.count();
        Set<BlockPos> locations = WarehouseManager.getItemLocations(task.itemId());
        if (locations != null && !locations.isEmpty()) {
            for (BlockPos pos : locations) {
                if (remaining <= 0) break;
                remaining = takeFromContainer(level, pos, item, remaining);
            }
        }
        if (remaining > 0) {
            synchronized (root) {
                for (WarehouseEntry entry : root.entries.values()) {
                    if (remaining <= 0) break;
                    remaining = takeFromContainer(level, entry.pos(), item, remaining);
                }
            }
        }

        long taken = task.count() - remaining;
        if (taken <= 0 || task.player() == null || !task.player().isAlive()) return;

        long left = taken;
        while (left > 0) {
            int give = (int) Math.min(left, 64);
            ItemStack out = new ItemStack(item, give);
            if (!task.player().getInventory().add(out)) {
                task.player().drop(out, false);
            }
            left -= give;
        }
    }

    private static long takeFromContainer(ServerLevel level, BlockPos pos, Item item, long remaining) {
        if (remaining <= 0) return remaining;
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof Container container)) return remaining;
        long left = remaining;
        for (int i = 0; i < container.getContainerSize() && left > 0; i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty() || !stack.is(item)) continue;
            int take = (int) Math.min(left, stack.getCount());
            stack.shrink(take);
            left -= take;
        }
        return left;
    }
}
