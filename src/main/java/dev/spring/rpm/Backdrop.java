package dev.spring.rpm;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Optional picture behind the menu: config/rpm/background.png. */
final class Backdrop {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("rpm", "backdrop");
    private static boolean tried;
    private static int width;
    private static int height;

    private static void load() {
        tried = true;
        Path file = FabricLoader.getInstance().getConfigDir().resolve("rpm").resolve("background.png");
        if (!Files.exists(file)) return;
        try (InputStream in = Files.newInputStream(file)) {
            NativeImage pixels = NativeImage.read(in);
            Minecraft.getInstance().getTextureManager().register(ID, new DynamicTexture(ID::toString, pixels));
            width = pixels.getWidth();
            height = pixels.getHeight();
        } catch (IOException | RuntimeException e) {
            // unreadable picture: the game world stays visible instead
        }
    }

    /** Fills the screen without stretching, then darkens the edges so the panels stand out. */
    static void draw(GuiGraphicsExtractor g, int screenWidth, int screenHeight, float fade) {
        if (!tried) load();
        if (width > 0) {
            float scale = Math.max(screenWidth / (float) width, screenHeight / (float) height);
            int w = (int) Math.ceil(width * scale);
            int h = (int) Math.ceil(height * scale);
            g.blit(RenderPipelines.GUI_TEXTURED, ID, (screenWidth - w) / 2, (screenHeight - h) / 2, 0, 0, w, h, w, h);
        }
        int shade = (int) (fade * 0x50) << 24;
        g.fill(0, 0, screenWidth, screenHeight, shade);
        // a smooth fade at the top and bottom, without visible stripes
        int band = screenHeight / 10;
        for (int y = 0; y < band; y += 2) {
            int alpha = (int) (fade * 0x60 * (band - y) / band) << 24;
            g.fill(0, y, screenWidth, y + 2, alpha);
            g.fill(0, screenHeight - y - 2, screenWidth, screenHeight - y, alpha);
        }
    }
}
