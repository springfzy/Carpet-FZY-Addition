package com.carpet.fzy.warehouse;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.LinkedHashMap;
import java.util.Map;

public class WarehouseEntry {
    public int x, y, z;
    public long lastScanTick;
    public Map<String, Long> items = new LinkedHashMap<>();

    public WarehouseEntry() {}

    public WarehouseEntry(BlockPos pos) {
        this.x = pos.getX();
        this.y = pos.getY();
        this.z = pos.getZ();
    }

    public BlockPos pos() {
        return new BlockPos(x, y, z);
    }

    public String regionKey() {
        return (x >> 7) + "_" + (z >> 7);
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        tag.putLong("lastScan", lastScanTick);
        CompoundTag itemsTag = new CompoundTag();
        for (Map.Entry<String, Long> e : items.entrySet()) {
            itemsTag.putLong(e.getKey(), e.getValue());
        }
        tag.put("items", itemsTag);
        return tag;
    }

    public static WarehouseEntry fromNbt(CompoundTag tag) {
        WarehouseEntry e = new WarehouseEntry();
        e.x = tag.getInt("x").orElse(0);
        e.y = tag.getInt("y").orElse(0);
        e.z = tag.getInt("z").orElse(0);
        e.lastScanTick = tag.getLong("lastScan").orElse(0L);
        e.items = new LinkedHashMap<>();
        if (tag.contains("items")) {
            CompoundTag itemsTag = tag.getCompound("items").orElse(new CompoundTag());
            for (String key : itemsTag.keySet()) {
                long count = itemsTag.getLong(key).orElse(0L);
                if (count > 0 && count <= 1_000_000_000L) {
                    e.items.put(key, count);
                }
            }
        }
        return e;
    }
}