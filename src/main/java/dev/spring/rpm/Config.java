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
    /** 1 once the removed "Optimization" category (index 15) has been migrated. */
    public int layout;
    /** Hash of the shared library already unpacked. */
    public int bundle;
    /** Where the window was dragged to, from the screen centre. */
    public int offsetX;
    public int offsetY;
    /** Category panel: 0 left, 1 top, 2 bottom, 3 right. */
    public int dock;
    /** 0 Russian, 1 English. */
    public int language;
    /** Index in Palette, 0 keeps the theme colours. */
    public int color;
    /** Own accent as RRGGBB, used while color is -1. */
    public int custom = 0xA45BF0;
    /** Menu look, all in percent: window opacity, extra dimming around it, menu size. */
    public int opacity = 100;
    public int dim;
    public int size = 100;
    /** Corner rounding, percent of the full shape. */
    public int corners = 100;
    public boolean aurora = true;
    public boolean spin = true;
    public boolean motion = true;
    public boolean sounds = true;
    /** Three saved looks; null while a slot is empty. */
    public int[][] styles = new int[3][];
    /** Set once the extra sections (sky, water and so on) have been added. */
    public boolean extraSections;
    /** Night sky of the Aurora theme (0 keeps its own), card base and text colour, all RRGGBB. */
    public int backColor;
    public int cardColor = 0x0C0C11;
    public int textColor = 0xFFFFFF;
    public int textSize = 100;
    public boolean bold;
    /** Which items are enlarged, one bit each. */
    public int big;
    /** Swap flat item packs at once; thin side edges of a held item may keep the old outline. */
    public boolean fastSwap = true;
    /** Pack files still to be deleted. */
    public List<String> pendingDelete = new ArrayList<>();
    /** Pack files marked with a star. */
    public List<String> favorites = new ArrayList<>();
    /** Swap item pictures at once even when the result will not look exactly like the pack. */
    public boolean fastAnyway;
    /** Packs shown without a reload, lowest priority first. */
    public List<String> instant = new ArrayList<>();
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
                if (c != null) {
                    c.migrate();
                    return c;
                }
            } catch (IOException | RuntimeException e) {
                LOG.error("Cannot read config, keeping a backup", e);
                try {
                    Files.copy(path(), path().resolveSibling("rpm.json.bak"));
                } catch (IOException ignored) {
                    LOG.warn("Backup not written");
                }
            }
        }
        Config fresh = new Config();
        fresh.layout = 3;
        return fresh;
    }

    /** Packs from removed categories move to "Items", the others keep their category under its new number. */
    private void migrate() {
        if (layout >= 3) return;
        if (layout < 2) {
        // new numbers of the old categories once "Optimization" (15) is gone
        int[] moved = {0, 1, 2, 3, 4, 5, 4, 6, 7, 4, 8, 4, 9, 10, 11};
        for (Entry e : packs) {
            if (layout < 1) {
                if (e.category == 15) e.category = 4;
                else if (e.category > 15) e.category--;
            }
            if (e.category >= moved.length) {
                e.category -= 3;
            } else if (e.category >= 0) {
                if (moved[e.category] == 4 && e.category != 4) e.sub = "";
                e.category = moved[e.category];
            }
        }
        }
        // Fonts, Glow, World and Sky (8 to 11) are gone: their packs leave the library, the files stay
        for (Entry e : packs) {
            if (e.category >= 8 && e.category <= 11) applied.remove(e.id());
        }
        packs.removeIf(e -> e.category >= 8 && e.category <= 11);
        for (Entry e : packs) {
            if (e.category >= 12) e.category -= 4;
        }
        layout = 3;
        save();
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
