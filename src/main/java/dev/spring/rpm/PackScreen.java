package dev.spring.rpm;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/**
 * The menu: title and navigation on top, categories on the left, cards in the middle, preview on the right.
 * Everything is laid out on a 960x540 canvas that is scaled to fit the window.
 */
public class PackScreen extends Screen {
    static final String[] CATEGORIES = {"Индикация", "Броня", "Мечи", "Булавы", "Предметы", "Big Items",
            "Fire", "Инвентарь"};
    private static final String[] ITEM_TABS = {"Чарки", "Гэплы", "Морковь", "Хорус", "Трапки", "Трезубец",
            "Перлы", "Опыт"};

    record Theme(String name, int panel, int item, int accent, int text) {}

    private static Theme theme(String name, int accent) {
        return new Theme(name, 0xD40B0B10, 0x14FFFFFF, accent, 0xFFFFFFFF);
    }

    // 0..7 are the seasons tab, 8..15 the custom tab
    static final Theme[] THEMES = {theme("Сияние", 0xFFB58CFF), theme("Зимняя", 0xFF9CD4FF),
            theme("Летняя", 0xFFB8F56A), theme("Мрамор", 0xFFD8D8D8), theme("Осенняя", 0xFFFFB84A),
            theme("Хэллоуин", 0xFFFF9A3C), theme("Весенняя", 0xFFFFA8D4), theme("Неоновая", 0xFF4FE8FF),
            theme("Жидкий хром", 0xFFFFFFFF), theme("Багровый", 0xFFFF6B7C), theme("Фиалковый", 0xFFC4A0FF),
            theme("Океан", 0xFF7FDCFF), theme("Изумруд", 0xFF8CF5BC), theme("Закат", 0xFFFFC080),
            theme("Золото", 0xFFFFD970), theme("Сакура", 0xFFFFC8E0)};
    static final int[] PANEL_BOTTOM = new int[THEMES.length];
    private static final int[] LOGO = {0xFFB58CFF, 0xFF6FC8FF, 0xFF8CE63C, 0xFF9A9AAA, 0xFFFF9A1A, 0xFFFF7A00,
            0xFFFF6FB4, 0xFF00E5FF, 0xFF8FA0C0, 0xFFFF4A5E, 0xFFB27CFF, 0xFF3FC8FF, 0xFF3FE89A, 0xFFFF9A4A,
            0xFFFFC83A, 0xFFFF8FC0};
    // how far each row of a corner is pulled in: the window, the boxes and the buttons
    private static final int[] WINDOW_CORNER = {34, 29, 25, 22, 19, 17, 15, 13, 11, 10, 8, 7, 6, 5, 4, 4, 3, 3, 2, 2, 1, 1, 1, 1, 1, 1};
    private int[] windowCorner = WINDOW_CORNER;
    private static final int[] BOX_CORNER = {19, 15, 12, 10, 8, 7, 5, 4, 3, 2, 2, 1, 1, 1, 1};
    private int[] boxCorner = BOX_CORNER;
    private static final int[] PILL_CORNER = {16, 12, 10, 8, 6, 5, 4, 3, 2, 2, 1, 1, 1, 1};
    private int[] pillCorner = PILL_CORNER;

    private static final int CATALOG = 0;
    private static final int FAVORITES = 1;
    private static final int CONFIGS = 2;
    private static final int SETTINGS = 3;
    private static final int ROWS = 19;

    private final Config config;
    private final ItemStack[] icons = Stream.of(Items.TOTEM_OF_UNDYING, Items.DIAMOND_CHESTPLATE,
            Items.DIAMOND_SWORD, Items.MACE, Items.STICK, Items.SHIELD, Items.FLINT_AND_STEEL,
            Items.CHEST).map(ItemStack::new).toArray(ItemStack[]::new);

    private int page = CATALOG;
    private boolean cross;
    private int category;
    String tab = "";
    int scroll;
    private int sideScroll;
    String status = "";
    private String notice = "";
    private long notifiedAt;
    private Config.Entry focus;
    private Config.Entry moving;
    /** Pack whose cross was pressed once. */
    private Config.Entry doomed;
    private Config.Entry dragEntry;
    private boolean dragging;
    private boolean picking;
    private int pickTab;
    private boolean sharing;
    private long closing;
    private long openedAt;
    private int shapedFor = 100;
    /** When the visible set of cards last changed, and which set it is. */
    private long cardsAt;
    private String cardsKey = "";
    private CrosshairPane pane;
    /** Slider being dragged: 0 opacity, 1 dimming, -1 none. */
    private int slider = -1;
    private int settingsTab;
    private List<Presets.Preset> presets = List.of();
    private int preset = -1;
    private boolean confirmDelete;
    /** Packs in the resourcepacks folder that are not in the library, for the settings page. */
    private List<String> found = List.of();
    private int addCategory;
    /** Set while a name is being typed. */
    private java.util.function.Consumer<String> naming;
    private String namingTitle = "";
    private EditBox nameBox;

    // canvas placement, recomputed every frame
    private float scale = 1;
    private float originX;
    private float originY;
    double mx;
    double my;
    private double pressX;
    private double pressY;

    public PackScreen(Config config) {
        super(Component.literal("Aurora Pack"));
        this.config = config;
        // added once at the end of the list, so a deleted section stays deleted
        if (!config.extraSections) {
            for (String name : EXTRA) {
                if (!config.categories.contains(name)) config.categories.add(name);
            }
            config.extraSections = true;
            config.save();
        }
    }

    private static final String[] EXTRA = {"Небо", "Вода", "Зелья", "ХотБар", "БоссБар", "Партиклы", "Звуки"};
    private final ItemStack[] extraIcons = Stream.of(Items.FEATHER, Items.WATER_BUCKET, Items.POTION,
            Items.ITEM_FRAME, Items.DRAGON_HEAD, Items.NETHER_STAR, Items.NOTE_BLOCK)
            .map(ItemStack::new).toArray(ItemStack[]::new);

    private ItemStack iconFor(int i) {
        if (i < CATEGORIES.length) return icons[Math.min(i, icons.length - 1)];
        int own = i - CATEGORIES.length;
        if (own < config.categories.size()) {
            int extra = java.util.Arrays.asList(EXTRA).indexOf(config.categories.get(own));
            if (extra >= 0) return extraIcons[extra];
        }
        return icons[icons.length - 1];
    }

    @Override
    protected void init() {
        if (pane == null) {
            pane = new CrosshairPane(this, config);
            picking = false;
        }
        for (int i = config.packs.size() - 1; i >= 0; i--) {
            if (config.packs.get(i).selected) exclusive(config.packs.get(i));
        }
        config.save();
        String typed = nameBox == null ? "" : nameBox.getValue();
        nameBox = new EditBox(font, 0, 0, 200, 20, Component.literal("name"));
        nameBox.setMaxLength(24);
        nameBox.setValue(typed);
        nameBox.visible = naming != null;
        addWidget(nameBox);
    }

    private void askName(String title, String initial, java.util.function.Consumer<String> done) {
        naming = done;
        namingTitle = title;
        nameBox.setValue(initial);
        nameBox.visible = true;
        setFocused(nameBox);
    }

    private void endName(boolean accept) {
        String value = nameBox.getValue().trim();
        java.util.function.Consumer<String> done = naming;
        if (accept && value.isEmpty()) return;
        naming = null;
        nameBox.visible = false;
        setFocused(null);
        if (accept) done.accept(value);
    }

    int themeIndex() { return Math.floorMod(config.theme, THEMES.length); }

    private Theme look() { return THEMES[themeIndex()]; }

    /* ---------- categories and lists ---------- */

    private int crosshairRow() { return CATEGORIES.length + config.categories.size(); }
    private int sideCount() { return crosshairRow() + 2; }

    private String categoryName(int i) {
        return i < CATEGORIES.length ? CATEGORIES[i] : config.categories.get(i - CATEGORIES.length);
    }

    private String sideLabel(int i) {
        if (i == crosshairRow()) return Lang.t("Прицелы");
        if (i > crosshairRow()) return Lang.t("+ Категория");
        return i < CATEGORIES.length ? Lang.t(CATEGORIES[i]) : categoryName(i);
    }

    private String[] tabs() {
        if (page != CATALOG) return new String[0];
        if (cross) return CrosshairPane.FILTERS;
        return category == 4 ? ITEM_TABS : new String[0];
    }

