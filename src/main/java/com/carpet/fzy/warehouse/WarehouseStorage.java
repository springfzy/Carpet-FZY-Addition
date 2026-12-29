package com.carpet.fzy.warehouse;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public class WarehouseStorage {

    public static Path warehouseRoot(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("carpet-fzy-addition/warehouse");
    }

    public static Path dir(MinecraftServer server, String warehouseId) {
        String[] parts = warehouseId.split("\\|", 2);
        String dimension = parts[0];
        String name = parts.length > 1 ? parts[1] : "default";
        return warehouseRoot(server).resolve(safe(dimension)).resolve(safe(name));
    }

    private static String safe(String s) {
        return s.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    public static class Root {
        public int version = 1;
        public WarehousePoint point;
        public Map<String, WarehouseEntry> entries = new LinkedHashMap<>();
        public transient Set<String> dirtyRegions = new HashSet<>();
    }

    public static void loadAll(MinecraftServer server) {
        Path root = warehouseRoot(server);
        if (!Files.exists(root)) return;
        try (var dims = Files.list(root)) {
            dims.filter(Files::isDirectory).forEach(dimDir -> {
                try (var names = Files.list(dimDir)) {
                    names.filter(Files::isDirectory).forEach(nameDir -> {
                        Root r = loadFromDir(nameDir);
                        if (r != null) WarehouseManager.registerLoaded(r);
                    });
                } catch (IOException ignored) {}
            });
        } catch (IOException e) { e.printStackTrace(); }
    }

    private static Root loadFromDir(Path dir) {
        Path metaFile = dir.resolve("meta.nbt");
        if (Files.notExists(metaFile)) return null;

        Root root = new Root();
        try {
            CompoundTag meta = NbtIo.read(metaFile);
            if (meta == null) return null;
            CompoundTag p = meta.getCompound("point").orElse(null);
            if (p == null) return null;

            WarehousePoint wp = new WarehousePoint();
            wp.name = p.getString("name").orElse("default");
            wp.dimension = p.getString("dimension").orElse("minecraft:overworld");
            wp.id = wp.dimension + "|" + wp.name;
            wp.ax = p.getInt("ax").orElse(0);
            wp.ay = p.getInt("ay").orElse(0);
            wp.az = p.getInt("az").orElse(0);
            wp.bx = p.getInt("bx").orElse(0);
            wp.by = p.getInt("by").orElse(0);
            wp.bz = p.getInt("bz").orElse(0);
            root.point = wp;
        } catch (IOException e) { e.printStackTrace(); return null; }

        try (var files = Files.list(dir)) {
            files.filter(f -> f.getFileName().toString().startsWith("region_")
                            && f.getFileName().toString().endsWith(".nbt"))
                    .forEach(file -> loadRegion(root, file));
        } catch (IOException e) { e.printStackTrace(); }
        return root;
    }

    private static void loadRegion(Root root, Path file) {
        try {
            CompoundTag tag = NbtIo.read(file);
            if (tag == null) return;
            ListTag list = tag.getList("entries").orElse(new ListTag());
            for (int i = 0; i < list.size(); i++) {
                WarehouseEntry entry = WarehouseEntry.fromNbt(
                        list.getCompound(i).orElse(new CompoundTag()));
                root.entries.put(entry.pos().toShortString(), entry);
            }
        } catch (IOException e) { e.printStackTrace(); }
    }

    public static void saveMeta(MinecraftServer server, String warehouseId, Root root) {
        if (root.point == null) return;
        Path dir = dir(server, warehouseId);
        try {
            Files.createDirectories(dir);
            CompoundTag meta = new CompoundTag();
            meta.putInt("version", 1);
            CompoundTag p = new CompoundTag();
            p.putString("name", root.point.name);
            p.putString("dimension", root.point.dimension);
            p.putInt("ax", root.point.ax);
            p.putInt("ay", root.point.ay);
            p.putInt("az", root.point.az);
            p.putInt("bx", root.point.bx);
            p.putInt("by", root.point.by);
            p.putInt("bz", root.point.bz);
            meta.put("point", p);

            Path tmp = dir.resolve("meta.nbt.tmp");
            NbtIo.write(meta, tmp);
            Files.move(tmp, dir.resolve("meta.nbt"),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { e.printStackTrace(); }
    }

    public static void saveDirtyRegions(MinecraftServer server, String warehouseId, Root root) {
        if (root.dirtyRegions.isEmpty()) return;
        Path dir = dir(server, warehouseId);

        Map<String, ListTag> groups = new HashMap<>();
        for (WarehouseEntry entry : root.entries.values()) {
            String region = entry.regionKey();
            if (!root.dirtyRegions.contains(region)) continue;
            groups.computeIfAbsent(region, k -> new ListTag()).add(entry.toNbt());
        }

        for (String region : root.dirtyRegions) {
            ListTag list = groups.getOrDefault(region, new ListTag());
            CompoundTag tag = new CompoundTag();
            tag.putInt("version", 1);
            tag.put("entries", list);
            try {
                Files.createDirectories(dir);
                Path file = dir.resolve("region_" + region + ".nbt");
                Path tmp = dir.resolve("region_" + region + ".nbt.tmp");
                NbtIo.write(tag, tmp);
                Files.move(tmp, file,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) { e.printStackTrace(); }
        }
        root.dirtyRegions.clear();
    }
}