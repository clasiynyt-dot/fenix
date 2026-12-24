package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipFile;

public class PackScreen extends Screen {
    private static final String[] CATEGORIES = {"Талисманы", "Броня", "Мечи", "Булавы", "Предметы", "Big Items",
            "Блеск чар", "Fire", "Инвентарь", "Apple Skins", "Fonts", "Particles", "Glow", "World", "Sky", "Оптимизация"};

    record Theme(String name, int panel, int item, int accent, int text) {}

    static final Theme[] THEMES = {
            new Theme("Прозрачная", 0x90101018, 0x40FFFFFF, 0xFF7FD4FF, 0xFFFFFFFF),
            new Theme("Зимняя", 0xE0DCEBF7, 0xFFFFFFFF, 0xFF3C8DDE, 0xFF12324F),
            new Theme("Летняя", 0xE0FFF1C9, 0xFFFFFBEA, 0xFFFF8A00, 0xFF4A2B00),
            new Theme("Весенняя", 0xE0E6F6DF, 0xFFFFF0F5, 0xFFE66A9C, 0xFF24401F),
            new Theme("Осенняя", 0xE03A2416, 0xFF5A3820, 0xFFE8A33D, 0xFFFFE9C7)};

    private final Config config;
    private int category;
    private int scroll;
    private final long opened = Util.getMillis();
    private long switched = opened;
    private long closing;
    private int mouseX;
    private int mouseY;
    private String status = "Перетащите ZIP в окно игры";

    public PackScreen(Config config) {
        super(Component.literal("Resource Pack Manager"));
        this.config = config;
    }

    private int left() { return Math.max(4, width / 2 - 200); }
    private int right() { return Math.min(width - 4, width / 2 + 200); }
    private int top() {
        float shown = closing == 0 ? Ui.ease(opened, 220) : 1 - Ui.ease(closing, 160);
        return Math.max(4, height / 2 - 118) + Math.round((1 - shown) * height);
    }
    private int bottom() { return top() + 232; }
    private int listLeft() { return left() + 90; }
    private int visibleRows() { return 9; }

    private List<Config.Entry> shown() {
        return config.packs.stream().filter(e -> e.category == category).toList();
    }

    private void box(GuiGraphicsExtractor g, int x1, int y1, int x2, int color, String label) {
        Ui.round(g, x1, y1, x2, y1 + 12, color);
        if (in(mouseX, mouseY, x1, y1, x2, 12)) Ui.round(g, x1, y1, x2, y1 + 12, 0x30FFFFFF);
        g.text(font, font.plainSubstrByWidth(label, x2 - x1 - 6), x1 + 3, y1 + 2, THEMES[theme()].text(), false);
    }

    private int theme() {
        return Math.floorMod(config.theme, THEMES.length);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (closing != 0 && Ui.ease(closing, 160) >= 1) {
            minecraft.gui.setScreen(null);
            return;
        }
        Theme t = THEMES[theme()];
        Ui.round(g, left() + 3, top() + 4, right() + 3, bottom() + 4, 0x50000000);
        Ui.round(g, left(), top(), right(), bottom(), t.panel());
        Ui.decor(g, theme(), left(), top(), right(), bottom());

        for (int i = 0; i < CATEGORIES.length; i++) {
            int y = top() + 4 + i * 13;
            box(g, left() + 4, y, left() + 84, i == category ? t.accent() : t.item(), CATEGORIES[i]);
        }

        box(g, left() + 4, top() + 4 + CATEGORIES.length * 13, left() + 84, t.item(), "Прицелы");

        List<Config.Entry> list = shown();
        for (int row = 0; row < visibleRows() && row + scroll < list.size(); row++) {
            Config.Entry e = list.get(row + scroll);
            int y = top() + 4 + row * 20;
            // cards slide in one after another
            int slide = Math.round((1 - Ui.ease(switched + row * 35L, 200)) * 24);
            Ui.round(g, listLeft() + slide, y, right() - 4, y + 18, e.selected ? t.accent() : t.item());
            if (in(mouseX, mouseY, listLeft(), y, right() - 4, 18)) {
                Ui.round(g, listLeft() + slide, y, right() - 4, y + 18, 0x25FFFFFF);
            }
            Previews.Preview p = Previews.get(e.file);
            if (p.icon() != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, p.icon(), listLeft() + 1, y + 1, 0, 0, 16, 16, 16, 16);
            }
            int textWidth = right() - listLeft() - 62;
            g.text(font, font.plainSubstrByWidth(e.file, textWidth), listLeft() + 21, y + 1, t.text(), false);
            g.text(font, font.plainSubstrByWidth(p.description(), textWidth), listLeft() + 21, y + 10,
                    t.text() & 0xB0FFFFFF, false);
            g.text(font, "▲", right() - 34, y + 5, t.text(), false);
            g.text(font, "✕", right() - 16, y + 5, t.text(), false);
        }
        if (list.isEmpty()) g.text(font, "Здесь пока пусто", listLeft() + 5, top() + 10, t.text(), false);

