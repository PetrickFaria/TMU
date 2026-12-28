package io.github.petrickfaria.tmu.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Prices;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import com.mojang.blaze3d.platform.InputConstants;

final class TmuCatalogScreen extends TmuContainerScreen {
    private static final int GRID_X = 19, GRID_Y = 63;
    private static final int CARD_W = 57, CARD_H = 18, STEP_X = 59, STEP_Y = 19;
    private static final int COLUMNS = 3;
    private static final int VIEW_HEIGHT = 85, VIEW_BOTTOM = GRID_Y + VIEW_HEIGHT;
    private static final int GRID_RIGHT = GRID_X + (COLUMNS - 1) * STEP_X + CARD_W;
    private static final int TRACK_X = 197, TRACK_WIDTH = 8;
    private static final int PREVIEW_X = 210, PREVIEW_CENTER = 245, PREVIEW_WIDTH = 70;
    private static final int VISIBLE_ROWS = Mth.positiveCeilDiv(VIEW_HEIGHT, STEP_Y) + 1;
    private static final int LOCKED_TEXT = 0xffc8b7ce;
    private final TmuScreen main;
    private final List<PanelButton> filters = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private List<Packets.Entry> known = List.of();
    private List<Packets.Entry> results = List.of();
    private final Map<Identifier, Packets.Entry> byId = new HashMap<>();
    private EditBox search;
    private PanelButton confirm;
    private Component unlockStatus;
    private List<PanelButton> modeOptions;
    private boolean settingsOpen;
    private int modeFocus;
    private boolean wasPaidMode;
    private Identifier candidate;
    private String query = "";
    private int sort;
    private double scroll;
    private double scrollTarget;
    private double dragOffset;
    private long lastFrame;
    private boolean draggingThumb;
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
        search = addRenderableWidget(new EditBox(font, leftPos + 26, topPos + 47, 94, 11,
                Component.translatable("screen.tmu.search")));
        search.setMaxLength(80);
        search.setBordered(false);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            updateResults(true);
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
        filters.add(up);
        filters.add(down);
        var settings = addRenderableWidget(new PanelButton(264, 28, 16, 13,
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
        for (int i = 0; i < VISIBLE_ROWS * COLUMNS; i++) {
            cards.add(addWidget(new Card(GRID_X + (i % COLUMNS) * STEP_X)));
        }
        confirm = button(PREVIEW_X + 4, 116, PREVIEW_WIDTH - 8, 15, Component.translatable("screen.tmu.select"),
                this::confirm, () -> false, true);
        button(PREVIEW_X + 10, 133, PREVIEW_WIDTH - 20, 13, Component.translatable("screen.tmu.back"),
                this::back, () -> false, false);
        updateResults(false);
    }

    private final class Card extends PanelButton {
        private Packets.Entry entry;
        private ItemStack item = ItemStack.EMPTY;

        Card(int x) {
            super(x, GRID_Y, CARD_W, CARD_H, Component.empty(), () -> {}, () -> false, false);
        }

        void bind(Packets.Entry row, int y) {
            setY(topPos + y);
            show(row != null && y < VIEW_BOTTOM && y + CARD_H > GRID_Y);
            if (entry == row) return;
            entry = row;
            item = row == null ? ItemStack.EMPTY : stack(row);
            setMessage(item.isEmpty() ? Component.empty() : item.getHoverName());
        }

        @Override protected boolean isSelected() { return entry.id().equals(candidate); }
        @Override protected boolean isFavorite() { return !entry.locked() && entry.favorite(); }
        @Override protected boolean isDimmed() { return entry.locked(); }

        @Override public boolean isMouseOver(double x, double y) {
            return inViewport(y) && super.isMouseOver(x, y);
        }

        @Override public void onPress(InputWithModifiers input) {
            if (entry != null) {
                candidate = entry.id();
                updateConfirm();
            }
        }

        @Override public void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            drawFace(graphics);
            int x = getX(), y = getY();
            if (isDimmed() && isSelected()) outline(graphics, x, y, CARD_W, CARD_H, 0xffbc84d9);
            icon(graphics, item, x + 3, y + 2, 14);
            int color = isDimmed() ? LOCKED_TEXT : CREAM;
            Component name = getMessage();
            int width = CARD_W - 23;
            if (font.width(name) * .78f > width) {
                String label = name.getString();
                String first = font.plainSubstrByWidth(label, (int) (width / .74f));
                int split = first.lastIndexOf(' ');
                if (split > 0) {
                    fit(graphics, Component.literal(label.substring(0, split)), x + 20, y + 2, width, .74f, color, false);
                    fit(graphics, Component.literal(label.substring(split + 1)), x + 20, y + 10, width, .74f, color, false);
                    return;
                }
            }
            fit(graphics, name, x + 20, y + 6, width, .78f, color, false);
        }
    }