    /** Text typed into the search pill; empty shows everything. */
    private String query = "";

    private boolean found(Config.Entry e) {
        return e.file.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    private List<Config.Entry> shown() {
        if (!cross && category == 4 && tab.isEmpty()) tab = ITEM_TABS[0];
        if (page == FAVORITES) {
            return config.packs.stream().filter(e -> config.favorites.contains(e.file) && found(e)).toList();
        }
        return config.packs.stream()
                .filter(e -> e.category == category && (category != 4 || tab.equals(e.sub)
                        || tab.equals(ITEM_TABS[0]) && (e.sub == null || e.sub.isEmpty())))
                .filter(this::found)
                .toList();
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
    }

    /* ---------- cards: four in a row, three rows ---------- */

    private int cardTop() { return tabs().length == 0 ? 136 : 158; }
    private int cardHeight() { return tabs().length == 0 ? 110 : 104; }
    int[] card(int slot) {
        return new int[] {304 + slot % 5 * 118, cardTop() + slot / 5 * (cardHeight() + 7), 112, cardHeight()};
    }

    private int cardCount() {
        if (cross) return pane.count();
        return shown().size() + (page == CATALOG ? 2 : 0);
    }

    /** Card 0 is the vanilla look, the last one adds packs; favourites have neither. */
    private Config.Entry entryAt(List<Config.Entry> list, int index) {
        int i = page == CATALOG ? index - 1 : index;
        return i >= 0 && i < list.size() ? list.get(i) : null;
    }

    /* ---------- drawing ---------- */

    static boolean in(double x, double y, int x1, int y1, int w, int h) {
        return x >= x1 && x < x1 + w && y >= y1 && y < y1 + h;
    }

    private boolean over(int x, int y, int w, int h) {
        return in(mx, my, x, y, w, h);
    }

    void text(GuiGraphicsExtractor g, String value, float x, float y, float size, int color) {
        // white text takes the chosen text colour
        if ((color & 0xFFFFFF) == 0xFFFFFF) color = color & 0xFF000000 | config.textColor;
        g.pose().pushMatrix();
        // grow around the middle of the line, so labels stay level with their buttons
        g.pose().translate(x, y - 4 * size * (textScale() - 1));
        g.pose().scale(size * textScale(), size * textScale());
        g.text(font, styled(value), 0, 0, color, false);
        g.pose().popMatrix();
    }

    void centered(GuiGraphicsExtractor g, String value, float cx, float y, int max, float size, int color) {
        float real = size * textScale() * (config.bold ? 1.12f : 1);
        String cut = font.plainSubstrByWidth(value, (int) (max / real));
        text(g, cut, cx - font.width(styled(cut)) * size * textScale() / 2, y, size, color);
    }

    private float textScale() {
        return Math.clamp(config.textSize, 85, 115) / 100f;
    }

    private Component styled(String value) {
        return Component.literal(value).withStyle(style -> style.withBold(config.bold));
    }

    /** A thin rounded border with a glass fill. */
    void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
        Ui.corner = boxCorner;
        Ui.round(g, x, y, x + w, y + h, border);
        Ui.round(g, x + 1, y + 1, x + w - 1, y + h - 1, 0xB0000000 | config.cardColor);
        Ui.round(g, x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private static int ink(int fill) {
        int light = ((fill >> 16 & 0xFF) * 3 + (fill >> 8 & 0xFF) * 6 + (fill & 0xFF)) / 10;
        return light > 140 ? 0xFF101014 : 0xFFFFFFFF;
    }

    /** White pill with dark text when chosen, the look of the reference. */
    void pill(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean chosen) {
        boolean hover = over(x, y, w, h);
        if (chosen) Ui.glow(g, x, y, x + w, y + h, look().accent() & 0xFFFFFF);
        Ui.corner = pillCorner;
        Ui.round(g, x, y, x + w, y + h, chosen ? look().accent() : hover ? 0x50FFFFFF : 0x22FFFFFF);
        centered(g, label, x + w / 2f, y + (h - 8) / 2f + 0.5f, w - 6, 1, chosen ? ink(look().accent()) : 0xFFFFFFFF);
    }

    void icon(GuiGraphicsExtractor g, Previews.Preview p, int x, int y, int size) {
        int sheet = Math.max(size, size * p.height() / Math.max(1, p.width()));
        g.blit(RenderPipelines.GUI_TEXTURED, p.icon(), x, y, 0, 0, size, size, size, sheet);
    }

    private void item(GuiGraphicsExtractor g, ItemStack stack, float x, float y, float size) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 16f, size / 16f);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }

    private static Identifier picture(String folder, int theme) {
        return Identifier.fromNamespaceAndPath("rpm", "textures/" + folder + "/" + theme + ".png");
    }

    /** The theme picture fills the window itself, row by row where the corners are round. */
    void window(GuiGraphicsExtractor g) {
        int[] corner = windowCorner;
        Ui.corner = corner;
        int opacity = Math.clamp(config.opacity, 30, 100);
        int tint = opacity * 255 / 100 << 24 | 0xFFFFFF;
        // the light rim is a full rectangle, so it would whiten a see-through window
        if (opacity == 100) Ui.round(g, 53, 38, 907, 502, 0x60FFFFFF);
        if (themeIndex() == 0) {
            int alpha = 0xF0 * opacity / 100 << 24;
            boolean own = config.backColor != 0;
            Ui.gradient(g, 54, 39, 906, 501, alpha | (own ? config.backColor : 0x171033),
                    alpha | (own ? config.backColor : 0x07151C));
            aurora(g);
            return;
        }
        Identifier id = picture("full", themeIndex());
        for (int i = 0; i < corner.length; i++) {
            int inset = corner[i];
            for (int y : new int[] {39 + i, 500 - i}) {
                g.blit(RenderPipelines.GUI_TEXTURED, id, 54 + inset, y, inset, y - 39 + 9, 852 - inset * 2, 1,
                        852, 480, tint);
            }
        }
        int top = 39 + corner.length;
        g.blit(RenderPipelines.GUI_TEXTURED, id, 54, top, 0, top - 39 + 9, 852, 501 - corner.length - top, 852, 480, tint);
        Ui.round(g, 54, 39, 906, 501, 0x8C * opacity / 100 << 24 | 0x08090C);
    }

