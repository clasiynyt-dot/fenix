package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Painted leaves, flowers, snow and cubes in the corners of a window. */
final class Decor {
    /** Picture sizes: top left, top right, bottom left, bottom right. */
    private static int[][] sizes(int theme) {
        return switch (theme) {
            case 0 -> new int[][] {{62, 62}, {127, 100}, {104, 85}, {105, 110}};
            case 1 -> new int[][] {{80, 95}, {85, 85}, {205, 131}, {222, 146}};
            case 2 -> new int[][] {{178, 182}, {107, 87}, {128, 206}, {97, 110}};
            case 4 -> new int[][] {{100, 200}, {90, 135}, {155, 201}, {102, 190}};
            case 6 -> new int[][] {{117, 157}, {112, 127}, {152, 184}, {110, 119}};
            case 7 -> new int[][] {{135, 165}, {93, 140}, {175, 189}, {160, 144}};
            default -> null;
        };
    }

    private static final Identifier[][] IDS = new Identifier[8][4];

    static {
        for (int theme = 0; theme < 8; theme++) {
            for (int corner = 0; corner < 4; corner++) {
                IDS[theme][corner] = Identifier.fromNamespaceAndPath("rpm",
                        "textures/decor/t" + theme + "_" + corner + ".png");
            }
        }
    }

    static void draw(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        int[][] sizes = sizes(theme);
        if (sizes == null || x2 - x1 < 110 || y2 - y1 < 60) return;
        // the reference panels are about 430 pixels tall
        float scale = Math.min((y2 - y1) / 390f, (x2 - x1) / 500f);
        for (int corner = 0; corner < 4; corner++) {
            int w = Math.round(sizes[corner][0] * scale);
            int h = Math.round(sizes[corner][1] * scale);
            if (w < 4 || h < 4) continue;
            int x = corner % 2 == 0 ? x1 - 4 : x2 - w + 4;
            int y = corner < 2 ? y1 - 4 : y2 - h + 4;
            g.blit(RenderPipelines.GUI_TEXTURED, IDS[theme][corner], x, y, 0, 0, w, h, w, h);
        }
    }
}
