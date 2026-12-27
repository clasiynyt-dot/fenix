package dev.spring.rpm;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import org.slf4j.LoggerFactory;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

public class PackScreen extends Screen {
    static final String[] CATEGORIES = {"Индикация", "Броня", "Мечи", "Булавы", "Предметы", "Big Items",
            "Блеск чар", "Fire", "Инвентарь", "Apple Skins", "Fonts", "Particles", "Glow", "World", "Sky"};

    record Theme(String name, int panel, int item, int accent, int text) {}

    static final Theme[] THEMES = {
            new Theme("Прозрачная", 0xD8333948, 0x28FFFFFF, 0xFF6C748E, 0xFFF4F7FF),
            new Theme("Зимняя", 0xF4152B57, 0x30BFDcFF, 0xFF2E6FD0, 0xFFF2F8FF),
            new Theme("Летняя", 0xF4132E12, 0x28C8FF90, 0xFF4E961C, 0xFFF4FFE8),
            new Theme("Чёрно-серая", 0xF4111113, 0x24FFFFFF, 0xFF6E6E76, 0xFFEDEDF0),
            new Theme("Осенняя", 0xF43A1B0A, 0x30FFB060, 0xFFC26A0C, 0xFFFFF0D8),
            new Theme("Хэллоуин", 0xF0180A2E, 0x40B070FF, 0xFFE8660C, 0xFFFFE8CC),
            new Theme("Весенняя", 0xF4322736, 0x30FFC0E0, 0xFFC04E8A, 0xFFFFF0F8),
            new Theme("Неоновая", 0xF4071A34, 0x2430C8FF, 0xFF0A80C4, 0xFFEAFBFF)};
    /** Second gradient colour of each theme. */
    static final int[] PANEL_BOTTOM = {0xD8232834, 0xF40C1A3A, 0xF40A1A08, 0xF42C2C31, 0xF41E0D05, 0xF0451C12, 0xF4241F2A, 0xF4030C1D};

    private final Config config;
    private int category;
    int scroll;
    /** Pack waiting for a new category, or null. */
    private Config.Entry moving;
    /** Sidebar icons in category order; the last one belongs to crosshairs. */
    private final ItemStack[] icons = Stream.of(Items.TOTEM_OF_UNDYING, Items.DIAMOND_CHESTPLATE,
            Items.DIAMOND_SWORD, Items.MACE, Items.STICK, Items.SHIELD, Items.ENCHANTED_BOOK, Items.FLINT_AND_STEEL,
            Items.CHEST, Items.APPLE, Items.WRITABLE_BOOK, Items.FIREWORK_ROCKET, Items.GLOWSTONE_DUST,
            Items.GRASS_BLOCK, Items.ENDER_PEARL, Items.SPYGLASS).map(ItemStack::new).toArray(ItemStack[]::new);
    private final long opened = Util.getMillis();
    private long switched = opened;
    private long closing;
    private int mouseX;
    private int mouseY;
    private int sideScroll;
    private Config.Entry focus;
    /** Tab inside the open category; empty means "all". */
    String tab = "";
    private boolean picking;
    private boolean cross;
    private CrosshairPane pane;
    private EditBox search;
    private boolean movingWindow;
    private double grabX;
    private double grabY;
    private Config.Entry dragEntry;
    private boolean dragging;
    private final Map<Config.Entry, float[]> places = new HashMap<>();
    private long pressedAt;
    private double pressX;
    private double pressY;
    private static final String[] ITEM_TABS = {"Чарки", "Гэплы", "Морковь", "Хорус", "Трапки",
            "Трезубец", "Перлы", "Опыт"};
    private static final String[] NO_TABS = {};
    private long notifiedAt;
    private String notice = "";
    private final ItemStack customIcon = new ItemStack(Items.NAME_TAG);
    String status = "Перетащите ZIP в окно игры";

    public PackScreen(Config config) {
        super(Component.literal("skins"));
        this.config = config;
    }

    /* Layout: the window and a separate category panel docked left, top, bottom or right of it. */
    private static final int SIDE = 104;
    private static final int TITLE = 36;
    private static final String[] DOCKS = {"слева", "сверху", "снизу", "справа"};
    private final float[] anim = new float[8];
    private final float[] goal = new float[8];
    private boolean placed;
    private boolean movingSide;

    private int dock() { return Math.floorMod(config.dock, 4); }
    private boolean vertical() { return dock() == 0 || dock() == 3; }
    private int goalWidth() { return vertical() ? Math.min(width - SIDE - 14, 500) : Math.min(width - 8, 600); }
    private int goalHeight() { return Math.min(height - (vertical() ? 66 : 96), 290); }
    private int blockWidth() { return goalWidth() + (vertical() ? SIDE + 6 : 0); }
    private int blockHeight() { return goalHeight() + 24 + (vertical() ? 0 : 30) + TITLE; }

    /** Moves the window and the category panel a step towards their places. */
    private void animate() {
        int roomX = Math.max(0, (width - blockWidth()) / 2);
        int roomY = Math.max(0, (height - blockHeight()) / 2);
        int bx = roomX + Math.clamp(config.offsetX, -roomX, roomX);
        int by = roomY + Math.clamp(config.offsetY, -roomY, roomY);
        int w = goalWidth(), h = goalHeight();
        int x = bx + (dock() == 0 ? SIDE + 6 : 0);
        int y = by + TITLE + (dock() == 1 ? 30 : 0);
        goal[0] = x;
        goal[1] = y;
        goal[2] = w;
        goal[3] = h;
        goal[4] = dock() == 0 ? bx : dock() == 3 ? x + w + 6 : x;
        goal[5] = dock() == 1 ? by + TITLE : dock() == 2 ? y + h + 26 : y;
        goal[6] = vertical() ? SIDE : w;
        goal[7] = vertical() ? h : 24;
        if (movingSide) {
            goal[4] = mouseX - 12;
            goal[5] = mouseY - 7;
        }
        for (int i = 0; i < 8; i++) {
            float step = goal[i] - anim[i];
            anim[i] = !placed || Math.abs(step) < 0.6f ? goal[i] : anim[i] + step * 0.2f;
        }
        placed = true;
        if (Math.round(anim[2]) != Math.round(goal[2])) laidOut = null;
    }

