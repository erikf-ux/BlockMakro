package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.game.Wear;
import de.blockmakro.core.run.MacroError;
import java.util.Set;
import java.util.function.IntToDoubleFunction;
import java.util.function.Predicate;

/** Suchen, Zählen und Bereitlegen von Items. */
public final class Hands {
    /** Essen, das schadet oder zu wertvoll ist. Kommt nur dran, wenn es nichts anderes gibt. */
    private static final Set<String> LAST_FOOD = Set.of("rotten_flesh", "spider_eye", "poisonous_potato",
            "pufferfish", "chicken", "suspicious_stew", "golden_apple", "enchanted_golden_apple", "chorus_fruit");

    private Hands() {
    }

    public static Txt label(GameApi g, String pattern) {
        if (pattern.equals(Ids.ANY)) {
            return Txt.of("alles", "everything");
        }
        Txt group = Ids.group(pattern);
        return group != null ? group : g.name(pattern);
    }

    public static int count(GameApi g, String pattern) {
        int n = 0;
        for (int i = 0; i <= 40; i++) {
            Item it = g.item(i);
            if (!it.empty() && Ids.matches(pattern, it.id())) {
                n += it.count();
            }
        }
        return n;
    }

    /** Erster passender Platz, Schnellleiste zuerst, oder -1. */
    public static int find(GameApi g, Predicate<Item> test) {
        Item held = g.item(g.slot());
        if (!held.empty() && test.test(held)) {
            return g.slot();
        }
        for (int i = 0; i < 36; i++) {
            Item it = g.item(i);
            if (!it.empty() && test.test(it)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Nimmt den Inhalt eines Platzes in die Hand.
     *
     * @return true, wenn er schon in der Hand ist, sonst ist es erst im nächsten Tick so weit
     */
    public static boolean hold(GameApi g, int slot) {
        if (slot == g.slot()) {
            return true;
        }
        int hotbar = slot < 9 ? slot : toHotbar(g, slot);
        if (hotbar != g.slot()) {
            g.slot(hotbar);
        }
        return false;
    }

    /** Holt ein Item aus dem Rucksack in die Schnellleiste, möglichst auf einen leeren Platz. */
    static int toHotbar(GameApi g, int slot) {
        int hotbar = g.slot();
        for (int i = 0; i < 9; i++) {
            if (g.item(i).empty()) {
                hotbar = i;
                break;
            }
        }
        g.swap(slot, hotbar);
        return hotbar;
    }

    public static boolean holdItem(GameApi g, String pattern) {
        int slot = find(g, it -> Ids.matches(pattern, it.id()));
        if (slot < 0) {
            throw new MacroError(Txt.of("Nicht im Inventar: {0}", "Not in your inventory: {0}").with(label(g, pattern)));
        }
        return hold(g, slot);
    }

    /** Platz mit einem passenden Item, das noch so viel Haltbarkeit hat, oder -1. Die Hand kommt zuerst dran. */
    public static int findGood(GameApi g, String pattern, double percent) {
        return find(g, it -> Ids.matches(pattern, it.id()) && Wear.percent(it) >= percent);
    }

    /** Wie {@link #holdItem}, aber abgenutzte Items bleiben liegen. */
    public static boolean holdGood(GameApi g, String pattern, double percent) {
        int slot = findGood(g, pattern, percent);
        if (slot < 0) {
            throw new MacroError(Txt.of("Nicht im Inventar: {0} mit mindestens {1} % Haltbarkeit",
                    "Not in your inventory: {0} with at least {1} % durability").with(label(g, pattern), percent));
        }
        return hold(g, slot);
    }

    /** Platz mit dem besten Essen oder -1. */
    public static int food(GameApi g) {
        int slot = find(g, it -> it.food() && !LAST_FOOD.contains(it.id()));
        return slot >= 0 ? slot : find(g, Item::food);
    }

    /** Platz mit dem schnellsten Werkzeug für einen Block. */
    public static int bestTool(GameApi g, int[] p) {
        return best(g, slot -> g.toolSpeed(slot, p[0], p[1], p[2]));
    }

    /** Platz mit der stärksten Waffe. */
    public static int bestWeapon(GameApi g) {
        return best(g, g::weaponDamage);
    }

    /** Platz mit dem höchsten Wert. Im Zweifel bleibt das Item in der Hand, fast Kaputtes wird geschont. */
    private static int best(GameApi g, IntToDoubleFunction value) {
        int best = g.slot();
        double top = worn(g.item(best)) ? 0 : value.applyAsDouble(best);
        for (int i = 0; i < 36; i++) {
            double v = worn(g.item(i)) ? 0 : value.applyAsDouble(i);
            if (v > top + 1e-6) {
                top = v;
                best = i;
            }
        }
        return best;
    }

    private static boolean worn(Item it) {
        return it.maxDamage() > 0 && it.maxDamage() - it.damage() <= 2;
    }
}
