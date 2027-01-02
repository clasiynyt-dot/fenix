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
    private static final String[] PARTS = {"Основа", "Детали", "Тени"};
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

    // laid out on the same 960x540 canvas as the main menu
    private static final int CELL = 22;
    private float scale = 1;
    private float originX;
    private float originY;

    private int cell() { return CELL; }
    private int canvasX() { return 268; }
    private int canvasY() { return 117; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        scale = Math.min(width / 960f, height / 540f) * 0.86f;
        originX = (width - 960 * scale) / 2;
        originY = (height - 540 * scale) / 2;
        parent.mx = (mouseX - originX) / scale;
        parent.my = (mouseY - originY) / scale;
        g.pose().pushMatrix();
        g.pose().translate(originX, originY);
        g.pose().scale(scale, scale);
        parent.window(g);
        parent.text(g, Lang.t("✎ Студия"), 76, 57, 2.4f, 0xFFFFFFFF);
        parent.text(g, Lang.t(status), 240, 490, 1, 0xB0FFFFFF);
        parent.text(g, Lang.t("Перекрасить:"), 300, 66, 1, 0xFFFFFFFF);
        for (int i = 0; i < 3; i++) parent.pill(g, 456 + i * 108, 56, 100, 29, Lang.t(PARTS[i]), false);
        parent.pill(g, 782, 56, 100, 29, Lang.t("Назад"), false);

        // tools
        parent.box(g, 71, 102, 150, 382, 0x0CFFFFFF, 0x30FFFFFF);
        parent.pill(g, 79, 112, 134, 30, "◀ " + Lang.t(TARGETS[target].name()) + " ▶", false);
        for (int i = 0; i < 4; i++) parent.pill(g, 79, 156 + i * 34, 134, 28, Lang.t(TOOLS[i]), tool == i);
        parent.pill(g, 79, 300, 134, 28, Lang.t(mirror ? "Зеркало: ВКЛ" : "Зеркало: ВЫКЛ"), mirror);
        parent.pill(g, 79, 346, 134, 28, Lang.t("Отмена"), false);
        parent.pill(g, 79, 380, 134, 28, Lang.t("Очистить"), false);
        parent.pill(g, 79, 444, 134, 30, Lang.t("Вернуть обычный вид"), false);

        // canvas
        parent.box(g, 236, 102, 416, 382, 0x0CFFFFFF, 0x30FFFFFF);
        Ui.round(g, 262, 111, 626, 475, 0xB0000000);
        for (int i = 0; i < 256; i++) {
            int x = canvasX() + i % 16 * CELL, y = canvasY() + i / 16 * CELL;
            g.fill(x, y, x + CELL, y + CELL, (i % 16 + i / 16) % 2 == 0 ? 0x30FFFFFF : 0x18FFFFFF);
            if (pixels[i] >>> 24 != 0) g.fill(x, y, x + CELL, y + CELL, pixels[i]);
        }
        if (mirror) g.fill(canvasX() + 8 * CELL - 1, canvasY(), canvasX() + 8 * CELL, canvasY() + 16 * CELL, 0x90FFFFFF);
        if (in(parent.mx, parent.my, canvasX(), canvasY(), 16 * CELL, 16 * CELL)) {
            // outline of the pixel under the cursor
            int x = canvasX() + (int) (parent.mx - canvasX()) / CELL * CELL;
            int y = canvasY() + (int) (parent.my - canvasY()) / CELL * CELL;
            g.fill(x, y, x + CELL, y + 1, 0xFFFFFFFF);
            g.fill(x, y + CELL - 1, x + CELL, y + CELL, 0xFFFFFFFF);
            g.fill(x, y, x + 1, y + CELL, 0xFFFFFFFF);
            g.fill(x + CELL - 1, y, x + CELL, y + CELL, 0xFFFFFFFF);
        }

        // preview and colours
        parent.box(g, 668, 102, 221, 382, 0x0CFFFFFF, 0x30FFFFFF);
        Ui.round(g, 726, 110, 830, 214, 0x50000000);
        for (int i = 0; i < 256; i++) {
            int x = 730 + i % 16 * 6, y = 114 + i / 16 * 6;
            if (pixels[i] >>> 24 != 0) g.fill(x, y, x + 6, y + 6, pixels[i]);
        }
        for (int i = 0; i < 16; i++) {
            int x = 680 + i % 8 * 25, y = 224 + i / 8 * 25;
            if (color == PALETTE[i]) Ui.round(g, x - 2, y - 2, x + 24, y + 24, 0xFFFFFFFF);
            Ui.round(g, x, y, x + 22, y + 22, PALETTE[i]);
        }
        for (int i = 0; i < 16 * 10; i++) {
            int x = 680 + i % 16 * 10, y = 282 + i / 16 * 10;
            g.fill(x, y, x + 10, y + 10, Color.HSBtoRGB(hue, i % 16 / 15f, 1 - i / 16 / 9f));
        }
        for (int i = 0; i < 50; i++) g.fill(854, 282 + i * 2, 874, 284 + i * 2, Color.HSBtoRGB(i / 50f, 1, 1));
        g.fill(851, 282 + (int) (hue * 99), 877, 284 + (int) (hue * 99), 0xFFFFFFFF);
        int sx = 680 + (int) (saturation * 158), sy = 282 + (int) ((1 - value) * 98);
        Ui.round(g, sx - 4, sy - 4, sx + 5, sy + 5, 0xFFFFFFFF);
        Ui.round(g, sx - 2, sy - 2, sx + 3, sy + 3, color);
        Ui.round(g, 680, 392, 714, 422, color);
        parent.text(g, String.format("#%06X", color & 0xFFFFFF), 724, 401, 1.4f, 0xFFFFFFFF);
        parent.pill(g, 680, 440, 197, 32, Lang.t("Сохранить и надеть"), true);
        g.pose().popMatrix();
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

    private static int light(int argb) {
        return ((argb >> 16 & 0xFF) * 30 + (argb >> 8 & 0xFF) * 59 + (argb & 0xFF) * 11) / 100;
    }

    /** Gives one brightness band the chosen colour, keeping how light each pixel was. */
    private void recolor(int part) {
        int[] lights = Arrays.stream(pixels).filter(p -> p >>> 24 != 0).map(StudioScreen::light).sorted().toArray();
        if (lights.length == 0) return;
        int low = lights[lights.length / 3], high = lights[lights.length * 2 / 3];
        remember();
        int base = light(color);
        for (int i = 0; i < 256; i++) {
            if (pixels[i] >>> 24 == 0) continue;
            int l = light(pixels[i]);
            int band = l <= low ? 2 : l >= high ? 1 : 0;
            if (band != part) continue;
            int rgb = 0;
            for (int shift = 16; shift >= 0; shift -= 8) {
                int c = color >> shift & 0xFF;
                // darker than the colour: scale it down, lighter: blend towards white
                int mixed = l <= base ? c * l / Math.max(1, base) : c + (255 - c) * (l - base) / Math.max(1, 255 - base);
                rgb |= Math.clamp(mixed, 0, 255) << shift;
            }
            pixels[i] = pixels[i] & 0xFF000000 | rgb;
        }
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
        if (in(x, y, 680, 282, 160, 100)) {
            saturation = (float) Math.clamp((x - 680) / 159.0, 0, 1);
            value = (float) Math.clamp(1 - (y - 282) / 99.0, 0, 1);
        } else if (in(x, y, 850, 282, 28, 100)) {
            hue = (float) Math.clamp((y - 282) / 99.0, 0, 0.999);
        } else {
            return false;
        }
        color = Color.HSBtoRGB(hue, saturation, value);
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = (event.x() - originX) / scale, y = (event.y() - originY) / scale;
        if (in(x, y, canvasX(), canvasY(), 16 * CELL, 16 * CELL)) {
            remember();
            painting = true;
            paint(x, y, event.button() == InputConstants.MOUSE_BUTTON_RIGHT);
            return true;
        }
        if (choose(x, y)) return true;
        for (int i = 0; i < 3; i++) {
            if (in(x, y, 456 + i * 108, 56, 100, 29)) {
                recolor(i);
                return true;
            }
        }
        for (int i = 0; i < 16; i++) {
            if (in(x, y, 680 + i % 8 * 25, 224 + i / 8 * 25, 22, 22)) {
                pick(PALETTE[i]);
                color = PALETTE[i];
                return true;
            }
        }
        for (int i = 0; i < 4; i++) {
            if (in(x, y, 79, 156 + i * 34, 134, 28)) {
                tool = i;
                return true;
            }
        }
        if (in(x, y, 79, 112, 134, 30)) {
            target = Math.floorMod(target + (x < 146 ? -1 : 1), TARGETS.length);
            load();
        } else if (in(x, y, 79, 300, 134, 28)) {
            mirror = !mirror;
        } else if (in(x, y, 680, 440, 197, 32)) {
            save();
        } else if (in(x, y, 79, 346, 134, 28)) {
            undo();
        } else if (in(x, y, 79, 380, 134, 28)) {
            remember();
            Arrays.fill(pixels, 0);
        } else if (in(x, y, 79, 444, 134, 30)) {
            minecraft.gui.setScreen(parent);
            parent.studioRemoved(packName());
        } else if (in(x, y, 782, 56, 100, 29)) {
            onClose();
        } else {
            return super.mouseClicked(event, doubleClick);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double x = (event.x() - originX) / scale, y = (event.y() - originY) / scale;
        if (painting && tool != 2) {
            paint(x, y, event.button() == InputConstants.MOUSE_BUTTON_RIGHT);
            return true;
        }
        return choose(x, y) || super.mouseDragged(event, dragX, dragY);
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