    private int panelWidth() { return Math.round(anim[2]); }
    private int panelHeight() { return Math.round(anim[3]); }
    private int left() { return Math.round(anim[0]); }
    int right() { return left() + panelWidth(); }
    private int slide() {
        float shown = closing == 0 ? Ui.ease(opened, 220) : 1 - Ui.ease(closing, 160);
        return Math.round((1 - shown) * height);
    }
    int top() { return Math.round(anim[1]) + slide(); }
    private int sideX() { return Math.round(anim[4]); }
    private int sideY() { return Math.round(anim[5]) + slide(); }
    private int sideW() { return Math.round(anim[6]); }
    private int sideH() { return Math.round(anim[7]); }
    /** How many categories fit into the panel. */
    private int sideSlots() {
        return Math.max(1, vertical() ? (sideH() - 20) / 13 : (sideW() - 24) / 22);
    }

    /** x, y, width and height of one visible category. */
    private int[] cell(int slot) {
        return vertical() ? new int[] {sideX() + 4, sideY() + 17 + slot * 13, sideW() - 8, 12}
                : new int[] {sideX() + 19 + slot * 22, sideY() + 2, 20, 20};
    }

    /** Category under the point, or -1. */
    private int categoryAt(double x, double y) {
        for (int slot = 0; slot < sideSlots() && sideScroll + slot < sideCount(); slot++) {
            int[] c = cell(slot);
            if (in(x, y, c[0], c[1], c[0] + c[2], c[3])) return sideScroll + slot;
        }
        return -1;
    }

    private void smallIcon(GuiGraphicsExtractor g, ItemStack icon, float x, float y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.item(icon, 0, 0);
        g.pose().popMatrix();
    }

    /** Every dock position has its own look. */
    private void drawSide(GuiGraphicsExtractor g, Theme t) {
        int x = sideX(), y = sideY(), w = sideW(), h = sideH(), dock = dock();
        if (movingSide) {
            // show where the panel will land
            for (int i = 0; i < 4; i++) {
                int color = i == dockAt(mouseX, mouseY) ? 0xC0FF5A48 : 0x40FF5A48;
                int zx = i == 0 ? left() - 14 : i == 3 ? right() + 4 : left() + 20;
                int zy = i == 1 ? top() - 14 : i == 2 ? top() + panelHeight() + 28 : top() + 20;
                boolean tall = i == 0 || i == 3;
                Ui.round(g, zx, zy, zx + (tall ? 10 : panelWidth() - 40), zy + (tall ? panelHeight() - 40 : 10), color);
            }
        }
        Ui.round(g, x - 1, y - 1, x + w + 1, y + h + 1, ThemeArt.RIM[theme()]);
        Art.panel(g, x, y, x + w, y + h, theme());
        if (vertical()) g.text(font, Lang.t("☰ Категории"), x + 8, y + 5, t.text(), false);
        else g.text(font, "☰", x + 6, y + 8, t.text(), false);

        sideScroll = Math.clamp(sideScroll, 0, Math.max(0, sideCount() - sideSlots()));
        int hovered = -1;
        for (int slot = 0; slot < sideSlots() && sideScroll + slot < sideCount(); slot++) {
            int i = sideScroll + slot;
            int[] c = cell(slot);
            int cx = c[0], cy = c[1], cw = c[2], ch = c[3];
            boolean chosen = i == (cross ? crosshairRow() : category);
            boolean over = in(mouseX, mouseY, cx, cy, cx + cw, ch);
            if (over) hovered = slot;
            switch (dock) {
                case 0 -> { // left: a pill that sticks out towards the window
                    if (chosen) {
                        Ui.round(g, cx - 2, cy, cx + cw + 8, cy + ch, 0xF0000000 | t.accent());
                    } else if (over) {
                        Ui.round(g, cx, cy, cx + cw, cy + ch, t.item());
                    }
                }
                case 1 -> { // top: a ribbon with a glowing underline
                    if (over) Ui.round(g, cx, cy, cx + cw, cy + ch, t.item());
                    if (chosen) {
                        Ui.glow(g, cx + 3, cy + ch - 3, cx + cw - 3, cy + ch - 1, t.accent() & 0xFFFFFF);
                        g.fill(cx + 3, cy + ch - 3, cx + cw - 3, cy + ch - 1, 0xFF000000 | t.accent());
                    }
                }
                case 2 -> { // bottom: a dock where the icon under the cursor grows
                    if (chosen) g.fill(cx + 8, cy + ch - 1, cx + 12, cy + ch + 1, 0xFFFFFFFF);
                }
                default -> { // right: separate chips with a coloured edge
                    Ui.round(g, cx, cy, cx + cw, cy + ch, chosen ? 0xF0000000 | t.accent() : t.item());
                    g.fill(cx + cw - 3, cy + 2, cx + cw - 1, cy + ch - 2, chosen || over ? 0xFFFFFFFF : 0x50FFFFFF);
                }
            }
            ItemStack icon = sideIcon(i);
            float scale = vertical() ? 0.75f : dock == 2 && over ? 1.4f : 1f;
            float ix = vertical() ? cx + 2 : cx + 10 - 8 * scale;
            float iy = vertical() ? cy : dock == 2 && over ? cy - 6 : cy + 2;
            if (icon != null) smallIcon(g, icon, ix, iy, scale);
            else g.text(font, "+", cx + (vertical() ? 5 : 7), cy + (vertical() ? 2 : 6), t.text(), false);
            if (vertical()) {
                g.text(font, fit(Lang.t(sideLabel(i)), cw - 24), cx + 16, cy + 2, t.text(), false);
                if (isCustom(i)) g.text(font, "✕", cx + cw - 9, cy + 2, t.text(), false);
            } else if (isCustom(i) && over) {
                g.text(font, "✕", cx + cw - 6, cy, 0xFFFF7060, false);
            }
        }
        if (!vertical() && hovered >= 0) {
            String label = Lang.t(sideLabel(sideScroll + hovered));
            int[] c = cell(hovered);
            int lw = font.width(label) + 8;
            int lx = Math.clamp(c[0] + 10 - lw / 2, 2, Math.max(2, width - lw - 2));
            int ly = dock == 1 ? y + h + 2 : y - 16;
            Ui.round(g, lx, ly, lx + lw, ly + 12, 0xF0101420);
            g.text(font, label, lx + 4, ly + 2, 0xFFFFFFFF, false);
        }
    }

    private int dockAt(double x, double y) {
        double dx = (x - (left() + panelWidth() / 2.0)) / panelWidth();
        double dy = (y - (top() + panelHeight() / 2.0)) / panelHeight();
        if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? 0 : 3;
        return dy < 0 ? 1 : 2;
    }

