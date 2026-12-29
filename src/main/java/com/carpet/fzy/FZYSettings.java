package com.carpet.fzy;

import carpet.api.settings.Rule;

public class FZYSettings {
    public static final String FZY = "FZY";

    public enum Mode {
        OFF,
        OBSERVE,
        FULL
    }

    @Rule(categories = {FZY})
    public static Mode VillagerOptimization = Mode.OFF;

    @Rule(categories = {FZY})
    public static int VillagerThreshold = 12;

    @Rule(categories = {FZY})
    public static boolean RequireSlept = true;

    @Rule(categories = {FZY})
    public static int PlayerProtectRadius = 32;

    @Rule(categories = {FZY})
    public static int PanicScanInterval = 5;

    @Rule(categories = {FZY})
    public static int FinalizeCooldown = 3600;

    @Rule(categories = {FZY})
    public static int KeepHeight = 2;

    @Rule(categories = {FZY})
    public static boolean RestoreVillagers = false;

    @Rule(categories = {FZY})
    public static boolean FakePeaceOptimization = false;

    @Rule(categories = {FZY})
    public static int FakePeaceThreshold = 1;

    @Rule(categories = {FZY})
    public static boolean FakePeaceSkipNoAiTick = true;

    @Rule(categories = {FZY})
    public static boolean FakePeaceWither = true;

    @Rule(categories = {FZY})
    public static boolean FakePeaceWarden = true;

    @Rule(categories = {FZY})
    public static boolean FakePeaceBlaze = true;

    @Rule(categories = {FZY})
    public static boolean FakePeaceZombie = true;

    @Rule(categories = {FZY})
    public static boolean FakePeaceZombieVillager = true;

    @Rule(categories = {FZY})
    public static String FakePeaceExtraMobs = "";

    @Rule(categories = {FZY})
    public static boolean ItemFrameOptimization = false;

    @Rule(categories = {FZY})
    public static boolean ItemFrameTickOnInteract = true;

    @Rule(categories = {FZY})
    public static boolean ItemFramePeriodicCheck = false;

    @Rule(categories = {FZY})
    public static int ItemFrameCheckInterval = 200;

    @Rule(categories = {FZY})
    public static int ItemFrameCheckBatch = 128;

    @Rule(categories = {FZY})
    public static boolean BoatOptimization = false;

    @Rule(categories = {FZY})
    public static boolean BoatIdleSkipTick = true;

    @Rule(categories = {FZY})
    public static int BoatIdleCheckInterval = 20;

    @Rule(categories = {FZY})
    public static int BoatMaxActivePerChunk = 64;

    @Rule(categories = {FZY})
    public static boolean ShulkerOptimization = false;

    @Rule(categories = {FZY})
    public static boolean ShulkerIdleSkipTick = true;

    @Rule(categories = {FZY})
    public static int ShulkerIdleCheckInterval = 10;

    @Rule(categories = {FZY})
    public static boolean PortalMobOptimization = false;

    @Rule(categories = {FZY})
    public static int PortalMergeThreshold = 1;

    @Rule(categories = {FZY})
    public static int PortalLootingRadius = 16;

    @Rule(categories = {FZY})
    public static int PortalLooting = 0;

    @Rule(categories = {FZY})
    public static boolean WarehouseEnabled = false;

    @Rule(categories = {FZY})
    public static int WarehouseScanIntervalTicks = 20;

    @Rule(categories = {FZY})
    public static int WarehouseScanBatchPerTick = 32;

    @Rule(categories = {FZY})
    public static int WarehouseMaxContainers = 20000;

    @Rule(categories = {FZY})
    public static int WarehouseSaveIntervalTicks = 100;

    @Rule(categories = {FZY})
    public static boolean ProjectionMaterialPreprocess = false;

    @Rule(categories = {FZY})
    public static String ProjectionWarehouseName = "default";

    @Rule(categories = {FZY})
    public static boolean ProjectionPlacementProtocol = false;

    @Rule(categories = {FZY})
    public static int ProjectionPlacementMaxPerTick = 32;

    @Rule(categories = {FZY})
    public static String WarehouseFakePlayerName = "FZY_WarehouseBot";

    @Rule(categories = {FZY})
    public static int GolemSpawnIntervalTicks = 700;

    @Rule(categories = {FZY})
    public static int GolemCheckRadius = 4;

}
