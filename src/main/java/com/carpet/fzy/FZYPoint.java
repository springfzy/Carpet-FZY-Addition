package com.carpet.fzy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FZYPoint {
    public String id;
    public int villagerCount;

    public boolean isOptimized = false;
    public long lastHostileTime = 0;
    public int topY = -999;
    public long lastGolemSpawnTime = 0;
    public Set<Long> chunks = new HashSet<>();
    public Set<String> villagerUUIDs = new HashSet<>();
    public List<int[]> recordedSpawns = new ArrayList<>();
    public Map<Integer, Integer> layerCounts = new HashMap<>();
    public transient Set<Long> recordedSpawnKeys = new HashSet<>();
    public transient Map<Long, Long> spawnPointCooldowns = new HashMap<>();
    public transient int spawnCursor = 0;
    public transient long golemCredit = 0;

    public FZYPoint(String id) {
        this.id = id;
    }

    public static long spawnKey(int x, int y, int z) {
        return (((long) (x & 0x3FFFFFF)) << 38)
                | (((long) (z & 0x3FFFFFF)) << 12)
                | (y & 0xFFF);
    }
}
