package de.blockmakro.mc;

import com.mojang.blaze3d.platform.InputConstants;
import de.blockmakro.core.ui.Host;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/** Dienste des Spiels für den Editor. */
final class McHost implements Host {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path projects;

    McHost(Path projects) {
        this.projects = projects;
    }

    @Override
    public int textWidth(String s) {
        return mc.font.width(s);
    }

    @Override
    public String clipboard() {
        return mc.keyboardHandler.getClipboard();
    }

    @Override
    public void setClipboard(String s) {
        mc.keyboardHandler.setClipboard(s);
    }

    @Override
    public String keyName(String key) {
        try {
            return InputConstants.getKey(key).getDisplayName().getString();
        } catch (IllegalArgumentException e) {
            return key;
        }
    }

    @Override
    public List<Entry> catalog(Catalog which) {
        return Names.catalog(which, mc.getLanguageManager().getSelected());
    }

    @Override
    public String server() {
        if (mc.level == null || mc.hasSingleplayerServer()) {
            return null;
        }
        ServerData s = mc.getCurrentServer();
        return s == null ? "unbekannt" : s.isRealm() ? "Realm " + s.name : s.ip;
    }

    @Override
    public void openFolder() {
        try {
            Files.createDirectories(projects);
        } catch (java.io.IOException e) {
            return;
        }
        Util.getPlatform().openPath(projects);
    }

    @Override
    public void close() {
        mc.setScreen(null);
    }

    @Override
    public void clickSound() {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
