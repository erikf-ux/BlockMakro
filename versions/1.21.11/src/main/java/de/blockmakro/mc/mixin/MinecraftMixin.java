package de.blockmakro.mc.mixin;

import de.blockmakro.mc.BlockMakroClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Das Spiel bricht den Abbau eines Blocks in jedem Tick ab, in dem die linke Maustaste nicht gedrückt ist.
 * Während ein Makro abbaut, wird diese Prüfung übersprungen.
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void blockmakro$keepMining(boolean pressed, CallbackInfo ci) {
        if (BlockMakroClient.game().isMining()) {
            ci.cancel();
        }
    }
}
