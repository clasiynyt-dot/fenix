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

    void draw(GuiGraphicsExtractor g) {
        List<String> list = shown();
        int total = list.size() + 2;
        screen.scroll = Math.clamp(screen.scroll, 0, Math.max(0, (total + 4) / 5 - 3));
        for (int slot = 0; slot < 15 && screen.scroll * 5 + slot < total; slot++) {
            int index = screen.scroll * 5 + slot;
            int[] c = screen.card(slot);
            int x = c[0], y = c[1], w = c[2], h = c[3];
            boolean add = index == total - 1;
            String name = index == 0 || add ? "" : list.get(index - 1);
            boolean applied = !add && name.equals(config.crosshair);
            screen.box(g, x, y, w, h, 0x0AFFFFFF,
                    applied ? 0xFF55FF88 : !add && name.equals(selected) ? 0xFFFFFFFF : 0x30FFFFFF);
            if (add) {
                screen.centered(g, "+", x + w / 2f, y + h / 2f - 22, w, 3, 0xFFFFFFFF);
                screen.centered(g, Lang.t("+ Свой"), x + w / 2f, y + h - 17, w, 1, 0xFFFFFFFF);
                continue;
            }
            if (name.isEmpty()) vanilla(g, x + w / 2, y + h / 2 - 8);
            else Crosshairs.draw(g, name, x + w / 2, y + h / 2 - 8, 34);
            screen.centered(g, name.isEmpty() ? Lang.t("Стандарт")
                    : Crosshairs.BUILT_IN.contains(name) ? Lang.t(title(name)) : "#" + index,
                    x + w / 2f, y + h - 17, w - 10, 1, 0xFFFFFFFF);
            if (name.isEmpty()) continue;
            screen.text(g, config.crossFavorites.contains(name) ? "★" : "☆", x + w - 16, y + 7, 1.2f, 0xFFFFD45A);
            if (!Crosshairs.BUILT_IN.contains(name)) {
                screen.text(g, confirm.equals(name) ? "✕?" : "✕", x + 9, y + 9, 1.2f, 0xFFFF8080);
            }
        }
    }

    private static void vanilla(GuiGraphicsExtractor g, int cx, int cy) {
        g.fill(cx - 5, cy, cx + 6, cy + 1, 0xFFFFFFFF);
        g.fill(cx, cy - 5, cx + 1, cy + 6, 0xFFFFFFFF);
    }

    private static final String[] MOVES = {"←", "→", "↑", "↓", "⊙"};

    void drawPreview(GuiGraphicsExtractor g) {
        Ui.round(g, 685, 116, 872, 280, BACKDROPS[backdrop]);
        if (selected.isEmpty()) vanilla(g, 778, 198);
        else Crosshairs.draw(g, selected, 778 + config.crossX, 198 + config.crossY, config.crossSize);
        screen.centered(g, selected.isEmpty() ? Lang.t("Стандартный") : Lang.t(title(selected)), 778, 292, 190, 1.3f,
                0xFFFFFFFF);
        screen.pill(g, 685, 314, 30, 22, "−", false);
        screen.pill(g, 842, 314, 30, 22, "+", false);
        screen.centered(g, Lang.t("Размер ") + config.crossSize, 778, 321, 120, 1, 0xFFFFFFFF);
        for (int i = 0; i < 5; i++) screen.pill(g, 685 + i * 38, 342, 35, 22, MOVES[i], false);
        screen.centered(g, config.crossX + " / " + config.crossY, 778, 374, 190, 1, 0x99FFFFFF);
    }

    /** Coordinates are on the menu's canvas. */
    void click(double x, double y, boolean doubleClick) {
        List<String> list = shown();
        int total = list.size() + 2;
        for (int slot = 0; slot < 15 && screen.scroll * 5 + slot < total; slot++) {
            int[] c = screen.card(slot);
            if (!PackScreen.in(x, y, c[0], c[1], c[2], c[3])) continue;
            int index = screen.scroll * 5 + slot;
            if (index == total - 1) {
                choose();
                return;
            }
            String name = index == 0 ? "" : list.get(index - 1);
            if (!name.isEmpty() && PackScreen.in(x, y, c[0] + c[2] - 24, c[1], 24, 26)) {
                if (!config.crossFavorites.remove(name)) config.crossFavorites.add(name);
                config.save();
            } else if (!name.isEmpty() && PackScreen.in(x, y, c[0], c[1], 26, 26) && !Crosshairs.BUILT_IN.contains(name)) {
                delete(name);
            } else {
                selected = name;
                confirm = "";
                if (doubleClick) apply();
            }
            return;
        }
        // the preview panel is drawn shifted to the left side
        x += 597;
        y -= 34;
        if (PackScreen.in(x, y, 685, 116, 187, 164)) {
            backdrop = (backdrop + 1) % BACKDROPS.length;
        } else if (PackScreen.in(x, y, 685, 314, 30, 22)) {
            config.crossSize = Math.max(3, config.crossSize - 2);
        } else if (PackScreen.in(x, y, 842, 314, 30, 22)) {
            config.crossSize = Math.min(65, config.crossSize + 2);
        } else if (PackScreen.in(x, y, 685, 342, 187, 22)) {
            switch (Math.min(4, (int) (x - 685) / 38)) {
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
            return;
        }
        config.save();
    }

    private boolean choosing;

    /** Shows the Windows "open file" window; where that is impossible, opens the folder. */
    private void choose() {
        if (choosing) return;
        choosing = true;
        screen.status = "Выберите PNG в открывшемся окне";
        String script = "[Console]::OutputEncoding=[Text.Encoding]::UTF8;Add-Type -AssemblyName System.Windows.Forms;"
                + "$d=New-Object Windows.Forms.OpenFileDialog;$d.Filter='PNG|*.png';$d.Multiselect=$true;"
                + "$o=New-Object Windows.Forms.Form;$o.TopMost=$true;"
                + "if($d.ShowDialog($o) -eq 'OK'){$d.FileNames}";
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                Process process = new ProcessBuilder("powershell", "-NoProfile", "-STA", "-Command", script)
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                String out = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                if (process.waitFor() != 0) return null;
                return out.lines().map(String::trim).filter(line -> !line.isEmpty()).map(Path::of).toList();
            } catch (IOException | InterruptedException | RuntimeException e) {
                return null;
            }
        }).thenAcceptAsync(chosen -> {
            choosing = false;
            if (chosen == null) {
                FriendScreen.open(Crosshairs.dir(), false);
                screen.status = "Положите PNG в открывшуюся папку и откройте прицелы снова";
            } else if (!chosen.isEmpty()) {
                addFiles(chosen);
            } else {
                screen.status = "";
            }
        }, Minecraft.getInstance());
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
