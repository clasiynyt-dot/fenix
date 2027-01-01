package dev.spring.rpm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Saved sets of packs ("configs"): one JSON file each, shared as a ZIP together with the packs. */
final class Presets {
    static final class Item {
        String file;
        int category;
        String sub = "";
        String categoryName = "";
    }

    static final class Preset {
        String name = "";
        List<Item> packs = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static Path dir() {
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("rpm").resolve("configs");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LoggerFactory.getLogger("rpm").warn("No config folder", e);
        }
        return dir;
    }

    static Path exportDir() {
        return FabricLoader.getInstance().getGameDir().resolve("aurora-configs");
    }

    static List<Preset> list() {
        List<Preset> result = new ArrayList<>();
        try (var files = Files.list(dir())) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                try {
                    Preset p = GSON.fromJson(Files.readString(file), Preset.class);
                    if (p != null && p.name != null && p.packs != null) result.add(p);
                } catch (RuntimeException e) {
                    LoggerFactory.getLogger("rpm").warn("Broken config {}", file, e);
                }
            }
        } catch (IOException e) {
            LoggerFactory.getLogger("rpm").warn("Cannot list configs", e);
        }
        return result;
    }

    /** Names become file names, so characters Windows forbids are replaced. */
    static String clean(String name) {
        String result = name.replaceAll("[\\\\/:*?\"<>|.]", "_").trim();
        return result.isEmpty() ? "config" : result;
    }

    private static Path file(String name) {
        return dir().resolve(clean(name) + ".json");
    }

    static boolean exists(String name) {
        return Files.exists(file(name));
    }

    static void save(Preset preset) throws IOException {
        Files.writeString(file(preset.name), GSON.toJson(preset));
    }

    static void delete(Preset preset) throws IOException {
        Files.deleteIfExists(file(preset.name));
    }

    /** The currently selected packs as a config of this name. */
    static Preset capture(String name, Config config) {
        Preset preset = new Preset();
        preset.name = clean(name);
        for (Config.Entry e : config.packs) {
            if (!e.selected) continue;
            Item item = new Item();
            item.file = e.file;
            item.category = e.category;
            item.sub = e.sub;
            int own = e.category - PackScreen.CATEGORIES.length;
            if (own >= 0 && own < config.categories.size()) item.categoryName = config.categories.get(own);
            preset.packs.add(item);
        }
        return preset;
    }

    /** Selects exactly the packs of the config, adding unknown ones to the library. */
    static int select(Preset preset, Config config) {
        config.packs.forEach(e -> e.selected = false);
        int found = 0;
        for (Item item : preset.packs) {
            Config.Entry entry = config.packs.stream().filter(e -> e.file.equals(item.file)).findFirst().orElse(null);
            if (entry == null) {
                int category = item.category;
                if (category >= PackScreen.CATEGORIES.length && item.categoryName.isEmpty()) {
                    // saved before some categories were removed
                    category = 4;
                } else if (category >= PackScreen.CATEGORIES.length) {
                    if (!config.categories.contains(item.categoryName)) config.categories.add(item.categoryName);
                    category = PackScreen.CATEGORIES.length + config.categories.indexOf(item.categoryName);
                }
                entry = new Config.Entry(item.file, category);
                entry.sub = item.sub;
                config.packs.add(entry);
            }
            entry.selected = true;
            found++;
        }
        config.save();
        return found;
    }

    /** One ZIP with the config and its packs, to hand to a friend. */
    static Path export(Preset preset, Path resourcepacks) throws IOException {
        Files.createDirectories(exportDir());
        Path target = exportDir().resolve(clean(preset.name) + ".zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            out.putNextEntry(new ZipEntry("config.json"));
            out.write(GSON.toJson(preset).getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            for (Item item : preset.packs) {
                Path pack = resourcepacks.resolve(item.file);
                if (!Files.exists(pack)) continue;
                List<Path> files;
                try (var walk = Files.walk(pack)) {
                    files = walk.filter(Files::isRegularFile).toList();
                }
                for (Path f : files) {
                    String tail = pack.relativize(f).toString().replace('\\', '/');
                    out.putNextEntry(new ZipEntry("packs/" + item.file + (tail.isEmpty() ? "" : "/" + tail)));
                    Files.copy(f, out);
                    out.closeEntry();
                }
            }
        }
        return target;
    }

    /** Returns the imported config's name, or null if the ZIP is not a shared config. */
    static String importZip(Path source, Path resourcepacks) throws IOException {
        try (ZipFile zip = new ZipFile(source.toFile())) {
            ZipEntry json = zip.getEntry("config.json");
            if (json == null) return null;
            Preset preset;
            try (InputStream in = zip.getInputStream(json)) {
                preset = GSON.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), Preset.class);
            }
            if (preset == null || preset.name == null || preset.packs == null) return null;
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                if (entry.isDirectory() || !entry.getName().startsWith("packs/")) continue;
                Path out = resourcepacks.resolve(entry.getName().substring(6)).normalize();
                if (!out.startsWith(resourcepacks) || Files.exists(out)) continue;
                Files.createDirectories(out.getParent());
                try (InputStream in = zip.getInputStream(entry)) {
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            String base = clean(preset.name);
            preset.name = base;
            for (int i = 2; exists(preset.name); i++) preset.name = base + " " + i;
            save(preset);
            return preset.name;
        }
    }
}
