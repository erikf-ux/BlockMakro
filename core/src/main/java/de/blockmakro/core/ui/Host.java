package de.blockmakro.core.ui;

import java.util.List;

/** Dienste des Spiels für den Editor. */
public interface Host {
    /** Eintrag im Verzeichnis der Items, Blöcke oder Mobs. */
    record Entry(String id, String name) {
    }

    enum Catalog { ITEMS, BLOCKS, MOBS }

    int textWidth(String s);

    String clipboard();

    void setClipboard(String s);

    /** Lesbarer Name einer Taste, zum Beispiel "R" für key.keyboard.r. */
    String keyName(String key);

    /** Alles, was diese Minecraft-Version kennt, mit Namen in der Sprache des Spiels. */
    List<Entry> catalog(Catalog which);

    /** Adresse des fremden Servers oder null im Einzelspieler und im eigenen LAN-Spiel. */
    String server();

    void openFolder();

    void close();

    void clickSound();
}
