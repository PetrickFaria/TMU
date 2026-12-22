package io.github.petrickfaria.tmu.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Prices;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

abstract class TmuContainerScreen extends AbstractContainerScreen<TmuMenu> {
    protected static final int CREAM = 0xfff8ecfb;
    protected static final int GOLD = 0xffffdd69;
    protected static final int LILAC = 0xffe3b9f7;
    private static final Identifier BUTTONS = Tmu.id("textures/gui/tmu_buttons.png");
    private final Identifier panel;
    private boolean changingView;
    protected final Inventory inventory;
    protected Locale locale;

    TmuContainerScreen(TmuMenu menu, Inventory inventory, Component title, String texture) {
        super(menu, inventory, title, TmuMenu.WIDTH, TmuMenu.HEIGHT);
        this.inventory = inventory;
        this.panel = Tmu.id("textures/gui/" + texture + ".png");
    }

    @Override protected void init() {
        super.init();
        locale = Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-'));
    }

    protected void changeView(TmuContainerScreen next) {
        changingView = true;
        minecraft.gui.setScreen(next);
        changingView = false;
    }

    @Override public void removed() {
        if (!changingView) super.removed();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        graphics.blit(GuiPipeline.TEXTURED, panel, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor graphics) {
        fit(graphics, title, imageWidth / 2, 13, imageWidth - 32, 1, CREAM, true);
    }

    protected void fit(GuiGraphicsExtractor graphics, Component text, int x, int y,
                       int maxWidth, float maxScale, int color, boolean centered) {
        int actualWidth = font.width(text);
        float scale = Math.min(maxScale, maxWidth / (float) Math.max(1, actualWidth));
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x - (centered ? actualWidth * scale / 2f : 0), y);
        pose.scale(scale);
        graphics.text(font, text, 0, 0, color);
        pose.popMatrix();
    }

    protected Component price(long units) {
        return wholePrice(Prices.wholeTmu(units));
    }

    protected Component wholePrice(long tmu) {
        return Component.translatable("screen.tmu.price", Prices.formatWhole(tmu, locale));
    }

    protected Packets.Entry selection() {
        var id = menu.selection();
        if (id == null) return null;
        for (var entry : menu.catalog()) if (entry.id().equals(id)) return entry;
        return null;
    }

    protected static ItemStack stack(Packets.Entry entry) {
        var item = ForgeRegistries.ITEMS.getValue(entry.id());
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    protected void icon(GuiGraphicsExtractor graphics, ItemStack stack, int left, int top, int size) {
        if (stack.isEmpty()) return;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(left, top);
        pose.scale(size / 16f);
        graphics.fakeItem(stack, 0, 0);
        pose.popMatrix();
    }

    protected PanelButton button(int x, int y, int w, int h, Component label,
                                 Runnable action, BooleanSupplier selected, boolean accent) {
        return addRenderableWidget(new PanelButton(x, y, w, h, label, action, selected, accent));
    }

    protected class PanelButton extends Button {
        final BooleanSupplier selected;
        final boolean accent;
        private String tooltipKey;

        PanelButton(int x, int y, int w, int h, Component label,
                    Runnable action, BooleanSupplier selected, boolean accent) {
            super(leftPos + x, topPos + y, w, h, label, ignored -> action.run(), DEFAULT_NARRATION);
            this.selected = selected;
            this.accent = accent;
        }

        void tooltip(String key) { tooltipKey = key; }

        void show(boolean shown) { visible = shown; active = shown; }

        @Override public void extractContents(GuiGraphicsExtractor graphics) {
            drawFace(graphics);
            fit(graphics, getMessage(), getX() + getWidth() / 2, getY() + Math.round((getHeight() - font.lineHeight * .9f) / 2), getWidth() - 7,
                    .9f, active ? CREAM : 0xffa797b1, true);
        }

        protected boolean isFavorite() { return false; }
        protected boolean isDimmed() { return false; }

        protected void drawFace(GuiGraphicsExtractor graphics) {
            int row = !active || isDimmed() ? 54 : selected.getAsBoolean() ? 18 : isHighlighted() || accent ? 36 : 0;
            if (active && isFavorite()) row = selected.getAsBoolean() ? 90 : 72;
            int x = getX(), y = getY(), height = getHeight();
            graphics.blit(GuiPipeline.TEXTURED, BUTTONS, x, y, 0, row, 5, height, 5, 18, 24, 108);
            graphics.blit(GuiPipeline.TEXTURED, BUTTONS, x + 5, y, 5, row, getWidth() - 10, height, 14, 18, 24, 108);
            graphics.blit(GuiPipeline.TEXTURED, BUTTONS, x + getWidth() - 5, y, 19, row, 5, height, 5, 18, 24, 108);
        }

        void tooltipAt(GuiGraphicsExtractor graphics, int x, int y) {
            if (tooltipKey != null && isMouseOver(x, y)) {
                graphics.setTooltipForNextFrame(font, Component.translatable(tooltipKey), x, y);
            }
        }
    }
}
