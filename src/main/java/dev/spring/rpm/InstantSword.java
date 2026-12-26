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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Changes item pictures (swords and everything else) by writing straight into the item atlas,
 * without reloading resources.
 */
final class InstantSword {
    private static final String ROOT = "assets/minecraft/";
    private static final String ITEMS = ROOT + "textures/item/";

    private static final Map<String, byte[]> images = new HashMap<>();
    /** Items currently repainted, so they can be given their own picture back. */
    private static final Set<String> touched = new HashSet<>();
    /** The atlas entry we last saw; a new one means the game reloaded and needs painting again. */
    private static TextureAtlasSprite painted;

    /** True if everything the pack changes is an item picture. */
    static boolean supports(String pack) {
        return !read(pack).isEmpty();
    }

    /** Models, sounds, sky, armour on the body and the like can only be loaded the normal way. */
    private static boolean needsReload(String file) {
        if (!file.startsWith("assets/")) return false;
        boolean itemPicture = file.startsWith(ITEMS) && file.endsWith(".png")
                && file.indexOf('/', ITEMS.length()) < 0;
        return !itemPicture;
    }

    private static String name(String file) {
        return file.substring(ITEMS.length(), file.length() - 4);
    }

    /** Item pictures of a pack. Empty if any part of it needs a normal reload. */
    private static Map<String, byte[]> read(String pack) {
        Map<String, byte[]> result = new HashMap<>();
        Path path = Minecraft.getInstance().getResourcePackDirectory().resolve(pack);
        try {
            if (Files.isDirectory(path)) {
                try (var walk = Files.walk(path)) {
                    for (Path file : walk.filter(Files::isRegularFile).toList()) {
                        String entry = path.relativize(file).toString().replace('\\', '/');
                        if (needsReload(entry)) return Map.of();
                        if (entry.startsWith(ITEMS)) result.put(name(entry), Files.readAllBytes(file));
                    }
                }
            } else {
                try (ZipFile zip = new ZipFile(path.toFile())) {
                    for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                        if (entry.isDirectory()) continue;
                        if (needsReload(entry.getName())) return Map.of();
                        if (!entry.getName().startsWith(ITEMS)) continue;
                        try (InputStream in = zip.getInputStream(entry)) {
                            result.put(name(entry.getName()), in.readAllBytes());
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
        return result;
    }

    /** Later packs win, the same order the game uses. */
    private static void collect(List<String> packs) {
        images.clear();
        for (String pack : packs) images.putAll(read(pack));
    }

    /** Puts these packs on; items no longer covered get the game's picture back. */
    static boolean use(List<String> packs) {
        collect(packs);
        return paint();
    }

    /** Called every tick, so the pictures survive restarts and reloads. */
    static void tick(Config config) {
        if (config.instant.isEmpty()) return;
        try {
            TextureAtlasSprite sprite = atlas().getSprite(id("netherite_sword"));
            if (sprite == painted) return;
            // a fresh atlas holds only the game's own pictures
            touched.clear();
            if (images.isEmpty()) collect(config.instant);
            paint();
        } catch (RuntimeException e) {
            // the atlas does not exist yet while the game is starting
        }
    }

    private static TextureAtlas atlas() {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS);
    }

    private static Identifier id(String item) {
        return Identifier.withDefaultNamespace("item/" + item);
    }

    private static boolean paint() {
        try {
            TextureAtlas atlas = atlas();
            painted = atlas.getSprite(id("netherite_sword"));
            Set<String> names = new HashSet<>(touched);
            names.addAll(images.keySet());
            for (String item : names) {
                TextureAtlasSprite sprite = atlas.getSprite(id(item));
                // an item this version does not have resolves to the "missing" picture
                if (!sprite.contents().name().equals(id(item))) continue;
                byte[] bytes = images.get(item);
                try (InputStream in = bytes != null ? new java.io.ByteArrayInputStream(bytes) : original(item)) {
                    if (in != null) write(atlas, sprite, in);
                }
            }
            touched.clear();
            touched.addAll(images.keySet());
            return true;
        } catch (IOException | RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("rpm").error("Instant item swap failed", e);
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
