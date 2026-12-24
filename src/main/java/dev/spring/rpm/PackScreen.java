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
            new Theme("Прозрачная", 0xB0202630, 0x30FFFFFF, 0xFF45A553, 0xFFFFFFFF),
            new Theme("Зимняя", 0xF01B3A66, 0x40DDF0FF, 0xFF3D9FDB, 0xFFFFFFFF),
            new Theme("Летняя", 0xF01E86BE, 0x45FFFFFF, 0xFFF06A22, 0xFFFFFFFF),
            new Theme("Весенняя", 0xF0CFEFD9, 0xB0FFFFFF, 0xFFE0588F, 0xFF24401F),
            new Theme("Осенняя", 0xF0431B12, 0x40FFD9A0, 0xFFD9781A, 0xFFFFEBCB)};
    /** Second gradient colour of each theme. */
    static final int[] PANEL_BOTTOM = {0xB0141922, 0xF05C93C4, 0xF0E08A3C, 0xF0FFDCEA, 0xF0A0521C};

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
    private int sideScroll;
    private Config.Entry focus;
    private long notifiedAt;
    private String notice = "";
    private final ItemStack customIcon = new ItemStack(Items.NAME_TAG);
    private String status = "Перетащите ZIP в окно игры";

    public PackScreen(Config config) {
        super(Component.literal("Resource Pack Manager"));
        this.config = config;
    }

    private int panelWidth() { return Math.min(width - 8, 600); }
    private int panelHeight() { return Math.min(height - 8, 300); }
    private int left() { return (width - panelWidth()) / 2; }
    private int right() { return left() + panelWidth(); }
    private int top() {
        float shown = closing == 0 ? Ui.ease(opened, 220) : 1 - Ui.ease(closing, 160);
        return (height - panelHeight()) / 2 + Math.round((1 - shown) * height);
    }
    private int bottom() { return top() + panelHeight(); }
    private int sideWidth() { return panelWidth() >= 440 ? 130 : 110; }
    /** Right edge of the library window; the preview window starts after a gap. */
    private int mainRight() { return right() - sideWidth() - 8; }
    private int gridLeft() { return left() + 104; }
    private int columns() { return Math.max(1, (mainRight() - gridLeft() - 2) / 56); }
    private int gridRows() { return Math.max(1, (panelHeight() - 30) / 60); }
    private int tileX(int i) { return gridLeft() + i % columns() * 56; }
    private int tileY(int i) { return top() + 8 + i / columns() * 60; }
    private int sideTop() { return top() + 24; }

    private int sideCount() { return CATEGORIES.length + config.categories.size() + 2; }
    private int sideRows() { return Math.max(1, (panelHeight() - 28) / 13); }
    private int crosshairRow() { return sideCount() - 2; }

    private String categoryName(int i) {
        return i < CATEGORIES.length ? CATEGORIES[i] : config.categories.get(i - CATEGORIES.length);
    }

    private String sideLabel(int i) {
        if (i == crosshairRow()) return "Прицелы";
        return i == sideCount() - 1 ? "+ Категория" : categoryName(i);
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
        scroll = 0;
        status = "Категория удалена, паки в «Предметах»";
    }

    private List<Config.Entry> shown() {
        return config.packs.stream().filter(e -> e.category == category).toList();
    }

    private int theme() {
        return Math.floorMod(config.theme, THEMES.length);
    }

    private static boolean in(double x, double y, int x1, int y1, int x2, int h) {
        return x >= x1 && x < x2 && y >= y1 && y < y1 + h;
    }

    private void centered(GuiGraphicsExtractor g, String text, int cx, int y, int max, int color) {
        String cut = font.plainSubstrByWidth(text, max);
        g.text(font, cut, cx - font.width(cut) / 2, y, color, false);
    }

    private void button(GuiGraphicsExtractor g, int x1, int y1, int x2, int h, int color, String label) {
        Ui.round(g, x1, y1, x2, y1 + h, color);
        if (in(mouseX, mouseY, x1, y1, x2, h)) Ui.round(g, x1, y1, x2, y1 + h, 0x30FFFFFF);
        centered(g, label, (x1 + x2) / 2, y1 + (h - 8) / 2, x2 - x1 - 4, THEMES[theme()].text());
    }

    private void window(GuiGraphicsExtractor g, int x1, int x2) {
        Theme t = THEMES[theme()];
        Ui.round(g, x1 + 3, top() + 4, x2 + 3, bottom() + 4, 0x40000000);
        Ui.gradient(g, x1, top(), x2, bottom(), t.panel(), PANEL_BOTTOM[theme()]);
        Ui.scenery(g, theme(), x1, top(), x2, bottom());
        Ui.decor(g, theme(), x1, top(), x2, bottom());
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
        window(g, left(), mainRight());
        window(g, mainRight() + 8, right());

        g.text(font, "Мои паки", left() + 8, top() + 9, t.text(), false);
        button(g, left() + 82, top() + 5, left() + 98, 16, t.item(), "◐");

        sideScroll = Math.clamp(sideScroll, 0, Math.max(0, sideCount() - sideRows()));
        for (int row = 0; row < sideRows() && sideScroll + row < sideCount(); row++) {
            int i = sideScroll + row;
            int y = sideTop() + row * 13;
            if (i == category) Ui.round(g, left() + 4, y, left() + 98, y + 12, t.accent());
            else if (in(mouseX, mouseY, left() + 4, y, left() + 98, 12)) {
                Ui.round(g, left() + 4, y, left() + 98, y + 12, t.item());
            }
            g.text(font, font.plainSubstrByWidth(sideLabel(i), 70), left() + 20, y + 2, t.text(), false);
            if (isCustom(i)) g.text(font, "✕", left() + 90, y + 2, t.text(), false);
            ItemStack icon = sideIcon(i);
            if (icon == null) continue;
            g.pose().pushMatrix();
            g.pose().translate(left() + 6, y);
            g.pose().scale(0.75f, 0.75f);
            g.item(icon, 0, 0);
            g.pose().popMatrix();
        }

        List<Config.Entry> list = shown();
        int page = columns() * gridRows();
        // one extra tile after the last pack is the "add" tile
        for (int i = 0; i < page && scroll * columns() + i <= list.size(); i++) {
            int index = scroll * columns() + i;
            int rise = Math.round((1 - Ui.ease(switched + i * 20L, 220)) * 10);
            int x = tileX(i), y = tileY(i) + rise;
            boolean over = in(mouseX, mouseY, x, tileY(i), x + 52, 56);
            if (index == list.size()) {
                for (int d = 4; d < 48; d += 8) {
                    g.fill(x + d, y, x + d + 4, y + 1, t.text());
                    g.fill(x + d, y + 55, x + d + 4, y + 56, t.text());
                    g.fill(x, y + d, x + 1, y + d + 4, t.text());
                    g.fill(x + 51, y + d, x + 52, y + d + 4, t.text());
                }
                if (over) Ui.round(g, x, y, x + 52, y + 56, t.item());
                centered(g, "+ Свой", x + 26, y + 24, 48, t.text());
                continue;
            }
            Config.Entry e = list.get(index);
            Ui.round(g, x - 1, y - 1, x + 53, y + 57, e.selected ? t.accent() : 0x50FFFFFF);
            Ui.round(g, x, y, x + 52, y + 56, e.selected ? t.panel() : t.item());
            if (e.selected) Ui.round(g, x, y, x + 52, y + 56, t.accent() & 0x70FFFFFF);
            if (over) Ui.round(g, x, y, x + 52, y + 56, 0x25FFFFFF);
            Previews.Preview p = Previews.get(e.file);
            if (p.icon() != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, p.icon(), x + 10, y + 8, 0, 0, 32, 32, 32, 32);
            } else {
                centered(g, "?", x + 26, y + 20, 48, t.text());
            }
            centered(g, title(e), x + 26, y + 45, 48, t.text());
            if (over) {
                g.text(font, "⇄", x + 3, y + 2, t.text(), false);
                g.text(font, "◀", x + 23, y + 2, t.text(), false);
                g.text(font, "✕", x + 43, y + 2, t.text(), false);
            }
        }
        g.text(font, font.plainSubstrByWidth(status, mainRight() - gridLeft() - 4), gridLeft(), bottom() - 19, t.text(), false);

        preview(g, t);

        if (notifiedAt != 0 && Util.getMillis() - notifiedAt < 8000) {
            int w = font.width(notice) + 20;
            int x = mainRight() - 4 - w;
            int drop = Math.round((1 - Ui.ease(notifiedAt, 250)) * -20);
            Ui.round(g, x, top() + 6 + drop, x + w, top() + 24 + drop, 0xF02E9E4F);
            g.text(font, notice, x + 10, top() + 11 + drop, 0xFFFFFFFF, false);
        }
    }

    private static String title(Config.Entry e) {
        return e.file.toLowerCase(Locale.ROOT).endsWith(".zip") ? e.file.substring(0, e.file.length() - 4) : e.file;
    }

    /** Right window: the player, the pack clicked last and the two main buttons. */
    private void preview(GuiGraphicsExtractor g, Theme t) {
        int x1 = mainRight() + 14, x2 = right() - 6, cx = (x1 + x2) / 2;
        g.text(font, "Выбрано: " + config.packs.stream().filter(e -> e.selected).count(), x1, top() + 8, t.text(), false);
        int modelBottom = top() + 20 + (panelHeight() - 20) / 2;
        Ui.round(g, x1, top() + 20, x2, modelBottom, t.item());
        if (minecraft.player != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, top() + 22, x2, modelBottom - 2,
                    (modelBottom - top() - 20) * 2 / 5, 0.0625F, mouseX, mouseY, minecraft.player);
        }
        if (focus != null && config.packs.contains(focus)) {
            Previews.Preview p = Previews.get(focus.file);
            int y = modelBottom + 4;
            if (p.icon() != null && bottom() - y > 90) {
                g.blit(RenderPipelines.GUI_TEXTURED, p.icon(), cx - 16, y, 0, 0, 32, 32, 32, 32);
                y += 36;
            }
            centered(g, title(focus), cx, y, x2 - x1, t.text());
            if (y + 22 < bottom() - 44) centered(g, p.description(), cx, y + 11, x2 - x1, t.text() & 0xB0FFFFFF);
        }
        button(g, x1, bottom() - 42, x2, 20, t.accent(), "Применить");
        button(g, x1, bottom() - 19, x2, 14, t.item(), "Сбросить");
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (in(x, y, left() + 82, top() + 5, left() + 98, 16)) {
            config.theme = (theme() + 1) % THEMES.length;
            config.save();
            status = "Тема: " + THEMES[theme()].name();
            return true;
        }
        for (int row = 0; row < sideRows() && sideScroll + row < sideCount(); row++) {
            if (!in(x, y, left() + 4, sideTop() + row * 13, left() + 98, 12)) continue;
            int i = sideScroll + row;
            if (i == crosshairRow()) {
                moving = null;
                minecraft.gui.setScreen(new CrosshairScreen(config, this));
            } else if (i == sideCount() - 1) {
                moving = null;
                minecraft.gui.setScreen(new NameScreen(config, this));
            } else if (isCustom(i) && x >= left() + 86) {
                moving = null;
                deleteCategory(i);
            } else {
                if (moving != null) {
                    moving.category = i;
                    moving = null;
                    config.save();
                    status = "Перенесён: " + categoryName(i);
                }
                category = i;
                scroll = 0;
                switched = Util.getMillis();
            }
            return true;
        }
        List<Config.Entry> list = shown();
        int page = columns() * gridRows();
        for (int i = 0; i < page && scroll * columns() + i <= list.size(); i++) {
            int tx = tileX(i), ty = tileY(i);
            if (!in(x, y, tx, ty, tx + 52, 56)) continue;
            int index = scroll * columns() + i;
            if (index == list.size()) {
                scan();
                return true;
            }
            Config.Entry e = list.get(index);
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
                moveUp(list, index);
            } else {
                e.selected = !e.selected;
                focus = e;
            }
            config.save();
            return true;
        }
        int x1 = mainRight() + 14, x2 = right() - 6;
        if (in(x, y, x1, bottom() - 42, x2, 20)) {
            apply(config.packs.stream().filter(e -> e.selected).map(Config.Entry::id).toList());
        } else if (in(x, y, x1, bottom() - 19, x2, 14)) {
            config.packs.forEach(e -> e.selected = false);
            apply(List.of());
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
        notice = chosen.isEmpty() ? "✔ Паки сброшены" : "✔ " + status;
        notifiedAt = available.size() == chosen.size() ? Util.getMillis() : 0;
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
        if (x < gridLeft()) {
            sideScroll -= (int) Math.signum(dy);
            return true;
        }
        int max = Math.max(0, (shown().size() + columns()) / columns() - gridRows());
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
