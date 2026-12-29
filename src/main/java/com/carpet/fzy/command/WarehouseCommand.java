package com.carpet.fzy.command;

import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.projection.MaterialPreprocessor;
import com.carpet.fzy.warehouse.*;
import com.carpet.fzy.warehouse.api.WarehouseTakeAPI;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public class WarehouseCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("warehouse")
                .then(Commands.literal("ui")
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            String name = WarehouseSelectionManager.getActiveName(p.getUUID());
                            String dim = p.level().dimension().identifier().toString();
                            WarehouseTakeAPI.openUI(p, name, dim);
                            return 1;
                        })
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String name = StringArgumentType.getString(ctx, "name");
                                    String dim = p.level().dimension().identifier().toString();
                                    WarehouseTakeAPI.openUI(p, name, dim);
                                    return 1;
                                }))
                )
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String name = StringArgumentType.getString(ctx, "name");
                                    WarehouseSelectionManager.setActiveName(p.getUUID(), name);
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal("§a当前仓库: " + name + "，用金斧选 A/B 点"), false);
                                    return 1;
                                })))
                .then(Commands.literal("select")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String name = StringArgumentType.getString(ctx, "name");
                                    WarehouseSelectionManager.setActiveName(p.getUUID(), name);
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal("§a当前仓库: " + name), false);
                                    return 1;
                                })))
                .then(Commands.literal("list")
                        .executes(ctx -> {
                            List<WarehouseInfo> list = WarehouseQueryAPI.listWarehouses();
                            if (list.isEmpty())
                                ctx.getSource().sendSuccess(() -> Component.literal("§e无仓库"), false);
                            for (WarehouseInfo info : list)
                                ctx.getSource().sendSuccess(() ->
                                        Component.literal("§e" + info.dimension + " §f/ §a" + info.name
                                                + " §7容器:" + info.containerCount
                                                + " 种类:" + info.itemTypes
                                                + " 总量:" + info.totalItems), false);
                            return 1;
                        }))
                .then(Commands.literal("info")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String name = StringArgumentType.getString(ctx, "name");
                                    String dim = p.level().dimension().identifier().toString();
                                    WarehouseInfo info = WarehouseQueryAPI.getWarehouseInfo(name, dim);
                                    if (info == null) {
                                        ctx.getSource().sendFailure(Component.literal("§c未找到"));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal("§a" + info.name + " @ " + info.dimension
                                                    + " §7容器:" + info.containerCount
                                                    + " 种类:" + info.itemTypes
                                                    + " 总量:" + info.totalItems), false);
                                    return 1;
                                })))
                .then(Commands.literal("delete")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String name = StringArgumentType.getString(ctx, "name");
                                    String dim = p.level().dimension().identifier().toString();
                                    boolean ok = WarehouseManager.deleteWarehouse(WarehouseManager.makeId(dim, name));
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal(ok ? "§a删除成功" : "§c未找到"), false);
                                    return 1;
                                })))
                .then(Commands.literal("rename")
                        .then(Commands.argument("old", StringArgumentType.word())
                                .then(Commands.argument("new", StringArgumentType.word())
                                        .executes(ctx -> {
                                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                                            String oldN = StringArgumentType.getString(ctx, "old");
                                            String newN = StringArgumentType.getString(ctx, "new");
                                            String dim = p.level().dimension().identifier().toString();
                                            boolean ok = WarehouseManager.renameWarehouse(
                                                    WarehouseManager.makeId(dim, oldN), newN, dim);
                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal(ok ? "§a重命名成功" : "§c失败"), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("total")
                        .then(Commands.argument("item", StringArgumentType.string())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String item = StringArgumentType.getString(ctx, "item");
                                    String name = WarehouseSelectionManager.getActiveName(p.getUUID());
                                    String dim = p.level().dimension().identifier().toString();
                                    long count = WarehouseQueryAPI.countInWarehouse(name, dim, item);
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal("§a" + name + " 中 " + item + ": §f" + count), false);
                                    return 1;
                                })
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(ctx -> {
                                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                                            String item = StringArgumentType.getString(ctx, "item");
                                            String name = StringArgumentType.getString(ctx, "name");
                                            String dim = p.level().dimension().identifier().toString();
                                            long count = WarehouseQueryAPI.countInWarehouse(name, dim, item);
                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal("§a" + name + " 中 " + item + ": §f" + count), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("take")
                        .then(Commands.argument("item", StringArgumentType.string())
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 1000000))
                                        .executes(ctx -> {
                                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                                            String item = StringArgumentType.getString(ctx, "item");
                                            int count = IntegerArgumentType.getInteger(ctx, "count");
                                            String name = WarehouseSelectionManager.getActiveName(p.getUUID());
                                            String dim = p.level().dimension().identifier().toString();
                                            int r = WarehouseTakeAPI.requestTake(p, name, dim, item, count);
                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal(r == 0 ? "§a取货成功" : "§c取货失败"), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("give")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .then(Commands.argument("item", StringArgumentType.string())
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 1000000))
                                                .executes(ctx -> {
                                                    String targetName = StringArgumentType.getString(ctx, "player");
                                                    String item = StringArgumentType.getString(ctx, "item");
                                                    int count = IntegerArgumentType.getInteger(ctx, "count");
                                                    ServerPlayer target = ctx.getSource().getServer()
                                                            .getPlayerList().getPlayers().stream()
                                                            .filter(p -> p.getGameProfile().name().equalsIgnoreCase(targetName))
                                                            .findFirst().orElse(null);
                                                    if (target == null) {
                                                        ctx.getSource().sendFailure(Component.literal("§c找不到玩家"));
                                                        return 0;
                                                    }
                                                    String dim = target.level().dimension().identifier().toString();
                                                    String name = WarehouseSelectionManager.getActiveName(
                                                            ctx.getSource().getPlayerOrException().getUUID());
                                                    int r = WarehouseTakeAPI.requestTake(target, name, dim, item, count);
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal(r == 0 ? "§a已发放" : "§c失败"), false);
                                                    return 1;
                                                })))))
                .then(Commands.literal("scan")
                        .executes(ctx -> {
                            FZYSettings.WarehouseEnabled = true;
                            ctx.getSource().sendSuccess(() ->
                                    Component.literal("§a已触发扫描"), false);
                            return 1;
                        }))
                .then(Commands.literal("projection")
                        .then(Commands.literal("add")
                                .then(Commands.argument("item", StringArgumentType.string())
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 1000000))
                                                .executes(ctx -> {
                                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                                    String item = StringArgumentType.getString(ctx, "item");
                                                    int count = IntegerArgumentType.getInteger(ctx, "count");
                                                    MaterialPreprocessor.addRequirement(p, item, count);
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("§a已登记: " + count + " x " + item), false);
                                                    return 1;
                                                }))))
                        .then(Commands.literal("check")
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    boolean ok = MaterialPreprocessor.canSatisfy(p);
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal(ok ? "§a材料充足" : "§c材料不足"), false);
                                    return 1;
                                }))
                        .then(Commands.literal("clear")
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    MaterialPreprocessor.clear(p.getUUID());
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal("§a已清空"), false);
                                    return 1;
                                })))
        );
    }
}