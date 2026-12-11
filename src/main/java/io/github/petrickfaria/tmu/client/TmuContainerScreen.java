package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Prices;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

abstract class TmuContainerScreen extends AbstractContainerScreen<TmuMenu> {
    protected static final int CREAM = 0xfff8ecfb;
    protected static final int GOLD = 0xffffdd69;
    protected static final int LILAC = 0xffe3b9f7;
    private static final ResourceLocation BUTTONS = Tmu.id("textures/gui/tmu_buttons.png");
    private final ResourceLocation panel;
    private boolean changingView;
    protected final Inventory inventory;
    protected Locale locale;

    TmuContainerScreen(TmuMenu menu, Inventory inventory, Component title, String texture) {
        super(menu, inventory, title);
        this.inventory = inventory;
        this.panel = Tmu.id("textures/gui/" + texture + ".png");
        imageWidth = TmuMenu.WIDTH;
        imageHeight = TmuMenu.HEIGHT;
    }

    @Override protected void init() {
        super.init();
        locale = Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().getCode().replace('_', '-'));
    }

    protected void changeView(TmuContainerScreen next) {
        changingView = true;
        minecraft.setScreen(next);
        changingView = false;
    }

    @Override public void removed() {
        if (!changingView) super.removed();
    }

    @Override public void render(PoseStack pose, int x, int y, float delta) {
        renderBackground(pose);
        super.render(pose, x, y, delta);
        renderTooltip(pose, x, y);
    }

    @Override protected void renderBg(PoseStack pose, float partialTick, int x, int y) {
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, panel);
        RenderSystem.enableBlend();
        blit(pose, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
        RenderSystem.disableBlend();
    }

    @Override protected void renderLabels(PoseStack pose, int x, int y) {
        fit(pose, title, imageWidth / 2, 13, imageWidth - 32, 1, CREAM, true);
    }

    protected void fit(PoseStack pose, Component text, int x, int y,
                       int maxWidth, float maxScale, int color, boolean centered) {
        int actualWidth = font.width(text);
        float scale = Math.min(maxScale, maxWidth / (float) Math.max(1, actualWidth));
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        font.drawShadow(pose, text, centered ? -actualWidth / 2f : 0, 0, color);
        pose.popPose();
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

    protected void icon(ItemStack stack, int left, int top, int size) {
        if (stack.isEmpty()) return;
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.translate(left, top, 0);
        view.scale(size / 16f, size / 16f, 1);
        RenderSystem.applyModelViewMatrix();
        itemRenderer.renderAndDecorateFakeItem(stack, 0, 0);
        view.popPose();
        RenderSystem.applyModelViewMatrix();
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
            super(leftPos + x, topPos + y, w, h, label, ignored -> action.run());
            this.selected = selected;
            this.accent = accent;
        }

        void tooltip(String key) { tooltipKey = key; }

        @Override public void renderButton(PoseStack pose, int mouseX, int mouseY, float tick) {
            drawFace(pose);
            fit(pose, getMessage(), x + getWidth() / 2, y + Math.round((height - font.lineHeight * .9f) / 2), getWidth() - 7,
                    .9f, active ? CREAM : 0xffa797b1, true);
        }

        protected boolean isFavorite() { return false; }
        protected boolean isDimmed() { return false; }

        protected void drawFace(PoseStack pose) {
            int row = !active || isDimmed() ? 54 : selected.getAsBoolean() ? 18 : isHoveredOrFocused() || accent ? 36 : 0;
            if (active && isFavorite()) row = selected.getAsBoolean() ? 90 : 72;
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setShaderTexture(0, BUTTONS);
            RenderSystem.enableBlend();
            blit(pose, x, y, 5, height, 0, row, 5, 18, 24, 108);
            blit(pose, x + 5, y, getWidth() - 10, height, 5, row, 14, 18, 24, 108);
            blit(pose, x + getWidth() - 5, y, 5, height, 19, row, 5, 18, 24, 108);
            RenderSystem.disableBlend();
        }

        void tooltipAt(PoseStack pose, int x, int y) {
            if (tooltipKey != null && isMouseOver(x, y)) {
                TmuContainerScreen.this.renderTooltip(pose, Component.translatable(tooltipKey), x, y);
            }
        }
    }
}
