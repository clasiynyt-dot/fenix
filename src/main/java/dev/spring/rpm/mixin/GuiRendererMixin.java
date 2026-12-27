package dev.spring.rpm.mixin;

import dev.spring.rpm.RpmClient;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Item icons in the hotbar and inventory are cached; the game redraws them when the GUI scale changes. */
@Mixin(GuiRenderer.class)
public class GuiRendererMixin {
    @Shadow
    private int cachedGuiScale;

    @Inject(method = "getGuiScaleInvalidatingItemAtlasIfChanged", at = @At("HEAD"), require = 0)
    private void rpm$redrawIcons(CallbackInfoReturnable<Integer> callback) {
        if (!RpmClient.redrawIcons) return;
        RpmClient.redrawIcons = false;
        // no real scale is negative, so the icon cache is dropped on this frame
        cachedGuiScale = -1;
    }
}
