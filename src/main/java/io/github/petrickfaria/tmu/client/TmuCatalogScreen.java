package io.github.petrickfaria.tmu.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Prices;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import com.mojang.blaze3d.platform.InputConstants;

final class TmuCatalogScreen extends TmuContainerScreen {
    private static final int GRID_X = 19, GRID_Y = 63;
    private static final int CARD_W = 57, CARD_H = 18, STEP_X = 59, STEP_Y = 19;
    private static final int COLUMNS = 3, PAGE_SIZE = 12;
    private static final int LOCKED_TEXT = 0xffc8b7ce;
    private final TmuScreen main;
    private final List<PanelButton> filters = new ArrayList<>();
    private final List<PanelButton> cards = new ArrayList<>();
    private List<Packets.Entry> known = List.of();
    private List<Packets.Entry> results = List.of();
    private EditBox search;
    private PanelButton previous;
    private PanelButton next;
    private PanelButton confirm;
    private Component unlockStatus;
    private List<PanelButton> modeOptions;
    private boolean settingsOpen;
    private int modeFocus;
    private boolean wasPaidMode;
    private Identifier candidate;
    private String query = "";
    private int sort;
    private int page;
    private boolean ascending = true;
    private boolean favoritePressed;

    TmuCatalogScreen(TmuMenu menu, Inventory inventory, Component title, TmuScreen main) {
        super(menu, inventory, title, "tmu_catalog");
        this.main = main;
        candidate = menu.selection();
        sort = menu.catalogOrder() / 2;
        ascending = menu.catalogOrder() % 2 == 0;
    }

