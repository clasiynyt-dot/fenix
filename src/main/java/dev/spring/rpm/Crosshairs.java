package dev.spring.rpm;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class Crosshairs {
    private record Image(Identifier id, int width, int height) {}

    /** Loaded once per file; a null value marks a file that cannot be read. */
    private static final Map<String, Image> CACHE = new HashMap<>();
    private static int counter;

    static Path dir() {
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("rpm").resolve("crosshairs");
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
            // list() returns empty and the screen shows no cards
        }
        return dir;
    }

    /** Built-in crosshairs shipped inside the mod; they cannot be deleted. */
    static final List<String> BUILT_IN = List.of("std_cross_white.png", "std_cross_green.png", "std_cross_cyan.png",
            "std_dot_red.png", "std_dot_white.png", "std_dot_yellow.png", "std_circle_white.png",
            "std_circle_green.png", "std_circle_red.png");

    private static void install() {
        Path dir = dir();
        for (String name : BUILT_IN) {
            Path target = dir.resolve(name);
            if (Files.exists(target)) continue;
            try (InputStream in = Crosshairs.class.getResourceAsStream("/assets/rpm/crosshairs/" + name)) {
                if (in != null) Files.copy(in, target);
            } catch (IOException ignored) {
                // a missing preset just does not show up
            }
        }
    }

    static List<String> list() {
        install();
        try (var files = Files.list(dir())) {
            return files.map(f -> f.getFileName().toString())
                    .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".png")).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    static void register(Config config) {
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (graphics, delta) -> {
            Image image = config.crosshair.isEmpty() ? null : load(config.crosshair);
            if (image == null) {
                vanilla.extractRenderState(graphics, delta);
                return;
            }
            if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
            draw(graphics, config.crosshair, graphics.guiWidth() / 2 + config.crossX,
                    graphics.guiHeight() / 2 + config.crossY, config.crossSize);
        });
    }

    /** Draws the image centered on (cx, cy), its longer side equal to size. */
    static void draw(GuiGraphicsExtractor g, String name, int cx, int cy, int size) {
        Image image = load(name);
        if (image == null) return;
        int longer = Math.max(image.width(), image.height());
        int w = Math.max(1, size * image.width() / longer);
        int h = Math.max(1, size * image.height() / longer);
        g.blit(RenderPipelines.GUI_TEXTURED, image.id(), cx - w / 2, cy - h / 2, 0, 0, w, h, w, h);
    }

    private static Image load(String name) {
        if (CACHE.containsKey(name)) return CACHE.get(name);
        Image result = null;
        try (InputStream in = Files.newInputStream(dir().resolve(name))) {
            NativeImage pixels = NativeImage.read(in);
            Identifier id = Identifier.fromNamespaceAndPath("rpm", "crosshair/" + counter++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, pixels));
            result = new Image(id, pixels.getWidth(), pixels.getHeight());
        } catch (IOException | RuntimeException e) {
            // unreadable file: remembered as null so it is not retried every frame
        }
        CACHE.put(name, result);
        return result;
    }

    static void forget(String name) {
        Image image = CACHE.remove(name);
        if (image != null) Minecraft.getInstance().getTextureManager().release(image.id());
    }
}
