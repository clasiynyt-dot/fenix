package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Language and colour on the left, adding your own resource packs on the right. */
public class SettingsScreen extends Screen {
    private static final String[] LANGUAGES = {"Русский", "English"};

    private final Config config;
    private final Screen parent;
    private List<String> found = List.of();
    private int category;
    private int scroll;
    private String status = "";

    SettingsScreen(Config config, Screen parent) {
        super(Component.literal("skins"));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        refresh();
    }

    private int w() { return Math.min(width - 8, 620); }
    private int h() { return Math.min(height - 8, 340); }
    private int half() { return w() * 2 / 5; }
    private int colW() { return (half() - 24) / 2; }
    private int step() { return Math.max(24, Math.min(32, (h() - 110) / 4)); }
    private int left() { return (width - w()) / 2; }
    private int top() { return (height - h()) / 2; }
    private int colorX(int i) { return left() + 10 + i % 2 * (colW() + 4); }
    private int colorY(int i) { return top() + 76 + i / 2 * step(); }
    private int rightX() { return left() + half() + 8; }
    private int rightW() { return w() - half() - 18; }
    private int rows() { return Math.max(1, (h() - 144) / 16); }

    /** Packs lying in the resourcepacks folder that the mod does not have yet. */
    private void refresh() {
        List<String> result = new ArrayList<>();
        try (var files = Files.list(minecraft.getResourcePackDirectory())) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (config.packs.stream().noneMatch(e -> e.file.equals(name)) && PackScreen.isPack(file)) {
                    result.add(name);
                }
            }
        } catch (IOException e) {
            status = "Не удалось открыть resourcepacks";
        }
        found = result;
        scroll = Math.clamp(scroll, 0, Math.max(0, found.size() - rows()));
    }

    private String categoryName(int i) {
        return i < PackScreen.CATEGORIES.length ? Lang.t(PackScreen.CATEGORIES[i])
                : config.categories.get(i - PackScreen.CATEGORIES.length);
    }

    private void add(String name) {
        config.packs.removeIf(e -> e.file.equals(name));
        config.packs.add(new Config.Entry(name, category));
        config.save();
        status = Lang.t("Добавлено: ") + name;
        refresh();
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, int color, boolean chosen) {
        Ui.round(g, x - 1, y - 1, x + w + 1, y + 19, chosen ? 0xFFFFFFFF : 0x50FFFFFF);
        Ui.round(g, x, y, x + w, y + 18, color);
        String cut = font.plainSubstrByWidth(label, w - 4);
        g.text(font, cut, x + (w - font.width(cut)) / 2, y + 5, 0xFFFFFFFF, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int x = left(), y = top(), rx = rightX(), rw = rightW();
        int theme = Math.floorMod(config.theme, PackScreen.THEMES.length);
        ThemeArt.use(theme);
        Ui.round(g, x - 1, y - 1, x + w() + 1, y + h() + 1, ThemeArt.RIM[theme % ThemeArt.RIM.length]);
        Art.panel(g, x, y, x + w(), y + h(), theme);
        if (Particles.handles(theme)) Particles.draw(g, theme, x, y, x + w(), y + h());
        g.text(font, Lang.t("Настройки"), x + 10, y + 10, 0xFFFFFFFF, false);
        g.text(font, Lang.t("Язык"), x + 10, y + 26, 0xFFB8C4D8, false);
        for (int i = 0; i < 2; i++) {
            button(g, x + 10 + i * (colW() + 4), y + 38, colW(), LANGUAGES[i], 0xFF2A3040, config.language == i);
        }
        g.text(font, Lang.t("Цвет"), x + 10, y + 63, 0xFFB8C4D8, false);
        for (int i = 0; i < Palette.NAMES.length; i++) {
            int color = i == 0 ? 0xFF2A3040 : Palette.ACCENT[i];
            button(g, colorX(i), colorY(i), colW(), Lang.t(Palette.NAMES[i]), color, config.color == i);
        }
        button(g, x + 10, y + 76 + 4 * step(), half() - 20,
                Lang.t(config.fastAnyway ? "Быстро, не точно: ВКЛ" : "Быстро, не точно: ВЫКЛ"), 0xFF2A3040, config.fastAnyway);
        button(g, x + 10, y + h() - 26, half() - 20, Lang.t("Назад"), 0xFF2A3040, false);

        g.fill(x + half(), y + 8, x + half() + 1, y + h() - 8, 0x60FFFFFF);
        g.text(font, Lang.t("Добавить свой ресурспак в мод"), rx, y + 10, 0xFFFFFFFF, false);
        button(g, rx, y + 24, rw, "◀ " + categoryName(category) + " ▶", 0xFF2A3040, false);
        // drop zone with a dashed border
        for (int d = 0; d < rw - 4; d += 8) {
            g.fill(rx + d, y + 48, rx + d + 4, y + 49, 0xFF7FD4FF);
            g.fill(rx + d, y + 87, rx + d + 4, y + 88, 0xFF7FD4FF);
        }
        String drop = Lang.t("⇩ Перетащи сюда ZIP-файл");
        g.text(font, drop, rx + (rw - font.width(drop)) / 2, y + 64, 0xFF7FD4FF, false);
        g.text(font, Lang.t("Или нажми на пак из папки:"), rx, y + 94, 0xFFB8C4D8, false);
        for (int row = 0; row < rows() && scroll + row < found.size(); row++) {
            int ry = y + 106 + row * 16;
            boolean over = mouseX >= rx && mouseX < rx + rw && mouseY >= ry && mouseY < ry + 15;
            Ui.round(g, rx, ry, rx + rw, ry + 15, over ? 0xFF3A4660 : 0xFF232838);
            g.text(font, font.plainSubstrByWidth("+ " + found.get(scroll + row), rw - 8), rx + 4, ry + 4,
                    0xFFFFFFFF, false);
        }
        if (found.isEmpty()) g.text(font, Lang.t("Новых паков в папке нет"), rx, y + 110, 0xFF808898, false);
        g.text(font, font.plainSubstrByWidth(status, rw), rx, y + h() - 37, 0xFF7CFF9A, false);
        button(g, rx, y + h() - 26, rw / 2 - 2, Lang.t("Открыть папку"), 0xFF2A3040, false);
        button(g, rx + rw / 2 + 2, y + h() - 26, rw / 2 - 2, Lang.t("Файл для друга"), 0xFF2A3040, false);
    }

    private static boolean in(double x, double y, int x1, int y1, int w, int h) {
        return x >= x1 && x < x1 + w && y >= y1 && y < y1 + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int l = left(), t = top(), rx = rightX(), rw = rightW();
        for (int i = 0; i < 2; i++) {
            if (in(x, y, l + 10 + i * (colW() + 4), t + 38, colW(), 18)) {
                config.language = i;
                Lang.english = i == 1;
                config.save();
                return true;
            }
        }
        for (int i = 0; i < Palette.NAMES.length; i++) {
            if (in(x, y, colorX(i), colorY(i), colW(), 18)) {
                config.color = i;
                Palette.apply(config);
                config.save();
                return true;
            }
        }
        for (int row = 0; row < rows() && scroll + row < found.size(); row++) {
            if (in(x, y, rx, t + 106 + row * 16, rw, 15)) {
                add(found.get(scroll + row));
                return true;
            }
        }
        if (in(x, y, l + 10, t + 76 + 4 * step(), half() - 20, 18)) {
            config.fastAnyway = !config.fastAnyway;
            config.save();
        } else if (in(x, y, rx, t + 24, rw, 18)) {
            int count = PackScreen.CATEGORIES.length + config.categories.size();
            category = Math.floorMod(category + (x < rx + rw / 2.0 ? -1 : 1), count);
        } else if (in(x, y, l + 10, t + h() - 26, half() - 20, 18)) {
            onClose();
        } else if (in(x, y, rx, t + h() - 26, rw / 2 - 2, 18)) {
            FriendScreen.open(minecraft.getResourcePackDirectory(), false);
        } else if (in(x, y, rx + rw / 2 + 2, t + h() - 26, rw / 2 - 2, 18)) {
            minecraft.gui.setScreen(new FriendScreen(this));
        } else {
            return super.mouseClicked(event, doubleClick);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, found.size() - rows()));
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        Path dir = minecraft.getResourcePackDirectory();
        int added = 0;
        for (Path file : files) {
            String name = PackScreen.copy(file, dir);
            if (name == null) continue;
            add(name);
            added++;
        }
        status = Lang.t("Добавлено: " + added + " из " + files.size());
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
