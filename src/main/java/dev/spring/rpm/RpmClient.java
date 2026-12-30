package dev.spring.rpm;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.sdl.SDLScancode;

public class RpmClient implements ClientModInitializer {
    private static Config library;
    /** Set after pictures were swapped, read by the GUI renderer. */
    public static boolean redrawIcons;

    /** Pack ids look like "file/name.zip". */
    public static boolean isInLibrary(String id) {
        return library != null && library.packs.stream().anyMatch(e -> e.id().equals(id));
    }

    @Override
    public void onInitializeClient() {
        // the movement group is the first one in the controls list
        KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.rpm.open", InputConstants.Type.KEYBOARD, SDLScancode.SDL_SCANCODE_O, KeyMapping.Category.MOVEMENT));
        Config config = Config.load();
        library = config;
        Share.install(config);
        Lang.english = config.language == 1;
        Palette.apply(config);
        Crosshairs.register(config);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            InstantSword.tick(config);
            Deleter.tick(config);
            while (open.consumeClick()) client.gui.setScreen(new PackScreen(config));
        });
    }
}
