package dev.spring.rpm;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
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
 * Changes pictures (items, blocks, interface, armour) without reloading resources: atlas pictures are
 * written straight into their atlas, single textures are registered over the game's own.
 */
final class InstantSword {
    private static final String ROOT = "assets/minecraft/";
    private static final String TEXTURES = ROOT + "textures/";
    /** Entity folders the game packs into atlases of their own; these still need a reload. */
    private static final List<String> OWN_ATLAS = List.of("entity/chest/", "entity/shulker/", "entity/signs/",
            "entity/bed/", "entity/banner/", "entity/shield/", "entity/decorated_pot/");

    private static final Map<String, byte[]> images = new HashMap<>();
    /** Pictures currently replaced, so they can be given back. */
    private static final Set<String> touched = new HashSet<>();
    /** The atlas entry we last saw; a new one means the game reloaded and needs painting again. */
    private static TextureAtlasSprite painted;

    /** True if everything the pack changes is an item picture. */
    /** With fast on, any flat pack qualifies; otherwise only one that would look exactly the same. */
    static boolean supports(String pack, boolean fast) {
        if (!fast) {
            Map<String, byte[]> found = read(pack, false);
            return !found.isEmpty() && exact(found);
        }
        if (hasShapes(pack)) return false;
        Map<String, byte[]> found = read(pack, true);
        try {
            boolean any = false;
            for (var picture : found.entrySet()) {
                if (!picture.getKey().startsWith("item/")) continue;
                Identifier id = Identifier.withDefaultNamespace(picture.getKey());
                TextureAtlasSprite sprite = atlas(AtlasIds.ITEMS).getSprite(id);
                if (!sprite.contents().name().equals(id)) continue;
                // a sharper picture than the game's slot would lose detail, so it loads normally
                try (NativeImage image = NativeImage.read(new ByteArrayInputStream(picture.getValue()))) {
                    if (image.getWidth() > sprite.contents().width()) return false;
                }
                any = true;
            }
            return any;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** 3D models, fonts, sounds and skies cannot be painted in place. */
    private static boolean shape(String file) {
        return file.startsWith("assets/") && (file.contains("/models/") || file.contains("/items/")
                || file.contains("/font") || file.contains("/sounds") || file.contains("/sky/"));
    }

    private static boolean hasShapes(String pack) {
        Path path = Minecraft.getInstance().getResourcePackDirectory().resolve(pack);
        try {
            if (Files.isDirectory(path)) {
                try (var walk = Files.walk(path)) {
                    return walk.filter(Files::isRegularFile)
                            .anyMatch(f -> shape(path.relativize(f).toString().replace('\\', '/')));
                }
            }
            try (ZipFile zip = new ZipFile(path.toFile())) {
                return zip.stream().anyMatch(e -> !e.isDirectory() && shape(e.getName()));
            }
        } catch (IOException | RuntimeException e) {
            return true;
        }
    }

    private static boolean swappable(String key) {
        if (OWN_ATLAS.stream().anyMatch(key::startsWith)) return false;
        return key.startsWith("item/") || key.startsWith("block/") || key.startsWith("gui/")
                || key.startsWith("entity/");
    }

    /** Models, sounds, sky, fonts and the like can only be loaded the normal way. */
    private static boolean needsReload(String file) {
        if (!file.startsWith("assets/")) return false;
        if (!file.startsWith(TEXTURES)) return true;
        // an animation description is skipped, the first frame is shown
        if (file.endsWith(".mcmeta")) return false;
        return !file.endsWith(".png") || !swappable(name(file));
    }

    private static String name(String file) {
        return file.substring(TEXTURES.length(), file.length() - 4);
    }

    /** Item pictures of a pack. Empty if any part of it needs a normal reload. */
    private static Map<String, byte[]> read(String pack, boolean lenient) {
        Map<String, byte[]> result = new HashMap<>();
        Path path = Minecraft.getInstance().getResourcePackDirectory().resolve(pack);
        try {
            if (Files.isDirectory(path)) {
                try (var walk = Files.walk(path)) {
                    for (Path file : walk.filter(Files::isRegularFile).toList()) {
                        String entry = path.relativize(file).toString().replace('\\', '/');
                        if (!lenient && needsReload(entry)) return Map.of();
                        if (entry.startsWith(TEXTURES) && entry.endsWith(".png") && swappable(name(entry))) {
                            result.put(name(entry), Files.readAllBytes(file));
                        }
                    }
                }
            } else {
                try (ZipFile zip = new ZipFile(path.toFile())) {
                    for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                        if (entry.isDirectory()) continue;
                        if (!lenient && needsReload(entry.getName())) return Map.of();
                        if (!entry.getName().startsWith(TEXTURES) || !entry.getName().endsWith(".png")
                                || !swappable(name(entry.getName()))) continue;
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

    /**
     * True if painting in place looks the same as loading the pack: no picture is larger than the game's
     * slot for it, and item outlines match, because the shape in the hand is built from the old outline.
     */
    private static boolean exact(Map<String, byte[]> found) {
        for (Map.Entry<String, byte[]> picture : found.entrySet()) {
            String key = picture.getKey();
            boolean item = key.startsWith("item/");
            if (!item && !key.startsWith("block/")) continue;
            try (NativeImage mine = NativeImage.read(new ByteArrayInputStream(picture.getValue()));
                 InputStream in = original(key)) {
                if (in == null) continue;
                try (NativeImage theirs = NativeImage.read(in)) {
                    if (mine.getWidth() > theirs.getWidth()) return false;
                    if (item && !sameOutline(mine, theirs)) return false;
                }
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameOutline(NativeImage a, NativeImage b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return false;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getPixel(x, y) >>> 24 == 0 != (b.getPixel(x, y) >>> 24 == 0)) return false;
            }
        }
        return true;
    }

    /** Item pictures a pack redraws, used to tell whether two packs fight over the same thing. */
    static Set<String> items(String pack) {
        Set<String> result = new HashSet<>(read(pack, true).keySet());
        result.removeIf(key -> !key.startsWith("item/"));
        return result;
    }

    /** Later packs win, the same order the game uses. */
    private static void collect(List<String> packs) {
        images.clear();
        for (String pack : packs) images.putAll(read(pack, true));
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
            TextureAtlasSprite sprite = probe();
            if (sprite == painted) return;
            // a fresh atlas holds only the game's own pictures
            touched.clear();
            if (images.isEmpty()) collect(config.instant);
            paint();
        } catch (RuntimeException e) {
            // the atlas does not exist yet while the game is starting
        }
    }

    private static TextureAtlas atlas(Identifier atlas) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(atlas);
    }

    private static TextureAtlasSprite probe() {
        return atlas(AtlasIds.ITEMS).getSprite(Identifier.withDefaultNamespace("item/netherite_sword"));
    }

    private static boolean paint() {
        try {
            painted = probe();
            Set<String> names = new HashSet<>(touched);
            names.addAll(images.keySet());
            for (String key : names) {
                byte[] bytes = images.get(key);
                if (key.startsWith("item/")) {
                    sprite(AtlasIds.ITEMS, key, key, bytes);
                } else if (key.startsWith("block/")) {
                    sprite(AtlasIds.BLOCKS, key, key, bytes);
                } else if (key.startsWith("gui/sprites/")) {
                    sprite(AtlasIds.GUI, key.substring("gui/sprites/".length()), key, bytes);
                } else {
                    single(key, bytes);
                }
            }
            touched.clear();
            touched.addAll(images.keySet());
            RpmClient.redrawIcons = true;
            return true;
        } catch (IOException | RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("rpm").error("Instant swap failed", e);
            return false;
        }
    }

    /** A texture that is loaded by itself (inventory, worn armour): put ours in its place. */
    private static void single(String key, byte[] bytes) throws IOException {
        Identifier id = Identifier.withDefaultNamespace("textures/" + key + ".png");
        var textures = Minecraft.getInstance().getTextureManager();
        if (bytes == null) {
            // the game loads its own picture again the next time it is needed
            textures.release(id);
        } else {
            textures.register(id, new DynamicTexture(id::toString, NativeImage.read(new ByteArrayInputStream(bytes))));
        }
    }

    private static void sprite(Identifier atlasId, String spriteName, String key, byte[] bytes) throws IOException {
        TextureAtlas atlas = atlas(atlasId);
        Identifier id = Identifier.withDefaultNamespace(spriteName);
        TextureAtlasSprite sprite = atlas.getSprite(id);
        // something this version does not have resolves to the "missing" picture
        if (!sprite.contents().name().equals(id)) return;
        try (InputStream in = bytes != null ? new ByteArrayInputStream(bytes) : original(key)) {
            if (in != null) write(atlas, sprite, in);
        }
    }

    private static InputStream original(String key) throws IOException {
        var resource = Minecraft.getInstance().getResourceManager()
                .getResource(Identifier.withDefaultNamespace("textures/" + key + ".png"));
        return resource.isPresent() ? resource.get().open() : null;
    }

    private static void write(TextureAtlas atlas, TextureAtlasSprite sprite, InputStream in) throws IOException {
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        // the picture itself starts after the padding, which u0 and v0 include
        int x = Math.round(sprite.getU0() * width / (sprite.getU1() - sprite.getU0()));
        int y = Math.round(sprite.getV0() * height / (sprite.getV1() - sprite.getV0()));
        try (NativeImage source = NativeImage.read(in)) {
            int side = Math.min(source.getWidth(), source.getHeight());
            // the smaller copies are what is seen on far away blocks
            for (int level = 0; level < atlas.getTexture().getMipLevels(); level++) {
                int w = width >> level;
                int h = height >> level;
                if (w < 1 || h < 1) break;
                try (NativeImage fitted = new NativeImage(w, h, false)) {
                    for (int py = 0; py < h; py++) {
                        for (int px = 0; px < w; px++) {
                            fitted.setPixel(px, py, source.getPixel(px * side / w, py * side / h));
                        }
                    }
                    RenderSystem.getDevice().createCommandEncoder()
                            .writeToTexture(atlas.getTexture(), fitted, level, 0, x >> level, y >> level);
                }
            }
        }
    }
}
