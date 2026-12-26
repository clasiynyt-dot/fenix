package dev.spring.rpm.mixin;

import dev.spring.rpm.RpmClient;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.Stream;

/** Keeps packs from the mod library out of both lists of the vanilla screen. They stay enabled. */
@Mixin(PackSelectionModel.class)
public class PackSelectionModelMixin {
    @Inject(method = {"getSelected", "getUnselected"}, at = @At("RETURN"), cancellable = true, require = 0)
    private void rpm$hideLibraryPacks(CallbackInfoReturnable<Stream<PackSelectionModel.Entry>> callback) {
        callback.setReturnValue(callback.getReturnValue().filter(entry -> !RpmClient.isInLibrary(entry.getId())));
    }
}
