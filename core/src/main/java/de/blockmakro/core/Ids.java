package de.blockmakro.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Namen von Blöcken, Items und Mobs. Gespeichert wird die kurze Kennung ohne "minecraft:".
 * Gruppen beginnen mit #, ein Stern bedeutet "alles". Die Gruppen richten sich nach dem Namen,
 * damit sie in jeder Minecraft-Version gelten.
 */
public final class Ids {
    public static final String ANY = "*";
    /** Ausgewachsene Feldfrüchte, Melonen, Kürbisse und Zuckerrohr. Geht nur bei Blöcken in der Welt. */
    public static final String RIPE = "#ripe";

    /** Gruppen von Blöcken und Items für die Auswahlliste. */
    public static final Map<String, Txt> GROUPS = new LinkedHashMap<>();
    /** Gruppen, die es nur bei Blöcken gibt. */
    public static final Map<String, Txt> BLOCK_GROUPS = new LinkedHashMap<>();
    /** Gruppen, die es nur bei Items gibt. */
    public static final Map<String, Txt> ITEM_GROUPS = new LinkedHashMap<>();
    /** Gruppen von Mobs für die Auswahlliste. */
    public static final Map<String, Txt> MOB_GROUPS = new LinkedHashMap<>();

    private static final Set<String> DIRT = Set.of("dirt", "grass_block", "coarse_dirt", "podzol",
            "rooted_dirt", "mycelium", "mud", "dirt_path", "farmland");
    private static final Set<String> STONE = Set.of("stone", "cobblestone", "deepslate", "cobbled_deepslate",
            "granite", "diorite", "andesite", "tuff", "calcite", "netherrack", "end_stone");
    /** Tut weh oder hält fest. Lava zählt extra. */
    private static final Set<String> HARMFUL = Set.of("fire", "soul_fire", "cactus", "magma_block", "campfire",
            "soul_campfire", "sweet_berry_bush", "wither_rose", "powder_snow", "cobweb", "nether_portal", "end_portal",
            "end_gateway", "pointed_dripstone");
    private static final Set<String> INTERACTIVE = Set.of("lever", "crafting_table", "stonecutter", "grindstone",
            "cartography_table", "smithing_table", "loom", "note_block", "repeater", "comparator", "daylight_detector",
            "cake", "respawn_anchor", "composter", "flower_pot", "jukebox", "beacon", "enchanting_table", "bell",
            "dragon_egg");
    private static final Set<String> CROPS = Set.of("wheat", "carrots", "potatoes", "beetroots", "nether_wart");

    static {
        GROUPS.put("#logs", Txt.of("Stamm (egal welcher)", "Any log"));
        GROUPS.put("#leaves", Txt.of("Laub (egal welches)", "Any leaves"));
        GROUPS.put("#planks", Txt.of("Bretter (egal welche)", "Any planks"));
        GROUPS.put("#ores", Txt.of("Erz (egal welches)", "Any ore"));
        GROUPS.put("#stone", Txt.of("Gestein (egal welches)", "Any stone"));
        GROUPS.put("#dirt", Txt.of("Erde (egal welche)", "Any dirt"));
        GROUPS.put("#crops", Txt.of("Feldfrucht (egal welche)", "Any crop"));
        BLOCK_GROUPS.put(RIPE, Txt.of("Reife Pflanzen", "Ripe plants"));
        ITEM_GROUPS.put("#pickaxes", Txt.of("Spitzhacke (egal welche)", "Any pickaxe"));
        ITEM_GROUPS.put("#axes", Txt.of("Axt (egal welche)", "Any axe"));
        ITEM_GROUPS.put("#shovels", Txt.of("Schaufel (egal welche)", "Any shovel"));
        ITEM_GROUPS.put("#hoes", Txt.of("Hacke (egal welche)", "Any hoe"));
        ITEM_GROUPS.put("#swords", Txt.of("Schwert (egal welches)", "Any sword"));
        MOB_GROUPS.put("#hostile", Txt.of("Monster", "Monster"));
        MOB_GROUPS.put("#animal", Txt.of("Tier", "Animal"));
        MOB_GROUPS.put("#mob", Txt.of("Mob (egal welcher)", "Any mob"));
        MOB_GROUPS.put("#player", Txt.of("Spieler", "Player"));
        MOB_GROUPS.put("#item", Txt.of("Item am Boden", "Dropped item"));
    }

    private Ids() {
    }

    /** Name einer Gruppe oder null. */
    public static Txt group(String id) {
        for (Map<String, Txt> groups : List.of(GROUPS, BLOCK_GROUPS, ITEM_GROUPS, MOB_GROUPS)) {
            if (groups.containsKey(id)) {
                return groups.get(id);
            }
        }
        return null;
    }

    /** Wird diese Pflanze geerntet, wenn sie ausgewachsen ist? Ein reifer Kürbisstamm zum Beispiel nicht. */
    public static boolean crop(String id) {
        return CROPS.contains(id) || id.equals("cocoa");
    }

    /** Früchte, die immer reif sind, sobald sie daliegen. */
    public static boolean fruit(String id) {
        return id.equals("melon") || id.equals("pumpkin");
    }

    /** Wächst nach, solange unten ein Stück stehen bleibt. */
    public static boolean regrows(String id) {
        return id.equals("sugar_cane");
    }

    /** Womit man eine Feldfrucht neu sät, null wenn das nicht geht. */
    public static String seed(String crop) {
        return switch (crop) {
            case "wheat" -> "wheat_seeds";
            case "carrots" -> "carrot";
            case "potatoes" -> "potato";
            case "beetroots" -> "beetroot_seeds";
            case "nether_wart" -> "nether_wart";
            default -> null;
        };
    }

    /** Muss die Wegsuche diesen Block meiden? */
    public static boolean harmful(String id) {
        return HARMFUL.contains(id);
    }

    /** Reagiert der Block auf Rechtsklick? Dann muss man zum Danebenbauen schleichen. */
    public static boolean interactive(String id) {
        return INTERACTIVE.contains(id) || id.endsWith("_door") || id.endsWith("_trapdoor") || id.endsWith("_fence_gate")
                || id.endsWith("_button") || id.endsWith("_bed") || id.endsWith("anvil") || id.endsWith("_cauldron");
    }

    /** Macht aus "minecraft:Oak Log" die Kennung "oak_log". */
    public static String norm(Object value) {
        String s = Values.str(value).trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        return s.startsWith("minecraft:") ? s.substring(10) : s;
    }

    public static boolean matches(String pattern, String id) {
        if (pattern.equals(ANY)) {
            return true;
        }
        if (!pattern.startsWith("#")) {
            return pattern.equals(id);
        }
        return switch (pattern) {
            case "#logs" -> id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_hyphae")
                    || id.equals("crimson_stem") || id.equals("warped_stem");
            case "#leaves" -> id.endsWith("_leaves");
            case "#planks" -> id.endsWith("_planks");
            case "#ores" -> id.endsWith("_ore") || id.equals("ancient_debris");
            case "#stone" -> STONE.contains(id);
            case "#dirt" -> DIRT.contains(id);
            case "#crops" -> CROPS.contains(id);
            case "#pickaxes" -> id.endsWith("_pickaxe");
            case "#axes" -> id.endsWith("_axe");
            case "#shovels" -> id.endsWith("_shovel");
            case "#hoes" -> id.endsWith("_hoe");
            case "#swords" -> id.endsWith("_sword");
            default -> false;
        };
    }
}