    private void changeOrder(int index, boolean increasing) {
        int order = index * 2 + (increasing ? 0 : 1);
        if (!menu.request(Packets.Action.SET_CATALOG_ORDER, null, order)) return;
        if (sort == index && ascending == increasing) return;
        sort = index;
        ascending = increasing;
        updateResults(true);
    }

    private void refreshResults() {
        var updated = menu.catalog();
        boolean modeChanged = wasPaidMode != menu.paidDiscovery();
        if (modeChanged || known != updated) {
            if (modeChanged || !known.equals(updated)) {
                known = updated;
                byId.clear();
                for (var entry : known) byId.put(entry.id(), entry);
                wasPaidMode = menu.paidDiscovery();
                updateResults(modeChanged);
            } else {
                known = updated;
            }
        }
    }

    private void updateResults(boolean reset) {
        var before = results;
        results = Catalog.view(known, query, sort, ascending, locale, row -> stack(row).getHoverName().getString());
        if (reset) {
            scroll = scrollTarget = 0;
            draggingThumb = false;
        } else if (scroll >= STEP_Y) {
            // Keep a visible item at the same offset when a favorite or unlock changes ranks.
            var indices = new HashMap<Identifier, Integer>();
            for (int i = 0; i < results.size(); i++) indices.put(results.get(i).id(), i);
            int first = ((int) scroll / STEP_Y) * COLUMNS;
            int end = Math.min(first + VISIBLE_ROWS * COLUMNS, before.size());
            for (int i = first; i < end; i++) {
                var entry = before.get(i);
                Integer updated = indices.get(entry.id());
                if (updated == null || !entry.equals(results.get(updated))) continue;
                int delta = (updated / COLUMNS - i / COLUMNS) * STEP_Y;
                scroll += delta;
                scrollTarget += delta;
                break;
            }
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());
        scrollTarget = Mth.clamp(scrollTarget, 0, maxScroll());
        updateConfirm();
        bindCards();
    }

    private int contentHeight() {
        return Math.max(0, Mth.positiveCeilDiv(results.size(), COLUMNS) * STEP_Y - (STEP_Y - CARD_H));
    }

    private int maxScroll() { return Math.max(0, contentHeight() - VIEW_HEIGHT); }

    private int thumbHeight() {
        return Math.max(10, VIEW_HEIGHT * VIEW_HEIGHT / Math.max(VIEW_HEIGHT, contentHeight()));
    }

    private int thumbTop() {
        return GRID_Y + (maxScroll() == 0 ? 0 : (int) Math.round(scroll * (VIEW_HEIGHT - thumbHeight()) / maxScroll()));
    }

    private void dragTo(double y) {
        double fraction = (y - topPos - GRID_Y - dragOffset) / (VIEW_HEIGHT - thumbHeight());
        scroll = scrollTarget = Mth.clamp(fraction, 0, 1) * maxScroll();
        bindCards();
    }

    private void scrollBy(double amount) {
        scrollTarget = Mth.clamp(scrollTarget + amount, 0, maxScroll());
    }

    private void animateScroll() {
        long now = Util.getMillis();
        double delta = scrollTarget - scroll;
        scroll = Math.abs(delta) < .5 ? scrollTarget
                : scroll + delta * (1 - Math.exp(-Math.min(100, now - lastFrame) / 45.0));
        lastFrame = now;
        bindCards();
    }

    private void bindCards() {
        int offset = (int) Math.round(scroll);
        int firstRow = offset / STEP_Y;
        for (int i = 0; i < cards.size(); i++) {
            int index = firstRow * COLUMNS + i;
            int y = GRID_Y + (firstRow + i / COLUMNS) * STEP_Y - offset;
            cards.get(i).bind(index < results.size() ? results.get(index) : null, y);
        }
    }

