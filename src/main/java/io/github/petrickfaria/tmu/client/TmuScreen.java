package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Prices;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

public final class TmuScreen extends AbstractContainerScreen<TmuMenu> {
    private static final ResourceLocation PANEL = Tmu.id("textures/gui/transmuter.png");
    private static final ResourceLocation BUTTON = Tmu.id("textures/gui/button.png");
    private static final int COLUMNS = 10;
    private static final int VISIBLE = COLUMNS * 2;
    private static final int GRID_X = 10, GRID_Y = 42, CELL_W = 23, CELL_H = 23;
    private static final int GOLD = 0xffedc976;
    private final List<Button> filterButtons = new ArrayList<>();
    private final List<Button> quantityButtons = new ArrayList<>();
    private List<Packets.Entry> previousCatalog;
    private List<Packets.Entry> visibleCatalog = List.of();
    private EditBox search;
    private String query = "";
    private Locale locale;
    private ResourceLocation selected;
    private int sort;
    private boolean ascending = true;
    private int firstRow;

    public TmuScreen(TmuMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = TmuMenu.WIDTH;
        imageHeight = TmuMenu.HEIGHT;
    }

    @Override protected void init() {
        super.init();
        locale = Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().getCode().replace('_', '-'));
        search = addRenderableWidget(new EditBox(font, leftPos + 11, topPos + 23, 117, 15,
                Component.translatable("screen.tmu.search")));
        search.setMaxLength(80);
        search.setValue(query);
        search.setSuggestion(query.isEmpty() ? Component.translatable("screen.tmu.search").getString() : "");
        search.setResponder(value -> {
            query = value;
            search.setSuggestion(value.isEmpty() ? Component.translatable("screen.tmu.search").getString() : "");
            firstRow = 0;
            refresh();
        });
        addRenderableWidget(button(130, 22, 15, Component.literal("×"), () -> search.setValue(""), () -> false));
        filterButtons.clear();
        String[] keys = {"alpha", "cost", "discovery"};
        String[] labels = {"A–Z", "TMU", "◈"};
        for (int i = 0; i < keys.length; i++) {
            int index = i;
            String tooltip = "screen.tmu." + keys[i];
            Button filter = button(147 + i * 25, 22, 23, Component.literal(labels[i]),
                    () -> { sort = index; firstRow = 0; refresh(); }, () -> sort == index, tooltip);
            addRenderableWidget(filter);
            filterButtons.add(filter);
        }
        filterButtons.add(addRenderableWidget(new PanelButton(223, 22, 18, Component.literal("↑"), () -> {
            ascending = !ascending;
            firstRow = 0;
            refresh();
        }, () -> !ascending, null) {
            @Override protected Component buttonLabel() { return Component.literal(ascending ? "↑" : "↓"); }
            @Override protected String tooltipKey() { return ascending ? "screen.tmu.asc" : "screen.tmu.desc"; }
        }));
        quantityButtons.clear();
        String[] quantities = {"1", "5", "10", "25", "50", "all"};
        for (int i = 0; i < quantities.length; i++) {
            int index = i;
            Component label = i == 5 ? Component.translatable("screen.tmu.all") : Component.literal(quantities[i]);
            Button buy = button(143 + i * 16, 120, i == 5 ? 27 : 15, label,
                    () -> { if (selected != null) Packets.order(menu.containerId, selected, index); }, () -> false);
            addRenderableWidget(buy);
            quantityButtons.add(buy);
        }
        refresh();
    }

    private PanelButton button(int x, int y, int width, Component label, Runnable action, BooleanSupplier pressed) {
        return button(x, y, width, label, action, pressed, null);
    }

    private PanelButton button(int x, int y, int width, Component label, Runnable action,
                               BooleanSupplier pressed, String tooltip) {
        return new PanelButton(x, y, width, label, action, pressed, tooltip);
    }

    private class PanelButton extends Button {
        private final BooleanSupplier pressed;
        private final String tooltip;
        PanelButton(int x, int y, int width, Component label, Runnable action,
                    BooleanSupplier pressed, String tooltip) {
            super(leftPos + x, topPos + y, width, 16, label, ignored -> action.run());
            this.pressed = pressed;
            this.tooltip = tooltip;
        }
        protected Component buttonLabel() { return getMessage(); }
        protected String tooltipKey() { return tooltip; }
        @Override public void renderButton(PoseStack pose, int mouseX, int mouseY, float tick) {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setShaderTexture(0, BUTTON);
            int row = !active ? 32 : isHoveredOrFocused() || pressed.getAsBoolean() ? 16 : 0;
            blit(pose, x, y, getWidth(), 16, 0, row, 18, 16, 18, 48);
            drawCenteredString(pose, font, buttonLabel(), x + getWidth() / 2, y + 4, active ? GOLD : 0xff8a7992);
        }
        @Override public void renderToolTip(PoseStack pose, int x, int y) {
            if (tooltipKey() != null) TmuScreen.this.renderTooltip(pose, Component.translatable(tooltipKey()), x, y);
        }
    }

    private void refresh() {
        previousCatalog = menu.catalog();
        visibleCatalog = Catalog.view(previousCatalog, query, sort, ascending, locale, entry -> item(entry).getHoverName().getString());
        firstRow = Math.min(firstRow, maxRow());
    }

    private ItemStack item(Packets.Entry entry) {
        var item = ForgeRegistries.ITEMS.getValue(entry.id());
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private int maxRow() { return Math.max(0, (visibleCatalog.size() + COLUMNS - 1) / COLUMNS - 2); }

    private int catalogIndex(double x, double y) {
        double sx = x - leftPos - GRID_X, sy = y - topPos - GRID_Y;
        if (sx < 0 || sy < 0 || sx >= CELL_W * COLUMNS || sy >= CELL_H * 2) return -1;
        int index = firstRow * COLUMNS + (int) (sy / CELL_H) * COLUMNS + (int) (sx / CELL_W);
        return index < visibleCatalog.size() ? index : -1;
    }

    @Override public boolean mouseScrolled(double x, double y, double amount) {
        if (x >= leftPos + 7 && x < leftPos + 245 && y >= topPos + 41 && y < topPos + 89) {
            firstRow = Math.max(0, Math.min(maxRow(), firstRow + (amount < 0 ? 1 : -1)));
            return true;
        }
        return super.mouseScrolled(x, y, amount);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        int index = catalogIndex(x, y);
        if (button == 0 && index >= 0) {
            search.setFocus(false);
            selected = visibleCatalog.get(index).id();
            return true;
        }
        if (!search.isMouseOver(x, y)) search.setFocus(false);
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (search.isFocused() && key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override protected void containerTick() {
        super.containerTick();
        search.tick();
    }

    @Override protected void renderBg(PoseStack pose, float tick, int x, int y) {
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, PANEL);
        blit(pose, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
    }

    @Override protected void renderLabels(PoseStack pose, int mouseX, int mouseY) {
        drawCenteredString(pose, font, title, imageWidth / 2, 7, GOLD);
        drawCenteredString(pose, font, Component.translatable("screen.tmu.balance"), 89, 100, GOLD);
        String balance = Prices.format(menu.balance(), locale);
        float scale = Math.min(1f, 90f / Math.max(1, font.width(balance)));
        pose.pushPose();
        pose.translate(89, 111, 0);
        pose.scale(scale, scale, 1);
        drawCenteredString(pose, font, balance, 0, 0, 0xfff6e7ff);
        pose.popPose();
        font.draw(pose, playerInventoryTitle, 46, 141, 0xffedddf3);
    }

    @Override public void render(PoseStack pose, int mouseX, int mouseY, float tick) {
        if (previousCatalog != menu.catalog()) refresh();
        boolean available = selected != null && visibleCatalog.stream().anyMatch(entry ->
                entry.id().equals(selected) && menu.balance() >= entry.cost());
        quantityButtons.forEach(button -> button.active = available);
        renderBackground(pose);
        super.render(pose, mouseX, mouseY, tick);
        int hover = catalogIndex(mouseX, mouseY);
        int start = firstRow * COLUMNS;
        for (int i = 0; i < VISIBLE && start + i < visibleCatalog.size(); i++) {
            var entry = visibleCatalog.get(start + i);
            int x = leftPos + GRID_X + (i % COLUMNS) * CELL_W, y = topPos + GRID_Y + (i / COLUMNS) * CELL_H;
            if (Objects.equals(selected, entry.id()) || start + i == hover) {
                fill(pose, x, y, x + CELL_W - 1, y + CELL_H - 1,
                        Objects.equals(selected, entry.id()) ? 0xff653969 : 0xff392542);
            }
            itemRenderer.renderAndDecorateItem(item(entry), x + 3, y);
            String price = Prices.format(entry.cost(), locale);
            float scale = Math.min(.68f, 20f / Math.max(1, font.width(price)));
            pose.pushPose();
            pose.translate(x + 11, y + 16, 0);
            pose.scale(scale, scale, 1);
            drawCenteredString(pose, font, price, 0, 0, GOLD);
            pose.popPose();
        }
        if (visibleCatalog.isEmpty()) {
            drawCenteredString(pose, font, Component.translatable("screen.tmu.empty"),
                    leftPos + imageWidth / 2, topPos + 60, 0xffcbb7d9);
        }
        if (maxRow() > 0) {
            int rail = topPos + 44;
            int thumb = rail + firstRow * 32 / maxRow();
            fill(pose, leftPos + 241, rail, leftPos + 244, rail + 40, 0xff38234a);
            fill(pose, leftPos + 241, thumb, leftPos + 244, thumb + 8, GOLD);
        }
        if (hover >= 0) {
            var entry = visibleCatalog.get(hover);
            renderComponentTooltip(pose, List.of(item(entry).getHoverName(),
                    Component.translatable("screen.tmu.price", Prices.format(entry.cost(), locale))), mouseX, mouseY);
        } else {
            for (Button filter : filterButtons) {
                if (filter.isMouseOver(mouseX, mouseY)) {
                    filter.renderToolTip(pose, mouseX, mouseY);
                    return;
                }
            }
            renderTooltip(pose, mouseX, mouseY);
        }
    }
}
