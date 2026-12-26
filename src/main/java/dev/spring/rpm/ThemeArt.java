package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** What makes each theme its own: shape, rim colour, light, frame and the change-over effect. */
final class ThemeArt {
    // glass, winter, summer, spring, autumn, halloween
    private static final int[][] SHAPES = {
            {10, 7, 5, 4, 3, 2, 2, 1, 1, 1}, {4, 3, 2, 1}, {7, 5, 3, 2, 1, 1}, {8, 5, 4, 3, 2, 1, 1}, {3, 1, 1}, {6, 5, 4, 3, 2, 1}};
    static final int[] RIM = {0x70FFFFFF, 0xB0BFE9FF, 0xB0FFE9A0, 0xB0FF9EC4, 0xB0E8B64C, 0xB0A96BFF};

    private static int current = -1;
    private static int previous = -1;
    private static long changed;

    /** Call first in every frame: sets the shape and notices a theme change. */
    static void use(int theme) {
        if (theme != current) {
            previous = current;
            current = theme;
            changed = Util.getMillis();
        }
        Ui.corner = SHAPES[theme];
    }

    private static int alpha(int rgb, double a) {
        return (int) Math.clamp(a, 0, 255) << 24 | rgb;
    }

    private static void light(GuiGraphicsExtractor g, int cx, int cy, int radius, int rgb, int strength) {
        for (int r = radius; r > 4; r -= radius / 6) Ui.disc(g, cx, cy, r, alpha(rgb, strength));
    }

    private static void star(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        g.fill(x - size, y, x + size + 1, y + 1, color);
        g.fill(x, y - size, x + 1, y + size + 1, color);
    }

    private static void edges(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int inset, int color) {
        g.fill(x1 + 10, y1 + inset, x2 - 10, y1 + inset + 1, color);
        g.fill(x1 + 10, y2 - inset - 1, x2 - 10, y2 - inset, color);
        g.fill(x1 + inset, y1 + 10, x1 + inset + 1, y2 - 10, color);
        g.fill(x2 - inset - 1, y1 + 10, x2 - inset, y2 - 10, color);
    }

