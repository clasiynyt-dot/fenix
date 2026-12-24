package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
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
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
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
    /** Pack waiting for a new category, or null. */
    private Config.Entry moving;
    /** Sidebar icons in category order; the last one belongs to crosshairs. */
    private final ItemStack[] icons = Stream.of(Items.TOTEM_OF_UNDYING, Items.DIAMOND_CHESTPLATE,
            Items.DIAMOND_SWORD, Items.MACE, Items.STICK, Items.SHIELD, Items.ENCHANTED_BOOK, Items.FLINT_AND_STEEL,
            Items.CHEST, Items.APPLE, Items.WRITABLE_BOOK, Items.FIREWORK_ROCKET, Items.GLOWSTONE_DUST,
            Items.GRASS_BLOCK, Items.ENDER_PEARL, Items.REDSTONE, Items.SPYGLASS).map(ItemStack::new).toArray(ItemStack[]::new);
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

    private int panelWidth() { return Math.min(width - 8, 540); }
    private int panelHeight() { return Math.min(height - 8, 280); }
    private int left() { return (width - panelWidth()) / 2; }
    private int right() { return left() + panelWidth(); }
    private int top() {
        float shown = closing == 0 ? Ui.ease(opened, 220) : 1 - Ui.ease(closing, 160);
        return (height - panelHeight()) / 2 + Math.round((1 - shown) * height);
    }
    private int bottom() { return top() + panelHeight(); }
    private int listLeft() { return left() + 102; }
    /** The player model is left out when the window is too narrow for it. */
    private int modelWidth() { return panelWidth() >= 440 ? 100 : 0; }
    private int listRight() { return right() - 4 - modelWidth(); }
    private int cardWidth() { return (listRight() - listLeft() - 4) / 2; }
    private int cardX(int i) { return listLeft() + i % 2 * (cardWidth() + 4); }
    private int cardY(int i) { return top() + 4 + i / 2 * 42; }
    private int cardsPerPage() { return Math.max(1, (panelHeight() - 48) / 42) * 2; }

    private List<Config.Entry> shown() {
        return config.packs.stream().filter(e -> e.category == category).toList();
    }

    private void box(GuiGraphicsExtractor g, int x1, int y1, int x2, int color, String label) {
        Ui.round(g, x1, y1, x2, y1 + 12, color);
        if (in(mouseX, mouseY, x1, y1, x2, 12)) Ui.round(g, x1, y1, x2, y1 + 12, 0x30FFFFFF);
        int indent = x1 == left() + 4 ? 16 : 3;
        g.text(font, font.plainSubstrByWidth(label, x2 - x1 - indent - 1), x1 + indent, y1 + 2, THEMES[theme()].text(), false);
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
            box(g, left() + 4, y, left() + 96, i == category ? t.accent() : t.item(), CATEGORIES[i]);
        }

        box(g, left() + 4, top() + 4 + CATEGORIES.length * 13, left() + 96, t.item(), "Прицелы");

        for (int i = 0; i < icons.length; i++) {
            g.pose().pushMatrix();
            g.pose().translate(left() + 6, top() + 4 + i * 13);
            g.pose().scale(0.75f, 0.75f);
            g.item(icons[i], 0, 0);
            g.pose().popMatrix();
        }

        List<Config.Entry> list = shown();
        for (int i = 0; i < cardsPerPage() && scroll * 2 + i < list.size(); i++) {
            Config.Entry e = list.get(scroll * 2 + i);
            // cards rise into place one after another
            int rise = Math.round((1 - Ui.ease(switched + i * 30L, 220)) * 12);
            int x = cardX(i), y = cardY(i) + rise, w = cardWidth();
            Ui.round(g, x, y, x + w, y + 38, e.selected ? t.accent() : t.item());
            if (in(mouseX, mouseY, x, cardY(i), x + w, 38)) Ui.round(g, x, y, x + w, y + 38, 0x25FFFFFF);
            Previews.Preview p = Previews.get(e.file);
            Ui.round(g, x + 3, y + 3, x + 35, y + 35, 0x40000000);
            if (p.icon() != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, p.icon(), x + 3, y + 3, 0, 0, 32, 32, 32, 32);
            }
            g.text(font, font.plainSubstrByWidth(e.file, w - 42), x + 39, y + 4, t.text(), false);
            g.text(font, font.plainSubstrByWidth(p.description(), w - 42), x + 39, y + 15,
                    t.text() & 0xB0FFFFFF, false);
            g.text(font, "⇄", x + w - 48, y + 27, t.text(), false);
            g.text(font, "▲", x + w - 30, y + 27, t.text(), false);
            g.text(font, "✕", x + w - 14, y + 27, t.text(), false);
        }
        if (list.isEmpty()) g.text(font, "Здесь пока пусто", listLeft() + 5, top() + 10, t.text(), false);

        if (modelWidth() > 0 && minecraft.player != null) {
            int x1 = listRight() + 4, x2 = right() - 4;
            Ui.round(g, x1, top() + 4, x2, bottom() - 44, t.item());
            // the model turns its head and body towards the cursor
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, top() + 8, x2, bottom() - 48,
                    Math.min(70, (panelHeight() - 60) / 3), 0.0625F, mouseX, mouseY, minecraft.player);
        }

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
            if (in(x, y, left() + 4, top() + 4 + i * 13, left() + 96, 12)) {
                if (moving != null) {
                    moving.category = i;
                    moving = null;
                    config.save();
                    status = "Перенесён: " + CATEGORIES[i];
                }
                category = i;
                scroll = 0;
                switched = Util.getMillis();
                return true;
            }
        }
        if (in(x, y, left() + 4, top() + 4 + CATEGORIES.length * 13, left() + 96, 12)) {
            moving = null;
            minecraft.gui.setScreen(new CrosshairScreen(config, this));
            return true;
        }
        List<Config.Entry> list = shown();
        for (int i = 0; i < cardsPerPage() && scroll * 2 + i < list.size(); i++) {
            int cx = cardX(i), cy = cardY(i), w = cardWidth();
            if (!in(x, y, cx, cy, cx + w, 38)) continue;
            Config.Entry e = list.get(scroll * 2 + i);
            boolean controls = y >= cy + 24;
            if (controls && x >= cx + w - 18) {
                config.packs.remove(e);
                moving = null;
                status = "Убран из библиотеки. Файл сохранён";
            } else if (controls && x >= cx + w - 36) {
                moveUp(list, scroll * 2 + i);
            } else if (controls && x >= cx + w - 54) {
                moving = e;
                status = "Выберите категорию слева";
                return true;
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
        int max = Math.max(0, (shown().size() + 1) / 2 - cardsPerPage() / 2);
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
