package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Hit;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Alles mit der rechten Maustaste und der Waffe: platzieren, benutzen, essen, angreifen. */
public final class Use {
    private static final Set<String> DRINKS = Set.of("potion", "milk_bucket", "honey_bottle", "ominous_bottle");
    /** So etwas spannt man eine Weile und lässt dann los. */
    private static final Set<String> AIMED = Set.of("bow", "crossbow", "trident");

    private Use() {
    }

    /** Schaut eine Ortsangabe an und klickt dort einmal rechts. */
    public static Task click(String where) {
        return new Task() {
            private int[] pos;
            private double[] aim;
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
                if (aim == null || idle % 5 == 4) {
                    aim = Dig.aim(c.engine, pos);
                }
                if (aim == null || View.aim(c.engine, aim) && ++idle > 20) {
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
                c.game.pressUse(true);
                return false;
            }

            @Override
            public void end(Ctx c) {
                c.game.pressUse(false);
            }
        };
    }

    public static Task place(String item, String where) {
        return new Place(item, where, null);
    }

    public static Task placeAt(String item, int x, int y, int z) {
        return new Place(item, null, new int[] {x, y, z});
    }

    /** Sieht man von hier eine Fläche, an die man an dieser Stelle bauen kann? */
    static boolean canPlace(GameApi g, int[] pos) {
        return new Place(null, null, pos).support(g) >= 0;
    }

    private static final class Place implements Task {
        /** Statt an einen Nachbarn auf das klicken, was an der Stelle selbst wächst. Gras oder Schnee wird dabei ersetzt. */
        private static final int SELF = 6;

        private final String item;
        private final String where;
        private int[] pos;
        private int tries;
        private int wait;
        private int idle;
        private int sneaking;
        private int aimedFace = -1;
        private double[] aim;

        Place(String item, String where, int[] pos) {
            this.item = item;
            this.where = where;
            this.pos = pos;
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
            int[] n = face == SELF ? pos : neighbour(face);
            Hit h = g.target();
            if (h != null && h.at(n[0], n[1], n[2]) && (face == SELF || h.face() == (face ^ 1))) {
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
            if (face != aimedFace || idle == 5) {
                aim = face == SELF ? Dig.aim(c.engine, pos) : idle == 5 ? facePoint(face) : anyPoint(c.engine, face);
                aimedFace = face;
            }
            if (View.aim(c.engine, aim) && ++idle > 20) {
                throw new MacroError("Du kannst die Stelle von hier nicht sehen.", "You cannot see that spot from here.");
            }
            return false;
        }

        /** Mit natürlichen Bewegungen klickt die Figur nicht immer genau in die Mitte der Fläche. */
        private double[] anyPoint(Engine e, int face) {
            int[] n = neighbour(face);
            for (int i = 0; i < 8 && e.natural.on; i++) {
                double[] at = facePoint(face);
                for (int axis = 0; axis < 3; axis++) {
                    at[axis] += GameApi.FACES[face][axis] == 0 ? (e.random.nextDouble() - 0.5) * 0.6 : 0;
                }
                if (shows(e.game, at, n, face)) {
                    return at;
                }
            }
            return facePoint(face);
        }

        private static boolean shows(GameApi g, double[] at, int[] n, int face) {
            Hit h = g.ray(at[0], at[1], at[2]);
            return h != null && h.at(n[0], n[1], n[2]) && h.face() == (face ^ 1);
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
                if (shows(g, facePoint(face), n, face)) {
                    return face;
                }
            }
            return !g.block(pos[0], pos[1], pos[2]).empty() && Dig.aim(g, pos) != null ? SELF : -1;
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

    /**
     * Nimmt ein Item in die Hand und klickt einmal rechts. Essen und Getränke werden ganz verbraucht, auch wenn
     * vor der Figur eine Truhe steht. Ein Bogen schießt nach gut einer Sekunde.
     */
    public static Task item(String item) {
        return new Task() {
            private boolean clicked;
            private int limit = 100;
            private int ticks;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (!clicked) {
                    if (!Hands.holdItem(g, item)) {
                        return false;
                    }
                    clicked = true;
                    GameApi.Item held = g.item(g.slot());
                    if (held.food() || DRINKS.contains(held.id())) {
                        g.holdUse(true);
                    } else {
                        limit = AIMED.contains(held.id()) ? 28 : limit;
                        g.use();
                        if (g.using()) {
                            g.holdUse(true); // sonst lässt das Spiel einen Bogen sofort wieder los
                        }
                    }
                    return false;
                }
                if (!g.using() || ++ticks > limit) {
                    return true;
                }
                g.holdUse(true);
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

    /** Was mit einem Mob passiert, sobald er angeschaut ist. */
    public enum With { LOOK, HIT, USE }

    /** Schaut den nächsten passenden Mob an und schlägt oder klickt ihn auf Wunsch einmal. */
    public static Task mob(String pattern, double radius, With with) {
        return mob(m -> m.matches(pattern), radius, with, m -> { });
    }

    /** @param then bekommt den Mob, der wirklich getroffen wurde */
    static Task mob(Predicate<Mob> who, double radius, With with, Consumer<Mob> then) {
        return new Task() {
            private int ticks;
            private double high = 0.6;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (ticks == 0 && c.engine.natural.on) {
                    high = 0.45 + 0.35 * c.engine.random.nextDouble();
                }
                Mob m = nearest(g, who, radius);
                if (m == null || ++ticks > 60) {
                    return true;
                }
                if (with == With.HIT && m.type() == Mob.Type.PLAYER) {
                    throw new MacroError("Makros greifen keine Spieler an.", "Macros do not attack players.");
                }
                boolean aimed = View.aim(c.engine, new double[] {m.x(), m.y() + m.height() * high, m.z()});
                if (with == With.LOOK) {
                    return aimed;
                }
                Hit h = g.target();
                Mob front = h == null ? null : h.mob();
                if (front == null || !who.test(front) || with == With.HIT && front.type() == Mob.Type.PLAYER) {
                    return aimed; // außer Reichweite, verdeckt oder ein anderer steht davor
                }
                if (with == With.USE) {
                    g.use();
                    then.accept(front);
                    return true;
                }
                if (g.hitReady() < 0.95) {
                    return false;
                }
                g.hit();
                then.accept(front);
                return true;
            }
        };
    }

    static Mob nearest(GameApi g, Predicate<Mob> who, double radius) {
        for (Mob m : g.mobs(radius)) {
            if (who.test(m)) {
                return m;
            }
        }
        return null;
    }

    /** Drückt eine Taste der Tastatur. Solange der Spieler selbst tippt, wartet sie, sonst käme sie dort an. */
    public static Task key(String key, double seconds) {
        return new Task() {
            private int left = Math.max(1, (int) Math.round(seconds * 20));
            private boolean down;

            @Override
            public boolean tick(Ctx c) {
                if (!down) {
                    if (!c.game.typing()) {
                        down = true;
                        c.game.press(key, true);
                    }
                    return false;
                }
                return --left <= 0;
            }

            @Override
            public void end(Ctx c) {
                if (down) {
                    c.game.press(key, false);
                }
            }
        };
    }
}
