package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.TmuMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

final class TmuCatalogScreen extends TmuContainerScreen {
    private static final int GRID_X = 19, GRID_Y = 63;
    private static final int CARD_W = 57, CARD_H = 18, STEP_X = 59, STEP_Y = 19;
    private static final int COLUMNS = 3, PAGE_SIZE = 12;
    private final TmuScreen main;
    private final List<PanelButton> filters = new ArrayList<>();
    private final List<PanelButton> cards = new ArrayList<>();
    private List<Packets.Entry> known = List.of();
    private List<Packets.Entry> results = List.of();
    private EditBox search;
    private PanelButton previous;
    private PanelButton next;
    private PanelButton confirm;
    private ResourceLocation candidate;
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

        cards.clear();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = i;
            int x = GRID_X + (i % COLUMNS) * STEP_X, y = GRID_Y + (i / COLUMNS) * STEP_Y;
            cards.add(addRenderableWidget(new PanelButton(x, y, CARD_W, CARD_H, Component.empty(),
                    () -> choose(index), () -> isCandidate(index), false) {
                @Override protected boolean isFavorite() {
                    var entry = at(index);
                    return entry != null && entry.favorite();
                }

                @Override public void renderButton(PoseStack pose, int mouseX, int mouseY, float tick) {
                    drawFace(pose);
                }
            }));
        }
        previous = button(55, 140, 18, 11, Component.literal("‹"), () -> pageBy(-1), () -> false, false);
        next = button(141, 140, 18, 11, Component.literal("›"), () -> pageBy(1), () -> false, false);
        confirm = button(209, 115, 65, 17, Component.translatable("screen.tmu.select"),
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
        confirm.active = current() != null;
        for (int i = 0; i < PAGE_SIZE; i++) {
            var entry = at(i);
            var card = cards.get(i);
            card.visible = entry != null;
            card.active = card.visible;
            if (entry != null) card.setMessage(stack(entry).getHoverName());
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
        if (current() != null && menu.request(Packets.Action.SELECT, candidate, 0)) changeView(main);
    }

    private void back() {
        if (menu.request(Packets.Action.BACK, null, 0)) changeView(main);
    }

    @Override public void onClose() { back(); }

    @Override protected void containerTick() {
        search.tick();
        if (known != menu.catalog()) updateResults();
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!search.isMouseOver(x, y)) search.setFocus(false);
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            for (int i = 0; i < PAGE_SIZE && at(i) != null; i++) {
                if (!cards.get(i).isMouseOver(x, y)) continue;
                var entry = at(i);
                if (menu.request(Packets.Action.TOGGLE_FAVORITE, entry.id(), 0) && !entry.favorite()) {
                    page = 0;
                    updateControls();
                }
                favoritePressed = true;
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && favoritePressed) {
            favoritePressed = false;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double amount) {
        if (amount != 0 && isHovering(GRID_X, GRID_Y, STEP_X * COLUMNS, STEP_Y * 4, x, y)) {
            pageBy(amount > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, amount);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (search.isFocused() && key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_DOWN || key == GLFW.GLFW_KEY_PAGE_UP) {
            pageBy(key == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override protected void renderLabels(PoseStack pose, int mouseX, int mouseY) {
        super.renderLabels(pose, mouseX, mouseY);
        fit(pose, Component.translatable("screen.tmu.catalog"), 147, 32, 105, .86f, CREAM, true);
        if (query.isEmpty() && !search.isFocused()) {
            fit(pose, Component.translatable("screen.tmu.search"), 27, 48, 90, .88f, 0xffb7a5c2, false);
        }
        if (results.isEmpty()) {
            fit(pose, Component.translatable("screen.tmu.empty"), 106, 96, 164, .87f, LILAC, true);
        } else {
            for (int i = 0; i < PAGE_SIZE && at(i) != null; i++) {
                var entry = at(i);
                int x = GRID_X + (i % COLUMNS) * STEP_X, y = GRID_Y + (i / COLUMNS) * STEP_Y;
                var stack = stack(entry);
                icon(stack, x + 4, y + (CARD_H - 14) / 2, 14);
                cardText(pose, stack.getHoverName(), x + 21, y);
            }
        }
        var entry = current();
        if (entry != null) {
            var stack = stack(entry);
            icon(stack, 225, 64, 32);
            fit(pose, stack.getHoverName(), 241, 97, 61, .85f, CREAM, true);
            fit(pose, price(entry.cost()), 241, 106, 61, .75f, GOLD, true);
        } else {
            fit(pose, Component.translatable("screen.tmu.preview_empty"), 241, 104, 63, .82f, LILAC, true);
        }
        fit(pose, Component.translatable("screen.tmu.page", page + 1, totalPages()), 107, 142, 61, .73f, CREAM, true);
    }

    private void cardText(PoseStack pose, Component name, int x, int y) {
        if (font.width(name) <= 52 || !name.getString().contains(" ")) {
            String text = name.getString();
            if (font.width(text) > 63) text = font.plainSubstrByWidth(text, 57).stripTrailing() + "…";
            fit(pose, Component.literal(text), x, y + 6, 33, .74f, CREAM, false);
            return;
        }
        var lines = font.split(name, 55);
        pose.pushPose();
        pose.translate(x, y + 3, 0);
        pose.scale(.60f, .60f, 1);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            font.drawShadow(pose, lines.get(i), 0, i * font.lineHeight, CREAM);
        }
        pose.popPose();
    }

    @Override public void render(PoseStack pose, int x, int y, float delta) {
        if (known != menu.catalog()) updateResults();
        super.render(pose, x, y, delta);
        for (int i = 0; i < PAGE_SIZE && at(i) != null; i++) {
            if (cards.get(i).isMouseOver(x, y)) {
                var entry = at(i);
                var item = stack(entry);
                var lines = new ArrayList<>(getTooltipFromItem(item));
                String hint = entry.favorite() ? "screen.tmu.favorite.remove" : "screen.tmu.favorite.add";
                lines.add(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
                renderTooltip(pose, lines, item.getTooltipImage(), x, y, item);
                return;
            }
        }
        for (PanelButton filter : filters) filter.tooltipAt(pose, x, y);
    }
}
