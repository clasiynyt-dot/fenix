package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/** Seasonal pieces drifting behind the content on three depths, shaded so they look rounded. */
final class Particles {
    /** A horizontal strip of one tone: 0 rim, 1 shade, 2 body, 3 light, 4 vein or sparkle. */
    private record Run(int x, int y, int length, int tone) {}

    private static final List<Run> SNOW = shape(
            "......+......", "....#.+.#....", ".....#+#.....", ".#....+....#.", "..#...+...#..",
            ".##.#.+.#.##.", "+++++++++++++", ".##.#.+.#.##.", "..#...+...#..", ".#....+....#.",
            ".....#+#.....", "....#.+.#....", "......+......");
    private static final List<Run> LEAF = shape(
            ".........####", "......######+", "....######+##", "...######+###", "..#####++####",
            ".#####+#+###.", ".####+###+##.", "####+#####...", "###+##+###...", "##+######....",
            "#+######.....", "+..###.......", "+............");
    private static final List<Run> MAPLE = shape(
            "......#......", ".....###.....", ".....#+#.....", "..#.##+##.#..", "..####+####..",
            "#..###+###..#", "###.##+##.###", "######+######", ".##+++++++##.", "###+##+##+###",
            "..####+####..", "......+......", "......+......");
    private static final List<Run> FLUFF = shape(
            "....#...#....", ".#....#....#.", "...#.....#...", "....##+#.....", "#..#++++##..#",
            "...#+++++#...", ".#.+++++++.#.", "...#+++++#...", "#..##+++#..#.", ".....#+##....",
            "...#.....#...", ".#....#....#.", "....#...#....");

    /** Turns a mask into strips once, choosing each pixel's tone as if lit from the top left. */
    private static List<Run> shape(String... rows) {
        int size = rows.length;
        List<Run> runs = new ArrayList<>();
        for (int y = 0; y < size; y++) {
            int start = 0, previous = -1;
            for (int x = 0; x <= size; x++) {
                int tone = -1;
                if (x < size && rows[y].charAt(x) != '.') {
                    boolean rim = y == size - 1 || x == size - 1
                            || rows[y + 1].charAt(x) == '.' || rows[y].charAt(x + 1) == '.';
                    tone = rows[y].charAt(x) == '+' ? 4 : rim ? 0 : x + y < size - 3 ? 3 : x + y > size + 2 ? 1 : 2;
                }
                if (tone == previous) continue;
                if (previous >= 0) runs.add(new Run(start - size / 2, y - size / 2, x - start, previous));
                start = x;
                previous = tone;
            }
        }
        return runs;
    }

    static boolean handles(int theme) {
        return theme == 1 || theme == 2 || theme == 4 || theme == 6 || theme == 7;
    }

    static void draw(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        int width = x2 - x1, height = y2 - y1;
        if (width < 60 || height < 60) return;
        double seconds = Util.getMillis() / 1000.0;
        int count = Math.clamp(width * height / 4200, 10, 34);
        // far pieces first, so near ones pass in front of them
        for (int depth = 0; depth < 3; depth++) {
            float scale = 0.65f + depth * 0.33f;
            double strength = 0.5 + depth * 0.22;
            for (int i = depth; i < count; i += 3) {
                double lane = (i * 0.618034) % 1;
                double travel = (seconds * (7 + depth * 5 + i % 4) / height + i * 0.381966) % 1;
                if (theme == 7) travel = 1 - travel;
                double sway = Math.sin(seconds * (0.6 + i % 3 * 0.2) + i * 2.1);
                float x = (float) (x1 + 18 + lane * (width - 36) + sway * (5 + depth * 3));
                float y = (float) (y1 + 11 + travel * (height - 22));
                double fade = Math.min(1, Math.min(travel, 1 - travel) * 8) * strength;
                float angle = (float) (sway * 0.6 + (theme == 1 ? seconds * 0.4 + i : 0));
                g.pose().pushMatrix();
                g.pose().translate(Math.clamp(x, x1 + 11, x2 - 11), y);
                g.pose().rotate(angle);
                g.pose().scale(scale, scale);
                piece(g, theme, i, fade, seconds);
                g.pose().popMatrix();
            }
        }
    }

    private static void piece(GuiGraphicsExtractor g, int theme, int i, double fade, double seconds) {
        // a leaf turning over looks narrower for a moment
        if (theme == 2 || theme == 4) {
            g.pose().scale((float) (0.55 + 0.45 * Math.abs(Math.cos(seconds * 1.1 + i))), 1f);
        }
        switch (theme) {
            case 1 -> paint(g, SNOW, fade, 0x7FB4E0, 0xB8DCF8, 0xDDF0FF, 0xFFFFFF, 0xFFFFFF);
            case 2 -> paint(g, LEAF, fade, 0x1F5C24, 0x2F8A34, 0x49AE3E, 0x86D85A, 0xC6F08A);
            case 4 -> {
                if (i % 3 == 0) paint(g, MAPLE, fade, 0x6E1D0C, 0x9E2E12, 0xC9451A, 0xEC7030, 0xF6B45A);
                else if (i % 3 == 1) paint(g, MAPLE, fade, 0x8A4A08, 0xB86A0C, 0xE39418, 0xF7BC3C, 0xFFE08A);
                else paint(g, MAPLE, fade, 0x7A3010, 0xAA4A14, 0xD9661C, 0xF29238, 0xFFC978);
            }
            case 6 -> paint(g, FLUFF, fade * 0.85, 0xE4ECDC, 0xF0F5EA, 0xF8FBF4, 0xFFFFFF, 0xFFFFFF);
            default -> {
                Ui.disc(g, 0, 0, 7, alpha(0x00E5FF, 20 * fade));
                Ui.disc(g, 0, 0, 4, alpha(0x00E5FF, 55 * fade));
                Ui.disc(g, 0, 0, 2, alpha(0x7FF4FF, 170 * fade));
                g.fill(-1, -1, 0, 0, alpha(0xFFFFFF, 230 * fade));
            }
        }
    }

    private static int alpha(int rgb, double value) {
        return (int) Math.clamp(value, 0.0, 255.0) << 24 | rgb;
    }

    private static void paint(GuiGraphicsExtractor g, List<Run> shape, double fade, int... tones) {
        int shadow = alpha(0x000000, 60 * fade);
        for (Run run : shape) g.fill(run.x() + 2, run.y() + 2, run.x() + run.length() + 2, run.y() + 3, shadow);
        for (Run run : shape) {
            g.fill(run.x(), run.y(), run.x() + run.length(), run.y() + 1, alpha(tones[run.tone()], 235 * fade));
        }
    }
}