    @Override protected void init() {
        super.init();
        search = addRenderableWidget(new EditBox(font, leftPos + 26, topPos + 45, 96, 14,
                Component.translatable("screen.tmu.search")));
        search.setMaxLength(80);
        search.setBordered(false);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            page = 0;
            updateResults();
        });
        filters.clear();
        PanelButton clear = button(123, 43, 14, 15, Component.literal("×"),
                () -> search.setValue(""), () -> false, false);
        clear.tooltip("screen.tmu.clear");
        filters.add(clear);
        String[] labels = {"A–Z", "TMU", Component.translatable("screen.tmu.discovery_short").getString()};
        String[] hints = {"screen.tmu.alpha", "screen.tmu.cost", "screen.tmu.discovery"};
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            PanelButton filter = button(141 + 34 * i, 43, 32, 15, Component.literal(labels[i]),
                    () -> changeOrder(index, ascending), () -> sort == index, false);
            filter.tooltip(hints[i]);
            filters.add(filter);
        }
        PanelButton up = button(247, 43, 15, 15, Component.literal("▲"),
                () -> changeOrder(sort, true), () -> ascending, false);
        PanelButton down = button(265, 43, 15, 15, Component.literal("▼"),
                () -> changeOrder(sort, false), () -> !ascending, false);
        up.tooltip("screen.tmu.asc");
        down.tooltip("screen.tmu.desc");
        filters.add(up);
        filters.add(down);
        var settings = addRenderableWidget(new PanelButton(264, 27, 16, 14,
                Component.translatable("screen.tmu.catalog_settings"), this::openSettings, () -> settingsOpen, false) {
            @Override public void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                drawFace(graphics);
                gear(graphics, getX() + 4, getY() + 3);
            }
        });
        settings.tooltip("screen.tmu.catalog_settings");
        filters.add(settings);
        modeOptions = List.of(modeOption(false, 68), modeOption(true, 104));

        cards.clear();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = i;
            int x = GRID_X + (i % COLUMNS) * STEP_X, y = GRID_Y + (i / COLUMNS) * STEP_Y;
            cards.add(addRenderableWidget(new PanelButton(x, y, CARD_W, CARD_H, Component.empty(),
                    () -> choose(index), () -> isCandidate(index), false) {
                @Override protected boolean isFavorite() {
                    var entry = at(index);
                    return entry != null && !entry.locked() && entry.favorite();
                }

                @Override protected boolean isDimmed() {
                    var entry = at(index);
                    return entry != null && entry.locked();
                }

                @Override public void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                    drawFace(graphics);
                    if (isDimmed() && isCandidate(index)) {
                        outline(graphics, getX(), getY(), CARD_W, CARD_H, 0xffbc84d9);
                    }
                }
            }));
        }
        previous = button(55, 140, 18, 11, Component.literal("‹"), () -> pageBy(-1), () -> false, false);
        next = button(141, 140, 18, 11, Component.literal("›"), () -> pageBy(1), () -> false, false);
        confirm = button(206, 115, 72, 17, Component.translatable("screen.tmu.select"),
                this::confirm, () -> false, true);
        button(220, 139, 55, 12, Component.translatable("screen.tmu.back"),
                this::back, () -> false, false);
        updateResults();
    }

    private boolean isCandidate(int index) {
        var entry = at(index);
        return entry != null && entry.id().equals(candidate);
    }

    private Packets.Entry at(int index) {
        int absolute = page * PAGE_SIZE + index;
        return absolute < results.size() ? results.get(absolute) : null;
    }

    private int totalPages() { return Math.max(1, (results.size() + PAGE_SIZE - 1) / PAGE_SIZE); }

    private void changeOrder(int index, boolean increasing) {
        if (sort == index && ascending == increasing) return;
        int order = index * 2 + (increasing ? 0 : 1);
        if (!menu.request(Packets.Action.SET_CATALOG_ORDER, null, order)) return;
        sort = index;
        ascending = increasing;
        page = 0;
        updateResults();
    }

    private void updateResults() {
        if (wasPaidMode != menu.paidDiscovery()) {
            wasPaidMode = menu.paidDiscovery();
            page = 0;
        }
        known = menu.catalog();
        results = Catalog.view(known, query, sort, ascending, locale, entry -> stack(entry).getHoverName().getString());
        page = Math.min(page, totalPages() - 1);
        if (current() == null) candidate = null;
        updateControls();
    }

    private void pageBy(int offset) {
        page = Math.max(0, Math.min(totalPages() - 1, page + offset));
        updateControls();
    }

    private void updateControls() {
        previous.active = page > 0;
        next.active = page + 1 < totalPages();
        updateConfirm();
        for (int i = 0; i < PAGE_SIZE; i++) {
            var entry = at(i);
            var card = cards.get(i);
            card.show(entry != null);
            if (entry != null) card.setMessage(stack(entry).getHoverName());
        }
    }

    private void updateConfirm() {
        var entry = current();
        boolean locked = entry != null && entry.locked();
        confirm.setMessage(locked
                ? Component.translatable("screen.tmu.unlock", price(entry.cost()))
                : Component.translatable("screen.tmu.select"));
        if (locked) {
            boolean hasRoom = menu.canReceive(entry.id());
            long deficit = entry.cost() - menu.balance();
            unlockStatus = !hasRoom ? Component.translatable("screen.tmu.no_output_room")
                    : deficit > 0 ? Component.translatable("screen.tmu.missing_tmu",
                    wholePrice(1 + (deficit - 1) / Prices.UNITS_PER_TMU))
                    : Component.translatable("screen.tmu.locked");
            confirm.active = hasRoom && deficit <= 0;
        } else {
            confirm.active = entry != null;
        }
    }

    private Packets.Entry current() {
        if (candidate == null) return null;
        for (var entry : known) if (entry.id().equals(candidate)) return entry;
        return null;
    }

    private void choose(int index) {
        var entry = at(index);
        if (entry != null) candidate = entry.id();
        updateControls();
    }

    private void confirm() {
        var entry = current();
        if (!confirm.active || entry == null) return;
        if (entry.locked()) {
            menu.requestUnlock(entry);
        } else if (menu.request(Packets.Action.SELECT, entry.id(), 0)) {
            changeView(main);
        }
    }

    private PanelButton modeOption(boolean paid, int y) {
        String key = paid ? "screen.tmu.mode_paid" : "screen.tmu.mode_items";
        return new PanelButton(69, y, 156, 18, Component.translatable(key),
                () -> chooseMode(paid), () -> menu.paidDiscovery() == paid, false);
    }

    private void openSettings() {
        search.setFocused(false);
        modeFocus = menu.paidDiscovery() ? 1 : 0;
        settingsOpen = true;
    }

    private void chooseMode(boolean paid) {
        if (paid == menu.paidDiscovery() || menu.request(Packets.Action.SET_DISCOVERY_MODE, null, paid ? 1 : 0)) {
            settingsOpen = false;
        }
    }

    private void back() {
        if (menu.request(Packets.Action.BACK, null, 0)) changeView(main);
    }

    @Override public void onClose() {
        if (settingsOpen) settingsOpen = false;
        else back();
    }

    @Override protected void containerTick() {
        if (known != menu.catalog()) updateResults();
        else updateConfirm();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int button = event.button();
        if (settingsOpen) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                for (var option : modeOptions) if (option.mouseClicked(event, doubleClick)) return true;
                if (!isHovering(54, 48, 186, 91, x, y)) settingsOpen = false;
            }
            return true;
        }
        if (!search.isMouseOver(x, y)) search.setFocused(false);
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            for (int i = 0; i < PAGE_SIZE && at(i) != null; i++) {
                if (!cards.get(i).isMouseOver(x, y)) continue;
                var entry = at(i);
                if (!entry.locked() && menu.request(Packets.Action.TOGGLE_FAVORITE, entry.id(), 0) && !entry.favorite()) {
                    page = 0;
                    updateControls();
                }
                favoritePressed = true;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        int button = event.button();
        if (settingsOpen) return true;
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && favoritePressed) {
            favoritePressed = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return settingsOpen || super.mouseDragged(event, dx, dy);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        return settingsOpen || super.charTyped(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double amount) {
        if (settingsOpen) return true;
        if (amount != 0 && isHovering(GRID_X, GRID_Y, STEP_X * COLUMNS, STEP_Y * 4, x, y)) {
            pageBy(amount > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, amount);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (settingsOpen) {
            switch (key) {
                case InputConstants.KEY_ESCAPE -> settingsOpen = false;
                case InputConstants.KEY_TAB -> modeFocus = 1 - modeFocus;
                case InputConstants.KEY_UP -> modeFocus = 0;
                case InputConstants.KEY_DOWN -> modeFocus = 1;
                case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> chooseMode(modeFocus == 1);
                default -> { }
            }
            return true;
        }
        if (search.isFocused() && key != InputConstants.KEY_ESCAPE && key != InputConstants.KEY_TAB) {
            search.keyPressed(event);
            return true;
        }
        if (key == InputConstants.KEY_PAGEDOWN || key == InputConstants.KEY_PAGEUP) {
            pageBy(key == InputConstants.KEY_PAGEDOWN ? 1 : -1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        fit(graphics, Component.translatable("screen.tmu.catalog"), 147, 32, 105, .86f, CREAM, true);
        if (query.isEmpty() && !search.isFocused()) {
            fit(graphics, Component.translatable("screen.tmu.search"), 27, 48, 90, .88f, 0xffb7a5c2, false);
        }
        if (results.isEmpty()) {
            fit(graphics, Component.translatable("screen.tmu.empty"), 106, 96, 164, .87f, LILAC, true);
        } else {
            for (int i = 0; i < PAGE_SIZE && at(i) != null; i++) {
                var entry = at(i);
                int x = GRID_X + (i % COLUMNS) * STEP_X, y = GRID_Y + (i / COLUMNS) * STEP_Y;
                var stack = stack(entry);
                icon(graphics, stack, x + 4, y + 2, 14);
                if (entry.locked()) dimIcon(graphics, x + 4, y + 2);
                cardText(graphics, stack.getHoverName(), x + 21, y, entry.locked() ? LOCKED_TEXT : CREAM);
            }
        }
        var entry = current();
        if (entry != null) {
            var stack = stack(entry);
            if (entry.locked()) {
                icon(graphics, stack, 228, 63, 25);
                lock(graphics, 258, 74);
                fit(graphics, stack.getHoverName(), 241, 89, 67, .85f, CREAM, true);
                fit(graphics, price(entry.cost()), 241, 98, 67, .77f, GOLD, true);
                fit(graphics, unlockStatus, 241, 107, 72, .72f, LILAC, true);
            } else {
                icon(graphics, stack, 225, 64, 32);
                fit(graphics, stack.getHoverName(), 241, 97, 61, .85f, CREAM, true);
                fit(graphics, price(entry.cost()), 241, 106, 61, .75f, GOLD, true);
            }
        } else {
            fit(graphics, Component.translatable("screen.tmu.preview_empty"), 241, 104, 63, .82f, LILAC, true);
        }
        fit(graphics, Component.translatable("screen.tmu.page", page + 1, totalPages()), 107, 142, 61, .73f, CREAM, true);
    }

    private void dimIcon(GuiGraphics graphics, int x, int y) {
        graphics.nextStratum();
        graphics.fill( x, y, x + 14, y + 14, 0x88272030);
        lock(graphics, x + 9, y + 8);
    }

    private static void lock(GuiGraphics graphics, int x, int y) {
        int color = 0xffd3a95e;
        graphics.fill( x + 1, y, x + 4, y + 1, color);
        graphics.fill( x + 1, y + 1, x + 2, y + 3, color);
        graphics.fill( x + 3, y + 1, x + 4, y + 3, color);
        graphics.fill( x, y + 2, x + 5, y + 5, color);
        graphics.fill( x + 2, y + 3, x + 3, y + 4, 0xff3c2c31);
    }

    private static void gear(GuiGraphics graphics, int x, int y) {
        graphics.fill( x + 2, y + 2, x + 6, y + 6, GOLD);
        graphics.fill( x + 3, y, x + 5, y + 2, GOLD);
        graphics.fill( x + 3, y + 6, x + 5, y + 8, GOLD);
        graphics.fill( x, y + 3, x + 2, y + 5, GOLD);
        graphics.fill( x + 6, y + 3, x + 8, y + 5, GOLD);
        graphics.fill( x + 3, y + 3, x + 5, y + 5, 0xff2d1c34);
    }

    private static void outline(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        graphics.fill( x, y, x + w, y + 1, color);
        graphics.fill( x, y + h - 1, x + w, y + h, color);
        graphics.fill( x, y + 1, x + 1, y + h - 1, color);
        graphics.fill( x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private void renderSettings(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = leftPos;
        int y = topPos;
        graphics.nextStratum();
        graphics.fill( x + 10, y + 27, x + 284, y + 151, 0xa5171120);
        graphics.fill( x + 55, y + 51, x + 242, y + 141, 0xd0120c18);
        graphics.fill( x + 54, y + 48, x + 240, y + 139, 0xff30273b);
        outline(graphics, x + 54, y + 48, 186, 91, GOLD);
        fit(graphics, Component.translatable("screen.tmu.discovery_mode"), x + 147, y + 55, 162, .94f, CREAM, true);
        for (var option : modeOptions) option.render(graphics, mouseX, mouseY, partialTick);
        var focused = modeOptions.get(modeFocus);
        outline(graphics, focused.getX() - 1, focused.getY() - 1, 158, 20, 0xffb794d1);
        fit(graphics, Component.translatable("screen.tmu.mode_items_help"), x + 147, y + 89, 172, .73f, LILAC, true);
        fit(graphics, Component.translatable("screen.tmu.mode_paid_help"), x + 147, y + 125, 172, .73f, LILAC, true);
    }

    private void cardText(GuiGraphics graphics, Component name, int x, int y, int color) {
        if (font.width(name) <= 52 || !name.getString().contains(" ")) {
            String text = name.getString();
            if (font.width(text) > 63) text = font.plainSubstrByWidth(text, 57).stripTrailing() + "…";
            fit(graphics, Component.literal(text), x, y + 6, 33, .74f, color, false);
            return;
        }
        var lines = font.split(name, 55);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y + 3);
        pose.scale(.60f);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), 0, i * font.lineHeight, color, false);
        }
        pose.popMatrix();
    }

    @Override public void render(GuiGraphics graphics, int x, int y, float partialTick) {
        if (known != menu.catalog()) updateResults();
        super.render(graphics, x, y, partialTick);
        if (settingsOpen) {
            renderSettings(graphics, x, y, partialTick);
            return;
        }
        for (int i = 0; i < PAGE_SIZE && at(i) != null; i++) {
            if (cards.get(i).isMouseOver(x, y)) {
                var entry = at(i);
                var item = stack(entry);
                var lines = new ArrayList<>(getTooltipFromItem(minecraft, item));
                String hint = entry.locked() ? "screen.tmu.locked"
                        : entry.favorite() ? "screen.tmu.favorite.remove" : "screen.tmu.favorite.add";
                lines.add(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
                graphics.setTooltipForNextFrame(font, lines, item.getTooltipImage(), x, y, item.get(net.minecraft.core.component.DataComponents.TOOLTIP_STYLE));
                return;
            }
        }
        for (PanelButton filter : filters) filter.tooltipAt(graphics, x, y);
    }
}
