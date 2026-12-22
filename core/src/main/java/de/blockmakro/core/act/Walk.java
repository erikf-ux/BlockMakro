package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Task;

/** Laufen, Springen und Drehen. */
public final class Walk {
    /** Nach dem Loslassen gleitet die Figur noch so viele Tickstrecken weiter. */
    private static final double GLIDE = 1.2;

    private Walk() {
    }

    /** Läuft auf geradem Weg zu einem Punkt, ohne die Blickrichtung zu ändern. */
    static final class Straight {
        private final double tx;
        private final double tz;
        private final double tolerance;
        private double lastX = Double.NaN;
        private double lastZ;
        private double best = Double.MAX_VALUE;
        private int idle;
        private int sneaking;
        boolean blocked;

        Straight(double tx, double tz, double tolerance) {
            this.tx = tx;
            this.tz = tz;
            this.tolerance = tolerance;
        }

        boolean tick(GameApi g, Engine e) {
            double vx = Double.isNaN(lastX) ? 0 : g.x() - lastX;
            double vz = Double.isNaN(lastX) ? 0 : g.z() - lastZ;
            lastX = g.x();
            lastZ = g.z();
            double dx = tx - g.x();
            double dz = tz - g.z();
            double yaw = Math.toRadians(g.yaw());
            double fx = -Math.sin(yaw);
            double fz = Math.cos(yaw);
            double forward = dx * fx + dz * fz;
            double right = -dx * fz + dz * fx;
            double speedF = vx * fx + vz * fz;
            double speedR = -vx * fz + vz * fx;

            double distance = Math.hypot(dx, dz);
            double speed = Math.hypot(vx, vz);
            if (distance <= tolerance && speed < 0.03) {
                return true;
            }
            if (distance < best - 0.02) {
                best = distance;
                idle = 0;
            } else if (++idle > 20) {
                blocked = distance > 0.35;
                return true;
            }
            // Ein kurzer Tastendruck schiebt die Figur gut 0,2 Blöcke weit, geduckt nur 0,07.
            // Das letzte Stück geht deshalb geduckt. Ducken wirkt erst einen Tick später.
            double tap = 0.11;
            if (distance < 0.3 && (sneaking > 0 || speed < 0.03)) {
                e.hold(Key.SNEAK);
                if (sneaking++ < 1) {
                    return false;
                }
                tap = 0.04;
            }
            press(e, forward - speedF * GLIDE, tap, Key.FORWARD, Key.BACK);
            press(e, right - speedR * GLIDE, tap, Key.RIGHT, Key.LEFT);
            return false;
        }

        private static void press(Engine e, double rest, double tap, Key plus, Key minus) {
            if (rest > tap) {
                e.hold(plus);
            } else if (rest < -tap) {
                e.hold(minus);
            }
        }
    }

    /** "gehe vorwärts 5 Blöcke". Bei Blick in eine Himmelsrichtung endet der Weg in einer Blockmitte. */
    public static Task blocks(String direction, double blocks) {
        return new Task() {
            private Straight way;
            private boolean arrived;
            private int falling;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (arrived) {
                    // Ging es eine Stufe hinunter, erst landen. Sonst stimmt "vorne" noch nicht.
                    return g.onGround() || g.inWater() || ++falling > 60;
                }
                if (way == null) {
                    if (blocks == 0) {
                        return true;
                    }
                    int side = switch (direction) {
                        case "right" -> 1;
                        case "back" -> 2;
                        case "left" -> 3;
                        default -> 0;
                    };
                    int facing = View.facing(g);
                    if (Math.abs(View.wrap(g.yaw() - facing * 90)) < 8) {
                        int d = (facing + side) % 4;
                        way = new Straight(Math.floor(g.x()) + 0.5 + View.DX[d] * blocks,
                                Math.floor(g.z()) + 0.5 + View.DZ[d] * blocks, 0.12);
                    } else {
                        double a = Math.toRadians(g.yaw() + side * 90);
                        way = new Straight(g.x() - Math.sin(a) * blocks, g.z() + Math.cos(a) * blocks, 0.12);
                    }
                }
                arrived = way.tick(g, c.engine);
                return arrived && (g.onGround() || g.inWater());
            }
        };
    }

    /** Stellt sich genau in die Mitte des Blocks. */
    public static Task center() {
        return new Task() {
            private Straight way;

            @Override
            public boolean tick(Ctx c) {
                if (way == null) {
                    way = new Straight(Math.floor(c.game.x()) + 0.5, Math.floor(c.game.z()) + 0.5, 0.06);
                }
                return way.tick(c.game, c.engine);
            }
        };
    }

    public static Key key(String direction) {
        return switch (direction) {
            case "back" -> Key.BACK;
            case "left" -> Key.LEFT;
            case "right" -> Key.RIGHT;
            default -> Key.FORWARD;
        };
    }

    public static Task seconds(String direction, double seconds) {
        return new Task() {
            private int left = (int) Math.round(seconds * 20);

            @Override
            public boolean tick(Ctx c) {
                if (left-- <= 0) {
                    return true;
                }
                c.engine.hold(key(direction));
                return false;
            }
        };
    }

    /** Springt und ist fertig, sobald die Figur ganz oben ist. So kann man unter sich bauen. */
    public static Task jump() {
        return new Task() {
            private double last = Double.NaN;
            private boolean up;
            private int ticks;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                double y = g.y();
                boolean rising = !Double.isNaN(last) && y > last + 0.001;
                last = y;
                if (rising) {
                    up = true;
                } else if (up) {
                    return true;
                }
                if (!up) {
                    c.engine.hold(Key.JUMP);
                }
                return ++ticks > 40;
            }
        };
    }

    public static Task turn(double yaw, double pitch) {
        return c -> View.turn(c.game, yaw, pitch);
    }

    /** Dreht sich um einen Winkel, gerechnet ab dem Moment, in dem der Block startet. */
    public static Task turnBy(double yaw, double pitch) {
        return new Task() {
            private double toYaw;
            private double toPitch;
            private double left = Double.NaN;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (Double.isNaN(left)) {
                    left = yaw;
                    toPitch = Math.max(-90, Math.min(90, g.pitch() + pitch));
                    toYaw = g.yaw();
                }
                // Drehungen ab 180 Grad in Teilen, sonst wäre die Richtung nicht eindeutig.
                double part = Math.max(-120, Math.min(120, left));
                if (View.turn(g, toYaw + part, toPitch)) {
                    toYaw += part;
                    left -= part;
                    return Math.abs(left) < 0.01;
                }
                return false;
            }
        };
    }

    public static Task lookAt(double x, double y, double z) {
        return c -> View.turnTo(c.game, new double[] {x, y, z});
    }

    public static Task pause(double seconds) {
        return new Task() {
            private int left = (int) Math.round(seconds * 20);

            @Override
            public boolean tick(Ctx c) {
                return left-- <= 0;
            }
        };
    }
}
