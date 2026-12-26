package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class SettingsScreen extends Screen {
    private static final String[] LANGUAGES = {"Русский", "English"};

    private final Config config;
    private final Screen parent;

    SettingsScreen(Config config, Screen parent) {
        super(Component.literal("skins"));
        this.config = config;
        this.parent = parent;
    }

    private int left() { return width / 2 - 110; }
    private int top() { return height / 2 - 80; }
    private int colorX(int i) { return left() + 10 + i % 2 * 102; }
    private int colorY(int i) { return top() + 68 + i / 2 * 19; }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, int color, boolean chosen) {
        Ui.round(g, x - 1, y - 1, x + w + 1, y + 16, chosen ? 0xFFFFFFFF : 0x50FFFFFF);
        Ui.round(g, x, y, x + w, y + 15, color);
        g.text(font, label, x + (w - font.width(label)) / 2, y + 4, 0xFFFFFFFF, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        Ui.round(g, left() - 1, top() - 1, left() + 221, top() + 171, 0x60FFFFFF);
        Ui.round(g, left(), top(), left() + 220, top() + 170, 0xF4181A22);
        g.text(font, Lang.t("Настройки"), left() + 10, top() + 9, 0xFFFFFFFF, false);
        g.text(font, Lang.t("Язык"), left() + 10, top() + 24, 0xFFB8C4D8, false);
        for (int i = 0; i < 2; i++) {
            button(g, left() + 10 + i * 102, top() + 35, 98, LANGUAGES[i], 0xFF2A3040, config.language == i);
        }
        g.text(font, Lang.t("Цвет"), left() + 10, top() + 56, 0xFFB8C4D8, false);
        for (int i = 0; i < Palette.NAMES.length; i++) {
            int color = i == 0 ? 0xFF2A3040 : Palette.ACCENT[i];
            button(g, colorX(i), colorY(i), 98, Lang.t(Palette.NAMES[i]), color, config.color == i);
        }
        button(g, colorX(7), colorY(7), 98, Lang.t("Назад"), 0xFF2A3040, false);
    }

    private static boolean in(double x, double y, int x1, int y1, int w) {
        return x >= x1 && x < x1 + w && y >= y1 && y < y1 + 15;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        for (int i = 0; i < 2; i++) {
            if (in(x, y, left() + 10 + i * 102, top() + 35, 98)) {
                config.language = i;
                Lang.english = i == 1;
                config.save();
                return true;
            }
        }
        for (int i = 0; i < Palette.NAMES.length; i++) {
            if (in(x, y, colorX(i), colorY(i), 98)) {
                config.color = i;
                Palette.apply(config);
                config.save();
                return true;
            }
        }
        if (in(x, y, colorX(7), colorY(7), 98)) {
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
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
