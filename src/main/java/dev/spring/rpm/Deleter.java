package dev.spring.rpm;

import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/**
 * Deletes pack files the person removed. A pack that is still loaded cannot be deleted on Windows,
 * so this tries again every second until the game lets go of it.
 */
final class Deleter {
    private static int ticks;

    static void tick(Config config) {
        if (config.pendingDelete.isEmpty() || ++ticks % 20 != 0) return;
        Path folder = Minecraft.getInstance().getResourcePackDirectory();
        boolean changed = false;
        for (String name : java.util.List.copyOf(config.pendingDelete)) {
            // added again in the meantime: keep it
            if (config.packs.stream().anyMatch(e -> e.file.equals(name))) {
                config.pendingDelete.remove(name);
                changed = true;
                continue;
            }
            Path pack = folder.resolve(name).normalize();
            if (!pack.startsWith(folder) || pack.equals(folder)) {
                config.pendingDelete.remove(name);
                changed = true;
                continue;
            }
            try {
                if (Files.exists(pack)) {
                    try (var walk = Files.walk(pack)) {
                        for (Path file : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
                    }
                }
                config.pendingDelete.remove(name);
                changed = true;
            } catch (IOException e) {
                // still in use, next second
            }
        }
        if (changed) config.save();
    }
}
