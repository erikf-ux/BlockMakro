package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/** Truhen, Wegwerfen und Craften. */
public final class Store {
    private Store() {
    }

    /** Öffnet eine Truhe oder Werkbank und wartet, bis das Fenster da ist. */
    public static Task open(String where) {
        return new Task() {
            private final Task click = Use.click(where);
            private boolean clicked;
            private int ticks;

            @Override
            public boolean tick(Ctx c) {
                if (c.game.containerSize() >= 0) {
                    return true;
                }
                if (!clicked) {
                    clicked = click.tick(c);
                    return false;
                }
                if (++ticks > 40) {
                    throw new MacroError("Hier geht nichts auf.", "Nothing opens here.");
                }
                return false;
            }
        };
    }

    private static MacroError notOpen() {
        return new MacroError("Öffne zuerst einen Behälter.", "Open a container first.");
    }

    /**
     * Räumt Items in den Behälter oder heraus, einen Stapel alle zwei Ticks.
     *
     * @param hotbar beim Einräumen auch die Schnellleiste leeren
     */
    public static Task move(String pattern, boolean out, boolean hotbar) {
        return new Task() {
            private int slot;
            private boolean pause;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                int size = g.containerSize();
                if (size < 0) {
                    throw notOpen();
                }
                pause = !pause;
                if (!pause) {
                    return false;
                }
                for (; slot < (out ? size : 36); slot++) {
                    if (!out && !hotbar && slot < 9) {
                        continue;
                    }
                    Item it = out ? g.containerItem(slot) : g.item(slot);
                    if (!it.empty() && Ids.matches(pattern, it.id())) {
                        g.quickMove(out, slot);
                        slot++;
                        return false;
                    }
                }
                return true;
            }
        };
    }

    public static Task close() {
        return new Task() {
            private boolean sent;

            @Override
            public boolean tick(Ctx c) {
                if (!sent && c.game.containerSize() >= 0) {
                    c.game.closeContainer();
                    sent = true;
                    return false;
                }
                return true;
            }
        };
    }

    public static Task drop(int amount, String pattern) {
        return new Task() {
            private int left = amount;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                for (int i = 0; i < 36 && left > 0; i++) {
                    Item it = g.item(i);
                    if (!it.empty() && Ids.matches(pattern, it.id())) {
                        boolean all = it.count() <= left;
                        g.drop(i, all);
                        left -= all ? it.count() : 1;
                        return left <= 0;
                    }
                }
                return true;
            }
        };
    }

    /** Stellt mindestens so viele Items her. Größere Rezepte brauchen eine offene Werkbank. */
    public static Task craft(int amount, String item) {
        return new Task() {
            private int made;
            private boolean placed;
            private int wait;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (made >= amount) {
                    return true;
                }
                if (!placed) {
                    Txt name = g.name(item);
                    switch (g.craft(item)) {
                        case NO_RECIPE -> throw new MacroError(Txt.of(
                                "Rezept unbekannt: {0}. Du musst es erst im Rezeptbuch freischalten.",
                                "Unknown recipe: {0}. Unlock it in the recipe book first.").with(name));
                        case NEED_TABLE -> throw new MacroError(Txt.of("Für {0} musst du zuerst eine Werkbank öffnen.",
                                "Open a crafting table first to make {0}.").with(name));
                        case MISSING -> throw new MacroError(Txt.of("Dir fehlen Zutaten für {0}.",
                                "You are missing ingredients for {0}.").with(name));
                        default -> {
                        }
                    }
                    placed = true;
                    wait = 0;
                    return false;
                }
                Item result = g.craftResult();
                if (result.empty() || !result.id().equals(item)) {
                    if (++wait > 40) {
                        throw new MacroError("Das Herstellen hat nicht geklappt. Ist noch Platz im Inventar?",
                                "Crafting did not work. Is there space in your inventory?");
                    }
                    return false;
                }
                made += result.count();
                g.takeCraft();
                placed = false;
                return false;
            }
        };
    }
}
