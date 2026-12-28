package io.github.petrickfaria.tmu.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import io.github.petrickfaria.tmu.BalanceCycle;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public final class TmuScreen extends TmuContainerScreen {
    private static final int BAR_X = 34;
    private static final int BAR_WIDTH = 226;
    private static final int BAR_TOP = 40;
    private static final float BALANCE_SCALE = .82f;
    private static final Identifier FLOW_ARROW = Tmu.id("textures/gui/flow_arrow.png");
    private static final int ARROW_SIZE = 15;
    // Bounds of the machine panels in tmu_main.png.
    private static final int INPUT_PANEL_RIGHT = 84;
    private static final int OUTPUT_PANEL_LEFT = 151;
    private final List<PanelButton> quantities = new ArrayList<>();
    private long lastBalance = -1;
    private long lastFrame;
    private float fill;

    public TmuScreen(TmuMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "tmu_main");
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(new PanelButton(88, 55, 119, 36,
                Component.translatable("screen.tmu.choose"), this::openCatalog, () -> false, true) {
            @Override public void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                if (isHoveredOrFocused()) graphics.fill(getX() + 6, getY() + 4, getX() + getWidth() - 6, getY() + getHeight() - 4, 0x315c1a8f);
            }
        });
        quantities.clear();
        String[] labels = {"1", "5", "10", "25", "50"};
        for (int i = 0; i <= labels.length; i++) {
            int index = i;
            boolean all = i == labels.length;
            Component label = all ? Component.translatable("screen.tmu.all") : Component.literal(labels[i]);
            quantities.add(button(46 + i * 34, 127, 32, 16, label, () -> buy(index), () -> false, all));
        }
    }

    private void openCatalog() {
        if (menu.request(Packets.Action.OPEN_CATALOG, null, 0)) {
            changeView(new TmuCatalogScreen(menu, inventory, title, this));
        }
    }

    private void buy(int index) {
        var entry = selection();
        if (entry != null) menu.requestOrder(entry, index);
    }

    @Override protected void containerTick() {
        var entry = selection();
        quantities.forEach(button -> button.active = entry != null && menu.balance() >= entry.cost());
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        balanceBar(graphics);
        flowArrows(graphics);
        fit(graphics, playerInventoryTitle, 18, 151, 46, .78f, CREAM, false);
        fit(graphics, Component.translatable("screen.tmu.input"), 59, 95, 45, .72f, CREAM, true);
        fit(graphics, Component.translatable("screen.tmu.output"), 210, 95, 110, .75f, CREAM, true);

        var entry = selection();
        if (entry == null) {
            fit(graphics, Component.literal("?"), 106, 64, 23, 1.4f, LILAC, true);
            fit(graphics, Component.translatable("screen.tmu.no_selection"), 123, 61, 77, .86f, CREAM, false);
        } else {
            var item = stack(entry);
            icon(graphics, item, 95, 62, 23);
            fit(graphics, item.getHoverName(), 124, 59, 77, .95f, CREAM, false);
            fit(graphics, Component.translatable("screen.tmu.cost_label", price(entry.cost())), 124, 70, 77, .82f, GOLD, false);
        }
        fit(graphics, Component.translatable("screen.tmu.choose"), 124, 81, 77, .73f, LILAC, false);
    }

    @Override public void render(GuiGraphics graphics, int x, int y, float partialTick) {
        super.render(graphics, x, y, partialTick);
        if (isHovering(89, 56, 116, 33, x, y)) {
            var entry = selection();
            if (entry != null) itemTooltip(graphics, stack(entry), x, y);
        } else if (isHovering(76, 33, 142, 11, x, y)) {
            graphics.setTooltipForNextFrame(font, price(menu.balance()), x, y);
        }
    }

    private void balanceBar(GuiGraphics graphics) {
        long balance = menu.balance();
        long now = Util.getMillis();
        float target = BalanceCycle.fill(balance);
        if (lastBalance >= 0 && BalanceCycle.index(lastBalance) != BalanceCycle.index(balance)) {
            fill = balance > lastBalance ? 0 : 1;
        }
        float alpha = 1f - (float) Math.exp(-Math.min(100, now - lastFrame) / 65.0);
        fill += (target - fill) * alpha;
        if (Math.abs(target - fill) < .001f) fill = target;
        lastBalance = balance;
        lastFrame = now;

        int width = Math.round(BAR_WIDTH * fill);
        for (int start = 0; start < width; start += 7) {
            int end = Math.min(start + 6, width);
            int x = BAR_X + start;
            graphics.fill( x, BAR_TOP, BAR_X + end, BAR_TOP + 7, 0xffec9a11);
            graphics.fill( x, BAR_TOP + 1, BAR_X + end, BAR_TOP + 4, 0xffffe540);
            graphics.fill( x, BAR_TOP + 1, BAR_X + end, BAR_TOP + 2, 0xfffff79a);
        }
        plaque(graphics);
    }

    private void plaque(GuiGraphics graphics) {
        Component amount = price(menu.balance());
        int width = Math.max(74, Math.min(142, (int) Math.ceil(font.width(amount) * BALANCE_SCALE) + 10));
        int center = BAR_X + BAR_WIDTH / 2;
        int left = center - width / 2;
        int right = left + width;
        int top = BAR_TOP - 7;
        int bottom = BAR_TOP + 4;
        graphics.fill( left, top, right, bottom, 0xffeeba55);
        graphics.fill( left + 1, top + 1, right - 1, bottom - 1, 0xff211629);
        fit(graphics, amount, center, top + 2, width - 10, BALANCE_SCALE, GOLD, true);
    }

    private void flowArrows(GuiGraphics graphics) {
        int middle = (INPUT_PANEL_RIGHT + OUTPUT_PANEL_LEFT) / 2;
        int leftCenter = (INPUT_PANEL_RIGHT + middle) / 2;
        int rightCenter = (middle + OUTPUT_PANEL_LEFT) / 2;
        int y = TmuMenu.MACHINE_Y + 8 - ARROW_SIZE / 2;
        graphics.blit(RenderPipelines.GUI_TEXTURED, FLOW_ARROW, leftCenter - ARROW_SIZE / 2, y, 0, 0, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE);
        graphics.blit(RenderPipelines.GUI_TEXTURED, FLOW_ARROW, rightCenter - ARROW_SIZE / 2, y, 0, 0, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE);
    }
}
