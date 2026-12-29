package com.carpet.fzy.warehouse.ui;

import com.carpet.fzy.warehouse.*;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.*;

public class WarehouseMenu extends AbstractContainerMenu {

    public static final int DISPLAY_ROWS = 5;
    public static final int DISPLAY_COLS = 9;
    public static final int DISPLAY_SLOTS = DISPLAY_ROWS * DISPLAY_COLS; // 45

    // 展示槽坐标（相对 GUI 左上角）
    public static final int DISPLAY_X = 9;
    public static final int DISPLAY_Y = 18;
    public static final int SLOT_STEP = 18;

    public record WarehouseData(String name, String dimension) {}

    public static final StreamCodec<RegistryFriendlyByteBuf, WarehouseData> STREAM_CODEC =
            StreamCodec.of(
                    (buf, data) -> {
                        buf.writeUtf(data.name());
                        buf.writeUtf(data.dimension());
                    },
                    buf -> new WarehouseData(buf.readUtf(), buf.readUtf()));

    private final String warehouseName;
    private final String warehouseDimension;
    private final String warehouseId;
    private final Inventory playerInventory;

    private final List<WarehouseDisplaySlot> displaySlots = new ArrayList<>();
    private List<Item> currentItems = new ArrayList<>();

    private int selectedTab = 0;
    private int scrollOffset = 0;
    private int warehouseTotalTypes = 0;
    private long warehouseTotalCount = 0;
    private int tabItemCount = 0;
    private final long[] slotTotals = new long[DISPLAY_SLOTS];

    private int tickCounter = 0;
    private boolean refreshing = false;

