package com.carpet.fzy.warehouse;

import net.minecraft.core.BlockPos;

public class WarehousePoint {
    public String id;
    public String name;
    public String dimension;

    public int ax, ay, az;
    public int bx, by, bz;

    public static WarehousePoint of(String name, String dimension, BlockPos a, BlockPos b) {
        WarehousePoint p = new WarehousePoint();
        p.name = name;
        p.dimension = dimension;
        p.id = dimension + "|" + name;
        p.ax = a.getX(); p.ay = a.getY(); p.az = a.getZ();
        p.bx = b.getX(); p.by = b.getY(); p.bz = b.getZ();
        return p;
    }

    public BlockPos min() {
        return new BlockPos(
                Math.min(ax, bx), Math.min(ay, by), Math.min(az, bz));
    }

    public BlockPos max() {
        return new BlockPos(
                Math.max(ax, bx), Math.max(ay, by), Math.max(az, bz));
    }

    public boolean contains(BlockPos pos) {
        BlockPos min = min();
        BlockPos max = max();
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }
}