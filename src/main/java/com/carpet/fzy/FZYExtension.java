package com.carpet.fzy;

import carpet.CarpetExtension;
import carpet.CarpetServer;
import carpet.api.settings.SettingsManager;
import com.carpet.fzy.handler.BoatOptimizationHandler;
import com.carpet.fzy.handler.FZYHashVerifier;
import com.carpet.fzy.handler.FZYQueueHandler;
import com.carpet.fzy.handler.FakePeaceHandler;
import com.carpet.fzy.handler.ItemFrameOptimizationHandler;
import com.carpet.fzy.handler.PortalMobOptimizationHandler;
import com.carpet.fzy.network.ProjectionNetwork;
import com.carpet.fzy.virtual.FZYVillagerManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.api.ModInitializer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import com.carpet.fzy.event.GoldAxeSelectionEvents;
import com.carpet.fzy.command.WarehouseCommand;
import com.carpet.fzy.warehouse.WarehouseManager;
import com.carpet.fzy.warehouse.WarehousePickupQueue;
import com.carpet.fzy.projection.MaterialPreprocessor;
import com.carpet.fzy.projection.PlacementProtocol;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.HashMap;
import java.util.Map;

public class FZYExtension implements CarpetExtension, ModInitializer {
    public static final String MOD_ID = "carpet-fzy-addition";

