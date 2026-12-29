package com.carpet.fzy.warehouse.ui;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class WarehouseDisplaySlot extends Slot {

    private static final Container EMPTY_CONTAINER = new SimpleContainer(1);

    private final int index;
    public String itemId;
    private ItemStack displayStack = ItemStack.EMPTY;
    private long totalCount = 0;

    public WarehouseDisplaySlot(int index, int x, int y) {
        super(EMPTY_CONTAINER, 0, x, y);
        this.index = index;
    }

    public int getSlotIndex() {
        return index;
    }

    public void setDisplay(ItemStack stack, long total) {
        this.displayStack = stack == null ? ItemStack.EMPTY : stack;
        this.totalCount = total;
    }

    public long getTotalCount() {
        return totalCount;
    }

    @Override
    public ItemStack getItem() {
        return displayStack;
    }

    @Override
    public boolean hasItem() {
        return !displayStack.isEmpty();
    }

    @Override
    public void set(ItemStack stack) {
        this.displayStack = stack == null ? ItemStack.EMPTY : stack;
    }

    @Override
    public void setByPlayer(ItemStack stack) {
        this.displayStack = stack == null ? ItemStack.EMPTY : stack;
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }
}