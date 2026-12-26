package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Crosshair picker: search and filters on top, cards on the left, live preview on the right. */
public class CrosshairScreen extends Screen {
    private static final String[] FILTERS = {"Все", "★", "Кресты", "Точки", "Круги", "Свои"};
    private static final int[] PREVIEW_COLORS = {0xFF4E7A34, 0xFF8FB8F0, 0xFF101014};

    private final Config config;
    private final Screen parent;
    private final long opened = Util.getMillis();

    private List<String> all = List.of();
    private List<String> shown = List.of();
    private EditBox search;
    private String query = "";
    private int filter;
    private int scroll;
    private int backdrop;
    private String selected;
    /** Name waiting for a second click before it is deleted. */
    private String confirm = "";
    private String status = "Клик: предпросмотр, двойной клик: сразу применить";
    private int mouseX;
    private int mouseY;

    CrosshairScreen(Config config, Screen parent) {
        super(Component.literal("Прицелы"));
        this.config = config;
        this.parent = parent;
        this.selected = config.crosshair;
    }

    @Override
    protected void init() {
        search = new EditBox(font, left() + 70, top() + 6, Math.min(160, panelWidth() - 100), 16,
                Component.literal("Поиск"));
        search.setMaxLength(32);
        search.setValue(query);
        search.setHint(Component.literal("Поиск по названию"));
        search.setResponder(value -> {
            query = value;
            refilter();
        });
        addWidget(search);
        all = Crosshairs.list();
        refilter();
    }

    private int panelWidth() { return Math.min(width - 8, 480); }
    private int panelHeight() { return Math.min(height - 8, 270); }
    private int left() { return (width - panelWidth()) / 2; }
    private int right() { return left() + panelWidth(); }
    private int top() {
        return (height - panelHeight()) / 2 + Math.round((1 - Ui.ease(opened, 200)) * 16);
    }
    private int bottom() { return top() + panelHeight(); }
    private int sideLeft() { return right() - 138; }
    private int columns() { return Math.max(1, (sideLeft() - left() - 8) / 64); }
    private int rows() { return Math.max(1, (panelHeight() - 58) / 66); }
    private int cardX(int i) { return left() + 8 + i % columns() * 64; }
    private int cardY(int i) { return top() + 44 + i / columns() * 66; }
    private int applyY() { return bottom() - 40; }

    private static String title(String file) {
        String name = file.substring(0, file.length() - 4);
        if (!Crosshairs.BUILT_IN.contains(file)) return name;
        String color = name.endsWith("white") ? "бел." : name.endsWith("green") ? "зел."
                : name.endsWith("cyan") ? "гол." : name.endsWith("red") ? "красн." : "жёлт.";
        String shape = name.contains("cross") ? "Крест " : name.contains("dot") ? "Точка " : "Круг ";
        return shape + color;
    }

