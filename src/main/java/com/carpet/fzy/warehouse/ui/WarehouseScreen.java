package com.carpet.fzy.warehouse.ui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public class WarehouseScreen extends AbstractContainerScreen<WarehouseMenu>
        implements MenuAccess<WarehouseMenu> {

    // 标签精灵（每条 7 个，对应 7 个列位）
    private static final Identifier[] TOP_SELECTED = buildTabSprites("tab_top_selected");
    private static final Identifier[] TOP_UNSELECTED = buildTabSprites("tab_top_unselected");
    private static final Identifier[] BOTTOM_SELECTED = buildTabSprites("tab_bottom_selected");
    private static final Identifier[] BOTTOM_UNSELECTED = buildTabSprites("tab_bottom_unselected");
    private static final Identifier SCROLLER_SPRITE =
            Identifier.fromNamespaceAndPath("minecraft", "container/creative_inventory/scroller");
    private static final Identifier SCROLLER_DISABLED_SPRITE =
            Identifier.fromNamespaceAndPath("minecraft", "container/creative_inventory/scroller_disabled");

    private static final int PANEL_WIDTH = 195;
    private static final int GRID_HEIGHT = 136;    // 创造面板（物品格区）高度

    private static final int TAB_W = 26;
    private static final int TAB_H = 28;
    private static final int TAB_SPACING = 27;

    public WarehouseScreen(WarehouseMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_WIDTH) / 2;
        this.topPos = (this.height - GRID_HEIGHT) / 2;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        this.extractTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int x = this.leftPos;
        int y = this.topPos;

        // 纯粉红色背景（不要原版格子底纹）
        graphics.fill(x, y, x + PANEL_WIDTH, y + GRID_HEIGHT, 0xFFFFC0CB);

        List<CreativeModeTab> tabs = WarehouseMenu.buildCategoryTabs();
        int selected = this.menu.getSelectedTab();

        // 顶部 7 个标签
        for (int i = 0; i < 7 && i < tabs.size(); i++) {
            drawTab(graphics, i, selected == i, false);
        }

        // 底部 5 个标签
        for (int i = 0; i < 5; i++) {
            int tabIndex = 7 + i;
            if (tabIndex >= tabs.size()) {
                break;
            }
            drawTab(graphics, i, selected == tabIndex, true);
        }

        // “仓库物品”箱子标签
        drawChestTab(graphics, selected < 0 || selected >= tabs.size());
    }

    private void drawTab(GuiGraphicsExtractor graphics, int column, boolean selected, boolean bottom) {
        Identifier sprite = bottom
                ? (selected ? BOTTOM_SELECTED[column] : BOTTOM_UNSELECTED[column])
                : (selected ? TOP_SELECTED[column] : TOP_UNSELECTED[column]);
        int x = this.leftPos - 4 + column * TAB_SPACING;
        int y = this.topPos + (bottom ? GRID_HEIGHT - 4 : (selected ? -24 : -28));
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, TAB_W, TAB_H);
    }

    private void drawChestTab(GuiGraphicsExtractor graphics, boolean selected) {
        Identifier sprite = selected ? BOTTOM_SELECTED[6] : BOTTOM_UNSELECTED[6];
        int x = this.leftPos + PANEL_WIDTH - TAB_W - 4;
        int y = this.topPos + GRID_HEIGHT - 4;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, TAB_W, TAB_H);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<CreativeModeTab> tabs = WarehouseMenu.buildCategoryTabs();
        int selected = this.menu.getSelectedTab();

        // 当前标签标题
        Component tabTitle = (selected >= 0 && selected < tabs.size())
                ? tabs.get(selected).getDisplayName()
                : Component.literal("仓库物品");
        graphics.text(this.font, tabTitle, 8, 6, 0x404040, false);

        // 右上角统计
        String stats = "种类:" + this.menu.getWarehouseTotalTypes()
                + " 总量:" + formatCount(this.menu.getWarehouseTotalCount());
        int sw = this.font.width(stats);
        graphics.text(this.font, stats, PANEL_WIDTH - 8 - sw, 6, 0x404040, false);

        // 顶部 7 个标签图标
        for (int i = 0; i < 7 && i < tabs.size(); i++) {
            boolean sel = (selected == i);
            int tx = -4 + i * TAB_SPACING + 5;
            int ty = (sel ? -24 : -28) + 8;
            ItemStack icon = tabs.get(i).getIconItem();
            if (!icon.isEmpty()) graphics.item(icon, tx, ty);
        }

        // 底部 5 个标签图标
        for (int i = 0; i < 5; i++) {
            int tabIndex = 7 + i;
            if (tabIndex >= tabs.size()) break;
            int tx = -4 + i * TAB_SPACING + 5;
            int ty = GRID_HEIGHT - 4 + 8;
            ItemStack icon = tabs.get(tabIndex).getIconItem();
            if (!icon.isEmpty()) graphics.item(icon, tx, ty);
        }

        // 右下角箱子图标
        graphics.item(new ItemStack(Items.CHEST), PANEL_WIDTH - TAB_W - 4 + 5, GRID_HEIGHT - 4 + 8);

        // 滚动条 + 槽位数量
        drawScrollbar(graphics);
        drawSlotCounts(graphics);
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics) {
        int tabItems = this.menu.getTabItemCount();
        int scroll = this.menu.getScrollOffset();
        int trackY = 18;
        int trackH = 90;
        int bx = 175;

        if (tabItems <= WarehouseMenu.DISPLAY_SLOTS) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SCROLLER_DISABLED_SPRITE, bx, trackY, 12, 15);
            return;
        }

        int maxScroll = tabItems - WarehouseMenu.DISPLAY_SLOTS;
        int thumbY = trackY + (int) ((trackH - 15) * (double) scroll / maxScroll);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SCROLLER_SPRITE, bx, thumbY, 12, 15);
    }

    private void drawSlotCounts(GuiGraphicsExtractor graphics) {
        for (int i = 0; i < WarehouseMenu.DISPLAY_SLOTS; i++) {
            if (!(this.menu.slots.get(i) instanceof WarehouseDisplaySlot slot)) continue;
            if (slot.getItem().isEmpty()) continue;

            long total = this.menu.getSlotTotal(i);
            // count <= 64 时原版堆叠数字已经显示，这里只补 >64 和 0 的情况
            if (total > 0 && total <= 64) continue;

            String text = (total <= 0) ? "0" : formatCount(total);
            int color = (total <= 0) ? 0xFFAAAAAA : 0xFFFFFF;
            int tw = this.font.width(text);
            int tx = slot.x + 17 - tw;
            int ty = slot.y + 9;

            graphics.fill(tx - 1, ty - 1, slot.x + 17, ty + 9, 0xFFFFC0CB);
            graphics.text(this.font, text, tx, ty, color, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean bl) {
        if (event.button() == 0 && this.minecraft != null && this.minecraft.gameMode != null) {
            double mouseX = event.x();
            double mouseY = event.y();
            int relX = (int) mouseX - this.leftPos;
            int relY = (int) mouseY - this.topPos;
            List<CreativeModeTab> tabs = WarehouseMenu.buildCategoryTabs();

            // 顶部 7 个标签
            if (relY >= -28 && relY <= 0) {
                for (int i = 0; i < 7 && i < tabs.size(); i++) {
                    int tx = -4 + i * TAB_SPACING;
                    if (relX >= tx && relX < tx + TAB_W) {
                        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, 100 + i);
                        return true;
                    }
                }
            }

            // 底部 5 个标签 + 箱子标签
            if (relY >= GRID_HEIGHT - 4 && relY <= GRID_HEIGHT - 4 + TAB_H) {
                for (int i = 0; i < 5; i++) {
                    int tabIndex = 7 + i;
                    if (tabIndex >= tabs.size()) break;
                    int tx = -4 + i * TAB_SPACING;
                    if (relX >= tx && relX < tx + TAB_W) {
                        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, 100 + tabIndex);
                        return true;
                    }
                }
                int chestX = PANEL_WIDTH - TAB_W - 4;
                if (relX >= chestX && relX < chestX + TAB_W) {
                    this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, 200);
                    return true;
                }
            }

            // 滚动条轨道点击：上半页向上翻，下半页向下翻
            int trackY = 18;
            int trackH = 90;
            int bx = 175;
            if (relX >= bx && relX < bx + 12 && relY >= trackY && relY <= trackY + trackH) {
                int btn = (relY < trackY + trackH / 2) ? 4 : 3;
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, btn);
                return true;
            }
        }
        return super.mouseClicked(event, bl);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && this.minecraft != null && this.minecraft.gameMode != null && this.menu != null) {
            int btn = scrollY > 0 ? 2 : 1; // 上滚 → 向上翻，下滚 → 向下翻
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, btn);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        if (stack.isEmpty()) return lines;

        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        lines.add(Component.literal(id.toString()).withStyle(ChatFormatting.DARK_GRAY));

        for (int i = 0; i < WarehouseMenu.DISPLAY_SLOTS; i++) {
            if (this.hoveredSlot == this.menu.slots.get(i)) {
                long total = this.menu.getSlotTotal(i);
                ChatFormatting color = total > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY;
                lines.add(Component.literal("仓库总量: " + formatCount(total) + " (" + total + ")")
                        .withStyle(color));
                break;
            }
        }
        return lines;
    }

    private static String formatCount(long n) {
        if (n < 10000) return String.valueOf(n);
        if (n < 1_000_000) return String.format("%.1fK", n / 1000.0);
        if (n < 1_000_000_000) return String.format("%.1fM", n / 1_000_000.0);
        return String.format("%.1fG", n / 1_000_000_000.0);
    }

    private static Identifier[] buildTabSprites(String base) {
        Identifier[] sprites = new Identifier[7];
        for (int i = 0; i < 7; i++) {
            sprites[i] = Identifier.fromNamespaceAndPath(
                    "minecraft", "container/creative_inventory/" + base + "_" + (i + 1));
        }
        return sprites;
    }
}
