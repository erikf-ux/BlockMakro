package de.blockmakro.core.ui;

import java.util.ArrayList;
import java.util.List;

/** Spielersatz für den Editor in Tests. */
public final class TestHost implements Host {
    private static final String[] BLOCKS = {"stone", "Stein", "cobblestone", "Bruchstein", "dirt", "Erde", "grass_block", "Grasblock",
        "pale_oak_log", "Blasseichenstamm", "oak_log", "Eichenstamm", "birch_log", "Birkenstamm", "oak_leaves", "Eichenlaub", "oak_planks", "Eichenholzbretter",
        "sand", "Sand", "gravel", "Kies", "coal_ore", "Steinkohle", "iron_ore", "Eisenerz", "diamond_ore", "Diamanterz",
        "deepslate_diamond_ore", "Tiefenschiefer-Diamanterz", "farmland", "Ackerboden", "wheat", "Weizenpflanzen", "torch", "Fackel",
        "chest", "Truhe", "crafting_table", "Werkbank", "furnace", "Ofen", "water", "Wasser", "lava", "Lava", "obsidian", "Obsidian",
        "bedrock", "Grundgestein", "glass", "Glas", "netherrack", "Netherrack", "tuff", "Tuffstein", "andesite", "Andesit"};
    private static final String[] ITEMS = {"stick", "Stock", "bread", "Brot", "wheat_seeds", "Weizenkörner", "iron_pickaxe", "Eisenspitzhacke",
        "diamond_pickaxe", "Diamantspitzhacke", "iron_axe", "Eisenaxt", "coal", "Kohle", "diamond", "Diamant", "apple", "Apfel"};
    private static final String[] MOBS = {"zombie", "Zombie", "creeper", "Creeper", "cow", "Kuh", "sheep", "Schaf", "villager", "Dorfbewohner"};

    public String clipboard = "";
    public String server;
    public int closed;

    @Override
    public int textWidth(String s) {
        return ImageCanvas.width(s);
    }

    @Override
    public String clipboard() {
        return clipboard;
    }

    @Override
    public void setClipboard(String s) {
        clipboard = s;
    }

    @Override
    public String keyName(String key) {
        String s = key.substring(key.lastIndexOf('.') + 1);
        return s.equals("space") ? "Leertaste" : s.toUpperCase();
    }

    @Override
    public List<Entry> catalog(Catalog which) {
        List<Entry> out = new ArrayList<>();
        String[][] sources = switch (which) {
            case ITEMS -> new String[][] {ITEMS, BLOCKS};
            case BLOCKS -> new String[][] {BLOCKS};
            case MOBS -> new String[][] {MOBS};
        };
        for (String[] s : sources) {
            for (int i = 0; i < s.length; i += 2) {
                out.add(new Entry(s[i], s[i + 1]));
            }
        }
        return out;
    }

    @Override
    public String server() {
        return server;
    }

    @Override
    public void openFolder() {
    }

    @Override
    public void close() {
        closed++;
    }

    @Override
    public void clickSound() {
    }
}
