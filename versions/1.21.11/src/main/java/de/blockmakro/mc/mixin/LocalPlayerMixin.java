package de.blockmakro.mc.mixin;

import de.blockmakro.mc.BlockMakroClient;
import de.blockmakro.mc.McGame;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zeigt Drehungen des Makros weich an. Ohne das würde die Kamera 20-mal je Sekunde springen. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Inject(method = "getViewYRot", at = @At("HEAD"), cancellable = true)
    private void blockmakro$smoothYaw(float partial, CallbackInfoReturnable<Float> cir) {
        McGame game = BlockMakroClient.game();
        if (game.isTurning()) {
            cir.setReturnValue(game.smoothYaw(partial));
        }
    }

    @Inject(method = "getViewXRot", at = @At("HEAD"), cancellable = true)
    private void blockmakro$smoothPitch(float partial, CallbackInfoReturnable<Float> cir) {
        McGame game = BlockMakroClient.game();
        if (game.isTurning()) {
            cir.setReturnValue(game.smoothPitch(partial));
        }
    }
}
