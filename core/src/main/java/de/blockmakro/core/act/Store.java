package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;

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

    /** Klickt im offenen Fenster auf einen Platz. */
    public static Task click(int slot, GameApi.Click click) {
        return inWindow(g -> {
            if (slot < 0 || slot >= g.containerSize()) {
                throw new MacroError(Txt.of("Dieses Fenster hat keinen Platz {0}, nur 1 bis {1}.",
                        "This window has no slot {0}, only 1 to {1}.").with(slot + 1.0, (double) g.containerSize()));
            }
            g.clickContainer(slot, click);
            return true;
        }, null);
    }

    /** Wählt im offenen Fenster ein Angebot, zum Beispiel an der Steinsäge oder am Zaubertisch. Das erste hat Nummer 0. */
    public static Task choose(int option) {
        return inWindow(g -> option >= 0 && g.choose(option), Txt.of(
                "Angebot {0} geht gerade nicht. Liegt alles Nötige im Fenster?",
                "Option {0} does not work right now. Is everything you need in the window?").with(option + 1.0));
    }

    /**
     * Macht etwas im offenen Fenster und wartet kurz, bis der Server geantwortet hat. Fenster und Inhalt
     * kommen oft erst einen Moment nach dem Rechtsklick oder Befehl an.
     */
    private static Task inWindow(Predicate<GameApi> act, Txt refused) {
        return new Task() {
            private int waited;
            private int after = -1;
            private int pause;
            private List<Item> before;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (after >= 0) {
                    return ++after > pause && (after > 10 || !content(g).equals(before));
                }
                if (g.containerSize() >= 0 && act.test(g)) {
                    after = 0;
                    pause = c.engine.natural.on ? 2 + c.engine.random.nextInt(6) : 1;
                    before = content(g);
                } else if (++waited > 40) {
                    throw g.containerSize() < 0 ? notOpen() : new MacroError(refused);
                }
                return false;
            }
        };
    }

    private static List<Item> content(GameApi g) {
        return IntStream.range(0, Math.max(0, g.containerSize())).mapToObj(g::containerItem).toList();
    }

    private static MacroError notOpen() {
        return new MacroError("Öffne zuerst einen Behälter.", "Open a container first.");
    }

    /**
     * Räumt Items in den Behälter oder heraus, einen Stapel nach dem anderen.
     *
     * @param hotbar beim Einräumen auch die Schnellleiste leeren
     * @param limit beim Herausnehmen aufhören, sobald man so viele hat, beim Einräumen so viele behalten
     */
    public static Task move(String pattern, boolean out, boolean hotbar, int limit) {
        return new Task() {
            private int slot;
            private int pause;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                int size = g.containerSize();
                if (size < 0) {
                    throw notOpen();
                }
                if (pause-- > 0) {
                    return false;
                }
                pause = c.engine.natural.on ? 2 + c.engine.random.nextInt(5) : 1;
                int have = Hands.count(g, pattern);
                for (; slot < (out ? size : 36); slot++) {
                    if (!out && !hotbar && slot < 9) {
                        continue;
                    }
                    Item it = out ? g.containerItem(slot) : g.item(slot);
                    if (it.empty() || !Ids.matches(pattern, it.id())) {
                        continue;
                    }
                    if (out ? have >= limit : have - it.count() < limit) {
                        if (out) {
                            return true;
                        }
                        continue; // ein kleinerer Stapel passt vielleicht noch
                    }
                    g.quickMove(out, slot);
                    slot++;
                    return false;
                }
                return true;
            }
        };
    }

    /** Tauscht beim offenen Händler, bis die Ware ausgeht, das Angebot erschöpft ist oder kein Platz mehr ist. */
    public static Task trade(int offer) {
        return new Task() {
            private int closed;
            private int wait;
            private int empty;
            private int full;
            private boolean placed;
            private boolean seen;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (placed) {
                    if (g.craftResult().empty()) {
                        if (seen || ++wait > 10) {
                            placed = false; // Ware aufgebraucht oder Angebot erschöpft
                            return !seen && ++empty >= 3;
                        }
                        return false;
                    }
                    seen = true;
                    if (full % 4 == 0) {
                        g.takeCraft();
                    }
                    return ++full > 40; // kein Platz im Inventar
                }
                switch (g.trade(offer)) {
                    case NOT_OPEN -> {
                        if (++closed > 40) {
                            throw new MacroError("Öffne zuerst einen Händler, zum Beispiel mit „klicke rechts auf Dorfbewohner“.",
                                    "Open a trader first, for example with “right-click villager”.");
                        }
                    }
                    case NO_OFFER -> throw new MacroError(Txt.of("Dieser Händler hat kein Angebot Nummer {0}.",
                            "This trader has no offer number {0}.").with(offer + 1.0));
                    case OK -> {
                        placed = true;
                        seen = false;
                        wait = 0;
                        full = 0;
                    }
                    default -> {
                        return true;
                    }
                }
                return false;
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
