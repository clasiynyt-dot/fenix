package dev.spring.rpm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class Config {
    public static class Entry {
        public String file;
        public int category;
        public boolean selected;
        public String sub = "";

        Entry(String file, int category) {
            this.file = file;
            this.category = category;
        }

        String id() {
            return "file/" + file;
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger("rpm");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Grows on every save so screens know when to rebuild their lists. */
    transient int version;
    public int theme = 0;
    public List<String> categories = new ArrayList<>();
    public String crosshair = "";
    public int crossSize = 15;
    public int crossX;
    public int crossY;
    public List<String> crossFavorites = new ArrayList<>();
    public List<Entry> packs = new ArrayList<>();
    /** Pack ids this mod has enabled, so reset never touches other packs. */
    public List<String> applied = new ArrayList<>();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("rpm.json");
    }

    static Config load() {
        if (Files.exists(path())) {
            try {
                Config c = GSON.fromJson(Files.readString(path()), Config.class);
                if (c != null) return c;
            } catch (IOException | RuntimeException e) {
                LOG.error("Cannot read config, keeping a backup", e);
                try {
                    Files.copy(path(), path().resolveSibling("rpm.json.bak"));
                } catch (IOException ignored) {
                    LOG.warn("Backup not written");
                }
            }
        }
        return new Config();
    }

    void save() {
        version++;
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (IOException e) {
            LOG.error("Cannot save config", e);
        }
    }
}
