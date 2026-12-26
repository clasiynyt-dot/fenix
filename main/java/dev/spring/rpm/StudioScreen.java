package dev.spring.rpm;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/** 16x16 pixel editor that saves the drawing as a small resource pack and puts it on. */
public class StudioScreen extends Screen {
    private record Target(String name, int category, String[] textures) {}

    private static final Target[] TARGETS = {
            new Target("Талисман", 0, new String[] {"totem_of_undying"}),
            new Target("Меч", 2, new String[] {"netherite_sword", "diamond_sword"}),
            new Target("Булава", 3, new String[] {"mace"}),
            new Target("Золотое яблоко", 4, new String[] {"golden_apple"}),
            new Target("Перка", 4, new String[] {"ender_pearl"}),
            new Target("Морковь", 4, new String[] {"golden_carrot"}),
            new Target("Нагрудник", 1, new String[] {"netherite_chestplate", "diamond_chestplate"})};
    private static final String[] TOOLS = {"Карандаш", "Ластик", "Заливка", "Пипетка"};
    private static final int[] PALETTE = {0xFF000000, 0xFF3A3A3A, 0xFF7A7A7A, 0xFFFFFFFF, 0xFFE53935, 0xFFFF7A1A,
            0xFFFFD21A, 0xFF7ED321, 0xFF1DB04B, 0xFF1ACFC0, 0xFF2979FF, 0xFF3A2FD0, 0xFF8E3BFF, 0xFFE23BD0,
            0xFFFF8AB0, 0xFF8A5A2B};

    private final PackScreen parent;
    private final int[] pixels = new int[256];
    private final Deque<int[]> undo = new ArrayDeque<>();
    private int target;
    private int tool;
    private boolean mirror;
    private int color = 0xFFE53935;
    private float hue;
    private float saturation = 0.76f;
    private float value = 0.9f;
    private boolean painting;
    private String status = "ЛКМ рисовать, ПКМ стереть, Ctrl+Z отмена";

    StudioScreen(PackScreen parent, int category) {
        super(Component.literal("Студия"));
        this.parent = parent;
        for (int i = TARGETS.length - 1; i >= 0; i--) {
            if (TARGETS[i].category() == category) target = i;
        }
    }

    private boolean loaded;

    @Override
    protected void init() {
        if (!loaded) load();
        loaded = true;
    }

    private String packName() {
        return "skins_studio_" + TARGETS[target].textures()[0];
    }

    /** Starts from the earlier drawing, or else from the texture the game shows now. */
    private void load() {
        Arrays.fill(pixels, 0);
        undo.clear();
        String texture = "textures/item/" + TARGETS[target].textures()[0] + ".png";
        Path own = minecraft.getResourcePackDirectory().resolve(packName()).resolve("assets/minecraft/" + texture);
        try {
            if (Files.exists(own)) {
                try (InputStream in = Files.newInputStream(own)) {
                    read(in);
                }
                return;
            }
            var resource = minecraft.getResourceManager().getResource(Identifier.withDefaultNamespace(texture));
            if (resource.isPresent()) {
                try (InputStream in = resource.get().open()) {
                    read(in);
                }
            }
        } catch (IOException e) {
            status = "Не удалось открыть текстуру, холст пустой";
        }
    }

    private void read(InputStream in) throws IOException {
        BufferedImage image = ImageIO.read(in);
        if (image == null) return;
        // animated textures are tall strips, only the first frame is edited
        int side = Math.min(image.getWidth(), image.getHeight());
        for (int i = 0; i < 256; i++) {
            pixels[i] = image.getRGB(i % 16 * side / 16, i / 16 * side / 16);
        }
    }

