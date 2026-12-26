package dev.spring.rpm;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Icon and description of each pack, read once in the background and cached until the game closes. */
final class Previews {
    record Preview(Identifier icon, int width, int height, String description) {}

    private record Raw(byte[] icon, String description) {}

    private static final Preview EMPTY = new Preview(null, 0, 0, "");
    @SuppressWarnings("unchecked")
    private static final Map<String, Preview>[] BY_CATEGORY = new Map[17];

    static {
        for (int i = 0; i < BY_CATEGORY.length; i++) BY_CATEGORY[i] = new HashMap<>();
    }
    private static int counter;

    /** Textures that show what a pack changes, by category; pack.png is the fallback. */
    private static String[] candidates(int category) {
        return switch (category) {
            case 0 -> new String[] {"item/totem_of_undying"};
            case 1 -> new String[] {"item/netherite_chestplate", "item/diamond_chestplate", "item/netherite_helmet"};
            case 2 -> new String[] {"item/netherite_sword", "item/diamond_sword", "item/iron_sword"};
            case 3 -> new String[] {"item/mace"};
            case 4 -> new String[] {"item/golden_apple", "item/ender_pearl", "item/golden_carrot",
                    "item/chorus_fruit", "item/trident", "item/experience_bottle"};
            case 6 -> new String[] {"misc/enchanted_glint_item"};
            case 7 -> new String[] {"block/fire_0", "block/fire_1"};
            case 8 -> new String[] {"gui/container/inventory"};
            case 9 -> new String[] {"item/golden_apple", "item/apple"};
            case 13 -> new String[] {"block/grass_block_side"};
            default -> new String[] {"item/netherite_sword", "item/diamond_sword", "item/mace",
                    "item/totem_of_undying"};
        };
    }

    /** Drops the cached picture of a pack that was just redrawn. */
    static void forget(String file) {
        for (Map<String, Preview> byFile : BY_CATEGORY) byFile.remove(file);
    }

    static Preview get(String file, int category) {
        Map<String, Preview> byFile = category < 16 ? BY_CATEGORY[category] : BY_CATEGORY[16];
        Preview cached = byFile.get(file);
        if (cached != null) return cached;
        byFile.put(file, EMPTY);
        Path path = Minecraft.getInstance().getResourcePackDirectory().resolve(file);
        CompletableFuture.supplyAsync(() -> read(path, candidates(category)), Util.ioPool())
                .thenAcceptAsync(raw -> byFile.put(file, upload(raw)), Minecraft.getInstance());
        return EMPTY;
    }

    private static Raw read(Path path, String[] textures) {
        try {
            if (Files.isDirectory(path)) {
                Path icon = path.resolve("pack.png");
                for (String texture : textures) {
                    Path candidate = path.resolve("assets/minecraft/textures/" + texture + ".png");
                    if (Files.exists(candidate)) {
                        icon = candidate;
                        break;
                    }
                }
                return new Raw(Files.exists(icon) ? Files.readAllBytes(icon) : null,
                        describe(Files.readAllBytes(path.resolve("pack.mcmeta"))));
            }
            try (ZipFile zip = new ZipFile(path.toFile())) {
                byte[] icon = null;
                for (int i = 0; i < textures.length && icon == null; i++) {
                    icon = entry(zip, "assets/minecraft/textures/" + textures[i] + ".png");
                }
                if (icon == null) icon = entry(zip, "pack.png");
                return new Raw(icon, describe(entry(zip, "pack.mcmeta")));
            }
        } catch (IOException e) {
            return new Raw(null, "");
        }
    }

    private static byte[] entry(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return null;
        try (InputStream in = zip.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    private static String describe(byte[] meta) {
        if (meta == null) return "";
        try {
            String json = new String(meta, StandardCharsets.UTF_8).replace("\uFEFF", "");
            JsonElement text = JsonParser.parseString(json).getAsJsonObject()
                    .getAsJsonObject("pack").get("description");
            return plain(text).replaceAll("§.", "").replace('\n', ' ');
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** A description is either a string or a text component (object or list). */
    private static String plain(JsonElement element) {
        if (element == null) return "";
        if (element.isJsonPrimitive()) return element.getAsString();
        StringBuilder result = new StringBuilder();
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(part -> result.append(plain(part)));
        } else if (element.isJsonObject()) {
            result.append(plain(element.getAsJsonObject().get("text")));
            result.append(plain(element.getAsJsonObject().get("extra")));
        }
        return result.toString();
    }

    private static Preview upload(Raw raw) {
        if (raw.icon() != null) {
            try {
                NativeImage pixels = NativeImage.read(new ByteArrayInputStream(raw.icon()));
                Identifier id = Identifier.fromNamespaceAndPath("rpm", "preview/" + counter++);
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, pixels));
                return new Preview(id, pixels.getWidth(), pixels.getHeight(), raw.description());
            } catch (IOException | RuntimeException e) {
                // broken icon: show the description only
            }
        }
        return new Preview(null, 0, 0, raw.description());
    }
}
