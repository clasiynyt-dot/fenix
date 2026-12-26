package dev.spring.rpm;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** The crosshair category: same tiles and columns as the packs, drawn inside the main window. */
final class CrosshairPane {
    static final String[] FILTERS = {"Все", "★ Избранное", "Кресты", "Точки", "Круги", "Свои"};
    private static final int[] BACKDROPS = {0xFF4E7A34, 0xFF8FB8F0, 0xFF101014};

    private final PackScreen screen;
    private final Config config;
    private List<String> all = List.of();
    String query = "";
    private String selected = "";
    private String confirm = "";
    private int backdrop;

    CrosshairPane(PackScreen screen, Config config) {
        this.screen = screen;
        this.config = config;
    }

    void open() {
        all = Crosshairs.list();
        selected = config.crosshair;
        confirm = "";
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private static String title(String file) {
        String name = file.substring(0, file.length() - 4);
        if (!Crosshairs.BUILT_IN.contains(file)) return name;
        String color = name.endsWith("white") ? "бел." : name.endsWith("green") ? "зел."
                : name.endsWith("cyan") ? "гол." : name.endsWith("red") ? "красн." : "жёлт.";
        String shape = name.contains("cross") ? "Крест " : name.contains("dot") ? "Точка " : "Круг ";
        return shape + color;
    }

    private List<String> shown() {
        String filter = screen.tab;
        String needle = query.trim().toLowerCase(Locale.ROOT);
        return all.stream().filter(file -> {
            if (!title(file).toLowerCase(Locale.ROOT).contains(needle)) return false;
            boolean builtIn = Crosshairs.BUILT_IN.contains(file);
            if (filter.equals(FILTERS[1])) return config.crossFavorites.contains(file);
            if (filter.equals(FILTERS[2])) return builtIn && file.contains("cross");
            if (filter.equals(FILTERS[3])) return builtIn && file.contains("dot");
            if (filter.equals(FILTERS[4])) return builtIn && file.contains("circle");
            if (filter.equals(FILTERS[5])) return !builtIn;
            return true;
        }).toList();
    }

    /** Tiles in the grid, counting "standard" and "add". */
    int count() {
        return shown().size() + 2;
    }

    void draw(GuiGraphicsExtractor g, PackScreen.Theme t, int mouseX, int mouseY) {
        List<String> list = shown();
        int page = screen.columns() * screen.gridRows();
        for (int i = 0; i < page && screen.scroll * screen.columns() + i < list.size() + 2; i++) {
            int index = screen.scroll * screen.columns() + i;
            int x = screen.tileX(i), y = screen.tileY(i);
            boolean over = PackScreen.in(mouseX, mouseY, x, y, x + 52, 56);
            if (over) y -= 1;
            if (index == list.size() + 1) {
                screen.button(g, x, y, x + 52, 56, t.item(), "+ Свой");
                continue;
            }
            String name = index == 0 ? "" : list.get(index - 1);
            boolean applied = name.equals(config.crosshair);
            if (applied) Ui.glow(g, x, y, x + 52, y + 56, t.accent() & 0xFFFFFF);
            Ui.round(g, x - 1, y - 1, x + 53, y + 57,
                    applied || name.equals(selected) ? 0xFFFFFFFF : ThemeArt.RIM[screen.theme()]);
            Ui.round(g, x, y, x + 52, y + 56, 0xF0222838);
            Ui.round(g, x, y, x + 52, y + 56, applied ? t.accent() & 0xB0FFFFFF : t.item());
            if (over) ThemeArt.sheen(g, x, y, x + 52, y + 56);
            if (name.isEmpty()) vanilla(g, x + 26, y + 24);
            else Crosshairs.draw(g, name, x + 26, y + 24, 28);
            screen.centered(g, name.isEmpty() ? Lang.t("Стандарт") : Crosshairs.BUILT_IN.contains(name) ? Lang.t(title(name)) : title(name), x + 26, y + 45, 50, 0xFFFFFFFF);
            if (applied) g.text(font(), "✔", x + 43, y + 2, 0xFFFFFFFF, false);
            if (name.isEmpty()) continue;
            boolean favorite = config.crossFavorites.contains(name);
            if (over || favorite && !applied) g.text(font(), favorite ? "★" : "☆", x + 43, y + 12, 0xFFFFD45A, false);
            if (over && !Crosshairs.BUILT_IN.contains(name)) {
                g.text(font(), confirm.equals(name) ? "✕?" : "✕", x + 3, y + 2, 0xFFFF7060, false);
            }
        }
        drawPreview(g, t);
    }

    private static void vanilla(GuiGraphicsExtractor g, int cx, int cy) {
        g.fill(cx - 5, cy, cx + 6, cy + 1, 0xFFFFFFFF);
        g.fill(cx, cy - 5, cx + 1, cy + 6, 0xFFFFFFFF);
    }

    private void drawPreview(GuiGraphicsExtractor g, PackScreen.Theme t) {
        int x1 = screen.mainRight() + 14, x2 = screen.right() - 6, cx = (x1 + x2) / 2, top = screen.top();
        Ui.round(g, x1, top + 20, x2, top + 98, BACKDROPS[backdrop]);
        if (selected.isEmpty()) vanilla(g, cx, top + 59);
        else Crosshairs.draw(g, selected, cx + config.crossX, top + 59 + config.crossY, config.crossSize);
        screen.centered(g, selected.isEmpty() ? Lang.t("Стандартный") : Lang.t(title(selected)), cx, top + 102, x2 - x1, t.text());
        screen.button(g, x1, top + 115, x1 + 16, 12, t.item(), "−");
        screen.button(g, x2 - 16, top + 115, x2, 12, t.item(), "+");
        screen.centered(g, Lang.t("Размер ") + config.crossSize, cx, top + 117, x2 - x1 - 36, t.text());
        String[] moves = {"←", "→", "↑", "↓", "⊙"};
        int step = (x2 - x1) / 5;
        for (int i = 0; i < 5; i++) {
            screen.button(g, x1 + i * step, top + 131, x1 + i * step + step - 2, 12, t.item(), moves[i]);
        }
        screen.centered(g, config.crossX + " / " + config.crossY, cx, top + 147, x2 - x1, t.text());
    }

    /** True if the click belonged to the grid or the preview column. */
    boolean click(double x, double y, boolean doubleClick) {
        List<String> list = shown();
        int page = screen.columns() * screen.gridRows();
        for (int i = 0; i < page && screen.scroll * screen.columns() + i < list.size() + 2; i++) {
            int tx = screen.tileX(i), ty = screen.tileY(i);
            if (!PackScreen.in(x, y, tx, ty, tx + 52, 56)) continue;
            int index = screen.scroll * screen.columns() + i;
            if (index == list.size() + 1) {
                all = Crosshairs.list();
                screen.status = "PNG: перетащите в окно или положите в config/rpm/crosshairs";
                return true;
            }
            String name = index == 0 ? "" : list.get(index - 1);
            if (!name.isEmpty() && x >= tx + 40 && y >= ty + 10 && y < ty + 24) {
                if (!config.crossFavorites.remove(name)) config.crossFavorites.add(name);
                config.save();
            } else if (!name.isEmpty() && x < tx + 16 && y < ty + 13 && !Crosshairs.BUILT_IN.contains(name)) {
                delete(name);
            } else {
                selected = name;
                confirm = "";
                if (doubleClick) apply();
            }
            return true;
        }
        int x1 = screen.mainRight() + 14, x2 = screen.right() - 6, top = screen.top();
        if (PackScreen.in(x, y, x1, top + 20, x2, 78)) {
            backdrop = (backdrop + 1) % BACKDROPS.length;
        } else if (PackScreen.in(x, y, x1, top + 115, x1 + 16, 12)) {
            config.crossSize = Math.max(3, config.crossSize - 2);
        } else if (PackScreen.in(x, y, x2 - 16, top + 115, x2, 12)) {
            config.crossSize = Math.min(65, config.crossSize + 2);
        } else if (PackScreen.in(x, y, x1, top + 131, x2, 12)) {
            switch (Math.min(4, (int) (x - x1) / ((x2 - x1) / 5))) {
                case 0 -> config.crossX--;
                case 1 -> config.crossX++;
                case 2 -> config.crossY--;
                case 3 -> config.crossY++;
                default -> {
                    config.crossX = 0;
                    config.crossY = 0;
                }
            }
        } else {
            return false;
        }
        config.save();
        return true;
    }

    void apply() {
        config.crosshair = selected;
        config.save();
        screen.status = selected.isEmpty() ? "Стандартный прицел" : "✔ Применён: " + title(selected);
    }

    void reset() {
        selected = "";
        apply();
    }

    private void delete(String name) {
        if (!confirm.equals(name)) {
            confirm = name;
            screen.status = "Нажмите ✕ ещё раз, чтобы удалить файл";
            return;
        }
        confirm = "";
        try {
            Files.delete(Crosshairs.dir().resolve(name));
            Crosshairs.forget(name);
            config.crossFavorites.remove(name);
            if (name.equals(config.crosshair)) config.crosshair = "";
            if (name.equals(selected)) selected = "";
            all = Crosshairs.list();
            config.save();
            screen.status = "Прицел удалён";
        } catch (IOException e) {
            screen.status = "Не удалось удалить файл";
        }
    }

    void addFiles(List<Path> dropped) {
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
        screen.status = "Добавлено: " + added + " из " + dropped.size();
    }
}