    private int bottom() { return top() + panelHeight(); }
    private int sideWidth() { return panelWidth() >= 440 ? 130 : 110; }
    /** Right edge of the library window; the preview window starts after a gap. */
    int mainRight() { return right() - sideWidth() - 8; }
    private int gridLeft() { return left() + 8; }
    int columns() { return Math.max(1, (mainRight() - gridLeft() - 2) / 56); }
    int gridRows() { return Math.max(1, (panelHeight() - 48 - tabsHeight()) / 60); }
    int tileX(int i) { return gridLeft() + i % columns() * 56; }
    int tileY(int i) { return top() + 28 + tabsHeight() + i / columns() * 60; }

    private String[] tabs() {
        if (cross) return CrosshairPane.FILTERS;
        return category == 4 ? ITEM_TABS : NO_TABS;
    }

    private String[] laidOut;
    private int[][] layout;

    /** Tabs wrap onto new lines; returns x, y (relative to the window) and width of one tab. */
    private int[] tabBox(int index) {
        String[] tabs = tabs();
        if (laidOut != tabs) {
            laidOut = tabs;
            layout = new int[tabs.length][];
            int x = 0, y = 28;
            for (int i = 0; i < tabs.length; i++) {
                int w = font.width(Lang.t(tabs[i])) + 10;
                if (x + w > mainRight() - gridLeft() - 4) {
                    x = 0;
                    y += 15;
                }
                layout[i] = new int[] {x, y, w};
                x += w + 3;
            }
        }
        return layout[index];
    }

    private int tabsHeight() {
        if (tabs().length == 0) return 0;
        return tabBox(tabs().length - 1)[1] - 28 + 17;
    }

    private int pickerWidth() { return Math.min(width - 8, 560); }
    private int pickerHeight() { return Math.min(height - 8, 310); }
    private int cardW() { return (pickerWidth() - 26) / 4 - 2; }
    private int cardH() { return (pickerHeight() - 70) / 2; }
    private int pickX(int i) { return (width - pickerWidth()) / 2 + 14 + i % 4 * (cardW() + 2); }
    private int pickY(int i) { return (height - pickerHeight()) / 2 + 38 + i / 4 * (cardH() + 6); }

