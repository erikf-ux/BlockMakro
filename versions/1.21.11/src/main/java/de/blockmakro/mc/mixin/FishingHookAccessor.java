package de.blockmakro.mc.mixin;

import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sagt, ob gerade etwas anbeißt. Ein Spieler sieht das am abtauchenden Schwimmer. */
@Mixin(FishingHook.class)
public interface FishingHookAccessor {
    @Accessor("biting")
    boolean blockmakro$biting();
}
