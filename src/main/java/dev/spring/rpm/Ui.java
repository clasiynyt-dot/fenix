package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** Drawing helpers shared by both screens. Nothing here allocates per frame. */
final class Ui {
    /** Corner profile of the active theme. */
    static int[] corner = {5, 3, 2, 1, 1};

    static void round(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        int rows = Math.min(corner.length, (y2 - y1) / 2);
        for (int i = 0; i < rows; i++) {
            g.fill(x1 + Math.min(corner[i], (x2 - x1) / 3), y1 + i, x2 - Math.min(corner[i], (x2 - x1) / 3), y1 + i + 1, color);
            g.fill(x1 + Math.min(corner[i], (x2 - x1) / 3), y2 - i - 1, x2 - Math.min(corner[i], (x2 - x1) / 3), y2 - i, color);
        }
        g.fill(x1, y1 + rows, x2, y2 - rows, color);
    }

    /** Soft halo around a rounded shape; rgb has no alpha. */
    static void glow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int rgb) {
        for (int i = 3; i >= 1; i--) {
            round(g, x1 - i, y1 - i, x2 + i, y2 + i, 0x14000000 | rgb);
        }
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
        // rounded edges row by row, the middle in bands of four: a third of the draw calls
        for (int row = 0; row < height; ) {
            int edge = Math.min(row, height - 1 - row);
            int inset = edge < corner.length ? corner[edge] : 0;
            int step = edge < corner.length ? 1 : Math.max(1, Math.min(4, height - corner.length - row));
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + step, mix(top, bottom, row / (float) height));
            row += step;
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

    static void disc(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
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
            case 5 -> graveyard(g, x1, y1, x2, y2);
            default -> {
                // glass: a single light reflection along the top edge
                g.fill(from + 2, y1 + 1, to - 2, y1 + 2, 0x50FFFFFF);
            }
        }
    }

    private static void pumpkin(GuiGraphicsExtractor g, int cx, int y, int glow) {
        round(g, cx - 9, y - 13, cx + 9, y, 0xFFE8711A);
        g.fill(cx - 3, y - 12, cx - 2, y - 1, 0xFFB5500F);
        g.fill(cx + 2, y - 12, cx + 3, y - 1, 0xFFB5500F);
        g.fill(cx - 1, y - 16, cx + 2, y - 13, 0xFF3F7A2A);
        g.fill(cx - 6, y - 10, cx - 3, y - 7, glow);
        g.fill(cx + 3, y - 10, cx + 6, y - 7, glow);
        g.fill(cx - 6, y - 5, cx + 6, y - 3, glow);
        g.fill(cx - 3, y - 3, cx + 3, y - 2, glow);
    }

    /** Thin threads fanning out of a corner; dirX and dirY point into the window. */
    private static void web(GuiGraphicsExtractor g, int x, int y, int dirX, int dirY) {
        for (int i = 0; i < 30; i++) {
            dot(g, x + dirX * i, y + dirY * (i / 6), 0x70FFFFFF);
            dot(g, x + dirX * i, y + dirY * i, 0x70FFFFFF);
            dot(g, x + dirX * (i / 6), y + dirY * i, 0x70FFFFFF);
        }
        for (int r = 10; r <= 26; r += 8) {
            for (int a = 0; a <= 16; a++) {
                double angle = a * Math.PI / 32;
                dot(g, x + dirX * (int) (Math.cos(angle) * r), y + dirY * (int) (Math.sin(angle) * r), 0x60FFFFFF);
            }
        }
    }

    private static void dot(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x, y, x + 1, y + 1, color);
    }

    /** Still part of the Halloween picture. */
    private static void graveyard(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        disc(g, x2 - 22, y1 + 22, 17, 0x25FFE9A8);
        disc(g, x2 - 22, y1 + 22, 12, 0xD0FFE9A8);
        disc(g, x2 - 26, y1 + 19, 3, 0x60C8A860);
        web(g, x1 + 3, y1 + 2, 1, 1);
        web(g, x1 + 3, y2 - 3, 1, -1);
        for (int x = x1 + 60, i = 0; x < x2 - 40; x += 74, i++) {
            int h = 12 + i % 2 * 4;
            round(g, x, y2 - h, x + 11, y2 - 1, 0xC0585468);
            g.fill(x + 5, y2 - h + 3, x + 6, y2 - h + 9, 0xC02A2836);
            g.fill(x + 3, y2 - h + 5, x + 8, y2 - h + 6, 0xC02A2836);
        }
    }

    /** Moving part: fog, embers, bats, ghosts, blinking eyes, pumpkin glow and a faint flash. */
    private static void spooky(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        long ms = Util.getMillis();
        int width = x2 - x1 - 24, height = y2 - y1 - 24;
        for (int i = 0; i < 24; i++) {
            int rise = (int) ((ms / (30 + i % 4 * 12) + i * 47) % height);
            int x = x1 + 12 + Math.floorMod(i * 67 + (int) (Math.sin((ms / 300.0) + i) * 5), width);
            g.fill(x, y2 - 12 - rise, x + 2, y2 - 10 - rise, i % 3 == 0 ? 0xB0B46CFF : 0xB0FF9A2E);
        }
        for (int i = 0; i < 2; i++) {
            int x = x1 + 12 + (int) ((ms / 55 + i * 190) % width);
            int y = y1 + 40 + i * height / 3 + (int) (Math.sin(ms / 500.0 + i * 3) * 8);
            round(g, x - 6, y - 7, x + 6, y + 6, 0x70F0F4FF);
            for (int tail = -6; tail < 6; tail += 4) g.fill(x + tail, y + 6, x + tail + 2, y + 9, 0x70F0F4FF);
            g.fill(x - 3, y - 3, x - 1, y, 0xC0101018);
            g.fill(x + 2, y - 3, x + 4, y, 0xC0101018);
        }
        for (int i = 0; i < 6; i++) {
            long path = ms / (18 + i * 3) + i * 131;
            int x = x1 + 12 + (int) (i % 2 == 0 ? path % width : width - 1 - path % width);
            int y = y1 + 14 + i * 23 % height + (int) (Math.sin(ms / 220.0 + i) * 6);
            int wing = (int) (Math.sin(ms / 70.0 + i) * 3);
            g.fill(x - 1, y - 2, x + 2, y + 2, 0xE0050208);
            for (int step = 1; step <= 6; step++) {
                int lift = wing * step / 6;
                g.fill(x - 1 - step, y - 1 - lift, x - step, y + 2 - lift - step / 4, 0xE0050208);
                g.fill(x + 1 + step, y - 1 - lift, x + 2 + step, y + 2 - lift - step / 4, 0xE0050208);
            }
        }
        for (int i = 0; i < 4; i++) {
            if ((ms + i * 977) % 4200 > 2600) continue;
            int x = x1 + 30 + i * 97 % width, y = y1 + 30 + i * 61 % height;
            g.fill(x, y, x + 3, y + 2, 0xD0FF3B3B);
            g.fill(x + 7, y, x + 10, y + 2, 0xD0FF3B3B);
        }
        int glow = (int) (Math.sin(ms / 160.0) * 40) + 200;
        for (int x = x1 + 30, i = 0; x < x2 - 14; x += 74, i++) {
            pumpkin(g, x, y2 - 2, 0xFF000000 | 255 << 16 | Math.min(255, glow + i % 3 * 8) << 8 | 0x40);
        }
        for (int i = 0; i < 3; i++) {
            int x = x1 + 4 + (int) ((ms / 90 + i * 150) % Math.max(1, x2 - x1 - 68));
            round(g, x, y2 - 9 - i * 3, x + 60, y2 - 3 - i * 3, 0x25D8C8FF);
        }
        // one short, faint flash of lightning
        if (ms % 9000 < 90) round(g, x1, y1, x2, y2, 0x28FFFFFF);
    }

    /** Falling snow, petals or leaves, or rising summer sparks. Theme 0 has none. */
    static void decor(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        if (theme == 0) return;
        if (theme == 5) {
            spooky(g, x1, y1, x2, y2);
            return;
        }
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