    /** Light and frame of a window, drawn under its content. */
    static void dress(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        long ms = Util.getMillis();
        double pulse = (Math.sin(ms / 700.0) + 1) / 2;
        int w = x2 - x1, h = y2 - y1, r = Math.min(48, Math.min(w, h) / 3);
        switch (theme) {
            case 0 -> { // glass: two colour pools and a slow diagonal reflection
                light(g, x1 + r, y1 + r, r, 0x6FA8FF, 7);
                light(g, x2 - r, y2 - r, r, 0xC58BFF, 7);
                int sweep = (int) (ms / 12 % (w * 3));
                for (int row = 2; row < h - 2; row += 2) {
                    int x = x1 + sweep - row / 2;
                    if (x > x1 + 6 && x < x2 - 34) {
                        g.fill(x, y1 + row, x + 28, y1 + row + 2, 0x0AFFFFFF);
                        g.fill(x + 9, y1 + row, x + 17, y1 + row + 2, 0x0CFFFFFF);
                    }
                }
                edges(g, x1, y1, x2, y2, 1, 0x40FFFFFF);
            }
            case 1 -> { // winter: frost growing from the corners and twinkling stars
                light(g, x1 + w / 2, y1 + r, r, 0xBFE9FF, 6);
                for (int i = 0; i < 60; i++) {
                    int dx = 2 + i * 13 % 38, dy = 2 + i * 29 % 38;
                    if (dx + dy > 44) continue;
                    int color = alpha(0xEAF8FF, 150 - (dx + dy) * 3);
                    star(g, x1 + dx, y1 + dy, 1 + i % 2, color);
                    star(g, x2 - 1 - dx, y2 - 1 - dy, 1 + i % 2, color);
                }
                for (int i = 0; i < 9; i++) {
                    double t = Math.sin(ms / 420.0 + i * 2.1);
                    if (t > 0.3) star(g, x1 + 12 + i * 83 % (w - 24), y1 + 12 + i * 47 % (h - 24),
                            (int) (t * 3), alpha(0xFFFFFF, t * 190));
                }
                edges(g, x1, y1, x2, y2, 2, 0x70CDEEFF);
            }
            case 2 -> { // summer: slowly turning sun rays and a warm horizon
                int sx = x2 - 20, sy = y1 + 20;
                int reach = Math.min(Math.min(w - 26, h - 26), 170);
                for (int ray = 0; ray < 9; ray++) {
                    double angle = ray * Math.PI / 18 + Math.sin(ms / 2600.0) * 0.08;
                    for (int d = 18; d < reach; d += 4) {
                        int x = sx - (int) (Math.cos(angle) * d), y = sy + (int) (Math.sin(angle) * d);
                        int size = 1 + d / 40;
                        g.fill(x - size, y - size, x + size, y + size, alpha(0xFFF4B0, (ray % 2 + 1) * 20 * (1 - d / (double) reach)));
                    }
                }
                light(g, x1 + w / 2, y2 - r, r, 0xFFC257, 8);
                edges(g, x1, y1, x2, y2, 1, 0x80FFF0B0);
            }
            case 3 -> { // spring: soft blooms and a vine swaying along the top
                light(g, x1 + r, y2 - r, r, 0xFF9CC5, 10);
                light(g, x2 - r, y1 + r, r, 0xA8E890, 10);
                for (int x = x1 + 12, i = 0; x < x2 - 12; x += 3, i++) {
                    int y = y1 + 2 + (int) (Math.sin(i / 3.0 + ms / 1400.0) * 1.5);
                    g.fill(x, y, x + 3, y + 1, 0xC05E9E4C);
                    if (i % 7 == 3) g.fill(x, y + 1, x + 2, y + 3, 0xC07FC266);
                    if (i % 17 == 8) {
                        star(g, x, y, 2, 0xE0F58DB8);
                        g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFD6E6);
                        g.fill(x, y, x + 1, y + 1, 0xFFFFC233);
                    }
                }
                edges(g, x1, y1, x2, y2, 2, 0x60E86C9E);
            }
            case 4 -> { // autumn: candle-warm light, double gold frame and corner jewels
                light(g, x1 + w / 2, y1 + r, r, 0xFFB347, (int) (7 + pulse * 5));
                edges(g, x1, y1, x2, y2, 2, 0xC0D9A441);
                edges(g, x1, y1, x2, y2, 4, 0x60FFDF8A);
                for (int corner = 0; corner < 4; corner++) {
                    int x = corner % 2 == 0 ? x1 + 5 : x2 - 6, y = corner < 2 ? y1 + 5 : y2 - 6;
                    for (int d = -3; d <= 3; d++) {
                        g.fill(x - (3 - Math.abs(d)), y + d, x + 4 - Math.abs(d), y + d + 1, 0xF0F2C462);
                    }
                }
                int shine = x1 + 10 + (int) (ms / 8 % (w * 2));
                if (shine < x2 - 34) g.fill(shine, y1 + 2, shine + 24, y1 + 3, 0xF0FFF3C4);
            }
            default -> { // halloween: breathing rim and a spark running around it
                light(g, x1 + r, y2 - r, r, 0x8E3BFF, (int) (8 + pulse * 7));
                light(g, x2 - r, y2 - r, r, 0xFF6A00, (int) (14 - pulse * 7));
                edges(g, x1, y1, x2, y2, 1, alpha(0xFF7A1A, 90 + pulse * 120));
                edges(g, x1, y1, x2, y2, 3, alpha(0x9B4DFF, 210 - pulse * 120));
                for (int i = 0; i < 14; i++) {
                    int p = Math.floorMod((int) (ms / 6) - i * 4, 2 * (w + h - 40));
                    int x = p < w - 20 ? x1 + 10 + p : p < w + h - 40 ? x2 - 2
                            : p < 2 * w + h - 60 ? x2 - 10 - (p - (w + h - 40)) : x1 + 1;
                    int y = p < w - 20 ? y1 + 1 : p < w + h - 40 ? y1 + 10 + p - (w - 20)
                            : p < 2 * w + h - 60 ? y2 - 2 : y2 - 10 - (p - (2 * w + h - 60));
                    g.fill(x, y, x + 2, y + 2, alpha(0xFFD27A, 255 - i * 17));
                }
            }
        }
    }

    /** A sheen that runs across the element under the cursor. */
    static void sheen(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        int span = x2 - x1 + 40;
        int x = x1 - 20 + (int) (Util.getMillis() / 5 % span);
        int left = Math.max(x1 + 3, x), right = Math.min(x2 - 3, x + 8);
        if (left < right) g.fill(left, y1 + 2, right, y2 - 2, 0x28FFFFFF);
    }

    /** Drawn last: the old colours peel away downwards, led by a line of light. */
    static void transition(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        if (previous < 0) return;
        float t = Ui.ease(changed, 550);
        if (t >= 1) return;
        int y = y1 + Math.round((y2 - y1) * t);
        int fade = (int) ((1 - t) * 0xF0) << 24;
        Ui.gradient(g, x1, y, x2, y2, fade | PackScreen.THEMES[previous].panel() & 0xFFFFFF,
                fade | PackScreen.PANEL_BOTTOM[previous] & 0xFFFFFF);
        g.fill(x1 + 4, y - 1, x2 - 4, y + 1, RIM[current]);
        for (int i = 0; i < 12; i++) {
            star(g, x1 + 12 + i * 61 % (x2 - x1 - 24), Math.max(y1 + 3, y - 3 - i * 7 % 14), 2, RIM[current]);
        }
    }
}
