package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** Drawing helpers shared by both screens. Nothing here allocates per frame. */
final class Ui {
    private static final int[] CORNER = {3, 1, 1};

    static void round(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        for (int i = 0; i < CORNER.length; i++) {
            g.fill(x1 + CORNER[i], y1 + i, x2 - CORNER[i], y1 + i + 1, color);
            g.fill(x1 + CORNER[i], y2 - i - 1, x2 - CORNER[i], y2 - i, color);
        }
        g.fill(x1, y1 + CORNER.length, x2, y2 - CORNER.length, color);
    }

    /** 0 to 1 with a soft stop, starting at the given time. */
    static float ease(long since, int millis) {
        float t = Math.clamp((Util.getMillis() - since) / (float) millis, 0f, 1f);
        float left = 1 - t;
        return 1 - left * left * left;
    }

    /** Gradient background of a window with the same rounded corners as round(). */
    static void gradient(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
        int height = y2 - y1;
        for (int row = 0; row < height; row++) {
            int edge = Math.min(row, height - 1 - row);
            int inset = edge < CORNER.length ? CORNER[edge] : 0;
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, mix(top, bottom, row / (float) height));
        }
    }

    private static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = a >>> shift & 0xFF, to = b >>> shift & 0xFF;
            result |= Math.round(from + (to - from) * t) << shift;
        }
        return result;
    }

    private static void disc(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private static void flower(GuiGraphicsExtractor g, int x, int y, int petal) {
        g.fill(x - 1, y - 3, x + 2, y + 4, petal);
        g.fill(x - 3, y - 1, x + 4, y + 2, petal);
        g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFD84D);
    }

    /** Still picture along the edges of a window, drawn behind the content. */
    static void scenery(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        int from = x1 + 4, to = x2 - 4;
        switch (theme) {
            case 1 -> {
                for (int x = from; x < to; x += 2) {
                    int cap = 2 + (int) (Math.abs(Math.sin(x / 9.0)) * 3);
                    g.fill(x, y1, Math.min(x + 2, to), y1 + cap, 0xF0F4FAFF);
                    int drift = 3 + (int) (Math.abs(Math.sin(x / 23.0)) * 6);
                    g.fill(x, y2 - drift, Math.min(x + 2, to), y2 - 1, 0xD0EAF5FF);
                }
                for (int tree = 0; tree < 3; tree++) {
                    int cx = tree == 2 ? x1 + 30 : x2 - 14 - tree * 16;
                    for (int row = 0; row < 18 - tree * 3; row++) {
                        int half = 1 + row % 6 + row / 4;
                        int y = y2 - 24 + tree * 3 + row;
                        g.fill(cx - half, y, cx + half, y + 1, 0x90134A43);
                    }
                }
            }
            case 2 -> {
                disc(g, x2 - 20, y1 + 20, 16, 0x30FFF2A0);
                disc(g, x2 - 20, y1 + 20, 11, 0x60FFE566);
                disc(g, x2 - 20, y1 + 20, 7, 0xC0FFF4B0);
                for (int x = from; x < to; x += 3) {
                    int blade = 3 + Math.floorMod(x * 7, 7);
                    g.fill(x, y2 - blade, x + 1, y2 - 1, 0xE05FAF3A);
                    g.fill(x + 1, y2 - blade / 2 - 1, x + 2, y2 - 1, 0xE03F8F2E);
                }
            }
            case 3 -> {
                for (int x = from; x < to; x += 3) {
                    g.fill(x, y2 - 3 - Math.floorMod(x * 5, 4), x + 2, y2 - 1, 0xE08CCB6A);
                }
                for (int x = from + 8, i = 0; x < to - 6; x += 26, i++) {
                    flower(g, x, y2 - 7 - i % 2 * 2, i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? 0xFFF27FAE : 0xFFC79BF2);
                }
                for (int i = 0; i < 5; i++) {
                    flower(g, x2 - 8 - i * 9, y1 + 3 + i * i % 5, 0xB0F7A8C8);
                }
            }
            case 4 -> {
                for (int x = from, i = 0; x < to - 4; x += 4, i++) {
                    int color = i % 3 == 0 ? 0xE0C9481C : i % 3 == 1 ? 0xE0E8A02E : 0xE08E2F18;
                    int y = y2 - 4 - Math.floorMod(i * 13, 5);
                    g.fill(x, y, x + 5, y + 3, color);
                    g.fill(x + 1, y - 1, x + 4, y + 4, color);
                }
                for (int x = from, i = 0; x < from + 70; x += 7, i++) {
                    g.fill(x, y1 + 2 + i / 4, x + 8, y1 + 4 + i / 4, 0xC03B1E10);
                    g.fill(x + 2, y1 + 4 + i / 4, x + 6, y1 + 8 + i / 4, i % 2 == 0 ? 0xD0E8782A : 0xD0D9A52E);
                }
            }
            default -> {
                // glass: a single light reflection along the top edge
                g.fill(from + 2, y1 + 1, to - 2, y1 + 2, 0x50FFFFFF);
            }
        }
    }

    /** Falling snow, petals or leaves, or rising summer sparks. Theme 0 has none. */
    static void decor(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        if (theme == 0) return;
        int width = x2 - x1 - 8;
        int height = y2 - y1 - 12;
        long time = Util.getMillis() / 45;
        for (int i = 0; i < 26; i++) {
            int fall = (int) ((time / (1 + i % 3) + i * 53) % height);
            int y = theme == 2 ? y2 - 4 - fall : y1 + 4 + fall;
            int sway = (int) (Math.sin((time + i * 31) / 14.0) * 4);
            int x = x1 + 4 + Math.floorMod(i * 71 + sway, width - 4);
            int color = switch (theme) {
                case 1 -> 0xC0FFFFFF;
                case 2 -> 0x90FFF08A;
                case 3 -> i % 3 == 0 ? 0x9070C060 : 0x90F08CB4;
                default -> i % 2 == 0 ? 0x90D9641E : 0x90E8B03D;
            };
            if (theme == 1) {
                g.fill(x - 3, y, x + 4, y + 1, color);
                g.fill(x, y - 3, x + 1, y + 4, color);
                g.fill(x - 1, y - 1, x + 2, y + 2, color);
            } else {
                g.fill(x + 1, y, x + 4, y + 1, color);
                g.fill(x, y + 1, x + 5, y + 3, color);
                g.fill(x + 1, y + 3, x + 4, y + 4, color);
                g.fill(x + 2, y + 4, x + 3, y + 6, color);
            }
        }
    }
}
