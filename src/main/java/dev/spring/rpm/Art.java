package dev.spring.rpm;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/** Pictures painted once and then drawn with a single call, which is far cheaper than many small fills. */
final class Art {
    private static final Map<String, Identifier> CACHE = new HashMap<>();
    // three colours per theme that flow into each other
    private static final int[][] FLOW = {
            {0x6FA8FF, 0xC58BFF, 0x6FF0E0}, {0x7FD0FF, 0xE8F8FF, 0x6A8CFF}, {0xFFD54A, 0x3FD6C0, 0xFF8A3C},
            {0x9A9AA6, 0x3A3A44, 0xD8D8E0}, {0xFF9A2E, 0xC9401A, 0xFFD35A}, {0xFF7A1A, 0x8E3BFF, 0x3A0A66},
            {0x8EF0A0, 0xFFA8CC, 0x9AD8FF}, {0x00E5FF, 0x0066FF, 0x7A5CFF}};

    static Identifier texture(String key, int width, int height, IntBinaryOperator argb) {
        Identifier id = CACHE.get(key);
        if (id != null) return id;
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setPixel(x, y, argb.applyAsInt(x, y));
        }
        id = Identifier.fromNamespaceAndPath("rpm", "art/" + CACHE.size());
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
        CACHE.put(key, id);
        return id;
    }

    private static int blend(int a, int b, double t) {
        int result = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int from = a >>> shift & 0xFF, to = b >>> shift & 0xFF;
            result |= (int) Math.round(from + (to - from) * t) << shift;
        }
        return result;
    }

    /** A rounded panel with slowly flowing, shimmering colours. */
    static void panel(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int theme) {
        Ui.round(g, x1, y1, x2, y2, PackScreen.THEMES[theme].panel() | 0xE8000000);
        // a colour picked in the settings keeps the plain flowing look
        if (!Palette.picked()) Decor.draw(g, theme, x1 + 1, y1 + 1, x2 - 1, y2 - 1);
        int accent = PackScreen.THEMES[theme].accent() & 0xFFFFFF;
        // a colour picked in the settings replaces the theme's own three
        boolean picked = Palette.picked();
        int[] colors = picked ? new int[] {accent, blend(accent, 0xFFFFFF, 0.45), blend(accent, 0, 0.45)} : FLOW[theme % FLOW.length];
        // the pattern repeats every 256 rows, so scrolling over two periods never shows a seam
        Identifier id = texture("flow" + theme + (picked ? "c" + accent : ""), 128, 512, (x, y) -> {
            double phase = (y / 256.0 + x / 128.0 * 0.6) * 3;
            int step = (int) phase % 3;
            int rgb = blend(colors[step], colors[(step + 1) % 3], phase - (int) phase);
            double shine = Math.pow(Math.max(0, Math.sin((y / 256.0 * 2 - x / 128.0) * Math.PI * 2)), 8);
            return (int) (20 + shine * 26) << 24 | rgb;
        });
        int width = x2 - x1 - 6, height = y2 - y1 - 6;
        if (width <= 0 || height <= 0) return;
        float offset = (Util.getMillis() % 9000) / 9000f * height;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x1 + 3, y1 + 3, 0, offset, width, height, width, height * 2);
    }
}
