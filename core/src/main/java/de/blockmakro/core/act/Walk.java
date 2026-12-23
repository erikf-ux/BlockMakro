package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Head;
import de.blockmakro.core.run.Task;
import de.blockmakro.core.run.Toggles;
import java.util.Random;
import java.util.function.Predicate;

/** Laufen, Springen und Drehen. */
public final class Walk {
    /** Nach dem Loslassen gleitet die Figur noch so viele Tickstrecken weiter. */
    private static final double GLIDE = 1.2;

    private Walk() {
    }

    /** So genau hält die Figur in der Blockmitte an. */
    static final double STOP = 0.12;

    /**
     * Kleine Ungenauigkeit beim Stehenbleiben, wenn natürliche Bewegungen an sind. Zusammen mit {@link #STOP}
     * bleibt sie unter 0,2. Sonst stünde die Figur noch auf der Kante des Blocks davor und fiele keine Stufe hinunter.
     */
    static double stray(Engine e) {
        return e.natural.on ? (e.random.nextDouble() - 0.5) * 0.14 : 0;
    }

    /** Läuft auf geradem Weg zu einem Punkt, ohne die Blickrichtung zu ändern. */
    static final class Straight {
        private final double tx;
        private final double tz;
        private final double tolerance;
        /** Anfang des Wegs. */
        private double sx = Double.NaN;
        private double sz;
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
            if (Double.isNaN(sx)) {
                sx = g.x();
                sz = g.z();
            }
            // Angesteuert wird ein Punkt kurz voraus auf der geraden Linie. Mit leicht schrägem Blick
            // würde die Figur sonst auf langen Wegen erst einen Bogen laufen, auf einer Brücke ins Leere.
            double length = Math.hypot(tx - sx, tz - sz);
            double ux = length < 1e-6 ? 0 : (tx - sx) / length;
            double uz = length < 1e-6 ? 0 : (tz - sz) / length;
            double done = Math.max(0, (g.x() - sx) * ux + (g.z() - sz) * uz);
            double back = Math.max(0, length - done - 1);
            double dx = tx - ux * back - g.x();
            double dz = tz - uz * back - g.z();
            double yaw = Math.toRadians(g.yaw());
            double fx = -Math.sin(yaw);
            double fz = Math.cos(yaw);
            double forward = dx * fx + dz * fz;
            double right = -dx * fz + dz * fx;
            double speedF = vx * fx + vz * fz;
            double speedR = -vx * fz + vz * fx;

            double distance = Math.hypot(tx - g.x(), tz - g.z());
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
            // Kommt sie so nicht voran, steht sie an einer Kante. Geduckt ginge es dort nie hinunter.
            double tap = 0.11;
            if (distance < 0.3 && idle < 8 && (sneaking > 0 || speed < 0.03)) {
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
                    double yaw = c.engine.head.yaw();
                    int facing = View.facing(yaw);
                    if (Math.abs(Head.wrap(yaw - facing * 90)) < 8) {
                        int d = (facing + side) % 4;
                        way = new Straight(Math.floor(g.x()) + 0.5 + View.DX[d] * blocks + stray(c.engine),
                                Math.floor(g.z()) + 0.5 + View.DZ[d] * blocks + stray(c.engine), STOP);
                    } else {
                        double a = Math.toRadians(yaw + side * 90);
                        way = new Straight(g.x() - Math.sin(a) * blocks, g.z() + Math.cos(a) * blocks, STOP);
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
            private Task way;

            @Override
            public boolean tick(Ctx c) {
                if (way == null) {
                    way = to(Math.floor(c.game.x()) + 0.5, Math.floor(c.game.z()) + 0.5);
                }
                return way.tick(c);
            }
        };
    }

    /** Geht ein kurzes Stück geradeaus und bleibt genau an diesem Punkt stehen. */
    static Task to(double x, double z) {
        Straight way = new Straight(x, z, 0.06);
        return c -> way.tick(c.game, c.engine);
    }

    private static void press(Engine e, String direction) {
        Toggles.keys(direction).forEach(e::hold);
    }

    public static Task seconds(String direction, double seconds) {
        return new Task() {
            private int left = (int) Math.round(seconds * 20);

            @Override
            public boolean tick(Ctx c) {
                if (left-- <= 0) {
                    return true;
                }
                press(c.engine, direction);
                return false;
            }
        };
    }

    /** Läuft, bis die Bedingung stimmt oder es drei Sekunden lang nicht vorangeht. */
    public static Task until(String direction, Predicate<Ctx> done) {
        return c -> {
            if (done.test(c) || c.engine.stuck() >= 60) {
                return true;
            }
            press(c.engine, direction);
            return false;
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
        return c -> c.engine.head.turn(yaw, pitch);
    }

    /** Dreht sich um einen Winkel, gerechnet ab dem Moment, in dem der Block startet. */
    public static Task turnBy(double yaw, double pitch) {
        return new Task() {
            private double toYaw = Double.NaN;
            private double toPitch;

            @Override
            public boolean tick(Ctx c) {
                Head h = c.engine.head;
                if (Double.isNaN(toYaw)) {
                    double now = c.game.yaw();
                    toYaw = now + Head.wrap(h.yaw() - now) + yaw;
                    toPitch = h.pitch() + pitch;
                }
                return h.turnFar(toYaw, toPitch);
            }
        };
    }

    /** Schaut auf einen Block, mit natürlichen Bewegungen nicht immer genau auf die Mitte. */
    public static Task lookAt(int x, int y, int z) {
        return new Task() {
            private double[] point;

            @Override
            public boolean tick(Ctx c) {
                if (point == null) {
                    point = new double[] {x + 0.5 + 3 * stray(c.engine), y + 0.5 + 3 * stray(c.engine), z + 0.5 + 3 * stray(c.engine)};
                }
                return View.aim(c.engine, point);
            }
        };
    }

    /** Schaut ein- oder zweimal kurz woandershin und dann wieder in die alte Richtung. */
    public static Task glance() {
        return new Task() {
            private double yaw = Double.NaN;
            private double pitch;
            private double toYaw;
            private double toPitch;
            private int looks;
            private int rest;

            @Override
            public boolean tick(Ctx c) {
                Random random = c.engine.random;
                if (Double.isNaN(yaw)) {
                    yaw = c.engine.head.yaw();
                    pitch = c.engine.head.pitch();
                    looks = 2 + random.nextInt(2);
                    next(random);
                }
                if (rest > 0) {
                    rest--;
                    return false;
                }
                if (!c.engine.head.turn(toYaw, toPitch)) {
                    return false;
                }
                if (looks == 0) {
                    return true;
                }
                rest = 3 + random.nextInt(12);
                next(random);
                return false;
            }

            private void next(Random random) {
                boolean back = --looks == 0;
                double side = (20 + random.nextInt(41)) * (random.nextBoolean() ? 1 : -1);
                toYaw = back ? yaw : yaw + side;
                toPitch = back ? pitch : Math.max(-60, Math.min(60, pitch - 15 + random.nextInt(31)));
            }
        };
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
