package de.blockmakro.mc.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Macht den normalen Rechtsklick des Spiels aufrufbar. */
@Mixin(Minecraft.class)
public interface MinecraftInvoker {
    @Invoker("startUseItem")
    void blockmakro$startUseItem();

    /** So viele Ticks wartet das Spiel bei gehaltener Taste bis zum nächsten Klick. */
    @Accessor("rightClickDelay")
    void blockmakro$setRightClickDelay(int ticks);
}
