package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Armor;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.game.Wear;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/** Rüstung anziehen und Items in die zweite Hand nehmen. */
public final class Gear {
    public static final int OFFHAND = 40;

    private Gear() {
    }

    private static MacroError missing(GameApi g, String pattern) {
        return new MacroError(Txt.of("Nicht im Inventar: {0}", "Not in your inventory: {0}").with(Hands.label(g, pattern)));
    }

    /**
     * Tauscht ein Item an einen festen Platz.
     *
     * @param to Platz in der Schnellleiste oder {@link #OFFHAND}
     */
    public static Task moveTo(String pattern, int to) {
        return new Task() {
            private int wait;
            private int tries;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                Item there = g.item(to);
                if (!there.empty() && Ids.matches(pattern, there.id())) {
                    return true;
                }
                if (wait-- > 0) {
                    return false;
                }
                int slot = Hands.find(g, it -> Ids.matches(pattern, it.id()));
                if (slot < 0) {
                    throw missing(g, pattern);
                }
                if (++tries > 4) {
                    throw new MacroError("Das Tauschen im Inventar hat nicht geklappt.", "Swapping in the inventory did not work.");
                }
                g.swap(slot, to);
                wait = 10;
                return false;
            }
        };
    }

    /** Zieht dieses Rüstungsteil an. Was vorher dort war, kommt ins Inventar. */
    public static Task wear(String pattern) {
        return new Task() {
            private final Put put = new Put();

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                for (int i = 36; i < 40; i++) {
                    if (!g.item(i).empty() && Ids.matches(pattern, g.item(i).id())) {
                        return true;
                    }
                }
                int slot = Hands.find(g, it -> Ids.matches(pattern, it.id()));
                if (slot < 0) {
                    throw missing(g, pattern);
                }
                Armor a = g.armor(slot);
                if (a == null) {
                    throw new MacroError(Txt.of("Das kann man nicht anziehen: {0}", "This cannot be worn: {0}")
                            .with(g.name(g.item(slot).id())));
                }
                put.tick(g, slot, a.slot());
                return false;
            }
        };
    }

    /** Zieht an jeder Stelle das Teil an, das am besten schützt. */
    public static Task best() {
        return new Task() {
            private final Put put = new Put();

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                for (int body = 39; body >= 36; body--) {
                    int best = body;
                    double top = value(g, body, body);
                    for (int i = 0; i < 36; i++) {
                        double v = value(g, i, body);
                        if (v > top + 1e-6) {
                            top = v;
                            best = i;
                        }
                    }
                    if (best != body) {
                        put.tick(g, best, body);
                        return false;
                    }
                }
                return true;
            }
        };
    }

    /** Schutz eines Teils an dieser Stelle. Fast Kaputtes zählt nicht. */
    private static double value(GameApi g, int slot, int body) {
        Item it = g.item(slot);
        Armor a = it.empty() ? null : g.armor(slot);
        return a == null || a.slot() != body || Wear.points(it) <= 2 ? 0 : a.points();
    }

    /** Bringt ein Item erst in die Schnellleiste und tauscht es dann an seine Stelle. */
    private static final class Put {
        private int wait;
        private int tries;

        void tick(GameApi g, int slot, int body) {
            if (g.containerSize() >= 0) {
                throw new MacroError("Schließe zuerst den Behälter.", "Close the container first.");
            }
            if (wait-- > 0) {
                return;
            }
            if (++tries > 12) {
                throw new MacroError(Txt.of("Das lässt sich nicht anziehen: {0}", "This cannot be put on: {0}")
                        .with(g.name(g.item(slot).id())));
            }
            wait = 3;
            if (slot < 9) {
                g.swap(body, slot);
            } else {
                Hands.toHotbar(g, slot);
            }
        }
    }
}