    private void drawPicker(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0x90000000);
        int w = pickerWidth(), h = pickerHeight(), x = (width - w) / 2, y = (height - h) / 2;
        Ui.round(g, x - 1, y - 1, x + w + 1, y + h + 1, ThemeArt.RIM[theme()]);
        Art.panel(g, x, y, x + w, y + h, theme());
        g.pose().pushMatrix();
        g.pose().translate(x + 14, y + 12);
        g.pose().scale(1.5f, 1.5f);
        g.text(font, Lang.t("Выберите тему"), 0, 0, 0xFFFFFFFF, true);
        g.pose().popMatrix();
        g.text(font, "✕", x + w - 18, y + 12, 0xFFFFFFFF, false);
        for (int i = 0; i < THEMES.length; i++) {
            int cx = pickX(i), cy = pickY(i), cw = cardW(), ch = cardH();
            boolean over = in(mouseX, mouseY, cx, cy, cx + cw, ch);
            if (over) cy -= 3;
            if (i == theme() || over) Ui.glow(g, cx, cy, cx + cw, cy + ch, i == theme() ? 0x3DD26A : 0xFFFFFF);
            Ui.round(g, cx - 1, cy - 1, cx + cw + 1, cy + ch + 1,
                    i == theme() ? 0xFF3DD26A : over ? 0xFFFFFFFF : 0x60FFFFFF);
            // each card is a live preview of the theme itself
            Art.panel(g, cx, cy, cx + cw, cy + ch, i);
            if (Particles.handles(i)) Particles.draw(g, i, cx, cy, cx + cw, cy + ch);
            else Ui.scenery(g, i, cx, cy, cx + cw, cy + ch);
            String name = Lang.t(THEMES[i].name());
            Ui.round(g, cx + 6, cy + ch - 22, cx + cw - 6, cy + ch - 6, 0xB0000000);
            centered(g, name, cx + cw / 2, cy + ch - 18, cw - 14, 0xFFFFFFFF);
        }
        g.text(font, Lang.t("Активная: " + THEMES[theme()].name()), x + 14, y + h - 18, 0xFFFFFFFF, false);
        g.text(font, Lang.t("Сбросить тему"), x + w - 14 - font.width(Lang.t("Сбросить тему")), y + h - 18,
                0xFFB8C4D8, false);
    }

    private void clickPicker(double mx, double my) {
        int w = pickerWidth(), h = pickerHeight(), x = (width - w) / 2, y = (height - h) / 2;
        for (int i = 0; i < THEMES.length; i++) {
            if (in(mx, my, pickX(i), pickY(i), pickX(i) + cardW(), cardH())) {
                config.theme = i;
                config.save();
                return;
            }
        }
        if (in(mx, my, x + w - 110, y + h - 22, x + w - 8, 16)) {
            config.theme = 0;
            config.save();
        } else if (in(mx, my, x + w - 24, y + 6, x + w - 6, 20) || !in(mx, my, x, y, x + w, h)) {
            picking = false;
        }
    }

    private int sideCount() { return CATEGORIES.length + config.categories.size() + 2; }
    private int crosshairRow() { return sideCount() - 2; }

    private String categoryName(int i) {
        return i < CATEGORIES.length ? CATEGORIES[i] : config.categories.get(i - CATEGORIES.length);
    }

    private String sideLabel(int i) {
        if (i == crosshairRow()) return "Прицелы";
        return i == sideCount() - 1 ? "Категория" : categoryName(i);
    }

    private ItemStack sideIcon(int i) {
        if (i < CATEGORIES.length) return icons[i];
        if (i == crosshairRow()) return icons[icons.length - 1];
        return i == sideCount() - 1 ? null : customIcon;
    }

    private boolean isCustom(int i) {
        return i >= CATEGORIES.length && i < crosshairRow();
    }

    private void deleteCategory(int index) {
        for (Config.Entry e : config.packs) {
            if (e.category == index) e.category = 4;
            else if (e.category > index) e.category--;
        }
        config.categories.remove(index - CATEGORIES.length);
        config.save();
        category = 4;
        tab = "";
        scroll = 0;
        status = "Категория удалена, паки в «Предметах»";
    }

    private List<Config.Entry> shownCache = List.of();
    private int shownSelected;
    private int selectedTotal;
    private int cacheVersion = -1;
    private int cacheCategory;
    private String cacheTab = "";

    private List<Config.Entry> shown() {
        // "Items" has no "all" tab, so the first tab is open by default
        if (!cross && category == 4 && tab.isEmpty()) tab = ITEM_TABS[0];
        if (cacheVersion != config.version || cacheCategory != category || !cacheTab.equals(tab)) {
            cacheVersion = config.version;
            cacheCategory = category;
            cacheTab = tab;
            shownCache = config.packs.stream()
                    .filter(e -> e.category == category && (tab.isEmpty() || tab.equals(e.sub)
                            || tab.equals(ITEM_TABS[0]) && (e.sub == null || e.sub.isEmpty()))).toList();
            shownSelected = (int) shownCache.stream().filter(e -> e.selected).count();
            selectedTotal = (int) config.packs.stream().filter(e -> e.selected).count();
        }
        return shownCache;
    }

    /** Trimmed text is measured once per width, not every frame. */
    private final Map<Integer, Map<String, String>> trimmed = new HashMap<>();

    private String fit(String text, int max) {
        Map<String, String> byText = trimmed.computeIfAbsent(max, k -> new HashMap<>());
        String result = byText.get(text);
        if (result == null) {
            result = font.plainSubstrByWidth(text, max);
            byText.put(text, result);
        }
        return result;
    }

    int theme() {
        return Math.floorMod(config.theme, THEMES.length);
    }

    static boolean in(double x, double y, int x1, int y1, int x2, int h) {
        return x >= x1 && x < x2 && y >= y1 && y < y1 + h;
    }

    void centered(GuiGraphicsExtractor g, String text, int cx, int y, int max, int color) {
        String cut = fit(text, max);
        g.text(font, cut, cx - font.width(cut) / 2, y, color, false);
    }

    void button(GuiGraphicsExtractor g, int x1, int y1, int x2, int h, int color, String label) {
        boolean over = in(mouseX, mouseY, x1, y1, x2, h);
        boolean down = Util.getMillis() - pressedAt < 140 && in(pressX, pressY, x1, y1, x2, h);
        int sink = down ? 1 : 0;
        if (over && !down) Ui.glow(g, x1, y1, x2, y1 + h, color & 0xFFFFFF);
        Ui.round(g, x1 - 1, y1 - 1 + sink, x2 + 1, y1 + h + 1 - sink, ThemeArt.RIM[theme()]);
        Ui.round(g, x1, y1 + sink, x2, y1 + h - sink, 0xF0222838);
        Ui.round(g, x1, y1 + sink, x2, y1 + h - sink, color);
        Ui.round(g, x1 + 2, y1 + 1 + sink, x2 - 2, y1 + h / 2, 0x20FFFFFF);
        if (over) ThemeArt.sheen(g, x1, y1 + sink, x2, y1 + h - sink);
        centered(g, Lang.t(label), (x1 + x2) / 2, y1 + (h - 8) / 2 + sink, x2 - x1 - 4, 0xFFFFFFFF);
    }

    private void window(GuiGraphicsExtractor g, int x1, int x2) {
        Theme t = THEMES[theme()];
        for (int i = 6; i >= 2; i -= 2) {
            Ui.round(g, x1 - i + 2, top() - i + 5, x2 + i + 2, bottom() + i + 3, 0x18000000);
        }
        Ui.glow(g, x1, top(), x2, bottom(), ThemeArt.RIM[theme()] & 0xFFFFFF);
        Ui.round(g, x1 - 1, top() - 1, x2 + 1, bottom() + 1, ThemeArt.RIM[theme()]);
        Art.panel(g, x1, top(), x2, bottom(), theme());
        ThemeArt.dress(g, theme(), x1, top(), x2, bottom());
        Ui.scenery(g, theme(), x1, top(), x2, bottom());
        Ui.round(g, x1 + 4, top() + 1, x2 - 4, top() + 14, 0x0CFFFFFF);
        Ui.decor(g, theme(), x1, top(), x2, bottom());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        shown();
        animate();
        super.extractRenderState(g, mouseX, mouseY, delta);
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (closing != 0 && Ui.ease(closing, 160) >= 1) {
            minecraft.gui.setScreen(null);
            return;
        }
        ThemeArt.use(theme());
        Theme t = THEMES[theme()];
        Backdrop.draw(g, width, height, closing == 0 ? Ui.ease(opened, 300) : 1 - Ui.ease(closing, 160));
        window(g, left(), right());
        g.fill(mainRight() + 10, top() + 8, mainRight() + 11, bottom() - 8, 0x80FFFFFF);
        if (picking) {
            drawPicker(g);
            return;
        }
        for (int i = 0; i < tabs().length; i++) {
            int[] r = tabBox(i);
            int bx = gridLeft() + r[0], by = top() + r[1], bw = r[2];
            boolean active = tab.equals(tabs()[i]) || i == 0 && tab.isEmpty();
            if (active) Ui.glow(g, bx, by, bx + bw, by + 13, ThemeArt.RIM[theme()] & 0xFFFFFF);
            Ui.round(g, bx - 1, by - 1, bx + bw + 1, by + 14, active ? 0xFFFFFFFF : ThemeArt.RIM[theme()]);
            Ui.round(g, bx, by, bx + bw, by + 13, active ? t.accent() : t.panel());
            if (in(mouseX, mouseY, bx, by, bx + bw, 13)) Ui.round(g, bx, by, bx + bw, by + 13, 0x30FFFFFF);
            g.text(font, Lang.t(tabs()[i]), bx + 5, by + 3, t.text(), false);
        }

        // title pill: hold it to move everything
        Ui.round(g, left() + 5, top() + 4, left() + 75, top() + 22, 0x60FFFFFF);
        Ui.round(g, left() + 6, top() + 5, left() + 74, top() + 21, 0xF0222838);
        g.text(font, Lang.t("Мои паки"), left() + 16, top() + 9, 0xFFFFFFFF, false);
        button(g, left() + 79, top() + 5, left() + 95, 16, t.item(), "◐");
        button(g, left() + 99, top() + 5, left() + 115, 16, t.item(), "⚙");

        search.visible = cross;
        if (cross) {
            search.setX(left() + 119);
            search.setY(top() + 5);
            search.setWidth(Math.max(60, Math.min(150, mainRight() - left() - 118)));
            search.extractRenderState(g, mouseX, mouseY, delta);
            pane.draw(g, t, mouseX, mouseY);
        } else {
        List<Config.Entry> list = shown();
        int page = columns() * gridRows();
        Config.Entry flying = null;
        // tile 0 is the vanilla look, then the packs, then the "add" tile
        for (int i = 0; i < page && scroll * columns() + i <= list.size() + 1; i++) {
            int index = scroll * columns() + i;
            int rise = Math.round((1 - Ui.ease(switched + i * 20L, 220)) * 10);
            int x = tileX(i), y = tileY(i) + rise;
            boolean over = dragEntry == null && in(mouseX, mouseY, x, tileY(i), x + 52, 56);
            if (index == list.size() + 1) {
                for (int d = 4; d < 48; d += 8) {
                    g.fill(x + d, y, x + d + 4, y + 1, t.text());
                    g.fill(x + d, y + 55, x + d + 4, y + 56, t.text());
                    g.fill(x, y + d, x + 1, y + d + 4, t.text());
                    g.fill(x + 51, y + d, x + 52, y + d + 4, t.text());
                }
                if (over) Ui.round(g, x, y, x + 52, y + 56, t.item());
                centered(g, Lang.t("+ Свой"), x + 26, y + 24, 48, t.text());
                continue;
            }
            if (index == 0) {
                tile(g, t, null, x, y, over);
                continue;
            }
            Config.Entry e = list.get(index - 1);
            // every pack glides from where it was to its new cell
            float[] at = places.computeIfAbsent(e, k -> new float[] {x - gridLeft(), y - top()});
            at[0] += (x - gridLeft() - at[0]) * 0.3f;
            at[1] += (y - top() - at[1]) * 0.3f;
            if (dragging && e == dragEntry) {
                flying = e;
                Ui.round(g, x, tileY(i), x + 52, tileY(i) + 56, 0x30FFFFFF);
                continue;
            }
            tile(g, t, e, gridLeft() + Math.round(at[0]), top() + Math.round(at[1]), over);
        }
        if (flying != null) {
            int x = mouseX - 26, y = mouseY - 28;
            Ui.glow(g, x, y, x + 52, y + 56, 0xFFFFFF);
            tile(g, t, flying, x, y, false);
            places.put(flying, new float[] {x - gridLeft(), y - top()});
        }
        int rows = (list.size() + 2 + columns() - 1) / columns();
        if (rows > gridRows()) {
            int y1 = tileY(0), track = gridRows() * 60 - 4;
            int thumb = Math.max(12, track * gridRows() / rows);
            int y = y1 + (track - thumb) * Math.min(scroll, rows - gridRows()) / (rows - gridRows());
            g.fill(mainRight() - 4, y1, mainRight() - 2, y1 + track, 0x30FFFFFF);
            g.fill(mainRight() - 4, y, mainRight() - 2, y + thumb, 0xD0FFFFFF);
        }
        }
        g.text(font, font.plainSubstrByWidth(Lang.t(status), mainRight() - gridLeft() - 4), gridLeft(), bottom() - 19, t.text(), false);

        if (!cross) preview(g, t);
        headerButtons(g, t);
        drawSide(g, t);
        logo(g);
        ThemeArt.transition(g, left(), top(), right(), bottom());
        button(g, left() + 4, bottom() + 5, left() + 64, 16, t.item(), "‹ Назад");
        button(g, right() - 172, bottom() + 5, right() - 108, 16, t.item(), "Сбросить");
        button(g, right() - 102, bottom() + 5, right() - 4, 16, t.accent(), "Применить");
        button(g, left() + 70, bottom() + 5, left() + 170, 16, t.item(), "Мод для друга");

        if (notifiedAt != 0 && Util.getMillis() - notifiedAt < 8000) {
            String note = Lang.t(notice);
            int w = font.width(note) + 20;
            int x = mainRight() - 4 - w;
            int drop = Math.round((1 - Ui.ease(notifiedAt, 250)) * -20);
            Ui.round(g, x, top() + 6 + drop, x + w, top() + 24 + drop, 0xF02E9E4F);
            g.text(font, note, x + 10, top() + 11 + drop, 0xFFFFFFFF, false);
        }
    }

    private void tile(GuiGraphicsExtractor g, Theme t, Config.Entry e, int x, int y, boolean over) {
        boolean active = e == null ? shownSelected == 0 : e.selected;
        if (over) y -= 1;
        if (active) Ui.glow(g, x, y, x + 52, y + 56, t.accent() & 0xFFFFFF);
        else if (over) Ui.glow(g, x, y, x + 52, y + 56, 0xFFFFFF);
        Ui.round(g, x - 1, y - 1, x + 53, y + 57, active ? 0xFFFFFFFF : ThemeArt.RIM[theme()]);
        Ui.round(g, x, y, x + 52, y + 56, active ? t.panel() : t.item());
        if (active) Ui.round(g, x, y, x + 52, y + 56, t.accent() & 0x90FFFFFF);
        if (over) ThemeArt.sheen(g, x, y, x + 52, y + 56);
        if (e == null) {
            ItemStack icon = category < CATEGORIES.length ? icons[category] : customIcon;
            g.pose().pushMatrix();
            g.pose().translate(x + 10, y + 8);
            g.pose().scale(2f, 2f);
            g.item(icon, 0, 0);
            g.pose().popMatrix();
            centered(g, Lang.t("Стандарт"), x + 26, y + 45, 50, t.text());
        } else {
            Previews.Preview p = Previews.get(e.file, e.category);
            if (p.icon() != null) {
                icon(g, p, x + 10, y + 8);
            } else {
                centered(g, "?", x + 26, y + 20, 48, t.text());
            }
            centered(g, title(e), x + 26, y + 45, 48, t.text());
        }
        if (active) g.text(font, "✔", x + 43, y + 2, 0xFFFFFFFF, false);
        if (over && e != null) {
            Ui.round(g, x, y, x + 52, y + 12, 0xC0000000);
            g.text(font, "⇄", x + 3, y + 2, 0xFFFFFFFF, false);
            g.text(font, "◀", x + 23, y + 2, 0xFFFFFFFF, false);
            g.text(font, "✕", x + 43, y + 2, 0xFFFFFFFF, false);
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double x = event.x(), y = event.y();
        if (movingSide) return true;
        if (movingWindow) {
            int roomX = Math.max(0, (width - blockWidth()) / 2);
            int roomY = Math.max(0, (height - blockHeight()) / 2);
            config.offsetX = Math.clamp((int) (x - grabX), -roomX, roomX);
            config.offsetY = Math.clamp((int) (y - grabY), -roomY, roomY);
            return true;
        }
        if (dragEntry != null) {
            if (Math.abs(x - pressX) + Math.abs(y - pressY) > 4) dragging = true;
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (movingSide) {
            movingSide = false;
            config.dock = dockAt(event.x(), event.y());
            status = "Категории " + DOCKS[dock()];
            config.save();
            return true;
        }
        if (movingWindow) {
            movingWindow = false;
            config.save();
            return true;
        }
        if (dragEntry == null) return super.mouseReleased(event);
        Config.Entry e = dragEntry;
        dragEntry = null;
        if (dragging) {
            dragging = false;
            drop(e, event.x(), event.y());
        } else {
            e.selected = !e.selected;
            if (e.selected) exclusive(e);
            focus = e;
        }
        config.save();
        return true;
    }

    /** Onto a category or tab moves the pack there, onto another tile reorders. */
    private void drop(Config.Entry e, double x, double y) {
        int to0 = categoryAt(x, y);
        if (to0 >= 0 && to0 < crosshairRow()) {
            e.category = to0;
            e.sub = "";
            status = "Перенесён: " + categoryName(to0);
            return;
        }
        for (int i = 0; i < tabs().length; i++) {
            int[] r = tabBox(i);
            int bx = gridLeft() + r[0];
            if (in(x, y, bx, top() + r[1], bx + r[2], 13)) {
                e.sub = tabs()[i];
                status = "Перенесён: " + tabs()[i];
                return;
            }
        }
        List<Config.Entry> list = shown();
        for (int i = 0; i < columns() * gridRows() && scroll * columns() + i <= list.size() + 1; i++) {
            if (!in(x, y, tileX(i), tileY(i), tileX(i) + 52, 56)) continue;
            int index = Math.clamp(scroll * columns() + i - 1, 0, list.size() - 1);
            Config.Entry target = list.get(index);
            if (target == e) return;
            int to = config.packs.indexOf(target);
            config.packs.remove(e);
            config.packs.add(to, e);
            status = "Порядок изменён: дальше в списке — выше приоритет";
            return;
        }
    }

    void studioSaved(String file, int target) {
        Config.Entry entry = config.packs.stream().filter(e -> e.file.equals(file)).findFirst().orElse(null);
        if (entry == null) {
            entry = new Config.Entry(file, target);
            config.packs.add(entry);
        }
        entry.selected = true;
        exclusive(entry);
        focus = entry;
        category = target;
        cross = false;
        tab = "";
        Previews.forget(file);
        boolean already = config.applied.contains(entry.id());
        apply(config.packs.stream().filter(e -> e.selected).map(Config.Entry::id).toList());
        // the pack list did not change, so ask for the new texture ourselves
        if (already) minecraft.reloadResourcePacks();
    }

    /** Removes a drawing made in the studio, so the vanilla texture comes back. */
    void studioRemoved(String file) {
        config.packs.removeIf(e -> e.file.equals(file));
        focus = null;
        cross = false;
        Previews.forget(file);
        Path folder = minecraft.getResourcePackDirectory().resolve(file);
        if (Files.exists(folder)) {
            try (var walk = Files.walk(folder)) {
                for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            } catch (IOException e) {
                status = "Не удалось удалить рисунок";
                return;
            }
        }
        apply(config.packs.stream().filter(e -> e.selected).map(Config.Entry::id).toList());
    }

    /** Slanted two-colour title with a pulsing four-point star. */
    private void logo(GuiGraphicsExtractor g) {
        String first = "§l§oAURORA ", second = "§l§oPACK";
        int firstWidth = font.width(first);
        int total = firstWidth + font.width(second) + 14;
        int accent = ThemeArt.RIM[theme()] | 0xFF000000;
        g.pose().pushMatrix();
        // centred over the window and the category panel together
        float centre = (Math.min(left(), sideX()) + Math.max(right(), sideX() + sideW())) / 2f;
        g.pose().translate(centre - total * 1.5f, top() - (dock() == 1 ? 30 : 0) - 33);
        g.pose().scale(3f, 3f);
        // star
        int size = 4 + (int) (Util.getMillis() / 500 % 2);
        for (int d = -size; d <= size; d++) {
            int half = (size - Math.abs(d)) / 3;
            g.fill(4 - half, 4 + d, 5 + half, 5 + d, accent);
            g.fill(4 + d, 4 - half, 5 + d, 5 + half, accent);
        }
        g.fill(3, 3, 6, 6, 0xFFFFFFFF);
        for (int d = 1; d >= -1; d -= 2) {
            g.text(font, first, 14 + d, 1, 0xA0000000, false);
            g.text(font, second, 14 + firstWidth + d, 1, 0xA0000000, false);
        }
        g.text(font, first, 14, 0, 0xFFF4F6FF, true);
        g.text(font, second, 14 + firstWidth, 0, accent, true);
        g.pose().popMatrix();
    }

    private void headerButtons(GuiGraphicsExtractor g, Theme t) {
        int x2 = right() - 6;
        button(g, mainRight() + 14, bottom() - 20, x2, 14, t.item(), "✎ Студия");
        button(g, x2 - 34, top() + 4, x2 - 18, 14, t.item(), "⇪");
        button(g, x2 - 16, top() + 4, x2, 14, t.item(), "⌨");
    }

    private static void icon(GuiGraphicsExtractor g, Previews.Preview p, int x, int y) {
        int sheetHeight = Math.max(32, 32 * p.height() / Math.max(1, p.width()));
        g.blit(RenderPipelines.GUI_TEXTURED, p.icon(), x, y, 0, 0, 32, 32, 32, sheetHeight);
    }

    private static String title(Config.Entry e) {
        return e.file.toLowerCase(Locale.ROOT).endsWith(".zip") ? e.file.substring(0, e.file.length() - 4) : e.file;
    }

    /** Right window: the player, the pack clicked last and the two main buttons. */
    private void preview(GuiGraphicsExtractor g, Theme t) {
        int x1 = mainRight() + 14, x2 = right() - 6, cx = (x1 + x2) / 2;
        g.text(font, Lang.t("Выбрано: ") + selectedTotal, x1, top() + 8, t.text(), false);
        int modelBottom = top() + 20 + (panelHeight() - 20) / 2;
        Ui.round(g, x1, top() + 20, x2, modelBottom, t.item());
        if (minecraft.player != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, top() + 22, x2, modelBottom - 2,
                    (modelBottom - top() - 20) * 2 / 5, 0.0625F, mouseX, mouseY, minecraft.player);
        }
        if (focus != null && config.packs.contains(focus)) {
            Previews.Preview p = Previews.get(focus.file, focus.category);
            int y = modelBottom + 4;
            if (p.icon() != null && bottom() - y > 90) {
                icon(g, p, cx - 16, y);
                y += 36;
            }
            centered(g, title(focus), cx, y, x2 - x1, t.text());
            if (y + 22 < bottom() - 44) centered(g, p.description(), cx, y + 11, x2 - x1, t.text() & 0xB0FFFFFF);
        }
    }

    @Override
    protected void init() {
        // the window may have been resized
        laidOut = null;
        for (int i = config.packs.size() - 1; i >= 0; i--) {
            if (config.packs.get(i).selected) exclusive(config.packs.get(i));
        }
        config.save();
        if (pane == null) pane = new CrosshairPane(this, config);
        search = new EditBox(font, 0, 0, 150, 16, Component.literal("Поиск"));
        search.setMaxLength(32);
        search.setValue(pane.query);
        search.setHint(Component.literal(Lang.t("Поиск прицела")));
        search.setResponder(value -> {
            pane.query = value;
            scroll = 0;
        });
        search.visible = cross;
        addWidget(search);
        if (cross) pane.open();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        pressedAt = Util.getMillis();
        pressX = x;
        pressY = y;
        if (picking) {
            clickPicker(x, y);
            return true;
        }
        boolean grip = vertical() ? in(x, y, sideX(), sideY(), sideX() + sideW(), 16)
                : in(x, y, sideX(), sideY(), sideX() + 18, 24);
        if (grip) {
            movingSide = true;
            return true;
        }
        if (in(x, y, left() + 6, top() + 4, left() + 76, 18)) {
            movingWindow = true;
            grabX = x - config.offsetX;
            grabY = y - config.offsetY;
            return true;
        }
        if (in(x, y, left() + 99, top() + 5, left() + 115, 16)) {
            minecraft.gui.setScreen(new SettingsScreen(config, this));
            return true;
        }
        if (in(x, y, left() + 79, top() + 5, left() + 95, 16)) {
            picking = true;
            return true;
        }
        for (int i = 0; i < tabs().length; i++) {
            int[] r = tabBox(i);
            int bx = gridLeft() + r[0];
            if (!in(x, y, bx, top() + r[1], bx + r[2], 13)) continue;
            String name = i == 0 && cross ? "" : tabs()[i];
            if (moving != null) {
                moving.category = category;
                moving.sub = name;
                moving = null;
                config.save();
                status = "Перенесён: " + tabs()[i];
            }
            tab = name;
            scroll = 0;
            switched = Util.getMillis();
            return true;
        }
        int picked = categoryAt(x, y);
        if (picked >= 0) {
            int[] c = cell(picked - sideScroll);
            boolean onCross = x >= c[0] + c[2] - 10 && (vertical() || y < c[1] + 9);
            if (picked == crosshairRow()) {
                moving = null;
                cross = true;
                tab = "";
                scroll = 0;
                pane.open();
                status = "Клик: предпросмотр, двойной клик: применить";
            } else if (picked == sideCount() - 1) {
                moving = null;
                minecraft.gui.setScreen(new NameScreen(config, this));
            } else if (isCustom(picked) && onCross) {
                moving = null;
                deleteCategory(picked);
            } else {
                if (moving != null) {
                    moving.category = picked;
                    moving.sub = "";
                    moving = null;
                    config.save();
                    status = "Перенесён: " + categoryName(picked);
                }
                cross = false;
                setFocused(null);
                category = picked;
                tab = "";
                scroll = 0;
                switched = Util.getMillis();
            }
            return true;
        }
        if (in(x, y, mainRight() + 14, bottom() - 20, right() - 6, 14)) {
            minecraft.gui.setScreen(new StudioScreen(this, category));
            return true;
        }
        if (cross && pane.click(x, y, doubleClick)) return true;
        List<Config.Entry> list = cross ? List.of() : shown();
        int page = cross ? 0 : columns() * gridRows();
        for (int i = 0; i < page && scroll * columns() + i <= list.size() + 1; i++) {
            int tx = tileX(i), ty = tileY(i);
            if (!in(x, y, tx, ty, tx + 52, 56)) continue;
            int index = scroll * columns() + i;
            if (index == list.size() + 1) {
                scan();
                return true;
            }
            if (index == 0) {
                list.forEach(p -> p.selected = false);
                focus = null;
                config.save();
                status = "Стандартный вид: нажмите «Применить»";
                return true;
            }
            Config.Entry e = list.get(index - 1);
            boolean controls = y < ty + 13;
            if (controls && x >= tx + 38) {
                config.packs.remove(e);
                moving = null;
                status = "Убран из библиотеки. Файл сохранён";
            } else if (controls && x < tx + 16) {
                moving = e;
                status = "Выберите категорию слева";
                return true;
            } else if (controls && x >= tx + 18 && x < tx + 34) {
                moveUp(list, index - 1);
            } else {
                // selected on release, unless the tile gets dragged
                dragEntry = e;
                return true;
            }
            config.save();
            return true;
        }
        int x1 = mainRight() + 14, x2 = right() - 6;
        if (in(x, y, x2 - 16, top() + 4, x2, 14)) {
            minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options));
            return true;
        }
        if (in(x, y, x2 - 34, top() + 4, x2 - 18, 14)) {
            share();
            return true;
        }
        if (in(x, y, left() + 70, bottom() + 5, left() + 170, 16)) {
            share();
            return true;
        }
        if (in(x, y, left() + 4, bottom() + 5, left() + 64, 16)) {
            onClose();
            return true;
        }
        if (in(x, y, right() - 102, bottom() + 5, right() - 4, 16)) {
            if (cross) pane.apply();
            else apply(config.packs.stream().filter(e -> e.selected).map(Config.Entry::id).toList());
        } else if (in(x, y, right() - 172, bottom() + 5, right() - 108, 16)) {
            if (cross) {
                pane.reset();
            } else {
                config.packs.forEach(e -> e.selected = false);
                apply(List.of());
            }
        } else {
            return super.mouseClicked(event, doubleClick);
        }
        return true;
    }

    private boolean sharing;

    private void share() {
        if (sharing) return;
        sharing = true;
        status = "Собираю мод для друга…";
        String json = new Gson().toJson(config);
        CompletableFuture.supplyAsync(() -> {
            try {
                return "Паков внутри: " + Share.export(json) + ". Отправь другу " + Share.FILE;
            } catch (IOException | RuntimeException e) {
                LoggerFactory.getLogger("rpm").error("Export failed", e);
                return "Не удалось создать файл";
            }
        }, Util.ioPool()).thenAcceptAsync(result -> {
            sharing = false;
            status = result;
            notice = result;
            notifiedAt = Util.getMillis();
            // explain where the new file is and what to do with it
            if (closing == 0) minecraft.gui.setScreen(new FriendScreen(this));
        }, minecraft);
    }

    /** Lower in the list means higher priority in game. */
    private void moveUp(List<Config.Entry> list, int index) {
        if (index == 0) return;
        int a = config.packs.indexOf(list.get(index));
        int b = config.packs.indexOf(list.get(index - 1));
        java.util.Collections.swap(config.packs, a, b);
    }

    /** Talismans, swords, maces, items and apple skins: single pictures that can always be swapped. */
    private static final List<Integer> ITEM_CATEGORIES = List.of(0, 2, 3, 4, 9);

    /** Leaves only this pack selected among those that change the same thing. */
    private void exclusive(Config.Entry chosen) {
        for (Config.Entry other : config.packs) {
            if (other == chosen || !other.selected || other.category != chosen.category) continue;
            // "Items" holds different things: apple and pearl may be on together
            if (chosen.category == 4 && different(chosen, other)) continue;
            other.selected = false;
        }
    }

    private static boolean different(Config.Entry a, Config.Entry b) {
        java.util.Set<String> mine = InstantSword.items(a.file);
        java.util.Set<String> theirs = InstantSword.items(b.file);
        if (mine.isEmpty() || theirs.isEmpty()) return !java.util.Objects.equals(a.sub, b.sub);
        return java.util.Collections.disjoint(mine, theirs);
    }

    private void apply(List<String> wanted) {
        // packs that only redraw items are painted in place instead of being loaded
        List<String> chosen = new ArrayList<>(wanted);
        List<String> instant = new ArrayList<>();
        for (Config.Entry e : config.packs) {
            if (chosen.contains(e.id()) && InstantSword.supports(e.file,
                    config.alwaysFast && ITEM_CATEGORIES.contains(e.category))) {
                chosen.remove(e.id());
                instant.add(e.file);
            }
        }
        boolean instantChanged = !instant.isEmpty() || !config.instant.isEmpty();
        config.instant = instant;
        PackRepository repo = minecraft.getResourcePackRepository();
        repo.reload();
        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        selected.removeAll(config.applied);
        selected.removeAll(chosen);
        List<String> available = chosen.stream().filter(repo::isAvailable).toList();
        selected.addAll(available);
        config.applied = new ArrayList<>(available);
        config.save();
        status = available.size() == chosen.size() ? "Применено паков: " + available.size() : "Часть файлов не найдена";
        notice = chosen.isEmpty() ? "✔ Паки сброшены" : "✔ " + status;
        notifiedAt = available.size() == chosen.size() ? Util.getMillis() : 0;
        // the loading screen itself is hidden by the Remove Reloading Screen mod
        if (!FabricLoader.getInstance().isModLoaded("rrls")) {
            status = "Чтобы убрать экран загрузки, поставь мод rrls";
        }
        repo.setSelected(selected);
        minecraft.options.updateResourcePacks(repo);
        if (instantChanged) {
            if (!InstantSword.use(instant)) {
                status = "Мгновенная смена не сработала";
            } else if (chosen.isEmpty()) {
                status = "Сменено без загрузки";
            } else {
                status = "Паков с обычной загрузкой: " + chosen.size();
            }
            notice = "✔ " + status;
            notifiedAt = Util.getMillis();
        }
    }

    /** Adds packs from the resourcepacks folder that are not in the library yet to the open category. */
    private void scan() {
        int added = 0;
        int skipped = 0;
        try (var files = Files.list(minecraft.getResourcePackDirectory())) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (config.packs.stream().anyMatch(e -> e.file.equals(name))) continue;
                if (isPack(file)) {
                    Config.Entry entry = new Config.Entry(name, category);
                    entry.sub = tab;
                    config.packs.add(entry);
                    added++;
                } else {
                    skipped++;
                }
            }
            config.save();
            status = "Найдено новых: " + added + ", не паки: " + skipped;
        } catch (IOException e) {
            status = "Не удалось открыть resourcepacks";
        }
    }

    static boolean isPack(Path file) {
        if (Files.isDirectory(file)) return Files.exists(file.resolve("pack.mcmeta"));
        if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) return false;
        try (ZipFile zip = new ZipFile(file.toFile())) {
            return zip.getEntry("pack.mcmeta") != null;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (cross) {
            pane.addFiles(files);
            return;
        }
        Path dir = minecraft.getResourcePackDirectory();
        int target = category;
        String targetTab = tab;
        status = "Импорт…";
        CompletableFuture.supplyAsync(() -> files.stream().map(f -> copy(f, dir)).filter(n -> n != null).toList(), Util.ioPool())
                .thenAcceptAsync(names -> {
                    for (String name : names) {
                        config.packs.removeIf(e -> e.file.equals(name));
                        Config.Entry entry = new Config.Entry(name, target);
                        entry.sub = targetTab;
                        config.packs.add(entry);
                    }
                    config.save();
                    status = "Добавлено: " + names.size() + " из " + files.size();
                }, minecraft);
    }

    /** Returns the file name, or null if this is not a resource pack ZIP or the copy failed. */
    static String copy(Path source, Path dir) {
        String name = source.getFileName().toString();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) return null;
        try (ZipFile zip = new ZipFile(source.toFile())) {
            if (zip.getEntry("pack.mcmeta") == null) return null;
            Path target = dir.resolve(name);
            if (!Files.exists(target)) Files.copy(source, target);
            return name;
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (in(x, y, sideX(), sideY(), sideX() + sideW(), sideH())) {
            sideScroll -= (int) Math.signum(dy);
            return true;
        }
        int tiles = cross ? pane.count() : shown().size() + 2;
        int max = Math.max(0, (tiles + columns() - 1) / columns() - gridRows());
        scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, max);
        return true;
    }

    @Override
    public void onClose() {
        if (closing == 0) closing = Util.getMillis();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
