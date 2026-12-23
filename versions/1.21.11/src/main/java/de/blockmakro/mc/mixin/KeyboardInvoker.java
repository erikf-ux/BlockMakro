package de.blockmakro.mc.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Gibt einen Tastendruck genau dort ab, wo auch die echte Tastatur ankommt. So hören ihn auch andere Mods. */
@Mixin(KeyboardHandler.class)
public interface KeyboardInvoker {
    @Invoker("keyPress")
    void blockmakro$keyPress(long window, int action, KeyEvent event);
}