    private void save() {
        Path pack = minecraft.getResourcePackDirectory().resolve(packName());
        try {
            Path textures = pack.resolve("assets/minecraft/textures/item");
            Files.createDirectories(textures);
            Files.writeString(pack.resolve("pack.mcmeta"),
                    "{\"pack\":{\"min_format\":71,\"max_format\":2048,\"description\":\"skins studio\"}}");
            BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int i = 0; i < 256; i++) image.setRGB(i % 16, i / 16, pixels[i]);
            for (String name : TARGETS[target].textures()) {
                ImageIO.write(image, "png", textures.resolve(name + ".png").toFile());
            }
        } catch (IOException e) {
            status = "Не удалось сохранить";
            return;
        }
        minecraft.gui.setScreen(parent);
        parent.studioSaved(packName(), TARGETS[target].category());
    }

    private int cell() {
        return Math.max(4, Math.min((height - 28) / 16, (width - 156) / 16));
    }

    private int canvasX() { return Math.max(4, (width - cell() * 16 - 144) / 2); }
    private int canvasY() { return Math.max(16, Math.min(height - 244, (height - cell() * 16) / 2 + 8)); }
    private int toolsX() { return canvasX() + cell() * 16 + 10; }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean active) {
        Ui.round(g, x - 1, y - 1, x + w + 1, y + 15, 0x60FFFFFF);
        Ui.round(g, x, y, x + w, y + 14, active ? 0xFF3FB35A : 0xF0222838);
        String cut = font.plainSubstrByWidth(Lang.t(label), w - 2);
        g.text(font, cut, x + (w - font.width(cut)) / 2, y + 3, 0xFFFFFFFF, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int cell = cell(), x0 = canvasX(), y0 = canvasY(), tx = toolsX(), y = canvasY();
        g.text(font, Lang.t("✎ Студия"), x0, y0 - 14, 0xFFFFFFFF, false);
        g.text(font, font.plainSubstrByWidth(Lang.t(status), width - x0 - 64), x0 + 60, y0 - 14, 0xFFB8C4D8, false);
        Ui.round(g, x0 - 5, y0 - 4, x0 + cell * 16 + 5, y0 + cell * 16 + 4, 0xB0161A24);
        for (int i = 0; i < 256; i++) {
            int x = x0 + i % 16 * cell, py = y0 + i / 16 * cell;
            g.fill(x, py, x + cell, py + cell, (i % 16 + i / 16) % 2 == 0 ? 0x50606470 : 0x50404450);
            if (pixels[i] >>> 24 != 0) g.fill(x, py, x + cell, py + cell, pixels[i]);
        }
        Ui.round(g, tx - 5, y0 - 4, tx + 135, y0 + 240, 0xB0161A24);
        button(g, tx, y, 130, "◀ " + TARGETS[target].name() + " ▶", false);
        for (int i = 0; i < 4; i++) button(g, tx + i % 2 * 66, y + 18 + i / 2 * 17, 64, TOOLS[i], tool == i);
        button(g, tx, y + 53, 130, "Зеркало: " + (mirror ? "ВКЛ" : "ВЫКЛ"), mirror);
        for (int i = 0; i < 16; i++) {
            int px = tx + 1 + i % 8 * 16, py = y + 72 + i / 8 * 14;
            if (color == PALETTE[i]) g.fill(px - 1, py - 1, px + 15, py + 13, 0xFFFFFFFF);
            g.fill(px, py, px + 14, py + 12, PALETTE[i]);
        }
        // saturation and brightness square, hue strip and the current colour
        for (int i = 0; i < 16 * 16; i++) {
            int px = tx + i % 16 * 4, py = y + 102 + i / 16 * 3;
            g.fill(px, py, px + 4, py + 3, Color.HSBtoRGB(hue, i % 16 / 15f, 1 - i / 16 / 15f));
        }
        for (int i = 0; i < 24; i++) {
            g.fill(tx + 68, y + 102 + i * 2, tx + 76, y + 104 + i * 2, Color.HSBtoRGB(i / 24f, 1, 1));
        }
        g.fill(tx + 66, y + 102 + (int) (hue * 47), tx + 78, y + 103 + (int) (hue * 47), 0xFFFFFFFF);
        int sx = tx + (int) (saturation * 62), sy = y + 102 + (int) ((1 - value) * 46);
        g.fill(sx - 1, sy - 1, sx + 2, sy + 2, 0xFFFFFFFF);
        g.fill(tx + 82, y + 102, tx + 98, y + 118, color);
        g.text(font, String.format("#%06X", color & 0xFFFFFF), tx + 82, y + 122, 0xFFB8C4D8, false);
        for (int i = 0; i < 256; i++) {
            int px = tx + 98 + i % 16 * 2, py = y + 134 + i / 16 * 2;
            if (pixels[i] >>> 24 != 0) g.fill(px, py, px + 2, py + 2, pixels[i]);
        }
        button(g, tx, y + 170, 130, "Сохранить и надеть", true);
        button(g, tx, y + 187, 64, "Отмена", false);
        button(g, tx + 66, y + 187, 64, "Очистить", false);
        button(g, tx, y + 204, 130, "Назад", false);
        button(g, tx, y + 221, 130, "Вернуть обычный вид", false);
    }

    private static boolean in(double x, double y, int x1, int y1, int w, int h) {
        return x >= x1 && x < x1 + w && y >= y1 && y < y1 + h;
    }

    private void remember() {
        undo.push(pixels.clone());
        if (undo.size() > 50) undo.removeLast();
    }

    private void undo() {
        if (!undo.isEmpty()) System.arraycopy(undo.pop(), 0, pixels, 0, 256);
    }

    private void paint(double mx, double my, boolean erase) {
        if (!in(mx, my, canvasX(), canvasY(), cell() * 16, cell() * 16)) return;
        int x = (int) (mx - canvasX()) / cell(), y = (int) (my - canvasY()) / cell();
        int paint = erase || tool == 1 ? 0 : color;
        if (!erase && tool == 3) {
            if (pixels[y * 16 + x] >>> 24 != 0) pick(pixels[y * 16 + x]);
        } else if (!erase && tool == 2) {
            fill(x, y, pixels[y * 16 + x], paint);
        } else {
            pixels[y * 16 + x] = paint;
            if (mirror) pixels[y * 16 + 15 - x] = paint;
        }
    }

    private void fill(int x, int y, int from, int to) {
        if (x < 0 || y < 0 || x > 15 || y > 15 || from == to || pixels[y * 16 + x] != from) return;
        pixels[y * 16 + x] = to;
        fill(x + 1, y, from, to);
        fill(x - 1, y, from, to);
        fill(x, y + 1, from, to);
        fill(x, y - 1, from, to);
    }

    private void pick(int argb) {
        color = argb | 0xFF000000;
        float[] hsb = Color.RGBtoHSB(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, null);
        hue = hsb[0];
        saturation = hsb[1];
        value = hsb[2];
    }

    private boolean choose(double x, double y) {
        int tx = toolsX(), top = canvasY();
        if (in(x, y, tx, top + 102, 64, 48)) {
            saturation = (float) Math.clamp((x - tx) / 63.0, 0, 1);
            value = (float) Math.clamp(1 - (y - top - 102) / 47.0, 0, 1);
        } else if (in(x, y, tx + 66, top + 102, 12, 48)) {
            hue = (float) Math.clamp((y - top - 102) / 47.0, 0, 0.999);
        } else {
            return false;
        }
        color = Color.HSBtoRGB(hue, saturation, value);
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int tx = toolsX(), top = canvasY();
        if (in(x, y, canvasX(), top, cell() * 16, cell() * 16)) {
            remember();
            painting = true;
            paint(x, y, event.button() == InputConstants.MOUSE_BUTTON_RIGHT);
            return true;
        }
        if (choose(x, y)) return true;
        for (int i = 0; i < 16; i++) {
            if (in(x, y, tx + 1 + i % 8 * 16, top + 72 + i / 8 * 14, 14, 12)) {
                pick(PALETTE[i]);
                color = PALETTE[i];
                return true;
            }
        }
        for (int i = 0; i < 4; i++) {
            if (in(x, y, tx + i % 2 * 66, top + 18 + i / 2 * 17, 64, 14)) {
                tool = i;
                return true;
            }
        }
        if (in(x, y, tx, top, 130, 14)) {
            target = Math.floorMod(target + (x < tx + 65 ? -1 : 1), TARGETS.length);
            load();
        } else if (in(x, y, tx, top + 53, 130, 14)) {
            mirror = !mirror;
        } else if (in(x, y, tx, top + 170, 130, 14)) {
            save();
        } else if (in(x, y, tx, top + 187, 64, 14)) {
            undo();
        } else if (in(x, y, tx + 66, top + 187, 64, 14)) {
            remember();
            Arrays.fill(pixels, 0);
        } else if (in(x, y, tx, top + 221, 130, 14)) {
            minecraft.gui.setScreen(parent);
            parent.studioRemoved(packName());
        } else if (in(x, y, tx, top + 204, 130, 14)) {
            onClose();
        } else {
            return super.mouseClicked(event, doubleClick);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (painting && tool != 2) {
            paint(event.x(), event.y(), event.button() == InputConstants.MOUSE_BUTTON_RIGHT);
            return true;
        }
        return choose(event.x(), event.y()) || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        painting = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_Z && minecraft.hasControlDown()) {
            undo();
            return true;
        }
        return super.keyPressed(event);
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
