package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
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
                // grows in and shrinks out at the edges
                float grow = (float) Math.min(1, Math.min(travel, 1 - travel) * 8);
                float angle = (float) (sway * 0.6 + (theme == 1 ? seconds * 0.4 + i : 0));
                float flip = theme == 2 || theme == 4
                        ? (float) (0.55 + 0.45 * Math.abs(Math.cos(seconds * 1.1 + i))) : 1f;
                g.pose().pushMatrix();
                g.pose().translate(Math.clamp(x, x1 + 11, x2 - 11), y);
                g.pose().rotate(angle);
                g.pose().scale(scale * grow * flip, scale * grow);
                g.blit(RenderPipelines.GUI_TEXTURED, sprite(theme, i % 3, strength), -8, -8, 0, 0, 17, 17, 17, 17);
                g.pose().popMatrix();
            }
        }
    }

    private static Identifier sprite(int theme, int variant, double strength) {
        String key = "piece" + theme + "-" + (theme == 4 ? variant : 0) + "-" + (int) (strength * 100);
        if (theme == 7) {
            return Art.texture(key, 17, 17, (x, y) -> {
                double d = Math.hypot(x - 8, y - 8);
                if (d < 1.5) return alpha(0xFFFFFF, 230 * strength);
                return alpha(0x00E5FF, Math.max(0, 1 - d / 8) * 210 * strength);
            });
        }
        List<Run> shape = theme == 1 ? SNOW : theme == 2 ? LEAF : theme == 4 ? MAPLE : FLUFF;
        int[] tones = switch (theme) {
            case 1 -> new int[] {0x7FB4E0, 0xB8DCF8, 0xDDF0FF, 0xFFFFFF, 0xFFFFFF};
            case 2 -> new int[] {0x1F5C24, 0x2F8A34, 0x49AE3E, 0x86D85A, 0xC6F08A};
            case 4 -> variant == 0 ? new int[] {0x6E1D0C, 0x9E2E12, 0xC9451A, 0xEC7030, 0xF6B45A}
                    : variant == 1 ? new int[] {0x8A4A08, 0xB86A0C, 0xE39418, 0xF7BC3C, 0xFFE08A}
                    : new int[] {0x7A3010, 0xAA4A14, 0xD9661C, 0xF29238, 0xFFC978};
            default -> new int[] {0xE4ECDC, 0xF0F5EA, 0xF8FBF4, 0xFFFFFF, 0xFFFFFF};
        };
        int[] pixels = new int[17 * 17];
        // the shadow first, the piece over it
        for (Run run : shape) {
            for (int k = 0; k < run.length(); k++) {
                pixels[(run.y() + 10) * 17 + run.x() + k + 10] = alpha(0x000000, 60 * strength);
            }
        }
        for (Run run : shape) {
            for (int k = 0; k < run.length(); k++) {
                pixels[(run.y() + 8) * 17 + run.x() + k + 8] = alpha(tones[run.tone()], 235 * strength);
            }
        }
        return Art.texture(key, 17, 17, (x, y) -> pixels[y * 17 + x]);
    }

    private static int alpha(int rgb, double value) {
        return (int) Math.clamp(value, 0.0, 255.0) << 24 | rgb;
    }
}
