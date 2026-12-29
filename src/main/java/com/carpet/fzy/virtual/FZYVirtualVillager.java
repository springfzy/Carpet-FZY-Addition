package com.carpet.fzy.virtual;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

public class FZYVirtualVillager {
    public UUID entityUuid;
    public String pointId;
    public int y;
    public double x, z;
    public CompoundTag entityNbt;
    public int stateHash32;
    public boolean hasSleptRecently = true;

    public static int computeStateHash(CompoundTag nbt) {
        int h = 1;
        h = 31 * h + nbt.getInt("Xp").orElse(0);
        h = 31 * h + Float.floatToIntBits(nbt.getFloat("Health").orElse(20.0f));
        h = 31 * h + nbt.getCompound("VillagerData")
                .flatMap(c -> c.getInt("level")).orElse(1);
        h = 31 * h + (nbt.getBoolean("Willing").orElse(false) ? 1 : 0);
        h = 31 * h + nbt.getCompound("Brain")
                .flatMap(b -> b.getCompound("memories"))
                .flatMap(m -> m.getCompound("minecraft:last_slept"))
                .flatMap(l -> l.getLong("value"))
                .map(l -> (int) (long) l)
                .orElse(0);
        return h;
    }
}