    @Override
    public void onInitialize() {
        CarpetServer.manageExtension(this);
        GoldAxeSelectionEvents.register();
        ProjectionNetwork.init();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            WarehouseManager.tick(server);
            WarehousePickupQueue.tick(server);
            MaterialPreprocessor.tick(server);
            PlacementProtocol.tick(server);
        });
    }

    @Override
    public String version() {
        return MOD_ID;
    }

    @Override
    public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher,
                                 CommandBuildContext commandBuildContext) {
        CommandNode<CommandSourceStack> carpetNode = dispatcher.getRoot().getChild("carpet");
        if (carpetNode == null) return;

        carpetNode.addChild(Commands.literal("restore")
                .executes(ctx -> {
                    FZYSettings.VillagerOptimization = FZYSettings.Mode.OFF;
                    int count = FZYVillagerManager.restoreAll(ctx.getSource().getLevel());
                    ctx.getSource().sendSuccess(() ->
                            Component.literal("§a[carpet-FZY] 已恢复 " + count + " 个隐藏村民，并关闭优化模式！"), false);
                    return 1;
                }).build());

        carpetNode.addChild(Commands.literal("finalize")
                .executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    var level = ctx.getSource().getLevel();
                    int count = FZYPointManager.forceFinalizeNearby(level, player.chunkPosition());
                    ctx.getSource().sendSuccess(() ->
                            Component.literal("§a[carpet-FZY] 强制固化了附近的 " + count + " 个点位！"), false);
                    return 1;
                }).build());

        carpetNode.addChild(Commands.literal("forcesave")
                .executes(ctx -> {
                    FZYVillagerManager.forceSave(ctx.getSource().getServer());
                    FZYPointManager.saveIfDirty(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() ->
                            Component.literal("§a[carpet-FZY] 已强制保存隐藏村民和点位数据！"), false);
                    return 1;
                }).build());
        WarehouseCommand.register(dispatcher);
    }

    @Override
    public Map<String, String> canHasTranslations(String lang) {
        Map<String, String> map = new HashMap<>();

        if ("zh_cn".equalsIgnoreCase(lang)) {
            map.put("carpet.category.FZY", "FZY");

            map.put("carpet.rule.VillagerOptimization.name", "村民优化模式");
            map.put("carpet.rule.VillagerOptimization.desc", "村民性能优化模式");
            map.put("carpet.rule.VillagerThreshold.name", "村民数量阈值");
            map.put("carpet.rule.VillagerThreshold.desc", "单区块触发优化的村民数量阈值");
            map.put("carpet.rule.RequireSlept.name", "必须睡过觉");
            map.put("carpet.rule.RequireSlept.desc", "必须睡过觉才能被优化");
            map.put("carpet.rule.PlayerProtectRadius.name", "玩家保护半径");
            map.put("carpet.rule.PlayerProtectRadius.desc", "玩家保护半径（该范围内不优化）");
            map.put("carpet.rule.PanicScanInterval.name", "恐慌扫描间隔");
            map.put("carpet.rule.PanicScanInterval.desc", "恐慌扫描间隔刻数");
            map.put("carpet.rule.FinalizeCooldown.name", "固化等待时间");
            map.put("carpet.rule.FinalizeCooldown.desc", "固化等待时间（刻），默认3600");
            map.put("carpet.rule.KeepHeight.name", "保留层高度");
            map.put("carpet.rule.KeepHeight.desc", "最高层往下保留几格内的村民不被隐藏");
            map.put("carpet.rule.RestoreVillagers.name", "一键恢复村民");
            map.put("carpet.rule.RestoreVillagers.desc", "设为 true 可瞬间恢复隐藏村民");
            map.put("carpet.rule.FakePeaceOptimization.name", "伪和平优化");
            map.put("carpet.rule.FakePeaceOptimization.desc", "单区块特定生物数量超过阈值时跳过其Tick");
            map.put("carpet.rule.FakePeaceThreshold.name", "伪和平阈值");
            map.put("carpet.rule.FakePeaceThreshold.desc", "单区块内触发跳过Tick的生物数量阈值");
            map.put("carpet.rule.FakePeaceSkipNoAiTick.name", "伪和平跳过实体Tick");
            map.put("carpet.rule.FakePeaceSkipNoAiTick.desc", "对触发伪和平的生物跳过实体Tick，仅占用刷怪上限");
            map.put("carpet.rule.FakePeaceWither.name", "包含凋零");
            map.put("carpet.rule.FakePeaceWither.desc", "是否对凋零启用伪和平");
            map.put("carpet.rule.FakePeaceWarden.name", "包含坚守者");
            map.put("carpet.rule.FakePeaceWarden.desc", "是否对坚守者启用伪和平");
            map.put("carpet.rule.FakePeaceBlaze.name", "包含烈焰人");
            map.put("carpet.rule.FakePeaceBlaze.desc", "是否对烈焰人启用伪和平");
            map.put("carpet.rule.FakePeaceZombie.name", "包含僵尸");
            map.put("carpet.rule.FakePeaceZombie.desc", "是否对僵尸启用伪和平");
            map.put("carpet.rule.FakePeaceZombieVillager.name", "包含僵尸村民");
            map.put("carpet.rule.FakePeaceZombieVillager.desc", "是否对僵尸村民启用伪和平");
            map.put("carpet.rule.FakePeaceExtraMobs.name", "额外自定义生物");
            map.put("carpet.rule.FakePeaceExtraMobs.desc", "逗号分隔的额外实体ID，用于模组生物等");
            map.put("carpet.rule.ItemFrameOptimization.name", "物品展示框优化");
            map.put("carpet.rule.ItemFrameOptimization.desc", "跳过展示框常规Tick，不交互时不计算");
            map.put("carpet.rule.ItemFrameTickOnInteract.name", "交互时唤醒展示框");
            map.put("carpet.rule.ItemFrameTickOnInteract.desc", "玩家交互时执行一次展示框Tick");
            map.put("carpet.rule.ItemFramePeriodicCheck.name", "展示框周期检查");
            map.put("carpet.rule.ItemFramePeriodicCheck.desc", "低频分批检查展示框附着状态");
            map.put("carpet.rule.ItemFrameCheckInterval.name", "展示框检查间隔");
            map.put("carpet.rule.ItemFrameCheckInterval.desc", "周期检查间隔（tick）");
            map.put("carpet.rule.ItemFrameCheckBatch.name", "展示框单次检查数量");
            map.put("carpet.rule.ItemFrameCheckBatch.desc", "每次最多检查多少展示框");
            map.put("carpet.rule.BoatOptimization.name", "船优化");
            map.put("carpet.rule.BoatOptimization.desc", "船吸刷怪塔无损优化总开关");
            map.put("carpet.rule.BoatIdleSkipTick.name", "空闲船跳过Tick");
            map.put("carpet.rule.BoatIdleSkipTick.desc", "无乘客且无速度的船跳过常规Tick，保留碰撞箱");
            map.put("carpet.rule.BoatIdleCheckInterval.name", "空闲船放行间隔");
            map.put("carpet.rule.BoatIdleCheckInterval.desc", "空闲船每隔多少Tick放行一次");
            map.put("carpet.rule.BoatMaxActivePerChunk.name", "单区块活跃船上限");
            map.put("carpet.rule.BoatMaxActivePerChunk.desc", "单区块超过此数量的空闲船将低频Tick，但不删除");
            map.put("carpet.rule.ShulkerOptimization.name", "潜影贝优化");
            map.put("carpet.rule.ShulkerOptimization.desc", "潜影贝农场无损优化总开关");
            map.put("carpet.rule.ShulkerIdleSkipTick.name", "空闲潜影贝跳过Tick");
            map.put("carpet.rule.ShulkerIdleSkipTick.desc", "无目标、无移动、无受伤时跳过常规Tick");
            map.put("carpet.rule.ShulkerIdleCheckInterval.name", "空闲潜影贝放行间隔");
            map.put("carpet.rule.ShulkerIdleCheckInterval.desc", "空闲潜影贝每隔多少Tick放行一次");
            map.put("carpet.rule.WarehouseEnabled.name", "全物品仓库");
            map.put("carpet.rule.WarehouseEnabled.desc", "启用全物品仓库扫描与取货接口");
            map.put("carpet.rule.WarehouseScanIntervalTicks.name", "仓库扫描间隔");
            map.put("carpet.rule.WarehouseScanIntervalTicks.desc", "主线程重新收集容器的间隔(tick)");
            map.put("carpet.rule.WarehouseScanBatchPerTick.name", "仓库分片读取数量");
            map.put("carpet.rule.WarehouseScanBatchPerTick.desc", "每tick主线程最多读取多少个容器");
            map.put("carpet.rule.WarehouseMaxContainers.name", "仓库容器上限");
            map.put("carpet.rule.WarehouseMaxContainers.desc", "单仓库最多登记的容器数量");
            map.put("carpet.rule.WarehouseSaveIntervalTicks.name", "仓库存盘间隔");
            map.put("carpet.rule.WarehouseSaveIntervalTicks.desc", "后台写盘间隔(tick)");
            map.put("carpet.rule.ProjectionMaterialPreprocess.name", "投影材料预处理");
            map.put("carpet.rule.ProjectionMaterialPreprocess.desc", "根据提交的材料清单自动从仓库补货");
            map.put("carpet.rule.ProjectionWarehouseName.name", "投影补货仓库名");
            map.put("carpet.rule.ProjectionWarehouseName.desc", "投影材料预处理从哪个仓库补货");
            map.put("carpet.rule.ProjectionPlacementProtocol.name", "投影精准放置协议");
            map.put("carpet.rule.ProjectionPlacementProtocol.desc", "限制单玩家单tick放置包数量，避免打印错位");
            map.put("carpet.rule.ProjectionPlacementMaxPerTick.name", "打印单tick放置上限");
            map.put("carpet.rule.ProjectionPlacementMaxPerTick.desc", "单玩家每tick最多允许的放置请求");
            map.put("carpet.rule.WarehouseFakePlayerName.name", "仓库假人名称");
            map.put("carpet.rule.WarehouseFakePlayerName.desc", "假人取货使用的默认假人名字");
            map.put("carpet.rule.PortalMobOptimization.name", "地狱门怪物合并优化");
            map.put("carpet.rule.PortalMobOptimization.desc", "同一tick穿过地狱门的多个同类怪物合并，删除多余并直接掉落战利品");
            map.put("carpet.rule.PortalMergeThreshold.name", "合并阈值");
            map.put("carpet.rule.PortalMergeThreshold.desc", "同tick同区块超过该数量的同类怪物才触发合并");
            map.put("carpet.rule.PortalLootingRadius.name", "抢夺检测半径");
            map.put("carpet.rule.PortalLootingRadius.desc", "在该半径内检测玩家手持武器的抢夺等级");
            map.put("carpet.rule.PortalLooting.name", "基础抢夺等级");
            map.put("carpet.rule.PortalLooting.desc", "TNT/烟花等非持剑农场手动设置的抢夺等级，与附近玩家检测取最大值");
            map.put("carpet.rule.GolemSpawnIntervalTicks.name", "铁傀儡产量周期");
            map.put("carpet.rule.GolemSpawnIntervalTicks.desc", "每村民平均多少 tick 产 1 个铁傀儡（原版原始概率约 700）");
            map.put("carpet.rule.GolemCheckRadius.name", "铁傀儡检测半径");
            map.put("carpet.rule.GolemCheckRadius.desc", "生成点附近多少格内有铁傀儡就不在该点生成（你当前用 4，原版是 16）");
        } else {
            map.put("carpet.category.FZY", "FZY");

            map.put("carpet.rule.VillagerOptimization.name", "Villager Optimization");
            map.put("carpet.rule.VillagerOptimization.desc", "Villager performance optimization");
            map.put("carpet.rule.VillagerThreshold.name", "Villager Threshold");
            map.put("carpet.rule.VillagerThreshold.desc", "Villager count threshold per chunk");
            map.put("carpet.rule.RequireSlept.name", "Require Slept");
            map.put("carpet.rule.RequireSlept.desc", "Require villager slept");
            map.put("carpet.rule.PlayerProtectRadius.name", "Player Protect Radius");
            map.put("carpet.rule.PlayerProtectRadius.desc", "Player protect radius");
            map.put("carpet.rule.PanicScanInterval.name", "Panic Scan Interval");
            map.put("carpet.rule.PanicScanInterval.desc", "Panic scan tick interval");
            map.put("carpet.rule.FinalizeCooldown.name", "Finalize Cooldown");
            map.put("carpet.rule.FinalizeCooldown.desc", "Cooldown ticks before finalizing");
            map.put("carpet.rule.KeepHeight.name", "Keep Height");
            map.put("carpet.rule.KeepHeight.desc", "How many blocks below the top layer to keep");
            map.put("carpet.rule.RestoreVillagers.name", "Restore Villagers");
            map.put("carpet.rule.RestoreVillagers.desc", "Set to true to restore all hidden villagers");
            map.put("carpet.rule.FakePeaceOptimization.name", "Fake Peace Optimization");
            map.put("carpet.rule.FakePeaceOptimization.desc", "Skip ticks when mob count in a chunk exceeds threshold");
            map.put("carpet.rule.FakePeaceThreshold.name", "Fake Peace Threshold");
            map.put("carpet.rule.FakePeaceThreshold.desc", "Mob count threshold per chunk");
            map.put("carpet.rule.FakePeaceSkipNoAiTick.name", "Fake Peace Skip Entity Tick");
            map.put("carpet.rule.FakePeaceSkipNoAiTick.desc", "Skip entity tick for fake peace mobs");
            map.put("carpet.rule.FakePeaceWither.name", "Include Wither");
            map.put("carpet.rule.FakePeaceWither.desc", "Enable fake peace for wither");
            map.put("carpet.rule.FakePeaceWarden.name", "Include Warden");
            map.put("carpet.rule.FakePeaceWarden.desc", "Enable fake peace for warden");
            map.put("carpet.rule.FakePeaceBlaze.name", "Include Blaze");
            map.put("carpet.rule.FakePeaceBlaze.desc", "Enable fake peace for blaze");
            map.put("carpet.rule.FakePeaceZombie.name", "Include Zombie");
            map.put("carpet.rule.FakePeaceZombie.desc", "Enable fake peace for zombie");
            map.put("carpet.rule.FakePeaceZombieVillager.name", "Include Zombie Villager");
            map.put("carpet.rule.FakePeaceZombieVillager.desc", "Enable fake peace for zombie villager");
            map.put("carpet.rule.FakePeaceExtraMobs.name", "Extra Mobs");
            map.put("carpet.rule.FakePeaceExtraMobs.desc", "Comma-separated extra entity IDs");
            map.put("carpet.rule.ItemFrameOptimization.name", "Item Frame Optimization");
            map.put("carpet.rule.ItemFrameOptimization.desc", "Skip regular item frame ticking");
            map.put("carpet.rule.ItemFrameTickOnInteract.name", "Tick Item Frame On Interact");
            map.put("carpet.rule.ItemFrameTickOnInteract.desc", "Run one item frame tick on player interaction");
            map.put("carpet.rule.ItemFramePeriodicCheck.name", "Item Frame Periodic Check");
            map.put("carpet.rule.ItemFramePeriodicCheck.desc", "Low frequency batched attachment check");
            map.put("carpet.rule.ItemFrameCheckInterval.name", "Item Frame Check Interval");
            map.put("carpet.rule.ItemFrameCheckInterval.desc", "Periodic check interval in ticks");
            map.put("carpet.rule.ItemFrameCheckBatch.name", "Item Frame Check Batch");
            map.put("carpet.rule.ItemFrameCheckBatch.desc", "Max item frames checked per pass");
            map.put("carpet.rule.BoatOptimization.name", "Boat Optimization");
            map.put("carpet.rule.BoatOptimization.desc", "Lossless optimization for boat mob farms");
            map.put("carpet.rule.BoatIdleSkipTick.name", "Boat Idle Skip Tick");
            map.put("carpet.rule.BoatIdleSkipTick.desc", "Skip ticks for idle boats without passengers");
            map.put("carpet.rule.BoatIdleCheckInterval.name", "Boat Idle Check Interval");
            map.put("carpet.rule.BoatIdleCheckInterval.desc", "How often idle boats tick once");
            map.put("carpet.rule.BoatMaxActivePerChunk.name", "Boat Max Active Per Chunk");
            map.put("carpet.rule.BoatMaxActivePerChunk.desc", "Throttle idle boats above this count per chunk without removing them");
            map.put("carpet.rule.ShulkerOptimization.name", "Shulker Optimization");
            map.put("carpet.rule.ShulkerOptimization.desc", "Lossless optimization for shulker farms");
            map.put("carpet.rule.ShulkerIdleSkipTick.name", "Shulker Idle Skip Tick");
            map.put("carpet.rule.ShulkerIdleSkipTick.desc", "Skip ticks for idle shulkers");
            map.put("carpet.rule.ShulkerIdleCheckInterval.name", "Shulker Idle Check Interval");
            map.put("carpet.rule.ShulkerIdleCheckInterval.desc", "How often idle shulkers tick once");
            map.put("carpet.rule.WarehouseEnabled.name", "All-Item Warehouse");
            map.put("carpet.rule.WarehouseEnabled.desc", "Enable all-item warehouse scanning and item retrieval APIs");
            map.put("carpet.rule.WarehouseScanIntervalTicks.name", "Warehouse Scan Interval");
            map.put("carpet.rule.WarehouseScanIntervalTicks.desc", "Interval in ticks for the main thread to re-collect containers");
            map.put("carpet.rule.WarehouseScanBatchPerTick.name", "Warehouse Scan Batch Size");
            map.put("carpet.rule.WarehouseScanBatchPerTick.desc", "Maximum number of containers read by the main thread per tick");
            map.put("carpet.rule.WarehouseMaxContainers.name", "Warehouse Max Containers");
            map.put("carpet.rule.WarehouseMaxContainers.desc", "Maximum number of registered containers per warehouse");
            map.put("carpet.rule.WarehouseSaveIntervalTicks.name", "Warehouse Save Interval");
            map.put("carpet.rule.WarehouseSaveIntervalTicks.desc", "Interval in ticks between background saves to disk");
            map.put("carpet.rule.ProjectionMaterialPreprocess.name", "Projection Material Preprocessing");
            map.put("carpet.rule.ProjectionMaterialPreprocess.desc", "Automatically restock from the warehouse based on the submitted material list");
            map.put("carpet.rule.ProjectionWarehouseName.name", "Projection Warehouse Name");
            map.put("carpet.rule.ProjectionWarehouseName.desc", "Warehouse name used by projection material restock");
            map.put("carpet.rule.ProjectionPlacementProtocol.name", "Projection Precise Placement Protocol");
            map.put("carpet.rule.ProjectionPlacementProtocol.desc", "Limit placement packets per player per tick to avoid schematic misplacement");
            map.put("carpet.rule.ProjectionPlacementMaxPerTick.name", "Projection Max Placements Per Tick");
            map.put("carpet.rule.ProjectionPlacementMaxPerTick.desc", "Maximum placement requests allowed per player per tick");
            map.put("carpet.rule.WarehouseFakePlayerName.name", "Warehouse Fake Player Name");
            map.put("carpet.rule.WarehouseFakePlayerName.desc", "Default fake player name used for warehouse item retrieval");
            map.put("carpet.rule.PortalMobOptimization.name", "Portal Mob Merge Optimization");
            map.put("carpet.rule.PortalMobOptimization.desc", "Merge same-type mobs going through a nether portal in the same tick, discard extras and drop loot directly");
            map.put("carpet.rule.PortalMergeThreshold.name", "Portal Merge Threshold");
            map.put("carpet.rule.PortalMergeThreshold.desc", "Only merge when more mobs than this pass the same portal in the same tick");
            map.put("carpet.rule.PortalLootingRadius.name", "Portal Looting Radius");
            map.put("carpet.rule.PortalLootingRadius.desc", "Search radius for a player's Looting level on their held weapon");
            map.put("carpet.rule.PortalLooting.name", "Portal Base Looting Level");
            map.put("carpet.rule.PortalLooting.desc", "Looting level for TNT/firework farms; takes the max with nearby player detection");
            map.put("carpet.rule.GolemSpawnIntervalTicks.name", "Golem Production Interval");
            map.put("carpet.rule.GolemSpawnIntervalTicks.desc", "Average ticks per villager to produce one iron golem (vanilla raw chance ~700)");
            map.put("carpet.rule.GolemCheckRadius.name", "Golem Check Radius");
            map.put("carpet.rule.GolemCheckRadius.desc", "Skip a spawn point if a golem exists within this radius (you use 4, vanilla is 16)");
        }

        return map;
    }

    @Override
    public void onGameStarted() {
        CarpetServer.settingsManager.parseSettingsClass(FZYSettings.class);
    }

    @Override
    public SettingsManager extensionSettingsManager() {
        return null;
    }

    @Override
    public void onServerLoaded(MinecraftServer server) {
        FZYPointManager.init(server);
        FZYVillagerManager.load(server);
        FZYChunkHandler.register();
        FZYHashVerifier.register();
        FZYQueueHandler.register();

        FakePeaceHandler.register();
        ItemFrameOptimizationHandler.register();
        BoatOptimizationHandler.register();
        PortalMobOptimizationHandler.register();

        FakePeaceHandler.rebuildAll(server);
        ItemFrameOptimizationHandler.rebuildAll(server);
        BoatOptimizationHandler.rebuildAll(server);
        WarehouseManager.init(server);
    }

    @Override
    public void onServerClosed(MinecraftServer server) {
        FZYHashVerifier.stop();
        FZYPointManager.save(server);
        FZYVillagerManager.saveNow(server);

        FZYQueueHandler.clear();
        FakePeaceHandler.clear();
        ItemFrameOptimizationHandler.clear();
        BoatOptimizationHandler.clear();
        PortalMobOptimizationHandler.clear();
        FZYVillagerManager.clear();
        WarehouseManager.saveAll(server);
    }

    public static boolean isFull() {
        return FZYSettings.VillagerOptimization == FZYSettings.Mode.FULL;
    }
}
