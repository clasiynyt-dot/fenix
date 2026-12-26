package dev.spring.rpm;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Tells where skins-friend.jar is and what to do with it. */
public class FriendScreen extends Screen {
    private final Screen parent;

    FriendScreen(Screen parent) {
        super(Component.literal("skins"));
        this.parent = parent;
    }

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve(Share.FILE).toAbsolutePath().normalize();
    }

    /** Opens Explorer; with select the path is a file that gets highlighted. Windows only. */
    static void open(Path path, boolean select) {
        try {
            String target = path.toAbsolutePath().normalize().toString();
            if (select) new ProcessBuilder("explorer.exe", "/select,", target).start();
            else new ProcessBuilder("explorer.exe", target).start();
        } catch (IOException e) {
            LoggerFactory.getLogger("rpm").warn("Cannot open the folder", e);
        }
    }

    private int w() { return Math.min(width - 8, 360); }
    private int left() { return (width - w()) / 2; }
    private int top() { return Math.max(4, height / 2 - 110); }

    /** A path has no spaces to wrap at, so it is cut by width. */
    private List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        while (!text.isEmpty()) {
            String part = font.plainSubstrByWidth(text, w() - 24);
            if (part.isEmpty()) break;
            lines.add(part);
            text = text.substring(part.length());
        }
        return lines;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int x = left(), y = top();
        boolean exists = Files.exists(file());
        Ui.round(g, x - 1, y - 1, x + w() + 1, y + 221, 0x60FFFFFF);
        Ui.round(g, x, y, x + w(), y + 220, 0xF4181A22);
        g.text(font, Lang.t(exists ? "✔ Файл для друга готов" : "Файла для друга ещё нет"), x + 12, y + 10,
                0xFF7CFF9A, false);
        g.text(font, Share.FILE, x + 12, y + 28, 0xFFFFD45A, false);
        g.text(font, Lang.t(exists ? "Лежит здесь:" : "Нажми «Мод для друга», и он появится здесь:"), x + 12, y + 44,
                0xFFB8C4D8, false);
        List<String> path = wrap(file().toString());
        for (int i = 0; i < Math.min(3, path.size()); i++) {
            g.text(font, path.get(i), x + 12, y + 56 + i * 11, 0xFFFFFFFF, false);
        }
        String[] steps = {"1. Нажми «Показать файл»", "2. Отправь другу именно этот файл",
                "3. Друг кладёт его в свою папку mods", "4. Ему нужны Fabric 26.3 и Fabric API",
                "Обычный skins из его mods надо убрать"};
        for (int i = 0; i < steps.length; i++) {
            g.text(font, font.plainSubstrByWidth(Lang.t(steps[i]), w() - 20), x + 12, y + 96 + i * 14,
                    0xFFFFFFFF, false);
        }
        int half = w() / 2 - 16;
        Ui.round(g, x + 12, y + 192, x + 12 + half, y + 210, 0xFF2E9E4F);
        Ui.round(g, x + w() - 12 - half, y + 192, x + w() - 12, y + 210, 0xFF2A3040);
        g.text(font, Lang.t("Показать файл"), x + 20, y + 197, 0xFFFFFFFF, false);
        g.text(font, Lang.t("Понятно"), x + w() - half, y + 197, 0xFFFFFFFF, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int half = w() / 2 - 16;
        if (y >= top() + 192 && y < top() + 210) {
            if (x >= left() + 12 && x < left() + 12 + half) {
                open(Files.exists(file()) ? file() : file().getParent(), Files.exists(file()));
                return true;
            }
            if (x >= left() + w() - 12 - half && x < left() + w() - 12) {
                onClose();
                return true;
            }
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
