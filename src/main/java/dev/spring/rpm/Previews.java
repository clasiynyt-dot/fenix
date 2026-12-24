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
    private static final Map<String, Preview> CACHE = new HashMap<>();
    private static int counter;

    static Preview get(String file) {
        Preview cached = CACHE.get(file);
        if (cached != null) return cached;
        CACHE.put(file, EMPTY);
        Path path = Minecraft.getInstance().getResourcePackDirectory().resolve(file);
        CompletableFuture.supplyAsync(() -> read(path), Util.ioPool())
                .thenAcceptAsync(raw -> CACHE.put(file, upload(raw)), Minecraft.getInstance());
        return EMPTY;
    }

    private static Raw read(Path path) {
        try {
            if (Files.isDirectory(path)) {
                Path icon = path.resolve("pack.png");
                return new Raw(Files.exists(icon) ? Files.readAllBytes(icon) : null,
                        describe(Files.readAllBytes(path.resolve("pack.mcmeta"))));
            }
            try (ZipFile zip = new ZipFile(path.toFile())) {
                return new Raw(entry(zip, "pack.png"), describe(entry(zip, "pack.mcmeta")));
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