    private boolean inViewport(double y) {
        return y >= topPos + GRID_Y && y < topPos + VIEW_BOTTOM;
    }

    private Card hoveredCard(double x, double y) {
        for (var card : cards) if (card.isMouseOver(x, y)) return card;
        return null;
    }

    private void updateConfirm() {
        var entry = current();
        boolean locked = entry != null && entry.locked();
        confirm.setMessage(Component.translatable(locked ? "screen.tmu.unlock" : "screen.tmu.select"));
        if (locked) {
            boolean hasRoom = menu.canReceive(entry.id());
            long deficit = entry.cost() - menu.balance();
            unlockStatus = !hasRoom ? Component.translatable("screen.tmu.no_output_room")
                    : deficit > 0 ? Component.translatable("screen.tmu.missing_tmu",
                    wholePrice(1 + (deficit - 1) / Prices.UNITS_PER_TMU))
                    : Component.translatable("screen.tmu.locked");
            confirm.active = hasRoom && deficit <= 0;
        } else {
            unlockStatus = Component.translatable("screen.tmu.unlocked");
            confirm.active = entry != null;
        }
    }

    private Packets.Entry current() {
        return byId.get(candidate);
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
        if (menu.request(Packets.Action.SET_DISCOVERY_MODE, null, paid ? 1 : 0)) {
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
        refreshResults();
        updateConfirm();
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
        if (button == InputConstants.MOUSE_BUTTON_LEFT && inViewport(y)
                && x >= leftPos + TRACK_X && x < leftPos + TRACK_X + TRACK_WIDTH) {
            if (maxScroll() > 0) {
                double relative = y - topPos - thumbTop();
                dragOffset = relative >= 0 && relative < thumbHeight() ? relative : thumbHeight() / 2.0;
                draggingThumb = true;
                dragTo(y);
            }
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            var card = hoveredCard(x, y);
            if (card != null) {
                if (!card.entry.locked()) menu.request(Packets.Action.TOGGLE_FAVORITE, card.entry.id(), 0);
                favoritePressed = true;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        int button = event.button();
        if (settingsOpen) return true;
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingThumb) {
            draggingThumb = false;
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && favoritePressed) {
            favoritePressed = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (settingsOpen) return true;
        if (draggingThumb && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (maxScroll() > 0) dragTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        return settingsOpen || super.charTyped(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double amount) {
        if (settingsOpen) return true;
        if (amount != 0 && inViewport(y) && x >= leftPos + GRID_X - 3 && x < leftPos + TRACK_X + TRACK_WIDTH) {
            scrollBy(-amount * STEP_Y * 2);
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
            scrollBy(key == InputConstants.KEY_PAGEDOWN ? VIEW_HEIGHT : -VIEW_HEIGHT);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int x, int y) {
        super.renderBg(graphics, partialTick, x, y);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(leftPos, topPos);
        graphics.fill(14, 60, 282, 152, 0xff322b39);
        graphics.fill(15, 60, 208, 151, 0xff251f2d);
        outline(graphics, 15, 60, 193, 91, 0xff665471);
        graphics.fill(PREVIEW_X, 60, PREVIEW_X + PREVIEW_WIDTH, 151, 0xff352b3f);
        outline(graphics, PREVIEW_X, 60, PREVIEW_WIDTH, 91, 0xffa87e55);
        graphics.fill(PREVIEW_X + 20, 63, PREVIEW_X + 50, 93, 0xff211a29);
        outline(graphics, PREVIEW_X + 20, 63, 30, 30, 0xff70567e);
        graphics.fill(TRACK_X, GRID_Y, TRACK_X + TRACK_WIDTH, VIEW_BOTTOM, 0xff1b1721);
        outline(graphics, TRACK_X, GRID_Y, TRACK_WIDTH, VIEW_HEIGHT, 0xff584668);
        if (maxScroll() > 0) {
            int top = thumbTop(), height = thumbHeight();
            graphics.fill(TRACK_X + 1, top, TRACK_X + TRACK_WIDTH - 1, top + height, 0xff8e56ae);
            outline(graphics, TRACK_X + 1, top, TRACK_WIDTH - 2, height, draggingThumb ? GOLD : 0xffc49ad8);
        }
        pose.popMatrix();
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        fit(graphics, Component.translatable("screen.tmu.catalog"), 147, 32, 105, .86f, CREAM, true);
        fit(graphics, playerInventoryTitle, 18, 156, 46, .78f, CREAM, false);
        if (query.isEmpty() && !search.isFocused()) {
            fit(graphics, Component.translatable("screen.tmu.search"), 26, 47, 91, .88f, 0xffb7a5c2, false);
        }
        if (results.isEmpty()) {
            fit(graphics, Component.translatable("screen.tmu.empty"), 106, 100, 164, .87f, LILAC, true);
        } else {
            renderCards(graphics, mouseX, mouseY);
        }

        var entry = current();
        if (entry == null) {
            fit(graphics, Component.translatable("screen.tmu.preview_empty"), PREVIEW_CENTER, 99, 62, .78f, LILAC, true);
            return;
        }
        var item = stack(entry);
        icon(graphics, item, PREVIEW_CENTER - 13, 65, 26);
        if (entry.locked()) {
            graphics.nextStratum();
            lock(graphics, PREVIEW_CENTER + 9, 86);
        }
        fit(graphics, item.getHoverName(), PREVIEW_CENTER, 95, 62, .83f, CREAM, true);
        fit(graphics, price(entry.cost()), PREVIEW_CENTER, 102, 62, .77f, GOLD, true);
        fit(graphics, unlockStatus, PREVIEW_CENTER, 109, 62, .72f, LILAC, true);
    }

    private void renderCards(GuiGraphics graphics, int x, int y) {
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(-leftPos, -topPos);
        graphics.enableScissor(leftPos + GRID_X, topPos + GRID_Y, leftPos + GRID_RIGHT, topPos + VIEW_BOTTOM);
        for (var card : cards) card.render(graphics, x, y, 0);
        graphics.nextStratum();
        for (var card : cards) {
            if (!card.visible || !card.entry.locked()) continue;
            int iconX = card.getX() + 3, iconY = card.getY() + 2;
            graphics.fill(iconX, iconY, iconX + 14, iconY + 14, 0x88272030);
            lock(graphics, iconX + 9, iconY + 8);
        }
        graphics.disableScissor();
        pose.popMatrix();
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

    @Override public void render(GuiGraphics graphics, int x, int y, float partialTick) {
        refreshResults();
        animateScroll();
        super.render(graphics, x, y, partialTick);
        if (settingsOpen) {
            renderSettings(graphics, x, y, partialTick);
            return;
        }
        var card = hoveredCard(x, y);
        if (card != null) {
            var entry = card.entry;
            var item = card.item;
            var lines = new ArrayList<>(getTooltipFromItem(minecraft, item));
            String hint = entry.locked() ? "screen.tmu.locked"
                    : entry.favorite() ? "screen.tmu.favorite.remove" : "screen.tmu.favorite.add";
            lines.add(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
            graphics.setTooltipForNextFrame(font, lines, item.getTooltipImage(), item, x, y,
                    item.get(net.minecraft.core.component.DataComponents.TOOLTIP_STYLE));
            return;
        }
        var entry = current();
        if (entry != null && isHovering(PREVIEW_X + 3, 63, PREVIEW_WIDTH - 6, 38, x, y)) {
            itemTooltip(graphics, stack(entry), x, y);
        } else if (entry != null && isHovering(PREVIEW_X + 3, 103, PREVIEW_WIDTH - 6, 12, x, y)) {
            graphics.setTooltipForNextFrame(font, List.of(price(entry.cost()), unlockStatus), java.util.Optional.empty(), x, y, null);
        } else if (isHovering(247, 44, 14, 13, x, y)) {
            graphics.setTooltipForNextFrame(font, Component.translatable(sort == 2 ? "screen.tmu.newest" : "screen.tmu.asc"), x, y);
        } else if (isHovering(265, 44, 14, 13, x, y)) {
            graphics.setTooltipForNextFrame(font, Component.translatable(sort == 2 ? "screen.tmu.oldest" : "screen.tmu.desc"), x, y);
        } else {
            for (PanelButton filter : filters) filter.tooltipAt(graphics, x, y);
        }
    }
}
