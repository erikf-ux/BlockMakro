package de.blockmakro.core.act;

import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/** Türme und Brücken bauen, so wie es auch Spieler machen. */
public final class Build {
    private Build() {
    }

    /** Springt und setzt dabei Blöcke unter sich. */
    public static Task pillar(int blocks, String item) {
        return new Job() {
            private int left = Math.min(blocks, 320);
            private boolean down;
            private boolean up;
            private int falling;

            @Override
            boolean plan(Ctx c) {
                GameApi g = c.game;
                if (up) {
                    up = false;
                    left--;
                    go(Use.place(item, "down"));
                    return false;
                }
                if (!g.onGround()) {
                    if (++falling > 60) {
                        throw new MacroError("Hier kannst du nicht nach oben bauen.", "You cannot build upwards here.");
                    }
                    return false;
                }
                falling = 0;
                if (left <= 0) {
                    return true;
                }
                if (!down) {
                    // Erst nach unten schauen, in der Luft reicht die Zeit dafür nicht.
                    down = true;
                    go(new Task() {
                        private final double yaw = c.engine.head.yaw();

                        @Override
                        public boolean tick(Ctx x) {
                            return x.engine.head.turn(yaw, 88);
                        }
                    });
                    return false;
                }
                int[] f = View.feet(g);
                if (!g.block(f[0], f[1] + 2, f[2]).passable()) {
                    throw new MacroError("Über dir ist kein Platz mehr.", "There is no more space above you.");
                }
                if (Hands.holdItem(g, item)) {
                    up = true;
                    go(Walk.jump());
                }
                return false;
            }
        };
    }

    /**
     * Baut in Blickrichtung über einen Abgrund. Die Figur schleicht dabei rückwärts an die Kante und setzt
     * den nächsten Block an die Seite des letzten. Schleichend kann sie nicht herunterfallen.
     */
    public static Task bridge(int blocks, String item) {
        return new Bridge(-1, blocks, item);
    }

    /** @param way Himmelsrichtung wie in {@link View#DX} */
    static Task bridge(int way, int blocks, String item) {
        return new Bridge(way, blocks, item);
    }

    private static final class Bridge implements Task {
        /** So weit ragt die Figur über die Kante. Mit 0,3 stünde sie gerade noch. */
        private static final double LEAN = 0.22;

        private final String item;
        private int left;
        private int way;
        private boolean started;
        private int x;
        private int y;
        private int z;
        private Walk.Straight walk;
        private Task place;
        private boolean turned;

        Bridge(int way, int blocks, String item) {
            this.way = way;
            this.left = Math.min(blocks, 1000);
            this.item = item;
        }

        @Override
        public boolean tick(Ctx c) {
            GameApi g = c.game;
            Engine e = c.engine;
            if (!started) {
                started = true;
                way = way < 0 ? View.facing(e.head.yaw()) : way;
                int[] f = View.feet(g);
                x = f[0];
                y = f[1] - 1;
                z = f[2];
            }
            e.hold(Key.SNEAK);
            if (!turned) {
                turned = e.head.turn(way * 90 + 180, 76);
                return false;
            }
            if (place != null) {
                if (place.tick(c)) {
                    place = null;
                }
                return false;
            }
            if (walk != null) {
                if (!walk.tick(g, e)) {
                    return false;
                }
                if (walk.blocked) {
                    throw blocked(g, x, z);
                }
                walk = null;
                return left == 0;
            }
            if (left == 0) {
                walk = new Walk.Straight(x + 0.5, z + 0.5, Walk.STOP);
                return false;
            }
            int nx = x + View.DX[way];
            int nz = z + View.DZ[way];
            if (!g.block(nx, y + 1, nz).passable() || !g.block(nx, y + 2, nz).passable()) {
                throw blocked(g, nx, nz);
            }
            BlockInfo next = g.block(nx, y, nz);
            if (next.passable() || next.replaceable()) {
                double px = (g.x() - x - 0.5) * View.DX[way] + (g.z() - z - 0.5) * View.DZ[way];
                if (px < 0.5 + LEAN - 0.1) {
                    walk = new Walk.Straight(x + 0.5 + View.DX[way] * (0.5 + LEAN), z + 0.5 + View.DZ[way] * (0.5 + LEAN), 0.06);
                } else {
                    place = Use.placeAt(item, nx, y, nz);
                }
                return false;
            }
            x = nx;
            z = nz;
            left--;
            return false;
        }

        private MacroError blocked(GameApi g, int bx, int bz) {
            BlockInfo b = g.block(bx, y + 2, bz).passable() ? g.block(bx, y + 1, bz) : g.block(bx, y + 2, bz);
            return new MacroError(b.passable() ? Txt.of("Ich komme hier nicht weiter.", "I cannot get any further here.")
                    : Txt.of("Hier ist etwas im Weg: {0}", "Something is in the way here: {0}").with(g.name(b.id())));
        }
    }
}
