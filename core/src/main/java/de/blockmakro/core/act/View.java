package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Hit;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/** Blickrichtung, Himmelsrichtungen und Ortsangaben wie "vorne" oder "unter mir". */
public final class View {
    /** Süden, Westen, Norden, Osten: die Reihenfolge, in der Minecraft den Drehwinkel zählt. */
    public static final int[] DX = {0, -1, 0, 1};
    public static final int[] DZ = {1, 0, -1, 0};
    /** Schnellste Drehung je Tick in Grad. */
    private static final double MAX_TURN = 32;

    private View() {
    }

    public static double wrap(double degrees) {
        double d = (degrees + 180) % 360;
        return (d < 0 ? d + 360 : d) - 180;
    }

    /** Himmelsrichtung, in die der Spieler am ehesten schaut, als Index für DX und DZ. */
    public static int facing(GameApi g) {
        return Math.floorMod((int) Math.floor(g.yaw() / 90.0 + 0.5), 4);
    }

    public static int facingIndex(String name) {
        return switch (name) {
            case "south" -> 0;
            case "west" -> 1;
            case "north" -> 2;
            default -> 3;
        };
    }

    /** Höhe der Füße als Blockkoordinate. Auf Ackerboden und Wegen zählt der Block darüber. */
    public static int feetY(GameApi g) {
        return (int) Math.floor(g.y() + 0.4);
    }

    public static int[] feet(GameApi g) {
        return new int[] {(int) Math.floor(g.x()), feetY(g), (int) Math.floor(g.z())};
    }

    /**
     * Löst eine Ortsangabe auf. Liefert null, wenn "im Fadenkreuz" gemeint ist und dort kein Block ist.
     */
    public static int[] spot(GameApi g, String where) {
        if (where.equals("target")) {
            Hit h = g.target();
            return h == null || !h.isBlock() ? null : new int[] {h.x(), h.y(), h.z()};
        }
        int[] p = feet(g);
        int f = facing(g);
        int turn = switch (where) {
            case "left" -> 3;
            case "back" -> 2;
            case "right" -> 1;
            default -> 0;
        };
        switch (where) {
            case "up" -> p[1] += 2;
            case "down" -> p[1] -= 1;
            case "feet" -> {
            }
            default -> {
                int d = (f + turn) % 4;
                p[0] += DX[d];
                p[2] += DZ[d];
                if (where.equals("front_up")) {
                    p[1] += 1;
                } else if (where.equals("front_down")) {
                    p[1] -= 1;
                }
            }
        }
        return p;
    }

    /** Dreh- und Neigungswinkel vom Auge zu einem Punkt. */
    public static double[] angles(GameApi g, double x, double y, double z) {
        double dx = x - g.x();
        double dy = y - g.eyeY();
        double dz = z - g.z();
        double flat = Math.sqrt(dx * dx + dz * dz);
        double yaw = flat < 1e-4 ? g.yaw() : Math.toDegrees(Math.atan2(-dx, dz));
        return new double[] {yaw, -Math.toDegrees(Math.atan2(dy, flat))};
    }

    /**
     * Dreht ein Stück weiter in Richtung Ziel, zügig, aber sichtbar.
     *
     * @return true, sobald der Blick genau stimmt
     */
    public static boolean turn(GameApi g, double yaw, double pitch) {
        double dy = wrap(yaw - g.yaw());
        double dp = Math.max(-90, Math.min(90, pitch)) - g.pitch();
        double size = Math.max(Math.abs(dy), Math.abs(dp));
        if (size < 0.05) {
            return true;
        }
        double step = Math.min(size, Math.max(8, Math.min(MAX_TURN, size * 0.6)));
        double part = step / size;
        g.look((float) (g.yaw() + dy * part), (float) (g.pitch() + dp * part));
        return part >= 1;
    }

    public static boolean turnTo(GameApi g, double[] point) {
        double[] a = angles(g, point[0], point[1], point[2]);
        return turn(g, a[0], a[1]);
    }

    /** Abstand vom Auge zur nächsten Stelle eines Blocks. */
    public static double eyeDistance(GameApi g, int x, int y, int z) {
        double dx = g.x() - clamp(g.x(), x);
        double dy = g.eyeY() - clamp(g.eyeY(), y);
        double dz = g.z() - clamp(g.z(), z);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double clamp(double v, int block) {
        return Math.max(block, Math.min(block + 1, v));
    }

    /**
     * Führt eine Handlung an einer Ortsangabe aus und schaut danach wieder in die alte Richtung.
     * Sonst würde "gehe vorwärts" nach "baue den Block links ab" nach links laufen.
     */
    public static Task steady(String where, Task task) {
        if (where.equals("target")) {
            return task;
        }
        return new Task() {
            private float yaw = Float.NaN;
            private boolean done;

            @Override
            public boolean tick(Ctx c) {
                if (Float.isNaN(yaw)) {
                    yaw = c.game.yaw();
                }
                done = done || task.tick(c);
                return done && turn(c.game, yaw, c.game.pitch());
            }

            @Override
            public void end(Ctx c) {
                task.end(c);
            }
        };
    }

    static MacroError tooFar() {
        return new MacroError("Der Block ist zu weit weg.", "The block is too far away.");
    }
}
