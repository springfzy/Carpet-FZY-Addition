package com.carpet.fzy.virtual;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.UUID;

public class FZYVillagerStorage {
    public static void save(Path path, Collection<FZYVirtualVillager> villagers) {
        CompoundTag root = new CompoundTag();
        root.putInt("version", 1);
        ListTag list = new ListTag();

        for (FZYVirtualVillager vv : villagers) {
            CompoundTag e = new CompoundTag();
            e.putString("uuid", vv.entityUuid.toString());
            e.putString("point", vv.pointId);
            e.putInt("y", vv.y);
            e.putDouble("x", vv.x);
            e.putDouble("z", vv.z);
            e.putInt("hash32", vv.stateHash32);
            e.putBoolean("slept", vv.hasSleptRecently);
            e.put("nbt", vv.entityNbt);
            list.add(e);
        }

        root.put("villagers", list);

        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            NbtIo.write(root, tmp);
            Files.move(tmp, path,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    public static void load(Path path) {
        if (Files.notExists(path)) return;
        try {
            CompoundTag root = NbtIo.read(path);
            if (root == null) return;

            ListTag list = root.getList("villagers").orElse(new ListTag());
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i).orElse(new CompoundTag());

                FZYVirtualVillager vv = new FZYVirtualVillager();
                vv.entityUuid = UUID.fromString(e.getString("uuid").orElse(""));
                vv.pointId = e.getString("point").orElse("");
                vv.y = e.getInt("y").orElse(0);
                vv.x = e.getDouble("x").orElse(0.0);
                vv.z = e.getDouble("z").orElse(0.0);
                vv.stateHash32 = e.getInt("hash32").orElse(0);
                vv.hasSleptRecently = e.getBoolean("slept").orElse(false);
                vv.entityNbt = e.getCompound("nbt").orElse(new CompoundTag());

                int recomputed = FZYVirtualVillager.computeStateHash(vv.entityNbt);
                if (recomputed != vv.stateHash32) {
                    vv.stateHash32 = recomputed;
                    FZYVillagerManager.markDirty();
                }
                FZYVillagerManager.restoreFromStorage(vv);
            }

            System.out.println("[carpet-FZY] 成功从 NBT 文件读取了 " + list.size() + " 个隐藏村民。");
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }
}