        g.text(font, font.plainSubstrByWidth(status, right() - listLeft() - 96), listLeft(), bottom() - 38, t.text(), false);
        box(g, right() - 84, bottom() - 40, right() - 4, t.item(), "Найти паки");
        int y = bottom() - 24;
        box(g, listLeft(), y, listLeft() + 90, t.accent(), "Применить");
        box(g, listLeft() + 94, y, listLeft() + 174, t.item(), "Сбросить");
        box(g, listLeft() + 178, y, right() - 4, t.item(), "Тема: " + t.name());
    }

    private static boolean in(double x, double y, int x1, int y1, int x2, int h) {
        return x >= x1 && x < x2 && y >= y1 && y < y1 + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (in(x, y, left() + 4, top() + 4 + i * 13, left() + 84, 12)) {
                category = i;
                scroll = 0;
                switched = Util.getMillis();
                return true;
            }
        }
        if (in(x, y, left() + 4, top() + 4 + CATEGORIES.length * 13, left() + 84, 12)) {
            minecraft.gui.setScreen(new CrosshairScreen(config, this));
            return true;
        }
        List<Config.Entry> list = shown();
        for (int row = 0; row < visibleRows() && row + scroll < list.size(); row++) {
            if (!in(x, y, listLeft(), top() + 4 + row * 20, right() - 4, 18)) continue;
            Config.Entry e = list.get(row + scroll);
            if (x >= right() - 20) {
                config.packs.remove(e);
                status = "Убран из библиотеки. Файл сохранён";
            } else if (x >= right() - 38) {
                moveUp(list, row + scroll);
            } else {
                e.selected = !e.selected;
            }
            config.save();
            return true;
        }
        if (in(x, y, right() - 84, bottom() - 40, right() - 4, 12)) {
            scan();
            return true;
        }
        int by = bottom() - 24;
        if (in(x, y, listLeft(), by, listLeft() + 90, 12)) {
            apply(config.packs.stream().filter(e -> e.selected).map(Config.Entry::id).toList());
        } else if (in(x, y, listLeft() + 94, by, listLeft() + 174, 12)) {
            config.packs.forEach(e -> e.selected = false);
            apply(List.of());
        } else if (in(x, y, listLeft() + 178, by, right() - 4, 12)) {
            config.theme = (theme() + 1) % THEMES.length;
            config.save();
        } else {
            return super.mouseClicked(event, doubleClick);
        }
        return true;
    }

    /** Lower in the list means higher priority in game. */
    private void moveUp(List<Config.Entry> list, int index) {
        if (index == 0) return;
        int a = config.packs.indexOf(list.get(index));
        int b = config.packs.indexOf(list.get(index - 1));
        java.util.Collections.swap(config.packs, a, b);
    }

    private void apply(List<String> chosen) {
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
        repo.setSelected(selected);
        minecraft.options.updateResourcePacks(repo);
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
                    config.packs.add(new Config.Entry(name, category));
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

    private static boolean isPack(Path file) {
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
        Path dir = minecraft.getResourcePackDirectory();
        int target = category;
        status = "Импорт…";
        CompletableFuture.supplyAsync(() -> files.stream().map(f -> copy(f, dir)).filter(n -> n != null).toList(), Util.ioPool())
                .thenAcceptAsync(names -> {
                    for (String name : names) {
                        config.packs.removeIf(e -> e.file.equals(name));
                        config.packs.add(new Config.Entry(name, target));
                    }
                    config.save();
                    status = "Добавлено: " + names.size() + " из " + files.size();
                }, minecraft);
    }

    /** Returns the file name, or null if this is not a resource pack ZIP or the copy failed. */
    private static String copy(Path source, Path dir) {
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
        int max = Math.max(0, shown().size() - visibleRows());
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
