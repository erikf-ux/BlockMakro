package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Item;

/** Haltbarkeit von Werkzeug und Rüstung. Leere Plätze und Unzerstörbares gelten immer als neu. */
public final class Wear {
    private static final int FEET = 36;
    private static final int HEAD = 39;
    private static final int OFFHAND = 40;

    private Wear() {
    }

    /** 100 = neu, 0 = kurz vor dem Zerbrechen. */
    public static double percent(Item it) {
        return it.maxDamage() <= 0 ? 100 : 100.0 * (it.maxDamage() - it.damage()) / it.maxDamage();
    }

    /** Wie oft man es mindestens noch benutzen kann. */
    public static double points(Item it) {
        return it.maxDamage() <= 0 ? Double.POSITIVE_INFINITY : it.maxDamage() - it.damage();
    }

    /** Item in der Hand oder ein Teil der Rüstung. */
    public static Item at(GameApi g, String where) {
        return switch (where) {
            case "offhand" -> g.item(OFFHAND);
            case "feet" -> g.item(FEET);
            case "legs" -> g.item(FEET + 1);
            case "chest" -> g.item(FEET + 2);
            case "head" -> g.item(HEAD);
            case "armor" -> weakest(g);
            default -> g.item(g.slot());
        };
    }

    private static Item weakest(GameApi g) {
        Item worst = g.item(FEET);
        for (int i = FEET + 1; i <= HEAD; i++) {
            if (percent(g.item(i)) < percent(worst)) {
                worst = g.item(i);
            }
        }
        return worst;
    }
}