    /** Three slow ribbons of northern lights behind the content. */
    private void aurora(GuiGraphicsExtractor g) {
        if (!config.aurora) return;
        double time = Util.getMillis() / 2600.0;
        int[] tones = {0x8B5CF6, 0x2DD4BF, 0xD946EF};
        for (int r = 0; r < tones.length; r++) {
            for (int x = 90; x < 870; x += 6) {
                double fade = Math.sin(Math.PI * (x - 90) / 780.0);
                int top = (int) (70 + r * 55 + Math.sin(x / 95.0 + time + r * 2) * 26
                        + Math.sin(x / 41.0 - time * 0.7) * 9);
                int height = (int) (70 + Math.sin(x / 63.0 + time * 1.3 + r) * 28);
                // brightest near the lower edge, like real aurora curtains
                for (int band = 0; band < 5; band++) {
                    int alpha = (int) ((band + 1) * 8 * fade);
                    g.fill(x, top + height * band / 5, x + 6, top + height * (band + 1) / 5,
                            alpha << 24 | tones[r]);
                }
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (closing != 0 && Ui.ease(closing, 140) >= 1) {
            minecraft.gui.setScreen(null);
            return;
        }
        scale = Math.min(width / 960f, height / 540f) * 0.86f * Math.clamp(config.size, 70, 115) / 100f;
        // the window grows softly on opening and shrinks on closing
        if (openedAt == 0) openedAt = Util.getMillis();
        float grown = !config.motion ? 1 : closing == 0 ? Ui.ease(openedAt, 220) : 1 - Ui.ease(closing, 140);
        scale *= 0.9f + 0.1f * grown;
        g.fill(0, 0, width, height, Math.clamp(config.dim, 0, 80) * 255 / 100 << 24);
        originX = (width - 960 * scale) / 2;
        originY = (height - 540 * scale) / 2;
        mx = (mouseX - originX) / scale;
        my = (mouseY - originY) / scale;
        Lang.english = config.language == 1;
        if (config.corners != shapedFor) {
            shapedFor = config.corners;
            windowCorner = shaped(WINDOW_CORNER);
            boxCorner = shaped(BOX_CORNER);
            pillCorner = shaped(PILL_CORNER);
        }

        g.pose().pushMatrix();
        g.pose().translate(originX, originY);
        g.pose().scale(scale, scale);
        window(g);
        if (Particles.handles(themeIndex())) Particles.draw(g, themeIndex(), 56, 41, 904, 499);
        header(g);
        if (picking) {
            picker(g);
        } else if (page == SETTINGS) {
            settings(g);
        } else if (page == CONFIGS) {
            configs(g);
        } else {
            tabRow(g);
            if (cross) pane.draw(g);
            else cards(g);
            right(g);
            if (page == CATALOG) {
                strip(g);
            }
        }
        footer(g);
        if (notifiedAt != 0 && Util.getMillis() - notifiedAt < 6000) {
            String note = Lang.t(notice);
            int w = font.width(note) + 24;
            box(g, 480 - w / 2, 8, w, 22, 0xC02E9E4F, 0x80FFFFFF);
            centered(g, note, 480, 15, w, 1, 0xFFFFFFFF);
        }
        if (naming != null) nameDialog(g);
        g.pose().popMatrix();
        if (naming == null) {
            model(g, mouseX, mouseY);
        } else {
            nameBox.setX(Math.round(originX + 350 * scale));
            nameBox.setY(Math.round(originY + 252 * scale));
            nameBox.setWidth(Math.round(260 * scale));
            nameBox.extractRenderState(g, mouseX, mouseY, delta);
        }
    }

    private int[] shaped(int[] base) {
        return java.util.Arrays.stream(base).map(v -> v * Math.clamp(config.corners, 0, 100) / 100).toArray();
    }

    private void header(GuiGraphicsExtractor g) {
        text(g, "Aurora", 76, 57, 2.4f, 0xFFFFFFFF);
        // a colour picked in the settings wins over the theme's own
        int accent = Palette.picked() ? look().accent() : LOGO[themeIndex()];
        text(g, "Pack", 76 + font.width("Aurora ") * 2.4f, 57, 2.4f, accent);
        String[] nav = {"Избранные", "Студия", "Каталог", "Конфиги"};
        int[] x = {375, 496, 608, 725};
        for (int i = 0; i < 4; i++) {
            boolean chosen = i == 0 && page == FAVORITES || i == 2 && page == CATALOG || i == 3 && page == CONFIGS;
            pill(g, x[i], 56, 100, 29, Lang.t(nav[i]), chosen);
        }
        pill(g, 847, 56, 36, 29, "⚙", page == SETTINGS);
    }

    /** Categories as a row of icons. */
    private void strip(GuiGraphicsExtractor g) {
        box(g, 71, 98, 818, 32, 0x0CFFFFFF, 0x30FFFFFF);
        sideScroll = Math.clamp(sideScroll, 0, Math.max(0, sideCount() - 24));
        String hint = null;
        int hintX = 0;
        for (int col = 0; col < 24 && sideScroll + col < sideCount(); col++) {
            int i = sideScroll + col, x = 74 + col * 34;
            boolean hover = over(x, 99, 32, 30);
            Ui.corner = pillCorner;
            if (i == (cross ? crosshairRow() : category)) {
                Ui.glow(g, x, 99, x + 32, 129, look().accent() & 0xFFFFFF);
                Ui.round(g, x, 99, x + 32, 129, look().accent());
            } else if (hover) {
                Ui.round(g, x, 99, x + 32, 129, 0x30FFFFFF);
            }
            if (i < crosshairRow()) item(g, iconFor(i), x + 6, 104, 20);
            else centered(g, i == crosshairRow() ? "⌖" : "+", x + 16, 107, 30, 1.8f, 0xFFFFFFFF);
            if (hover) {
                hint = sideLabel(i);
                hintX = x + 16;
                if (i >= CATEGORIES.length && i < crosshairRow()) text(g, "✕", x + 23, 100, 1, 0xFFFF8080);
            }
        }
        if (hint != null) {
            int w = font.width(hint) + 16;
            int left = Math.clamp(hintX - w / 2, 71, 889 - w);
            box(g, left, 133, w, 18, 0xF0101016, look().accent());
            centered(g, hint, left + w / 2f, 138, w, 1, 0xFFFFFFFF);
        }
    }

    private void tabRow(GuiGraphicsExtractor g) {
        String[] tabs = tabs();
        int x = 304;
        for (int i = 0; i < tabs.length; i++) {
            int w = font.width(Lang.t(tabs[i])) + 14;
            boolean chosen = tabs[i].equals(tab) || i == 0 && tab.isEmpty();
            pill(g, x, 136, w, 17, Lang.t(tabs[i]), chosen);
            x += w + 4;
        }
    }

    private void cards(GuiGraphicsExtractor g) {
        List<Config.Entry> list = shown();
        int total = cardCount();
        scroll = Math.clamp(scroll, 0, Math.max(0, (total + 4) / 5 - 3));
        String key = page + ":" + category + ":" + tab;
        if (!key.equals(cardsKey)) {
            cardsKey = key;
            cardsAt = Util.getMillis();
        }
        for (int slot = 0; slot < 15 && scroll * 5 + slot < total; slot++) {
            int index = scroll * 5 + slot;
            int[] c = card(slot);
            // cards rise into place one after another
            float rise = config.motion ? Ui.ease(cardsAt + slot * 25L, 220) : 1;
            if (rise <= 0) continue;
            int x = c[0], y = c[1] + Math.round((1 - rise) * 18), w = c[2], h = c[3];
            boolean hover = over(x, y, w, h) && dragEntry == null;
            Config.Entry e = entryAt(list, index);
            boolean add = page == CATALOG && index == total - 1;
            boolean vanilla = page == CATALOG && index == 0;
            boolean on = e != null && e.selected;
            if (hover) y -= 2;
            if (on) Ui.glow(g, x, y, x + w, y + h, look().accent() & 0xFFFFFF);
            box(g, x, y, w, h, hover ? 0x1CFFFFFF : 0x0AFFFFFF, on ? look().accent() : hover ? 0x80FFFFFF : 0x30FFFFFF);
            if (add) {
                centered(g, "+", x + w / 2f, y + h / 2f - 22, w, 3, 0xFFFFFFFF);
                centered(g, Lang.t("+ Свой"), x + w / 2f, y + h - 17, w, 1, 0xFFFFFFFF);
            } else if (vanilla) {
                vanillaPicture(g, x + w / 2 - 36, y + h / 2 - 46);
                text(g, Lang.t("Стандарт"), x + 9, y + h - 17, 1, 0xFFFFFFFF);
            } else if (e != null) {
                if (!(dragging && e == dragEntry)) picture(g, e, x + w / 2 - 36, y + h / 2 - 46, 72);
                text(g, "#" + (list.indexOf(e) + 1), x + 9, y + h - 17, 1, 0xFFFFFFFF);
                text(g, config.favorites.contains(e.file) ? "★" : "☆", x + w - 16, y + 7, 1.2f, 0xFFFFFFFF);
                if (hover) {
                    text(g, e == doomed ? "✕?" : "✕", x + 9, y + 9, 1.2f, 0xFFFF8080);
                    text(g, "⇄", x + 27, y + 9, 1.2f, 0xFFFFFFFF);
                }
            }
        }
        if (dragging && dragEntry != null) picture(g, dragEntry, (int) mx - 18, (int) my - 18, 36);
        if (total == 0) text(g, Lang.t("Здесь пока пусто"), 310, cardTop() + 20, 1.2f, 0xFFFFFFFF);
    }

    /** The plain item of the open category or tab. */
    private void vanillaPicture(GuiGraphicsExtractor g, int x, int y) {
        String item = switch (category) {
            case 0 -> "totem_of_undying";
            case 1 -> "netherite_chestplate";
            case 2 -> "netherite_sword";
            case 3 -> "mace";
            case 4 -> switch (Math.max(0, java.util.Arrays.asList(ITEM_TABS).indexOf(tab))) {
                case 2 -> "golden_carrot";
                case 3 -> "chorus_fruit";
                case 4 -> "netherite_scrap";
                case 5 -> "trident";
                case 6 -> "ender_pearl";
                case 7 -> "experience_bottle";
                default -> "golden_apple";
            };
            default -> null;
        };
        Previews.Preview p = item == null ? null : Previews.vanilla(item);
        if (p != null && p.icon() != null) icon(g, p, x, y, 72);
        else item(g, iconFor(category), x + 4, y + 4, 64);
    }

    private void picture(GuiGraphicsExtractor g, Config.Entry e, int x, int y, int size) {
        Previews.Preview p = Previews.get(e.file, e.category);
        if (p.icon() != null) icon(g, p, x, y, size);
        else item(g, iconFor(e.category), x + size / 8f, y + size / 8f, size * 0.75f);
    }

    private void right(GuiGraphicsExtractor g) {
        if (cross) {
            box(g, 71, 136, 221, 348, 0x0CFFFFFF, 0x30FFFFFF);
            g.pose().pushMatrix();
            g.pose().translate(-597, 34);
            pane.drawPreview(g);
            g.pose().popMatrix();
        } else {
            box(g, 71, 136, 221, 348, 0x0CFFFFFF, 0x30FFFFFF);
            int accent = look().accent() & 0xFFFFFF;
            // glowing pedestal in the menu colour
            for (int i = 0; i < 3; i++) {
                Ui.corner = pillCorner;
                Ui.round(g, 125 + i * 10, 398 + i * 2, 237 - i * 10, 410 - i * 2, (0x30 + i * 0x30) << 24 | accent);
            }
            if (focus != null && config.packs.contains(focus)) {
                float turn = !config.spin ? 1 : (float) Math.max(0.08, Math.abs(Math.cos(Util.getMillis() / 900.0)));
                g.pose().pushMatrix();
                g.pose().translate(181, 372);
                g.pose().scale(turn, 1);
                picture(g, focus, -26, -26, 52);
                g.pose().popMatrix();
                int number = config.packs.stream().filter(e -> e.category == focus.category).toList().indexOf(focus) + 1;
                centered(g, "#" + number + "  " + Lang.t(categoryName(focus.category)), 181, 422, 200, 1, 0xFFFFFFFF);
            }
        }
        int dx = -597;
        if (!cross) {
            pill(g, 79, 141, 205, 18, query.isEmpty() ? "⌕ " + Lang.t("Поиск по пакам")
                    : "✕ " + font.plainSubstrByWidth(query, 160), !query.isEmpty());
        }
        pill(g, 685 + dx, 447, 86, 27, Lang.t("Тема"), false);
        pill(g, 782 + dx, 447, 90, 27, Lang.t("Готово"), true);
    }

    /** The player looks at the cursor; drawn in screen pixels, outside the scaled canvas. */
    private void model(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (picking || cross || page == CONFIGS || page == SETTINGS || minecraft.player == null) return;
        int x1 = Math.round(originX + (cross ? 678 : 81) * scale), y1 = Math.round(originY + (cross ? 108 : 142) * scale);
        int x2 = Math.round(originX + (cross ? 878 : 281) * scale), y2 = Math.round(originY + (cross ? 396 : 340) * scale);
        InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, Math.round((cross ? 108 : 78) * scale), 0.0625F,
                mouseX, mouseY, minecraft.player);
    }

    private void footer(GuiGraphicsExtractor g) {
        String[] labels = {"‹ Назад", "Сбросить", "⌨ Клавиша", "Мод для друга"};
        for (int i = 0; i < 4; i++) pill(g, 71 + i * 108, 509, 102, 22, Lang.t(labels[i]), false);
        text(g, font.plainSubstrByWidth(Lang.t(status), 380), 512, 516, 1, 0xFFFFFFFF);
    }

    /* ---------- theme picker ---------- */

    private int[] themeCard(int i) {
        return new int[] {80 + i % 4 * 202, 148 + i / 4 * 160, 196, 150};
    }

    private void picker(GuiGraphicsExtractor g) {
        pill(g, 80, 104, 180, 30, Lang.t("Времена года"), pickTab == 0);
        pill(g, 268, 104, 180, 30, Lang.t("Кастомные"), pickTab == 1);
        pill(g, 844, 104, 38, 30, "✕", false);
        for (int i = 0; i < 8; i++) {
            int theme = pickTab * 8 + i;
            int[] c = themeCard(i);
            int y = over(c[0], c[1], c[2], c[3]) ? c[1] - 3 : c[1];
            boolean chosen = theme == themeIndex();
            if (chosen) Ui.glow(g, c[0], y, c[0] + c[2], y + c[3], 0xFFFFFF);
            box(g, c[0], y, c[2], c[3], 0, chosen ? 0xFFFFFFFF : 0x40FFFFFF);
            int px = c[0] + 8, py = y + 10, pw = c[2] - 16, ph = c[3] - 44;
            if (theme == 0) {
                g.fill(px, py, px + pw, py + ph, 0xFF120E2A);
                int[] tones = {0x8B5CF6, 0x2DD4BF, 0xD946EF};
                for (int x = 0; x < pw; x += 4) {
                    for (int r = 0; r < 3; r++) {
                        int top = py + 12 + r * 24 + (int) (Math.sin(x / 26.0 + r * 2) * 9);
                        g.fill(px + x, top, Math.min(px + x + 4, px + pw), top + 14, 0x28000000 | tones[r]);
                        g.fill(px + x, top + 14, Math.min(px + x + 4, px + pw), top + 24, 0x70000000 | tones[r]);
                    }
                }
            } else {
                g.blit(RenderPipelines.GUI_TEXTURED, picture("full", theme), px, py, 0, 0, pw, ph, pw, ph);
            }
            centered(g, Lang.t(THEMES[theme].name()), c[0] + c[2] / 2f, y + c[3] - 22, c[2], 1.3f, 0xFFFFFFFF);
        }
    }

    /* ---------- configs ---------- */

    private static final String[] ACTIONS = {"Применить", "Переделать (взять выбранное)", "Переименовать",
            "Скинуть другу", "Открыть папку", "Удалить"};

    private void packPicture(GuiGraphicsExtractor g, Presets.Item pack, int x, int y, int size) {
        Previews.Preview p = Previews.get(pack.file, pack.category);
        if (p.icon() != null) icon(g, p, x, y, size);
        else centered(g, "?", x + size / 2f, y + size / 4f, size, 2, 0xFFFFFFFF);
    }

    private void configs(GuiGraphicsExtractor g) {
        box(g, 71, 102, 221, 382, 0x0CFFFFFF, 0x30FFFFFF);
        pill(g, 83, 112, 197, 24, Lang.t("+ Создать конфиг"), true);
        scroll = Math.clamp(scroll, 0, Math.max(0, presets.size() - 8));
        for (int row = 0; row < 8 && scroll + row < presets.size(); row++) {
            Presets.Preset p = presets.get(scroll + row);
            int y = 144 + row * 40;
            boolean chosen = scroll + row == preset;
            box(g, 83, y, 197, 36, over(83, y, 197, 36) ? 0x1CFFFFFF : 0x0AFFFFFF,
                    chosen ? look().accent() : 0x30FFFFFF);
            text(g, font.plainSubstrByWidth(p.name, 90), 93, y + 14, 1, 0xFFFFFFFF);
            for (int i = 0; i < Math.min(3, p.packs.size()); i++) packPicture(g, p.packs.get(i), 188 + i * 29, y + 5, 26);
        }
        if (presets.isEmpty()) centered(g, Lang.t("Конфигов пока нет"), 181, 166, 190, 1, 0x99FFFFFF);
        box(g, 304, 102, 585, 382, 0x0CFFFFFF, 0x30FFFFFF);
        if (preset < 0 || preset >= presets.size()) {
            int accent = look().accent() & 0xFFFFFF;
            for (int i = 0; i < 3; i++) Ui.disc(g, 596, 230, 46 - i * 12, (0x18 + i * 0x18) << 24 | accent);
            centered(g, "+", 596, 219, 60, 3, 0xFFFFFFFF);
            centered(g, Lang.t("Собери свой набор паков"), 596, 298, 540, 1.6f, 0xFFFFFFFF);
            centered(g, Lang.t("Выбери паки в каталоге, затем создай конфиг"), 596, 326, 540, 1, 0x99FFFFFF);
            centered(g, Lang.t("Перетащи сюда ZIP от друга, чтобы добавить"), 596, 456, 540, 1, 0x99FFFFFF);
            return;
        }
        Presets.Preset p = presets.get(preset);
        text(g, p.name, 320, 116, 1.8f, 0xFFFFFFFF);
        for (int i = 0; i < Math.min(27, p.packs.size()); i++) {
            int x = 320 + i % 9 * 62, y = 146 + i / 9 * 62;
            box(g, x, y, 56, 56, 0x0AFFFFFF, 0x30FFFFFF);
            packPicture(g, p.packs.get(i), x + 9, y + 9, 38);
        }
        if (p.packs.size() > 27) text(g, "+" + (p.packs.size() - 27), 322, 340, 1, 0xCCFFFFFF);
        for (int i = 0; i < ACTIONS.length; i++) {
            String label = i == 5 && confirmDelete ? "Точно удалить?" : ACTIONS[i];
            pill(g, 320 + i % 3 * 188, 412 + i / 3 * 32, 180, 26, Lang.t(label), i == 0);
        }
    }

    /* ---------- settings ---------- */

    private void refreshFound() {
        List<String> result = new ArrayList<>();
        try (var files = Files.list(minecraft.getResourcePackDirectory())) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (config.packs.stream().noneMatch(e -> e.file.equals(name)) && isPack(file)) result.add(name);
            }
        } catch (IOException e) {
            say("Не удалось открыть resourcepacks");
        }
        found = result;
    }

    private static final String[] SETTING_TABS = {"Общие", "Цвета", "Окно", "Эффекты", "Стили", "Размер"};

    private static final String[] SHAPES = {"Прямые", "Чуть-чуть", "Обычные", "Круглые"};
    private static final int[] SHAPE_VALUES = {0, 25, 60, 100};
    private static final String[] EFFECTS = {"Сияние за меню", "Крутящийся предмет", "Анимации", "Звуки меню"};

    private static final String[] STYLE_NAMES = {"Сияние", "Полярная ночь", "Малина", "Мята", "Янтарь", "Графит",
            "Лёд", "Пиксель"};
    private static final int[][] STYLES = {
            {-1, 0xB58CFF, 100, 100, 0, 0}, {-1, 0x5C7CFF, 60, 100, 30, 0}, {-1, 0xFF5C8A, 100, 90, 20, 0},
            {-1, 0x3FE0B0, 60, 85, 10, 0}, {-1, 0xFFB02E, 25, 100, 20, 0}, {-1, 0xC9C9D4, 25, 100, 40, 0},
            {-1, 0x8FD8FF, 100, 60, 0, 0}, {-1, 0xFFD84A, 0, 100, 20, 0}};

    private static final String[] LAYERS = {"Фон", "Карточки", "Текст"};
    private static final int[][] SHADES = {
            {0, 0x05050A, 0x1A0B24, 0x071A24, 0x0C1F14, 0x24100C},
            {0x0C0C11, 0x000000, 0x25143A, 0x0E2740, 0x123022, 0x3A1620},
            {0xFFFFFF, 0xE9DDFF, 0xCFF4FF, 0xD8FFE0, 0xFFF0C8, 0xFFD6E4}};

    static final String BIG_PACK = "aurora_big_items";
    private static final String[] BIG_IDS = {"golden_apple", "enchanted_golden_apple", "ender_pearl",
            "experience_bottle", "chorus_fruit"};
    private static final String[] BIG_NAMES = {"Золотое яблоко", "Чарка", "Перка", "Пузырёк опыта", "Плод хоруса"};
    private static final int[] BIG_SCALE = {2, 2, 4, 2, 2};
    private final ItemStack[] bigIcons = Stream.of(Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE,
            Items.ENDER_PEARL, Items.EXPERIENCE_BOTTLE, Items.CHORUS_FRUIT).map(ItemStack::new).toArray(ItemStack[]::new);

    /** Rewrites the small pack of item models that only changes the size on the ground, then applies it. */
    private void setBig(int mask) {
        Path pack = minecraft.getResourcePackDirectory().resolve(BIG_PACK);
        try {
            Path models = pack.resolve("assets/minecraft/models/item");
            Files.createDirectories(models);
            Files.writeString(pack.resolve("pack.mcmeta"),
                    "{\"pack\":{\"min_format\":71,\"max_format\":2048,\"description\":\"AuroraPack big items\"}}");
            for (int i = 0; i < BIG_IDS.length; i++) {
                Path model = models.resolve(BIG_IDS[i] + ".json");
                if ((mask & 1 << i) == 0) {
                    Files.deleteIfExists(model);
                    continue;
                }
                // the enchanted apple shares the picture of the plain one
                String texture = BIG_IDS[i].replace("enchanted_", "");
                float size = BIG_SCALE[i] * 0.5f;
                Files.writeString(model, "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"minecraft:item/"
                        + texture + "\"},\"display\":{\"ground\":{\"translation\":[0," + BIG_SCALE[i] * 2
                        + ",0],\"scale\":[" + size + "," + size + "," + size + "]}}}");
            }
        } catch (IOException e) {
            say("Не удалось сохранить");
            return;
        }
        config.big = mask;
        config.save();
        boolean already = config.applied.contains("file/" + BIG_PACK);
        apply(config.packs.stream().filter(e -> e.selected).map(Config.Entry::id).toList());
        // the pack list did not change, so ask for the new models ourselves
        if (already && mask != 0) minecraft.reloadResourcePacks();
    }

    private void settings(GuiGraphicsExtractor g) {
        settingsTab = Math.clamp(settingsTab, 0, 5);
        for (int i = 0; i < 6; i++) {
            pill(g, 71 + i * 114, 102, 110, 20, Lang.t(SETTING_TABS[i]), settingsTab == i);
        }
        if (settingsTab == 0) {
            box(g, 71, 130, 380, 354, 0x0CFFFFFF, 0x30FFFFFF);
            text(g, Lang.t("Язык"), 85, 144, 1.3f, 0xFFFFFFFF);
            pill(g, 85, 164, 170, 24, "Русский", config.language == 0);
            pill(g, 265, 164, 170, 24, "English", config.language == 1);
            pill(g, 85, 206, 350, 24, Lang.t(config.fastSwap ? "Быстрая загрузка: ВКЛ" : "Быстрая загрузка: ВЫКЛ"),
                    config.fastSwap);
            pill(g, 85, 244, 170, 24, Lang.t("Файл для друга"), false);
            pill(g, 265, 244, 170, 24, Lang.t("Открыть папку"), false);

            box(g, 465, 130, 424, 354, 0x0CFFFFFF, 0x30FFFFFF);
            text(g, Lang.t("Добавить свой ресурспак в мод"), 479, 144, 1.3f, 0xFFFFFFFF);
            pill(g, 479, 168, 396, 24, "◀ " + Lang.t(categoryName(addCategory)) + " ▶", false);
            centered(g, Lang.t("⇩ Перетащи сюда ZIP-файл"), 677, 196, 390, 1.2f, 0xFF9CD4FF);
            scroll = Math.clamp(scroll, 0, Math.max(0, found.size() - 8));
            for (int row = 0; row < 8 && scroll + row < found.size(); row++) {
                String name = found.get(scroll + row);
                int y = 200 + row * 34;
                box(g, 479, y, 396, 31, over(479, y, 396, 31) ? 0x1CFFFFFF : 0x0AFFFFFF, 0x30FFFFFF);
                Previews.Preview p = Previews.get(name, addCategory);
                if (p.icon() != null) icon(g, p, 485, y + 4, 23);
                text(g, font.plainSubstrByWidth(name, 340), 516, y + 12, 1, 0xFFFFFFFF);
            }
            if (found.isEmpty()) text(g, Lang.t("Новых паков в папке нет"), 479, 214, 1, 0x99FFFFFF);
        } else if (settingsTab == 1) {
            box(g, 71, 130, 818, 354, 0x0CFFFFFF, 0x30FFFFFF);
            text(g, Lang.t("Цвет"), 85, 144, 1.3f, 0xFFFFFFFF);
            for (int i = 0; i < Palette.NAMES.length; i++) {
                int x = 85 + i * 44;
                pill(g, x, 164, 40, 24, i == 0 ? "A" : "", config.color == i);
                if (i > 0) Ui.round(g, x + 10, 168, x + 30, 184, Palette.ACCENT[i]);
            }
            for (int x = 0; x < 350; x += 2) {
                g.fill(85 + x, 202, 87 + x, 214, 0xFF000000 | Palette.rainbow(x / 350.0));
            }
            pill(g, 85, 226, 350, 24, "HEX  #" + String.format("%06X", config.custom), config.color < 0);
            int[] used = {config.backColor, config.cardColor, config.textColor};
            for (int row = 0; row < 3; row++) {
                int y = 264 + row * 52;
                text(g, Lang.t(LAYERS[row]), 85, y, 1, 0xFFFFFFFF);
                for (int i = 0; i < 6; i++) {
                    int x = 85 + i * 44, shade = SHADES[row][i];
                    pill(g, x, y + 14, 40, 24, shade == 0 && row == 0 ? "A" : "", used[row] == shade);
                    if (shade != 0 || row != 0) Ui.round(g, x + 10, y + 18, x + 30, y + 34, 0xFF000000 | shade);
                }
            }
        } else if (settingsTab == 2) {
            box(g, 71, 130, 818, 354, 0x0CFFFFFF, 0x30FFFFFF);
            text(g, Lang.t("Окно"), 85, 144, 1.3f, 0xFFFFFFFF);
            slider(g, 160, "Прозрачность", config.opacity, 30, 100);
            slider(g, 200, "Затемнение", config.dim, 0, 80);
            text(g, Lang.t("Размер меню"), 85, 244, 1, 0xFFFFFFFF);
            pill(g, 235, 236, 40, 24, "−", false);
            centered(g, config.size + "%", 335, 244, 80, 1, 0xFFFFFFFF);
            pill(g, 395, 236, 40, 24, "+", false);
            text(g, Lang.t("Углы"), 85, 284, 1.3f, 0xFFFFFFFF);
            for (int i = 0; i < 4; i++) {
                pill(g, 85 + i * 114, 304, 108, 24, Lang.t(SHAPES[i]), config.corners == SHAPE_VALUES[i]);
            }
            text(g, Lang.t("Размер текста"), 85, 354, 1, 0xFFFFFFFF);
            pill(g, 235, 346, 40, 24, "−", false);
            centered(g, config.textSize + "%", 335, 354, 80, 1, 0xFFFFFFFF);
            pill(g, 395, 346, 40, 24, "+", false);
            pill(g, 85, 382, 350, 24, Lang.t("Жирный текст") + ": " + Lang.t(config.bold ? "ВКЛ" : "ВЫКЛ"), config.bold);
        } else if (settingsTab == 3) {
            box(g, 71, 130, 818, 354, 0x0CFFFFFF, 0x30FFFFFF);
            text(g, Lang.t("Эффекты"), 85, 144, 1.3f, 0xFFFFFFFF);
            boolean[] on = {config.aurora, config.spin, config.motion, config.sounds};
            for (int i = 0; i < 4; i++) {
                pill(g, 85, 168 + i * 34, 350, 26, Lang.t(EFFECTS[i]) + ": " + Lang.t(on[i] ? "ВКЛ" : "ВЫКЛ"), on[i]);
            }
        } else if (settingsTab == 4) {
            box(g, 71, 130, 818, 354, 0x0CFFFFFF, 0x30FFFFFF);
            text(g, Lang.t("Готовые стили"), 85, 144, 1.3f, 0xFFFFFFFF);
            for (int i = 0; i < STYLES.length; i++) {
                int x = 85 + i % 4 * 198, y = 166 + i / 4 * 44;
                pill(g, x, y, 190, 36, Lang.t(STYLE_NAMES[i]), false);
                Ui.disc(g, x + 18, y + 18, 7, 0xFF000000 | STYLES[i][1]);
            }
            text(g, Lang.t("Мои стили"), 85, 268, 1.3f, 0xFFFFFFFF);
            for (int i = 0; i < 3; i++) {
                int[] own = config.styles[i];
                int x = 85 + i * 198;
                pill(g, x, 290, 190, 36, Lang.t(own == null ? "Пусто" : "Включить") + " " + (i + 1), false);
                if (own != null) Ui.disc(g, x + 18, 308, 7, 0xFF000000 | own[1]);
                pill(g, x, 332, 190, 24, Lang.t("Сохранить сюда"), false);
            }
        } else {
            box(g, 71, 130, 818, 354, 0x0CFFFFFF, 0x30FFFFFF);
            text(g, Lang.t("Крупные предметы на земле и в полёте"), 85, 144, 1.3f, 0xFFFFFFFF);
            for (int i = 0; i < BIG_IDS.length; i++) {
                int y = 170 + i * 44;
                boolean on = (config.big & 1 << i) != 0;
                pill(g, 125, y, 310, 32, Lang.t(BIG_NAMES[i]) + "  ×" + BIG_SCALE[i] + ": " + Lang.t(on ? "ВКЛ" : "ВЫКЛ"), on);
                item(g, bigIcons[i], 87, y + 2, 28);
            }
            pill(g, 125, 398, 310, 32, Lang.t(config.big == 31 ? "Выключить все" : "Включить все"), false);
        }
    }

    private void slider(GuiGraphicsExtractor g, int y, String label, int value, int min, int max) {
        text(g, Lang.t(label), 85, y + 8, 1, 0xFFFFFFFF);
        int knob = 235 + (Math.clamp(value, min, max) - min) * 150 / (max - min);
        g.fill(235, y + 11, 385, y + 13, 0x40FFFFFF);
        g.fill(235, y + 11, knob, y + 13, look().accent());
        Ui.disc(g, knob, y + 12, 5, 0xFFFFFFFF);
        text(g, value + "%", 435 - font.width(value + "%"), y + 8, 1, 0x99FFFFFF);
    }

    private void setColor(int rgb) {
        config.color = -1;
        config.custom = rgb;
        Palette.apply(config);
    }

    private void slide(double x) {
        if (slider == 2) {
            setColor(Palette.rainbow(Math.clamp((x - 85) / 350, 0, 1)));
            return;
        }
        double t = Math.clamp((x - 235) / 150, 0, 1);
        if (slider == 0) config.opacity = 30 + (int) Math.round(t * 70);
        else config.dim = (int) Math.round(t * 80);
    }

    private void addPack(String name) {
        config.packs.removeIf(e -> e.file.equals(name));
        config.packs.add(new Config.Entry(name, addCategory));
        config.save();
        say("Добавлено: " + name);
    }

    private void clickSettings(double x, double y) {
        for (int i = 0; i < 6; i++) {
            if (in(x, y, 71 + i * 114, 102, 110, 20)) {
                settingsTab = i;
                return;
            }
        }
        if (settingsTab == 0) {
            if (in(x, y, 85, 164, 170, 24) || in(x, y, 265, 164, 170, 24)) {
                config.language = x < 260 ? 0 : 1;
                Lang.english = config.language == 1;
                config.save();
            } else if (in(x, y, 85, 206, 350, 24)) {
                config.fastSwap = !config.fastSwap;
                config.save();
                say(config.fastSwap ? "Нажмите «Готово», чтобы применить" : "Паки будут грузиться полностью");
            } else if (in(x, y, 85, 244, 170, 24)) {
                minecraft.gui.setScreen(new FriendScreen(this));
            } else if (in(x, y, 265, 244, 170, 24)) {
                FriendScreen.open(minecraft.getResourcePackDirectory(), false);
            } else if (in(x, y, 479, 168, 396, 24)) {
                int count = CATEGORIES.length + config.categories.size();
                addCategory = Math.floorMod(addCategory + (x < 677 ? -1 : 1), count);
            }
            for (int row = 0; row < 8 && scroll + row < found.size(); row++) {
                if (in(x, y, 479, 200 + row * 34, 396, 31)) {
                    addPack(found.get(scroll + row));
                    refreshFound();
                    return;
                }
            }
        } else if (settingsTab == 1) {
            for (int i = 0; i < Palette.NAMES.length; i++) {
                if (in(x, y, 85 + i * 44, 164, 40, 24)) {
                    config.color = i;
                    Palette.apply(config);
                    config.save();
                }
            }
            for (int row = 0; row < 3; row++) {
                for (int i = 0; i < 6; i++) {
                    if (!in(x, y, 85 + i * 44, 278 + row * 52, 40, 24)) continue;
                    if (row == 0) config.backColor = SHADES[0][i];
                    else if (row == 1) config.cardColor = SHADES[1][i];
                    else config.textColor = SHADES[2][i];
                    config.save();
                }
            }
            if (in(x, y, 85, 200, 350, 16)) {
                slider = 2;
                slide(x);
            } else if (in(x, y, 85, 226, 350, 24)) {
                askName("Цвет HEX", String.format("#%06X", config.custom), value -> {
                    String hex = value.replace("#", "");
                    if (!hex.matches("[0-9a-fA-F]{6}")) {
                        say("Нужно 6 символов, например #A45BF0");
                        return;
                    }
                    setColor(Integer.parseInt(hex, 16));
                    config.save();
                });
            }
        } else if (settingsTab == 2) {
            for (int i = 0; i < 4; i++) {
                if (in(x, y, 85 + i * 114, 304, 108, 24)) {
                    config.corners = SHAPE_VALUES[i];
                    config.save();
                }
            }
            if (in(x, y, 235, 346, 40, 24) || in(x, y, 395, 346, 40, 24)) {
                config.textSize = Math.clamp(config.textSize + (x < 300 ? -5 : 5), 85, 115);
                config.save();
            } else if (in(x, y, 85, 382, 350, 24)) {
                config.bold = !config.bold;
                config.save();
            }
            if (in(x, y, 229, 156, 162, 28)) {
                slider = 0;
                slide(x);
            } else if (in(x, y, 229, 196, 162, 28)) {
                slider = 1;
                slide(x);
            } else if (in(x, y, 235, 236, 40, 24) || in(x, y, 395, 236, 40, 24)) {
                config.size = Math.clamp(config.size + (x < 300 ? -5 : 5), 70, 115);
                config.save();
            }
        } else if (settingsTab == 3) {
            for (int i = 0; i < 4; i++) {
                if (!in(x, y, 85, 168 + i * 34, 350, 26)) continue;
                if (i == 0) config.aurora = !config.aurora;
                else if (i == 1) config.spin = !config.spin;
                else if (i == 2) config.motion = !config.motion;
                else config.sounds = !config.sounds;
                config.save();
            }
        } else if (settingsTab == 4) {
            for (int i = 0; i < STYLES.length; i++) {
                if (in(x, y, 85 + i % 4 * 198, 166 + i / 4 * 44, 190, 36)) useStyle(STYLES[i]);
            }
            for (int i = 0; i < 3; i++) {
                if (in(x, y, 85 + i * 198, 290, 190, 36) && config.styles[i] != null) {
                    useStyle(config.styles[i]);
                } else if (in(x, y, 85 + i * 198, 332, 190, 24)) {
                    // own colour if one is set, otherwise the preset or theme colour in use
                    int rgb = config.color < 0 ? config.custom : look().accent() & 0xFFFFFF;
                    config.styles[i] = new int[] {config.color < 0 || config.color > 0 ? -1 : 0, rgb,
                            config.corners, config.opacity, config.dim, config.theme};
                    config.save();
                    say("Стиль сохранён");
                }
            }
        } else {
            for (int i = 0; i < BIG_IDS.length; i++) {
                if (in(x, y, 125, 170 + i * 44, 310, 32)) setBig(config.big ^ 1 << i);
            }
            if (in(x, y, 125, 398, 310, 32)) setBig(config.big == 31 ? 0 : 31);
        }
    }


    /** A style is: colour mode, own colour, corners, opacity, dimming, theme. */
    private void useStyle(int[] style) {
        if (style.length < 6) return;
        config.color = style[0];
        config.custom = style[1];
        config.corners = style[2];
        config.opacity = style[3];
        config.dim = style[4];
        config.theme = style[5];
        Palette.apply(config);
        config.save();
    }

    private void nameDialog(GuiGraphicsExtractor g) {
        Ui.corner = new int[] {10, 7, 5, 4, 3, 2, 1, 1, 1};
        Ui.round(g, 54, 39, 906, 501, 0xB0000000);
        box(g, 320, 196, 320, 148, 0xF014151B, 0x80FFFFFF);
        centered(g, Lang.t(namingTitle), 480, 214, 300, 1.5f, 0xFFFFFFFF);
        pill(g, 350, 302, 125, 24, Lang.t("Сохранить"), true);
        pill(g, 485, 302, 125, 24, Lang.t("Назад"), false);
    }

    private void reloadPresets(String select) {
        presets = Presets.list();
        preset = -1;
        for (int i = 0; i < presets.size(); i++) {
            if (presets.get(i).name.equals(select)) preset = i;
        }
    }

    private void say(String message) {
        status = message;
        notice = message;
        notifiedAt = Util.getMillis();
    }

    private void applySelected() {
        apply(config.packs.stream().filter(e -> e.selected).map(Config.Entry::id).toList());
    }

    private void saveAs(String name, String previous) {
        try {
            Presets.Preset p = previous == null ? Presets.capture(name, config) : presets.get(preset);
            if (previous != null) {
                if (Presets.exists(name)) {
                    say("Такое имя уже есть");
                    return;
                }
                Presets.delete(p);
                p.name = Presets.clean(name);
            } else if (Presets.exists(name)) {
                say("Такое имя уже есть");
                return;
            }
            Presets.save(p);
            reloadPresets(p.name);
            say("Конфиг сохранён");
        } catch (IOException | IndexOutOfBoundsException e) {
            LoggerFactory.getLogger("rpm").error("Cannot save config", e);
            say("Не удалось сохранить конфиг");
        }
    }

    private void action(int i) {
        Presets.Preset p = presets.get(preset);
        boolean confirmed = confirmDelete;
        confirmDelete = false;
        try {
            switch (i) {
                case 0 -> {
                    Presets.select(p, config);
                    applySelected();
                    say("Конфиг применён: " + p.name);
                }
                case 1 -> {
                    Presets.save(Presets.capture(p.name, config));
                    reloadPresets(p.name);
                    say("Конфиг обновлён");
                }
                case 2 -> askName("Новое имя", p.name, n -> saveAs(n, p.name));
                case 3 -> {
                    FriendScreen.open(Presets.export(p, minecraft.getResourcePackDirectory()), true);
                    say("Файл в папке aurora-configs");
                }
                case 4 -> FriendScreen.open(Presets.dir(), false);
                default -> {
                    if (!confirmed) {
                        confirmDelete = true;
                        return;
                    }
                    Presets.delete(p);
                    reloadPresets("");
                    say("Конфиг удалён");
                }
            }
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("rpm").error("Config action failed", e);
            say("Не получилось");
        }
    }

    /* ---------- input ---------- */

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (config.sounds) {
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                    .forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
        double x = (event.x() - originX) / scale, y = (event.y() - originY) / scale;
        pressX = x;
        pressY = y;
        if (naming != null) {
            if (in(x, y, 350, 302, 125, 24)) endName(true);
            else if (in(x, y, 485, 302, 125, 24)) endName(false);
            else super.mouseClicked(event, doubleClick);
            return true;
        }
        int[] navX = {375, 496, 608, 725};
        for (int i = 0; i < 4; i++) {
            if (!in(x, y, navX[i], 56, 100, 29)) continue;
            if (i == 1) {
                minecraft.gui.setScreen(new StudioScreen(this, category));
                return true;
            }
            page = i == 0 ? FAVORITES : i == 2 ? CATALOG : CONFIGS;
            picking = false;
            cross = false;
            moving = null;
            scroll = 0;
            if (page == CONFIGS) reloadPresets("");
            return true;
        }
        if (in(x, y, 847, 56, 36, 29)) {
            page = SETTINGS;
            picking = false;
            cross = false;
            moving = null;
            scroll = 0;
            refreshFound();
            return true;
        }
        for (int i = 0; i < 4; i++) {
            if (!in(x, y, 71 + i * 108, 509, 102, 22)) continue;
            if (i == 0) onClose();
            else if (i == 1) reset();
            else if (i == 2) minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options));
            else share();
            return true;
        }
        if (picking) {
            if (in(x, y, 80, 104, 180, 30)) pickTab = 0;
            else if (in(x, y, 268, 104, 180, 30)) pickTab = 1;
            else if (in(x, y, 844, 104, 38, 30)) picking = false;
            for (int i = 0; i < 8; i++) {
                int[] c = themeCard(i);
                if (in(x, y, c[0], c[1], c[2], c[3])) {
                    config.theme = pickTab * 8 + i;
                    config.save();
                }
            }
            return true;
        }
        if (page == SETTINGS) {
            clickSettings(x, y);
            return true;
        }
        if (page == CONFIGS) {
            clickConfigs(x, y);
            return true;
        }
        if (!cross && in(x, y, 79, 141, 205, 18)) {
            if (query.isEmpty()) {
                askName("Поиск по пакам", "", value -> {
                    query = value;
                    scroll = 0;
                });
            } else {
                query = "";
                scroll = 0;
            }
        } else if (in(x + 597, y, 685, 447, 86, 27)) {
            picking = true;
            pickTab = themeIndex() / 8;
        } else if (in(x + 597, y, 782, 447, 90, 27)) {
            if (cross) pane.apply();
            else applySelected();
        } else if (page == CATALOG && clickSide(x, y) || clickTabs(x, y)) {
            return true;
        } else if (cross) {
            pane.click(x, y, doubleClick);
        } else {
            clickCards(x, y);
        }
        return true;
    }

    private void reset() {
        if (cross) {
            pane.reset();
            return;
        }
        config.packs.forEach(e -> e.selected = false);
        apply(List.of());
    }

    private void clickConfigs(double x, double y) {
        if (in(x, y, 83, 112, 197, 24)) {
            askName("Имя конфига", "", n -> saveAs(n, null));
            return;
        }
        for (int row = 0; row < 8 && scroll + row < presets.size(); row++) {
            if (in(x, y, 83, 144 + row * 40, 197, 36)) {
                preset = scroll + row;
                confirmDelete = false;
                return;
            }
        }
        if (preset < 0 || preset >= presets.size()) return;
        for (int i = 0; i < ACTIONS.length; i++) {
            if (in(x, y, 320 + i % 3 * 188, 412 + i / 3 * 32, 180, 26)) {
                action(i);
                return;
            }
        }
    }

    private int sideAt(double x, double y) {
        for (int col = 0; col < 24 && sideScroll + col < sideCount(); col++) {
            if (in(x, y, 74 + col * 34, 99, 32, 30)) return sideScroll + col;
        }
        return -1;
    }

    private boolean clickSide(double x, double y) {
        int i = sideAt(x, y);
        if (i < 0) return false;
        if (i > crosshairRow()) {
            askName("Новая категория", "", name -> {
                config.categories.add(name);
                config.save();
            });
        } else if (i == crosshairRow()) {
            cross = true;
            moving = null;
            tab = "";
            scroll = 0;
            pane.open();
        } else if (i >= CATEGORIES.length && y < 111 && (x - 74) % 34 > 20) {
            moving = null;
            deleteCategory(i);
        } else {
            if (moving != null) {
                moving.category = i;
                moving.sub = "";
                moving = null;
                config.save();
                say("Перенесён: " + categoryName(i));
            }
            cross = false;
            category = i;
            tab = "";
            scroll = 0;
        }
        return true;
    }

    private boolean clickTabs(double x, double y) {
        String[] tabs = tabs();
        int tx = 304;
        for (int i = 0; i < tabs.length; i++) {
            int w = font.width(Lang.t(tabs[i])) + 14;
            if (in(x, y, tx, 136, w, 17)) {
                String name = i == 0 && cross ? "" : tabs[i];
                if (moving != null) {
                    moving.category = category;
                    moving.sub = name;
                    moving = null;
                    config.save();
                }
                tab = name;
                scroll = 0;
                return true;
            }
            tx += w + 4;
        }
        return false;
    }

    private void clickCards(double x, double y) {
        List<Config.Entry> list = shown();
        int total = cardCount();
        for (int slot = 0; slot < 15 && scroll * 5 + slot < total; slot++) {
            int[] c = card(slot);
            if (!in(x, y, c[0], c[1], c[2], c[3])) continue;
            int index = scroll * 5 + slot;
            Config.Entry e = entryAt(list, index);
            if (page == CATALOG && index == total - 1) {
                scan();
            } else if (page == CATALOG && index == 0) {
                list.forEach(p -> p.selected = false);
                focus = null;
                config.save();
                status = "Стандартный вид: нажмите «Готово»";
            } else if (e != null && in(x, y, c[0] + c[2] - 24, c[1], 24, 26)) {
                if (!config.favorites.remove(e.file)) config.favorites.add(e.file);
                config.save();
            } else if (e != null && in(x, y, c[0], c[1], 22, 26)) {
                if (e == doomed) {
                    deletePack(e);
                } else {
                    doomed = e;
                    say("Нажмите ✕ ещё раз: пак удалится с компьютера");
                }
            } else if (e != null && page == CATALOG && in(x, y, c[0] + 22, c[1], 22, 26)) {
                moving = e;
                status = "Выберите категорию сверху";
            } else if (e != null) {
                // selected on release, unless the card gets dragged
                dragEntry = e;
            }
            return;
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (slider >= 0) {
            slide((event.x() - originX) / scale);
            return true;
        }
        if (dragEntry == null) return super.mouseDragged(event, dragX, dragY);
        double x = (event.x() - originX) / scale, y = (event.y() - originY) / scale;
        if (page == CATALOG && Math.abs(x - pressX) + Math.abs(y - pressY) > 8) dragging = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (slider >= 0) {
            slider = -1;
            config.save();
            return true;
        }
        if (dragEntry == null) return super.mouseReleased(event);
        Config.Entry e = dragEntry;
        dragEntry = null;
        if (!dragging) {
            e.selected = !e.selected;
            if (e.selected) exclusive(e);
            focus = e;
        } else {
            dragging = false;
            double x = (event.x() - originX) / scale, y = (event.y() - originY) / scale;
            int i = sideAt(x, y);
            if (i >= 0 && i < crosshairRow()) {
                e.category = i;
                e.sub = "";
                say("Перенесён: " + categoryName(i));
            } else {
                reorder(e, x, y);
            }
        }
        config.save();
        return true;
    }

    /** Removes the pack from the mod and its file from the resourcepacks folder. */
    private void deletePack(Config.Entry e) {
        doomed = null;
        focus = null;
        config.packs.remove(e);
        config.favorites.remove(e.file);
        config.pendingDelete.add(e.file);
        // counted as ours, so applying switches it off and the file can be deleted
        if (!config.applied.contains(e.id())) config.applied.add(e.id());
        config.save();
        Previews.forget(e.file);
        applySelected();
        say("Пак удалён");
    }

    /** Dropping a card on another puts it there; later in the list means higher priority. */
    private void reorder(Config.Entry e, double x, double y) {
        List<Config.Entry> list = shown();
        for (int slot = 0; slot < 15; slot++) {
            int[] c = card(slot);
            Config.Entry target = entryAt(list, scroll * 5 + slot);
            if (target != null && target != e && in(x, y, c[0], c[1], c[2], c[3])) {
                int to = config.packs.indexOf(target);
                config.packs.remove(e);
                config.packs.add(to, e);
                return;
            }
        }
    }

    @Override
    public boolean mouseScrolled(double sx, double sy, double dx, double dy) {
        double x = (sx - originX) / scale;
        int step = (int) Math.signum(dy);
        if (page == CATALOG && (sy - originY) / scale < 132) sideScroll -= step;
        else scroll = Math.max(0, scroll - step);
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        Path dir = minecraft.getResourcePackDirectory();
        if (page == CONFIGS) {
            for (Path file : files) {
                try {
                    String name = Presets.importZip(file, dir);
                    reloadPresets(name == null ? "" : name);
                    say(name == null ? "Это не конфиг" : "Конфиг добавлен: " + name);
                } catch (IOException | RuntimeException e) {
                    LoggerFactory.getLogger("rpm").error("Cannot import", e);
                    say("Не получилось");
                }
            }
            return;
        }
        if (page == SETTINGS) {
            for (Path file : files) {
                String name = copy(file, dir);
                if (name != null) addPack(name);
            }
            refreshFound();
            return;
        }
        if (cross) {
            pane.addFiles(files);
            return;
        }
        int target = category;
        String targetTab = tab;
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

    @Override
    public void onClose() {
        if (naming != null) {
            endName(false);
            return;
        }
        if (closing == 0) closing = Util.getMillis();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /* ---------- loading and saving packs ---------- */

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
        // last, so its item models win over other packs
        if (config.big != 0) chosen.add("file/" + BIG_PACK);
        for (Config.Entry e : config.packs) {
            if (chosen.contains(e.id()) && InstantSword.supports(e.file,
                    config.fastSwap)) {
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

    /** Adds packs from the resourcepacks folder that are not in the library yet to the open category. */
    private void scan() {
        int added = 0;
        int skipped = 0;
        try (var files = Files.list(minecraft.getResourcePackDirectory())) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (name.equals(BIG_PACK) || config.packs.stream().anyMatch(e -> e.file.equals(name))) continue;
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
}
