package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public class CrosshairScreen extends Screen {
    private static final int PER_PAGE = 12;
    private static final String[] BUTTONS = {"Применить", "Стандартный", "Удалить", "Назад",
            "Размер −", "Размер +", "←", "→", "↑", "↓", "Центр", "Стр. →"};

    private final Config config;
    private final Screen parent;
    private List<String> files = List.of();
    private String selected;
    private int page;
    private String status = "Пусто? Положите PNG в config/rpm/crosshairs";

    CrosshairScreen(Config config, Screen parent) {
        super(Component.literal("Прицелы"));
        this.config = config;
        this.parent = parent;
        this.selected = config.crosshair;
    }

    @Override
    protected void init() {
        files = Crosshairs.list();
    }

    private int left() { return width / 2 - 156; }
    private int top() { return Math.max(4, height / 2 - 116); }
    private int cardX(int i) { return left() + i % 4 * 78; }
    private int cardY(int i) { return top() + i / 4 * 48; }
    private int buttonX(int i) { return left() + i % 4 * 78; }
    private int buttonY(int i) { return top() + 170 + i / 4 * 15; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int theme = Math.floorMod(config.theme, PackScreen.THEMES.length);
        PackScreen.Theme t = PackScreen.THEMES[theme];
        ThemeArt.use(theme);
        Ui.gradient(g, left() - 4, top() - 4, left() + 312, top() + 230, t.panel(), PackScreen.PANEL_BOTTOM[theme]);
        ThemeArt.dress(g, theme, left() - 4, top() - 4, left() + 312, top() + 230);
        Ui.scenery(g, theme, left() - 4, top() - 4, left() + 312, top() + 230);
        Ui.decor(g, theme, left() - 4, top() - 4, left() + 312, top() + 230);
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < files.size(); i++) {
            String name = files.get(page * PER_PAGE + i);
            int x = cardX(i), y = cardY(i);
            Ui.round(g, x, y, x + 74, y + 44, name.equals(selected) ? 0xFF35D05A : t.item());
            Ui.round(g, x + 2, y + 2, x + 72, y + 42, 0xFF26262E);
            Crosshairs.draw(g, name, x + 37, y + 17, 26);
            g.text(font, font.plainSubstrByWidth(name, 68), x + 3, y + 32, 0xFFFFFFFF, false);
        }
        g.text(font, font.plainSubstrByWidth(status, 308), left(), top() + 148, t.text(), false);
        g.text(font, "Размер " + config.crossSize + ", смещение " + config.crossX + " / " + config.crossY,
                left(), top() + 159, t.text(), false);
        for (int i = 0; i < BUTTONS.length; i++) {
            boolean over = mouseX >= buttonX(i) && mouseX < buttonX(i) + 74
                    && mouseY >= buttonY(i) && mouseY < buttonY(i) + 12;
            Ui.round(g, buttonX(i), buttonY(i), buttonX(i) + 74, buttonY(i) + 12, over ? t.accent() : t.item());
            g.text(font, BUTTONS[i], buttonX(i) + 4, buttonY(i) + 2, t.text(), false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < files.size(); i++) {
            if (x >= cardX(i) && x < cardX(i) + 74 && y >= cardY(i) && y < cardY(i) + 44) {
                selected = files.get(page * PER_PAGE + i);
                return true;
            }
        }
        for (int i = 0; i < BUTTONS.length; i++) {
            if (x >= buttonX(i) && x < buttonX(i) + 74 && y >= buttonY(i) && y < buttonY(i) + 12) {
                press(i);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void press(int button) {
        switch (button) {
            case 0 -> {
                if (files.contains(selected)) {
                    config.crosshair = selected;
                    status = "Прицел применён";
                }
            }
            case 1 -> {
                config.crosshair = "";
                selected = "";
                status = "Возвращён стандартный прицел";
            }
            case 2 -> delete();
            case 3 -> onClose();
            case 4 -> config.crossSize = Math.max(3, config.crossSize - 2);
            case 5 -> config.crossSize = Math.min(65, config.crossSize + 2);
            case 6 -> config.crossX--;
            case 7 -> config.crossX++;
            case 8 -> config.crossY--;
            case 9 -> config.crossY++;
            case 10 -> {
                config.crossX = 0;
                config.crossY = 0;
            }
            default -> page = (page + 1) % Math.max(1, (files.size() + PER_PAGE - 1) / PER_PAGE);
        }
        config.save();
    }

    private void delete() {
        if (!files.contains(selected)) return;
        try {
            Files.delete(Crosshairs.dir().resolve(selected));
            Crosshairs.forget(selected);
            if (selected.equals(config.crosshair)) config.crosshair = "";
            selected = "";
            page = 0;
            files = Crosshairs.list();
            status = "Прицел удалён";
        } catch (IOException e) {
            status = "Не удалось удалить файл";
        }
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
            } catch (IOException e) {
                // counted as not added
            }
        }
        files = Crosshairs.list();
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
