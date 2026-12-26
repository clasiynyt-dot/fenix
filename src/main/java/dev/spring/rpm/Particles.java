package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** Seasonal pieces drifting behind the content: shaded 2D sprites with a soft shadow. */
final class Particles {
    // o = darker edge, x = body, + = light side or vein
    private static final String[] SNOW = {
            "....+....", "..x.x.x..", "...xxx...", ".x..x..x.", "+xxx+xxx+",
            ".x..x..x.", "...xxx...", "..x.x.x..", "....o...."};
    private static final String[] LEAF = {
            "......oo.", "....oxx+o", "..oxxx+xo", ".oxxx+xxo", ".oxx+xxxo",
            "oxx+xxxo.", "ox+xxxo..", "o+oooo...", "+........"};
    private static final String[] MAPLE = {
            ".....+.....", "....x+x....", "..o.x+x.o..", "..xxx+xxx..", "x..xx+xx..x",
            "xxx.x+x.xxx", ".xxxx+xxxx.", "oxx+++++xxo", "..oxx+xxo..", ".....o.....", ".....o....."};
    private static final String[] FLUFF = {
            "...o.o...", ".o.....o.", "...ooo...", "o.ox++o.o", "..ox+xo..",
            "o.oxxxo.o", "...ooo...", ".o.....o.", "...o.o..."};

    static boolean handles(int theme) {
        return theme == 1 || theme == 2 || theme == 4 || theme == 6 || theme == 7;
    }

    static void draw(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        int width = x2 - x1, height = y2 - y1;
        if (width < 60 || height < 60) return;
        double seconds = Util.getMillis() / 1000.0;
        int count = Math.clamp(width * height / 9000, 5, 14);
        for (int i = 0; i < count; i++) {
            // one lane per piece keeps them spread evenly; speed and sway differ
            double lane = (i + 0.5) / count;
            double travel = (seconds * (9 + i * 7 % 6) / height + i * 0.618) % 1;
            if (theme == 7) travel = 1 - travel;
            double sway = Math.sin(seconds * (0.7 + i % 3 * 0.2) + i * 2.1);
            float x = (float) (x1 + 16 + lane * (width - 32) + sway * 8);
            float y = (float) (y1 + 10 + travel * (height - 20));
            // fades in and out, so nothing pops up or crosses the border
            double fade = Math.min(1, Math.min(travel, 1 - travel) * 8);
            float angle = theme == 6 ? 0 : (float) (sway * 0.5 + (theme == 1 ? seconds * 0.3 + i : 0));
            g.pose().pushMatrix();
            g.pose().translate(Math.clamp(x, x1 + 9, x2 - 9), y);
            g.pose().rotate(angle);
            switch (theme) {
                case 1 -> sprite(g, SNOW, 0x9CC8EA, 0xDDF0FF, 0xFFFFFF, fade);
                case 2 -> sprite(g, LEAF, 0x2F7D32, 0x55B947, 0xA8E66B, fade);
                case 4 -> sprite(g, MAPLE, i % 2 == 0 ? 0x8E2F12 : 0x9A5A0E, i % 2 == 0 ? 0xD9581E : 0xE8A02E,
                        0xF8CE6A, fade);
                case 6 -> sprite(g, FLUFF, 0xF2F6EE, 0xFFFFFF, 0xFFFFFF, fade * 0.8);
                default -> {
                    Ui.disc(g, 0, 0, 5, alpha(0x00E5FF, 22 * fade));
                    Ui.disc(g, 0, 0, 2, alpha(0x00E5FF, 90 * fade));
                    g.fill(0, 0, 1, 1, alpha(0xE6FBFF, 200 * fade));
                }
            }
            g.pose().popMatrix();
        }
    }

    private static int alpha(int rgb, double value) {
        return (int) Math.clamp(value, 0.0, 255.0) << 24 | rgb;
    }

    /** Draws the picture centred on the origin, its shadow first. */
    private static void sprite(GuiGraphicsExtractor g, String[] rows, int edge, int body, int light, double fade) {
        int half = rows.length / 2;
        for (int pass = 0; pass < 2; pass++) {
            for (int row = 0; row < rows.length; row++) {
                for (int col = 0; col < rows[row].length(); col++) {
                    char c = rows[row].charAt(col);
                    if (c == '.') continue;
                    int x = col - half, y = row - half;
                    if (pass == 0) {
                        g.fill(x + 2, y + 2, x + 3, y + 3, alpha(0x000000, 55 * fade));
                    } else {
                        int rgb = c == 'o' ? edge : c == 'x' ? body : light;
                        g.fill(x, y, x + 1, y + 1, alpha(rgb, 215 * fade));
                    }
                }
            }
        }
    }
}
