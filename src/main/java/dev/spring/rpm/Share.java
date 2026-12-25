package dev.spring.rpm;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Makes a copy of the mod with the library inside, and unpacks such a copy on the friend's computer. */
final class Share {
    static final String FILE = "resource-pack-manager-friend.jar";

    private static ModContainer mod() {
        return FabricLoader.getInstance().getModContainer("rpm").orElseThrow();
    }

    private static Path game(String name) {
        return FabricLoader.getInstance().getGameDir().resolve(name);
    }

    /** json is the library taken on the main thread. Returns how many packs were put inside. */
    static int export(String json) throws IOException {
        Config library = new Gson().fromJson(json, Config.class);
        Path own = mod().getOrigin().getPaths().get(0);
        Path temp = game(FILE + ".tmp");
        int count = 0;
        try (ZipFile source = new ZipFile(own.toFile());
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(temp))) {
            Enumeration<? extends ZipEntry> entries = source.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory() || entry.getName().startsWith("bundled/")) continue;
                out.putNextEntry(new ZipEntry(entry.getName()));
                try (InputStream in = source.getInputStream(entry)) {
                    in.transferTo(out);
                }
                out.closeEntry();
            }
            for (Config.Entry pack : library.packs) {
                Path file = game("resourcepacks").resolve(pack.file);
                if (!Files.exists(file)) continue;
                add(out, file, "bundled/resourcepacks/" + pack.file);
                count++;
            }
            Path crosshairs = Crosshairs.dir();
            add(out, crosshairs, "bundled/crosshairs");
            out.putNextEntry(new ZipEntry("bundled/library.json"));
            out.write(json.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        Files.move(temp, game(FILE), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return count;
    }

    /** Adds a file, or every file of a folder, under the given name. */
    private static void add(ZipOutputStream out, Path path, String name) throws IOException {
        if (!Files.exists(path)) return;
        List<Path> files;
        try (var walk = Files.walk(path)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        for (Path file : files) {
            String tail = path.relativize(file).toString().replace('\\', '/');
            out.putNextEntry(new ZipEntry(tail.isEmpty() ? name : name + "/" + tail));
            try (InputStream in = Files.newInputStream(file)) {
                in.transferTo((OutputStream) out);
            }
            out.closeEntry();
        }
    }

    /** Runs at start-up. Does nothing for a normal build or when this bundle was installed before. */
    static void install(Config config) {
        var bundle = mod().findPath("bundled/library.json");
        if (bundle.isEmpty()) return;
        try {
            String json = Files.readString(bundle.get());
            int id = json.hashCode();
            if (config.bundle == id) return;
            Config library = new Gson().fromJson(json, Config.class);
            unpack("bundled/resourcepacks", game("resourcepacks"));
            unpack("bundled/crosshairs", Crosshairs.dir());
            for (Config.Entry pack : library.packs) {
                if (config.packs.stream().anyMatch(e -> e.file.equals(pack.file))) continue;
                // own categories are matched by name, the friend may already have some
                if (pack.category >= PackScreen.CATEGORIES.length) {
                    int own = pack.category - PackScreen.CATEGORIES.length;
                    if (own >= library.categories.size()) continue;
                    String name = library.categories.get(own);
                    if (!config.categories.contains(name)) config.categories.add(name);
                    pack.category = PackScreen.CATEGORIES.length + config.categories.indexOf(name);
                }
                config.packs.add(pack);
            }
            config.bundle = id;
            config.save();
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("rpm").error("Cannot unpack the shared library", e);
        }
    }

    /** Copies a folder out of the jar; files the friend already has stay untouched. */
    private static void unpack(String folder, Path target) throws IOException {
        var root = mod().findPath(folder);
        if (root.isEmpty()) return;
        try (var walk = Files.walk(root.get())) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                Path out = target.resolve(root.get().relativize(file).toString()).normalize();
                if (!out.startsWith(target) || Files.exists(out)) continue;
                Files.createDirectories(out.getParent());
                Files.copy(file, out);
            }
        }
    }
}
