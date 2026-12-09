package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.petrickfaria.tmu.BalanceCycle;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class TmuScreen extends TmuContainerScreen {
    private static final int BAR_X = 34;
    private static final int BAR_WIDTH = 226;
    private static final int BAR_TOP = 40;
    private static final float BALANCE_SCALE = .82f;
    private static final ResourceLocation FLOW_ARROW = Tmu.id("textures/gui/flow_arrow.png");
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
        addRenderableWidget(new PanelButton(79, 56, 136, 41,
                Component.translatable("screen.tmu.choose"), this::openCatalog, () -> false, true) {
            @Override public void renderButton(PoseStack pose, int mouseX, int mouseY, float tick) {
                if (isHoveredOrFocused()) fill(pose, x + 6, y + 4, x + getWidth() - 6, y + height - 4, 0x315c1a8f);
            }
        });
        quantities.clear();
        String[] labels = {"1", "5", "10", "25", "50"};
        for (int i = 0; i <= labels.length; i++) {
            int index = i;
            boolean all = i == labels.length;
            Component label = all ? Component.translatable("screen.tmu.all") : Component.literal(labels[i]);
            quantities.add(button(45 + i * 34, 133, 32, 16, label, () -> buy(index), () -> false, all));
        }
    }

    private void openCatalog() {
        if (menu.request(Packets.Action.OPEN_CATALOG, null, 0)) {
            changeView(new TmuCatalogScreen(menu, inventory, title, this));
        }
    }

    private void buy(int index) {
        var entry = selection();
        if (entry != null) menu.request(Packets.Action.ORDER, entry.id(), index);
    }

    @Override protected void containerTick() {
        var entry = selection();
        quantities.forEach(button -> button.active = entry != null && menu.balance() >= entry.cost());
    }

    @Override protected void renderLabels(PoseStack pose, int mouseX, int mouseY) {
        super.renderLabels(pose, mouseX, mouseY);
        balanceBar(pose);
        flowArrows(pose);
        fit(pose, playerInventoryTitle, 26, 151, 100, .8f, CREAM, false);
        fit(pose, Component.translatable("screen.tmu.input"), 59, 103, 59, .75f, CREAM, true);
        fit(pose, Component.translatable("screen.tmu.output"), 210, 103, 105, .75f, CREAM, true);

        var entry = selection();
        if (entry == null) {
            fit(pose, Component.literal("?"), 100, 69, 24, 1.4f, LILAC, true);
            fit(pose, Component.translatable("screen.tmu.no_selection"), 119, 65, 88, .86f, CREAM, false);
        } else {
            var item = stack(entry);
            icon(item, 88, 65, 24);
            fit(pose, item.getHoverName(), 118, 62, 87, 1, CREAM, false);
            fit(pose, Component.translatable("screen.tmu.cost_label", price(entry.cost())), 118, 73, 87, .83f, GOLD, false);
        }
        fit(pose, Component.translatable("screen.tmu.choose"), 118, 85, 87, .73f, LILAC, false);
    }

    private void balanceBar(PoseStack pose) {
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
            fill(pose, x, BAR_TOP, BAR_X + end, BAR_TOP + 7, 0xffec9a11);
            fill(pose, x, BAR_TOP + 1, BAR_X + end, BAR_TOP + 4, 0xffffe540);
            fill(pose, x, BAR_TOP + 1, BAR_X + end, BAR_TOP + 2, 0xfffff79a);
        }
        plaque(pose);
    }

    private void plaque(PoseStack pose) {
        Component amount = price(menu.balance());
        int width = Math.max(74, Math.min(142, (int) Math.ceil(font.width(amount) * BALANCE_SCALE) + 10));
        int center = BAR_X + BAR_WIDTH / 2;
        int left = center - width / 2;
        int right = left + width;
        int top = BAR_TOP - 7;
        int bottom = BAR_TOP + 4;
        fill(pose, left, top, right, bottom, 0xffeeba55);
        fill(pose, left + 1, top + 1, right - 1, bottom - 1, 0xff211629);
        fit(pose, amount, center, top + 2, width - 10, BALANCE_SCALE, GOLD, true);
    }

    private void flowArrows(PoseStack pose) {
        int middle = (INPUT_PANEL_RIGHT + OUTPUT_PANEL_LEFT) / 2;
        int leftCenter = (INPUT_PANEL_RIGHT + middle) / 2;
        int rightCenter = (middle + OUTPUT_PANEL_LEFT) / 2;
        int y = TmuMenu.MACHINE_Y + 8 - ARROW_SIZE / 2;
        RenderSystem.setShaderTexture(0, FLOW_ARROW);
        RenderSystem.enableBlend();
        blit(pose, leftCenter - ARROW_SIZE / 2, y, 0, 0, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE);
        blit(pose, rightCenter - ARROW_SIZE / 2, y, 0, 0, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE);
        RenderSystem.disableBlend();
    }
}
