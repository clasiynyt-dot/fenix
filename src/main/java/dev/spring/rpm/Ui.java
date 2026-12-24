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
                case 1 -> 0xB07FB8EA;
                case 2 -> 0x90FFB300;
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
