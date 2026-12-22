package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Hit;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/** Alles mit der rechten Maustaste und der Waffe: platzieren, benutzen, essen, angreifen. */
public final class Use {
    private Use() {
    }

    /** Schaut eine Ortsangabe an und klickt dort einmal rechts. */
    public static Task click(String where) {
        return new Task() {
            private int[] pos;
            private int idle;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (where.equals("target")) {
                    g.use();
                    return true;
                }
                if (pos == null) {
                    pos = View.spot(g, where);
                }
                Hit h = g.target();
                if (h != null && h.at(pos[0], pos[1], pos[2])) {
                    g.use();
                    return true;
                }
                double[] aim = Dig.aim(g, pos);
                if (aim == null || View.turnTo(g, aim) && ++idle > 20) {
                    throw new MacroError("Da ist nichts, was du anklicken kannst.", "There is nothing to click there.");
                }
                return false;
            }
        };
    }

    /** Hält die rechte Maustaste, zum Beispiel für den Bogen. */
    public static Task holdFor(double seconds) {
        return new Task() {
            private int left = (int) Math.round(seconds * 20);

            @Override
            public boolean tick(Ctx c) {
                if (left-- <= 0) {
                    return true;
                }
                c.game.holdUse(true);
                return false;
            }

            @Override
            public void end(Ctx c) {
                c.game.holdUse(false);
            }
        };
    }

    public static Task place(String item, String where) {
        return new Place(item, where);
    }

    private static final class Place implements Task {
        private final String item;
        private final String where;
        private int[] pos;
        private int tries;
        private int wait;
        private int idle;
        private int sneaking;

        Place(String item, String where) {
            this.item = item;
            this.where = where;
        }

        @Override
        public boolean tick(Ctx c) {
            GameApi g = c.game;
            if (pos == null) {
                pos = spot(g);
            }
            BlockInfo b = g.block(pos[0], pos[1], pos[2]);
            if (!b.replaceable()) {
                if (tries > 0 || Ids.matches(item, b.id())) {
                    return true;
                }
                throw new MacroError(Txt.of("Hier ist schon ein Block: {0}", "There is already a block here: {0}")
                        .with(g.name(b.id())));
            }
            if (!Hands.holdItem(g, item)) {
                return false;
            }
            if (sneaking > 0) {
                c.engine.hold(Key.SNEAK);
                sneaking++;
            }
            if (wait > 0) {
                wait--;
                return false;
            }
            int face = support(g);
            if (face < 0) {
                throw new MacroError("Hier fehlt ein Nachbarblock, an den du bauen kannst.",
                        "There is no neighbouring block to build on.");
            }
            int[] n = neighbour(face);
            Hit h = g.target();
            if (h != null && h.at(n[0], n[1], n[2]) && h.face() == (face ^ 1)) {
                if (g.block(n[0], n[1], n[2]).interactive() && sneaking < 3) {
                    // Geduckt öffnet der Klick keine Truhe, sondern platziert.
                    sneaking = Math.max(1, sneaking);
                    return false;
                }
                if (tries++ >= 5) {
                    throw new MacroError("Hier lässt sich nichts platzieren. Stehst du im Weg?",
                            "Nothing can be placed here. Are you in the way?");
                }
                g.use();
                wait = 4;
                return false;
            }
            if (View.turnTo(g, facePoint(face)) && ++idle > 20) {
                throw new MacroError("Du kannst die Stelle von hier nicht sehen.", "You cannot see that spot from here.");
            }
            return false;
        }

        private int[] spot(GameApi g) {
            if (!where.equals("target")) {
                return View.spot(g, where);
            }
            Hit h = g.target();
            if (h == null || !h.isBlock()) {
                throw new MacroError("Schau auf einen Block, an den du bauen willst.", "Look at a block to build on.");
            }
            if (g.block(h.x(), h.y(), h.z()).replaceable()) {
                return new int[] {h.x(), h.y(), h.z()};
            }
            int[] f = GameApi.FACES[h.face()];
            return new int[] {h.x() + f[0], h.y() + f[1], h.z() + f[2]};
        }

        private int[] neighbour(int face) {
            int[] f = GameApi.FACES[face];
            return new int[] {pos[0] + f[0], pos[1] + f[1], pos[2] + f[2]};
        }

        /** Mitte der Fläche zwischen dem Ziel und seinem Nachbarn. */
        private double[] facePoint(int face) {
            int[] f = GameApi.FACES[face];
            return new double[] {pos[0] + 0.5 + f[0] * 0.505, pos[1] + 0.5 + f[1] * 0.505, pos[2] + 0.5 + f[2] * 0.505};
        }

        /** Seite, an der man bauen kann. Unten zuerst, denn Pflanzen und Fackeln stehen auf dem Boden. */
        private int support(GameApi g) {
            for (int face = 0; face < 6; face++) {
                int[] n = neighbour(face);
                BlockInfo b = g.block(n[0], n[1], n[2]);
                if (b.replaceable() || b.empty()) {
                    continue;
                }
                double[] at = facePoint(face);
                Hit h = g.ray(at[0], at[1], at[2]);
                if (h != null && h.at(n[0], n[1], n[2]) && h.face() == (face ^ 1)) {
                    return face;
                }
            }
            return -1;
        }
    }

    public static Task eat() {
        return new Task() {
            private int slot = -1;
            private boolean started;
            private int ticks;
            private double before;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (slot < 0) {
                    before = g.stat("food");
                    if (before >= 20) {
                        return true;
                    }
                    slot = Hands.food(g);
                    if (slot < 0) {
                        throw new MacroError("Du hast nichts zu essen dabei.", "You have nothing to eat.");
                    }
                    if (!Hands.hold(g, slot)) {
                        return false;
                    }
                }
                if (started && !g.using()) {
                    return true;
                }
                if (++ticks > 80) {
                    throw new MacroError("Das Essen hat nicht geklappt.", "Eating did not work.");
                }
                g.holdUse(true);
                started |= g.using();
                return false;
            }

            @Override
            public void end(Ctx c) {
                c.game.holdUse(false);
            }
        };
    }

    /** Ein Schlag, sobald die Waffe ganz ausgeholt ist. */
    public static Task hit() {
        return new Task() {
            private int ticks;

            @Override
            public boolean tick(Ctx c) {
                if (c.game.hitReady() < 0.95 && ++ticks < 60) {
                    return false;
                }
                c.game.hit();
                return true;
            }
        };
    }

    /** Schaut den nächsten passenden Mob an. Mit {@code hit} schlägt er auch einmal zu. */
    public static Task mob(String pattern, double radius, boolean hit) {
        return new Task() {
            private int ticks;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                Mob m = nearest(g, pattern, radius);
                if (m == null || ++ticks > 60) {
                    return true;
                }
                if (hit && m.type() == Mob.Type.PLAYER) {
                    throw new MacroError("Makros greifen keine Spieler an.", "Macros do not attack players.");
                }
                boolean aimed = View.turnTo(g, new double[] {m.x(), m.y() + m.height() * 0.6, m.z()});
                if (!hit) {
                    return aimed;
                }
                Hit h = g.target();
                boolean onMob = h != null && h.mob() != null && h.mob().type() != Mob.Type.PLAYER;
                if (!onMob) {
                    return aimed; // außer Reichweite oder verdeckt
                }
                if (g.hitReady() < 0.95) {
                    return false;
                }
                g.hit();
                return true;
            }
        };
    }

    public static Mob nearest(GameApi g, String pattern, double radius) {
        for (Mob m : g.mobs(radius)) {
            if (m.matches(pattern)) {
                return m;
            }
        }
        return null;
    }
}