    private boolean matches(String file) {
        if (!title(file).toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT))) return false;
        boolean builtIn = Crosshairs.BUILT_IN.contains(file);
        return switch (filter) {
            case 1 -> config.crossFavorites.contains(file);
            case 2 -> builtIn && file.contains("cross");
            case 3 -> builtIn && file.contains("dot");
            case 4 -> builtIn && file.contains("circle");
            case 5 -> !builtIn;
            default -> true;
        };
    }

    private void refilter() {
        shown = all.stream().filter(this::matches).toList();
        scroll = 0;
    }

    private static boolean in(double x, double y, int x1, int y1, int w, int h) {
        return x >= x1 && x < x1 + w && y >= y1 && y < y1 + h;
    }

    private int theme() { return Math.floorMod(config.theme, PackScreen.THEMES.length); }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int color) {
        boolean over = in(mouseX, mouseY, x, y, w, h);
        if (over) Ui.glow(g, x, y, x + w, y + h, color & 0xFFFFFF);
        Ui.round(g, x - 1, y - 1, x + w + 1, y + h + 1, ThemeArt.RIM[theme()]);
        Ui.round(g, x, y, x + w, y + h, 0xF0222838);
        Ui.round(g, x, y, x + w, y + h, color);
        if (over) ThemeArt.sheen(g, x, y, x + w, y + h);
        String cut = font.plainSubstrByWidth(label, w - 2);
        g.text(font, cut, x + (w - font.width(cut)) / 2, y + (h - 8) / 2, 0xFFFFFFFF, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        int theme = theme();
        ThemeArt.use(theme);
        PackScreen.Theme t = PackScreen.THEMES[theme];
        Backdrop.draw(g, width, height, Ui.ease(opened, 300));
        Ui.round(g, left() - 1, top() - 1, right() + 1, bottom() + 1, ThemeArt.RIM[theme]);
        Ui.gradient(g, left(), top(), right(), bottom(), t.panel() | 0xD0000000, PackScreen.PANEL_BOTTOM[theme]);
        ThemeArt.dress(g, theme, left(), top(), right(), bottom());

        g.text(font, "Прицелы", left() + 10, top() + 10, t.text(), false);
        search.extractRenderState(g, mouseX, mouseY, delta);
        button(g, right() - 22, top() + 6, 16, 16, "✕", t.item());

        int fx = left() + 8;
        for (int i = 0; i < FILTERS.length; i++) {
            int w = font.width(FILTERS[i]) + 12;
            button(g, fx, top() + 27, w, 12, FILTERS[i], i == filter ? t.accent() : t.item());
            fx += w + 4;
        }
        drawCards(g, t);
        drawPreview(g, t);
        g.text(font, font.plainSubstrByWidth(status, sideLeft() - left() - 14), left() + 8, bottom() - 11,
                t.text(), false);
    }

    private void drawCards(GuiGraphicsExtractor g, PackScreen.Theme t) {
        int page = columns() * rows();
        // the tile after the last card adds your own picture
        for (int i = 0; i < page && scroll * columns() + i <= shown.size(); i++) {
            int index = scroll * columns() + i;
            int x = cardX(i), y = cardY(i);
            boolean over = in(mouseX, mouseY, x, y, 60, 62);
            if (over) y -= 1;
            if (index == shown.size()) {
                button(g, x, y, 60, 62, "+ Свой", t.item());
                continue;
            }
            String name = shown.get(index);
            boolean applied = name.equals(config.crosshair);
            boolean marked = name.equals(selected);
            Ui.round(g, x + 2, y + 3, x + 62, y + 65, 0x40000000);
            if (applied) Ui.glow(g, x, y, x + 60, y + 62, 0x55FF88);
            Ui.round(g, x - 1, y - 1, x + 61, y + 63,
                    applied ? 0xFF55FF88 : marked ? 0xFFFFFFFF : ThemeArt.RIM[theme()]);
            Ui.round(g, x, y, x + 60, y + 62, 0xE0181A22);
            if (over) ThemeArt.sheen(g, x, y, x + 60, y + 62);
            Crosshairs.draw(g, name, x + 30, y + 24, 30);
            String label = font.plainSubstrByWidth(applied ? "✔ Выбран" : title(name), 56);
            g.text(font, label, x + 30 - font.width(label) / 2, y + 50, applied ? 0xFF55FF88 : 0xFFFFFFFF, false);
            boolean favorite = config.crossFavorites.contains(name);
            if (favorite || over) g.text(font, favorite ? "★" : "☆", x + 49, y + 3, 0xFFFFD45A, false);
        }
        if (shown.isEmpty()) g.text(font, "Ничего не найдено", left() + 76, top() + 70, t.text(), false);
    }

    private void drawPreview(GuiGraphicsExtractor g, PackScreen.Theme t) {
        int x = sideLeft(), w = 130, y = top() + 27;
        Ui.round(g, x - 1, y - 1, x + w + 1, y + 79, ThemeArt.RIM[theme()]);
        Ui.round(g, x, y, x + w, y + 78, PREVIEW_COLORS[backdrop]);
        boolean custom = all.contains(selected);
        if (custom) {
            Crosshairs.draw(g, selected, x + w / 2 + config.crossX, y + 39 + config.crossY,
                    Math.min(65, config.crossSize));
        } else {
            g.fill(x + w / 2 - 5, y + 39, x + w / 2 + 6, y + 40, 0xFFFFFFFF);
            g.fill(x + w / 2, y + 34, x + w / 2 + 1, y + 45, 0xFFFFFFFF);
        }
        g.text(font, "фон: клик", x + 4, y + 67, 0x90FFFFFF, false);
        String name = custom ? title(selected) : "Стандартный";
        g.text(font, font.plainSubstrByWidth(name, w), x, y + 83, t.text(), false);

        g.text(font, "Разм. " + config.crossSize + "  " + config.crossX + "/" + config.crossY, x, y + 98, t.text(), false);
        button(g, x + w - 34, y + 96, 15, 12, "−", t.item());
        button(g, x + w - 15, y + 96, 15, 12, "+", t.item());
        String[] moves = {"←", "→", "↑", "↓", "⊙"};
        for (int i = 0; i < moves.length; i++) button(g, x + i * 27, y + 113, 22, 12, moves[i], t.item());
        if (custom) {
            boolean favorite = config.crossFavorites.contains(selected);
            button(g, x, y + 130, 63, 12, favorite ? "★ Убрать" : "☆ В избр.", t.item());
            if (!Crosshairs.BUILT_IN.contains(selected)) {
                button(g, x + 67, y + 130, 63, 12, confirm.equals(selected) ? "Точно?" : "Удалить",
                        confirm.equals(selected) ? 0xFFC03030 : t.item());
            }
        }
        button(g, x, applyY(), w, 18, "Применить", t.accent());
        button(g, x, applyY() + 22, w, 12, "Стандартный", t.item());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (in(x, y, right() - 22, top() + 6, 16, 16)) {
            onClose();
            return true;
        }
        int fx = left() + 8;
        for (int i = 0; i < FILTERS.length; i++) {
            int w = font.width(FILTERS[i]) + 12;
            if (in(x, y, fx, top() + 27, w, 12)) {
                filter = i;
                refilter();
                return true;
            }
            fx += w + 4;
        }
        int page = columns() * rows();
        for (int i = 0; i < page && scroll * columns() + i <= shown.size(); i++) {
            if (!in(x, y, cardX(i), cardY(i), 60, 62)) continue;
            int index = scroll * columns() + i;
            if (index == shown.size()) {
                all = Crosshairs.list();
                refilter();
                filter = 0;
                status = "Перетащите PNG в окно или положите в config/rpm/crosshairs";
                return true;
            }
            String name = shown.get(index);
            if (x >= cardX(i) + 46 && y < cardY(i) + 15) {
                toggleFavorite(name);
            } else {
                selected = name;
                confirm = "";
                if (doubleClick) apply();
            }
            return true;
        }
        if (clickPreview(x, y)) return true;
        return super.mouseClicked(event, doubleClick);
    }

    private boolean clickPreview(double mx, double my) {
        int x = sideLeft(), w = 130, y = top() + 27;
        if (in(mx, my, x, y, w, 78)) {
            backdrop = (backdrop + 1) % PREVIEW_COLORS.length;
        } else if (in(mx, my, x + w - 34, y + 96, 15, 12)) {
            config.crossSize = Math.max(3, config.crossSize - 2);
        } else if (in(mx, my, x + w - 15, y + 96, 15, 12)) {
            config.crossSize = Math.min(65, config.crossSize + 2);
        } else if (in(mx, my, x, y + 113, w, 12)) {
            switch (Math.min(4, (int) (mx - x) / 27)) {
                case 0 -> config.crossX--;
                case 1 -> config.crossX++;
                case 2 -> config.crossY--;
                case 3 -> config.crossY++;
                default -> {
                    config.crossX = 0;
                    config.crossY = 0;
                }
            }
        } else if (all.contains(selected) && in(mx, my, x, y + 130, 63, 12)) {
            toggleFavorite(selected);
        } else if (all.contains(selected) && !Crosshairs.BUILT_IN.contains(selected)
                && in(mx, my, x + 67, y + 130, 63, 12)) {
            delete();
        } else if (in(mx, my, x, applyY(), w, 18)) {
            apply();
        } else if (in(mx, my, x, applyY() + 22, w, 12)) {
            selected = "";
            config.crosshair = "";
            status = "Возвращён стандартный прицел";
        } else {
            return false;
        }
        config.save();
        return true;
    }

    /** An empty selection means the vanilla crosshair. */
    private void apply() {
        config.crosshair = all.contains(selected) ? selected : "";
        config.save();
        status = config.crosshair.isEmpty() ? "Стандартный прицел" : "✔ Применён: " + title(selected);
    }

    private void toggleFavorite(String name) {
        if (!config.crossFavorites.remove(name)) config.crossFavorites.add(name);
        config.save();
        if (filter == 1) refilter();
    }

    private void delete() {
        if (!confirm.equals(selected)) {
            confirm = selected;
            status = "Нажмите ещё раз, чтобы удалить файл";
            return;
        }
        try {
            Files.delete(Crosshairs.dir().resolve(selected));
            Crosshairs.forget(selected);
            config.crossFavorites.remove(selected);
            if (selected.equals(config.crosshair)) config.crosshair = "";
            selected = "";
            all = Crosshairs.list();
            refilter();
            status = "Прицел удалён";
        } catch (IOException e) {
            status = "Не удалось удалить файл";
        }
        confirm = "";
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int total = (shown.size() + 1 + columns() - 1) / columns();
        scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, total - rows()));
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> dropped) {
        int added = 0;
        for (Path file : dropped) {
            String name = file.getFileName().toString();
            Path target = Crosshairs.dir().resolve(name);
            if (!name.toLowerCase(Locale.ROOT).endsWith(".png") || Files.exists(target)) continue;
            try {
                Files.copy(file, target);
                added++;
                selected = name;
            } catch (IOException e) {
                // counted as not added
            }
        }
        all = Crosshairs.list();
        refilter();
        status = "Добавлено: " + added + " из " + dropped.size();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