    private final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> selectedTab;
                case 1 -> warehouseTotalTypes;
                case 2 -> (int) (warehouseTotalCount & 0xFFFFFFFFL);
                case 3 -> (int) (warehouseTotalCount >>> 32);
                case 4 -> scrollOffset;
                case 5 -> tabItemCount;
                default -> {
                    int rem = index - 6;
                    if (rem >= 0 && rem < DISPLAY_SLOTS * 2) {
                        int slot = rem / 2;
                        boolean high = (rem & 1) == 1;
                        long v = slotTotals[slot];
                        yield high ? (int) (v >>> 32) : (int) (v & 0xFFFFFFFFL);
                    }
                    yield 0;
                }
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> selectedTab = value;
                case 1 -> warehouseTotalTypes = value;
                case 2 -> warehouseTotalCount = (warehouseTotalCount & 0xFFFFFFFF00000000L) | (value & 0xFFFFFFFFL);
                case 3 -> warehouseTotalCount = (warehouseTotalCount & 0x00000000FFFFFFFFL) | ((long) value << 32);
                case 4 -> scrollOffset = value;
                case 5 -> tabItemCount = value;
                default -> {
                    int rem = index - 6;
                    if (rem >= 0 && rem < DISPLAY_SLOTS * 2) {
                        int slot = rem / 2;
                        boolean high = (rem & 1) == 1;
                        if (high) {
                            slotTotals[slot] = (slotTotals[slot] & 0x00000000FFFFFFFFL) | ((long) value << 32);
                        } else {
                            slotTotals[slot] = (slotTotals[slot] & 0xFFFFFFFF00000000L) | (value & 0xFFFFFFFFL);
                        }
                    }
                }
            }
        }

        @Override
        public int getCount() {
            return 6 + DISPLAY_SLOTS * 2;
        }
    };

    public static List<CreativeModeTab> buildCategoryTabs() {
        List<CreativeModeTab> list = new ArrayList<>();
        for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
            if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
                list.add(tab);
            }
        }
        return list;
    }

    public static List<Item> getTabItems(CreativeModeTab tab) {
        List<Item> result = new ArrayList<>();
        Set<Item> seen = new LinkedHashSet<>();
        for (ItemStack stack : tab.getDisplayItems()) {
            if (!stack.isEmpty() && seen.add(stack.getItem())) {
                result.add(stack.getItem());
            }
        }
        return result;
    }

    /** 客户端工厂 */
    public WarehouseMenu(int id, Inventory playerInv, WarehouseData data) {
        super(WarehouseMenuType.WAREHOUSE_MENU, id);
        this.warehouseName = data.name();
        this.warehouseDimension = data.dimension();
        this.warehouseId = WarehouseManager.makeId(warehouseDimension, warehouseName);
        this.playerInventory = playerInv;
        this.addDisplaySlots();
        this.addDataSlots(this.dataAccess);
    }

    /** 服务端工厂 */
    public WarehouseMenu(int id, Inventory playerInv, Player player, String name, String dimension) {
        super(WarehouseMenuType.WAREHOUSE_MENU, id);
        this.warehouseName = name;
        this.warehouseDimension = dimension;
        this.warehouseId = WarehouseManager.makeId(dimension, name);
        this.playerInventory = playerInv;
        this.addDisplaySlots();
        this.addDataSlots(this.dataAccess);
        this.refreshDisplay();
    }

    private void addDisplaySlots() {
        for (int row = 0; row < DISPLAY_ROWS; row++) {
            for (int col = 0; col < DISPLAY_COLS; col++) {
                int idx = row * DISPLAY_COLS + col;
                WarehouseDisplaySlot slot = new WarehouseDisplaySlot(
                        idx, DISPLAY_X + col * SLOT_STEP, DISPLAY_Y + row * SLOT_STEP);
                displaySlots.add(slot);
                this.addSlot(slot);
            }
        }
    }

    @Override
    public void broadcastChanges() {
        if (!refreshing && playerInventory != null
                && playerInventory.player instanceof ServerPlayer) {
            if (++tickCounter >= 10) {
                tickCounter = 0;
                refreshing = true;
                WarehouseManager.pollWarehouseLive(warehouseName, warehouseDimension);
                refreshDisplay();
                refreshing = false;
            }
        }
        super.broadcastChanges();
    }

    public void refreshDisplay() {
        if (!(playerInventory.player instanceof ServerPlayer)) return;

        Map<String, Long> allItems = WarehouseQueryAPI.allInWarehouse(warehouseName, warehouseDimension);
        this.warehouseTotalTypes = allItems.size();
        long sum = 0;
        for (long v : allItems.values()) sum += Math.max(0, v);
        this.warehouseTotalCount = sum;

        List<CreativeModeTab> tabs = buildCategoryTabs();
        this.currentItems = new ArrayList<>();

        if (selectedTab < 0 || selectedTab >= tabs.size()) {
            // 仓库物品标签：只显示仓库里有数量的物品
            List<String> keys = new ArrayList<>(allItems.keySet());
            keys.sort(String::compareTo);
            for (String id : keys) {
                Item item = WarehouseAPI.itemById(id);
                if (item != null) currentItems.add(item);
            }
        } else {
            CreativeModeTab tab = tabs.get(selectedTab);
            currentItems.addAll(getTabItems(tab));
            if (currentItems.isEmpty()) {
                for (Item item : BuiltInRegistries.ITEM) {
                    currentItems.add(item);
                }
            }
        }

        this.tabItemCount = currentItems.size();
        int maxScroll = Math.max(0, tabItemCount - DISPLAY_SLOTS);
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (scrollOffset < 0) scrollOffset = 0;

        for (int i = 0; i < DISPLAY_SLOTS; i++) {
            int src = scrollOffset + i;
            WarehouseDisplaySlot slot = displaySlots.get(i);
            if (src >= currentItems.size()) {
                slotTotals[i] = 0;
                slot.setDisplay(ItemStack.EMPTY, 0);
                slot.itemId = null;
                continue;
            }
            Item item = currentItems.get(src);
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            String itemId = id.toString();
            long count = allItems.getOrDefault(itemId, 0L);

            // count <= 64 时用原版堆叠数字显示；> 64 时客户端会用覆盖层画具体数量
            int stackCount = (count > 0 && count <= 64) ? (int) count : 1;
            slotTotals[i] = count;
            slot.setDisplay(new ItemStack(item, stackCount), count);
            slot.itemId = itemId;
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            super.clicked(slotId, button, input, player);
            return;
        }

        // 展示槽：点击取货；光标上有物品时则为存货
        if (slotId >= 0 && slotId < DISPLAY_SLOTS) {
            WarehouseDisplaySlot slot = displaySlots.get(slotId);
            if (slot.itemId == null) return;

            ItemStack carried = this.getCarried();
            if (!carried.isEmpty()) {
                // 把光标上的物品存进仓库；右键只存 1 个
                if (button == 1) {
                    long deposited = depositItem(sp, carried.getItem(), 1);
                    if (deposited > 0) {
                        carried.shrink(1);
                        if (carried.isEmpty()) carried = ItemStack.EMPTY;
                    }
                } else {
                    carried = depositStack(sp, carried);
                }
                this.setCarried(carried);
                refreshDisplay();
                super.broadcastChanges();
                return;
            }

            long available = WarehouseQueryAPI.countInWarehouse(warehouseName, warehouseDimension, slot.itemId);
            if (available <= 0) {
                refreshDisplay();
                super.broadcastChanges();
                return;
            }

            long want;
            if (input == ContainerInput.QUICK_MOVE) want = Math.min(2304, available);
            else if (button == 1) want = 1;
            else want = Math.min(64, available);
            if (want <= 0) return;

            long taken = takeImmediate(sp, warehouseName, warehouseDimension, slot.itemId, want);
            if (taken > 0) {
                giveToPlayer(sp, slot.itemId, (int) taken);
                refreshDisplay();
                super.broadcastChanges();
            }
            return;
        }

        super.clicked(slotId, button, input, player);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        switch (id) {
            case 1 -> scroll(1);          // 向下翻一行
            case 2 -> scroll(-1);         // 向上翻一行
            case 3 -> scrollPage(1);      // 向下翻一页
            case 4 -> scrollPage(-1);     // 向上翻一页
            case 200 -> selectTab(-1);    // 仓库物品标签
            default -> {
                if (id >= 100 && id < 200) selectTab(id - 100);
                else return false;
            }
        }
        return true;
    }

    public void selectTab(int tab) {
        this.selectedTab = tab;
        this.scrollOffset = 0;
        refreshDisplay();
        super.broadcastChanges();
    }

    public void scroll(int delta) {
        if (!(playerInventory.player instanceof ServerPlayer)) return;
        int maxScroll = Math.max(0, tabItemCount - DISPLAY_SLOTS);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset + delta * DISPLAY_COLS));
        refreshDisplay();
        super.broadcastChanges();
    }

    public void scrollPage(int delta) {
        if (!(playerInventory.player instanceof ServerPlayer)) return;
        int maxScroll = Math.max(0, tabItemCount - DISPLAY_SLOTS);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset + delta * DISPLAY_SLOTS));
        refreshDisplay();
        super.broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!(player instanceof ServerPlayer sp)) return ItemStack.EMPTY;

        // 展示槽：shift 点击 = 取一整组
        if (index >= 0 && index < DISPLAY_SLOTS) {
            WarehouseDisplaySlot slot = displaySlots.get(index);
            if (slot.itemId != null) {
                long available = WarehouseQueryAPI.countInWarehouse(warehouseName, warehouseDimension, slot.itemId);
                if (available > 0) {
                    long taken = takeImmediate(sp, warehouseName, warehouseDimension, slot.itemId, Math.min(2304, available));
                    if (taken > 0) {
                        giveToPlayer(sp, slot.itemId, (int) taken);
                        refreshDisplay();
                    }
                }
            }
            return ItemStack.EMPTY;
        }

        // 玩家物品栏 / 快捷栏：shift 点击 = 把该物品存进仓库
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem() && slot.mayPickup(player)) {
            ItemStack stack = slot.getItem();
            ItemStack leftover = depositStack(sp, stack);
            if (leftover.getCount() != stack.getCount()) {
                stack.setCount(leftover.getCount());
                slot.setChanged();
                refreshDisplay();
                super.broadcastChanges();
            }
        }
        return ItemStack.EMPTY;
    }

    private long depositItem(ServerPlayer player, Item item, long count) {
        WarehouseStorage.Root root = WarehouseManager.getWarehouseByName(warehouseName, warehouseDimension);
        if (root == null) return 0;
        ServerLevel level = WarehouseManager.levelFor(player.level().getServer(), root);
        if (level == null) return 0;
        return WarehouseManager.depositItem(level, root, item, count);
    }

    private ItemStack depositStack(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        long deposited = depositItem(player, stack.getItem(), stack.getCount());
        long left = stack.getCount() - deposited;
        return left > 0 ? new ItemStack(stack.getItem(), (int) left) : ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    public int getSelectedTab() { return dataAccess.get(0); }
    public int getWarehouseTotalTypes() { return dataAccess.get(1); }

    public long getWarehouseTotalCount() {
        long low = dataAccess.get(2) & 0xFFFFFFFFL;
        long high = dataAccess.get(3) & 0xFFFFFFFFL;
        return (high << 32) | low;
    }

    public int getScrollOffset() { return dataAccess.get(4); }
    public int getTabItemCount() { return dataAccess.get(5); }

    public long getSlotTotal(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= DISPLAY_SLOTS) return 0;
        int lowIdx = 6 + slotIndex * 2;
        int highIdx = lowIdx + 1;
        long low = dataAccess.get(lowIdx) & 0xFFFFFFFFL;
        long high = dataAccess.get(highIdx) & 0xFFFFFFFFL;
        return (high << 32) | low;
    }

    public String getWarehouseName() { return warehouseName; }
    public String getWarehouseDimension() { return warehouseDimension; }

    public static long takeImmediate(ServerPlayer player, String name, String dimension,
                                     String itemId, long want) {
        WarehouseStorage.Root root = WarehouseManager.getWarehouseByName(name, dimension);
        if (root == null) return 0;
        ServerLevel level = WarehouseManager.levelFor(player.level().getServer(), root);
        if (level == null) return 0;
        Item item = WarehouseAPI.itemById(itemId);
        if (item == null) return 0;

        long remaining = want;
        Set<BlockPos> locations = WarehouseManager.getItemLocations(itemId);
        if (locations != null && !locations.isEmpty()) {
            for (BlockPos pos : new ArrayList<>(locations)) {
                if (remaining <= 0) break;
                if (!level.isLoaded(pos)) continue;
                long before = remaining;
                remaining = takeFromContainer(level, pos, item, remaining);
                if (remaining < before) {
                    WarehouseManager.refreshEntryNow(level, root, pos);
                }
            }
        }
        if (remaining > 0) {
            synchronized (root) {
                for (WarehouseEntry entry : new ArrayList<>(root.entries.values())) {
                    if (remaining <= 0) break;
                    BlockPos pos = entry.pos();
                    if (!level.isLoaded(pos)) continue;
                    long before = remaining;
                    remaining = takeFromContainer(level, pos, item, remaining);
                    if (remaining < before) {
                        WarehouseManager.refreshEntryNow(level, root, pos);
                    }
                }
            }
        }
        return want - remaining;
    }

    private static long takeFromContainer(ServerLevel level, BlockPos pos, Item item, long remaining) {
        if (remaining <= 0) return remaining;
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof Container container)) return remaining;
        long left = remaining;
        boolean changed = false;
        for (int i = 0; i < container.getContainerSize() && left > 0; i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty() || !stack.is(item)) continue;
            int take = (int) Math.min(left, stack.getCount());
            stack.shrink(take);
            left -= take;
            changed = true;
        }
        if (changed) {
            container.setChanged();
        }
        return left;
    }

    public static void giveToPlayer(ServerPlayer player, String itemId, int count) {
        Item item = WarehouseAPI.itemById(itemId);
        if (item == null || count <= 0) return;
        int left = count;
        while (left > 0) {
            int give = Math.min(left, 64);
            ItemStack out = new ItemStack(item, give);
            if (!player.getInventory().add(out)) player.drop(out, false);
            left -= give;
        }
    }

    public static class Provider implements ExtendedMenuProvider<WarehouseData> {
        private final String name;
        private final String dimension;

        public Provider(String name, String dimension) {
            this.name = name;
            this.dimension = dimension;
        }

        @Override
        public Component getDisplayName() {
            return Component.literal("全物品仓库: " + name);
        }

        @Override
        public AbstractContainerMenu createMenu(int id, Inventory playerInv, Player player) {
            WarehouseManager.requestScan();
            return new WarehouseMenu(id, playerInv, player, name, dimension);
        }

        @Override
        public WarehouseData getScreenOpeningData(ServerPlayer player) {
            return new WarehouseData(name, dimension);
        }
    }
}
