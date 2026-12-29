package dev.spring.rpm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** The painted background of a theme. */
final class Decor {
    static void draw(GuiGraphicsExtractor g, int theme, int x1, int y1, int x2, int y2) {
        int width;
        int height;
        switch (theme) {
            case 0 -> {
                width = 532;
                height = 474;
            }
            case 1 -> {
                width = 537;
                height = 462;
            }
            case 2 -> {
                width = 507;
                height = 462;
            }
            case 4 -> {
                width = 540;
                height = 462;
            }
            case 6 -> {
                width = 507;
                height = 474;
            }
            case 7 -> {
                width = 540;
                height = 474;
            }
            default -> {
                if (theme >= 8) {
                    Identifier custom = Identifier.fromNamespaceAndPath("rpm", "textures/full/" + theme + ".png");
                    g.blit(RenderPipelines.GUI_TEXTURED, custom, x1, y1, 0, 0, x2 - x1, y2 - y1, x2 - x1, y2 - y1);
                    g.fill(x1, y1, x2, y2, 0x90000000);
                }
                return;
            }
        }
        Identifier id = Identifier.fromNamespaceAndPath("rpm", "textures/bg/" + theme + ".png");
        int w = x2 - x1;
        int h = y2 - y1;
        // the decorated sides keep their proportions, only the plain middle is stretched
        int fullWidth = Math.round(width * (h / (float) height));
        int side = Math.round(fullWidth * 0.35f);
        if (w <= side * 2) {
            g.blit(RenderPipelines.GUI_TEXTURED, id, x1, y1, 0, 0, w, h, w, h);
        } else {
            int middle = w - side * 2;
            int middleWidth = Math.round(middle / 0.3f);
            g.blit(RenderPipelines.GUI_TEXTURED, id, x1, y1, 0, 0, side, h, fullWidth, h);
            g.blit(RenderPipelines.GUI_TEXTURED, id, x1 + side, y1, middleWidth * 0.35f, 0, middle, h, middleWidth, h);
            g.blit(RenderPipelines.GUI_TEXTURED, id, x1 + side + middle, y1, fullWidth * 0.65f, 0, side, h,
                    fullWidth, h);
        }
        g.fill(x1, y1, x2, y2, 0x28000000);
    }
}
