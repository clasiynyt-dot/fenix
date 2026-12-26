package dev.spring.rpm;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Changes sword pictures by writing straight into the item atlas, without reloading resources. */
final class InstantSword {
    private static final String[] SWORDS = {"netherite_sword", "diamond_sword", "iron_sword", "golden_sword",
            "stone_sword", "wooden_sword", "copper_sword"};

    private static final Map<String, byte[]> images = new HashMap<>();
    /** The atlas entry we last wrote to; a new one means the game reloaded and needs painting again. */
    private static TextureAtlasSprite painted;

    /** True if the pack only redraws sword textures in a way that can be swapped in place. */
    static boolean supports(String pack) {
        return !read(pack).isEmpty();
    }

    /** Sword textures of a pack. Empty if it has none, or uses its own 3D models. */
    private static Map<String, byte[]> read(String pack) {
        Map<String, byte[]> result = new HashMap<>();
        Path path = Minecraft.getInstance().getResourcePackDirectory().resolve(pack);
        try {
            if (Files.isDirectory(path)) {
                for (String sword : SWORDS) {
                    if (Files.exists(path.resolve("assets/minecraft/models/item/" + sword + ".json"))
                            || Files.exists(path.resolve("assets/minecraft/items/" + sword + ".json"))) return Map.of();
                    Path file = path.resolve("assets/minecraft/textures/item/" + sword + ".png");
                    if (Files.exists(file)) result.put(sword, Files.readAllBytes(file));
                }
            } else {
                try (ZipFile zip = new ZipFile(path.toFile())) {
                    for (String sword : SWORDS) {
                        if (zip.getEntry("assets/minecraft/models/item/" + sword + ".json") != null
                                || zip.getEntry("assets/minecraft/items/" + sword + ".json") != null) return Map.of();
                        ZipEntry entry = zip.getEntry("assets/minecraft/textures/item/" + sword + ".png");
                        if (entry == null) continue;
                        try (InputStream in = zip.getInputStream(entry)) {
                            result.put(sword, in.readAllBytes());
                        }
                    }
                }
            }
        } catch (IOException e) {
            return Map.of();
        }
        return result;
    }

    /** Puts the pack on, or the game's own swords back when the name is empty. */
    static boolean use(String pack) {
        images.clear();
        if (!pack.isEmpty()) images.putAll(read(pack));
        return paint();
    }

    /** Called every tick while a sword pack is on, so it survives restarts and reloads. */
    static void tick(Config config) {
        if (config.instantSword.isEmpty()) return;
        try {
            TextureAtlasSprite sprite = atlas().getSprite(id("netherite_sword"));
            if (sprite == painted) return;
            if (images.isEmpty()) images.putAll(read(config.instantSword));
            paint();
        } catch (RuntimeException e) {
            // the atlas does not exist yet while the game is starting
        }
    }

    private static TextureAtlas atlas() {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS);
    }

    private static Identifier id(String sword) {
        return Identifier.withDefaultNamespace("item/" + sword);
    }

    private static boolean paint() {
        try {
            TextureAtlas atlas = atlas();
            painted = atlas.getSprite(id("netherite_sword"));
            for (String sword : SWORDS) {
                TextureAtlasSprite sprite = atlas.getSprite(id(sword));
                // a sword this version does not have resolves to the "missing" picture
                if (!sprite.contents().name().equals(id(sword))) continue;
                byte[] bytes = images.get(sword);
                try (InputStream in = bytes != null ? new java.io.ByteArrayInputStream(bytes) : original(sword)) {
                    if (in != null) write(atlas, sprite, in);
                }
            }
            return true;
        } catch (IOException | RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("rpm").error("Instant sword swap failed", e);
            return false;
        }
    }

    private static InputStream original(String sword) throws IOException {
        var resource = Minecraft.getInstance().getResourceManager()
                .getResource(Identifier.withDefaultNamespace("textures/item/" + sword + ".png"));
        return resource.isPresent() ? resource.get().open() : null;
    }

    private static void write(TextureAtlas atlas, TextureAtlasSprite sprite, InputStream in) throws IOException {
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        // the picture itself starts after the padding, which u0 and v0 include
        int x = Math.round(sprite.getU0() * width / (sprite.getU1() - sprite.getU0()));
        int y = Math.round(sprite.getV0() * height / (sprite.getV1() - sprite.getV0()));
        try (NativeImage source = NativeImage.read(in); NativeImage fitted = new NativeImage(width, height, false)) {
            int side = Math.min(source.getWidth(), source.getHeight());
            for (int py = 0; py < height; py++) {
                for (int px = 0; px < width; px++) {
                    fitted.setPixel(px, py, source.getPixel(px * side / width, py * side / height));
                }
            }
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(atlas.getTexture(), fitted, 0, 0, x, y);
        }
    }
}
