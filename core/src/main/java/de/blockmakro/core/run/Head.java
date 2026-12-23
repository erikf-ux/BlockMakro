package de.blockmakro.core.run;

import de.blockmakro.core.game.GameApi;
import java.util.Random;

/**
 * Dreht den Kopf der Figur. Normal geht das zügig und endet genau auf dem Ziel. Mit natürlichen Bewegungen
 * beschleunigt und bremst die Drehung, läuft in einem leichten Bogen, ist mal schneller und mal langsamer
 * und endet nicht immer auf demselben Grad.
 *
 * <p>Die gewollte Richtung bleibt dabei bekannt. Kleine Abweichungen summieren sich deshalb nie auf,
 * auch nicht nach tausend Vierteldrehungen.
 */
public final class Head {
    /** Schnellste Drehung je Tick in Grad, wenn natürliche Bewegungen aus sind. */
    private static final double MAX_TURN = 32;
    /** So nah am Ziel gilt eine natürliche Drehung als fertig. */
    private static final double DONE = 0.12;
    /** Ab so viel Grad je Tick schwenkt der Blick. Dann baut der Dauerabbau nichts im Vorbeigehen ab. */
    private static final double FAST = 1.5;

    /** Prüft, ob der Blick in dieser Richtung noch auf dasselbe zeigt. */
    interface Keeps {
        boolean test(double yaw, double pitch);
    }

    private final GameApi g;
    private final Natural natural;
    private final Random random;

    /** Gewollte Richtung. */
    private double goalYaw;
    private double goalPitch;
    /** Kleine Abweichung davon und wohin sie gerade wandert. */
    private double offYaw;
    private double offPitch;
    private double toYaw;
    private double toPitch;
    private double drift;
    /** Kleines Stück über das Ziel hinaus, wird danach korrigiert. */
    private double overYaw;
    private double overPitch;
    private double vYaw;
    private double vPitch;
    /** Tempo der laufenden Drehung in Grad je Tick. */
    private double max = MAX_TURN;
    private float setYaw = Float.NaN;
    private float setPitch;
    private double turned;
    private boolean reached;
    private boolean moving;
    private boolean used;
    private boolean far;
    private int calm;
    private int prefer;
    /** Größte erlaubte Abweichung in Grad. */
    private double most = 15;

    Head(GameApi g, Natural natural, Random random) {
        this.g = g;
        this.natural = natural;
        this.random = random;
    }

    public static double wrap(double degrees) {
        double d = (degrees + 180) % 360;
        return (d < 0 ? d + 360 : d) - 180;
    }

    private static double clamp(double pitch) {
        return Math.max(-90, Math.min(90, pitch));
    }

    void reset() {
        setYaw = Float.NaN;
        reached = false;
        moving = false;
        used = false;
        turned = 0;
        drift = 0;
        offYaw = 0;
        offPitch = 0;
        max = MAX_TURN;
        calm = 30;
    }

    // ---------------------------------------------------------------- gewollte Richtung

    /** Steht der Blick noch so, wie das Makro ihn zuletzt eingestellt hat? */
    private boolean untouched() {
        return !Float.isNaN(setYaw) && Math.abs(wrap(g.yaw() - setYaw)) < 0.02 && Math.abs(g.pitch() - setPitch) < 0.02;
    }

    /** Gewollter Drehwinkel ohne die kleine Abweichung. Hat der Spieler die Maus bewegt, gilt sein Blick. */
    public double yaw() {
        return reached && untouched() ? goalYaw : g.yaw();
    }

    public double pitch() {
        return reached && untouched() ? goalPitch : g.pitch();
    }

    /** Schwenkt der Blick in diesem Tick gerade schnell? */
    public boolean swinging() {
        return turned > FAST;
    }

    /** Bis zu so viel Grad daneben darf die Figur schon loslaufen, ohne vom Weg abzukommen. */
    public double aside() {
        return natural.on ? Math.max(8, Math.min(45, max * 3)) : 45;
    }

    private void look(double yaw, double pitch) {
        g.look((float) yaw, (float) clamp(pitch));
        setYaw = g.yaw();
        setPitch = g.pitch();
    }

    // ---------------------------------------------------------------- drehen

    /** Dreht ein Stück weiter in diese Richtung. Liefert true, sobald der Blick stimmt. */
    public boolean turn(double yaw, double pitch) {
        far = false;
        return turn(yaw, clamp(pitch), true);
    }

    /** Wie {@link #turn}, aber nicht auf dem kürzesten Weg. Von 0 bis 360 Grad ist das eine ganze Drehung. */
    public boolean turnFar(double yaw, double pitch) {
        far = true;
        return turn(yaw, clamp(pitch), true);
    }

    /** Wie {@link #turn}, aber höchstens zwei Grad daneben. Beim Laufen zu einem Ziel zählt der sichere Weg. */
    public boolean steer(double yaw, double pitch) {
        most = 2;
        boolean done = turn(yaw, pitch);
        most = 15;
        return done;
    }

    /** Wie {@link #turn}, aber ohne Abweichung am Ende. Zum Zielen auf Blöcke und Mobs. */
    public boolean aim(double yaw, double pitch) {
        far = false;
        return turn(yaw, clamp(pitch), false);
    }

    private double left(double yaw) {
        return far ? yaw - g.yaw() : wrap(yaw - g.yaw());
    }

    private boolean turn(double yaw, double pitch, boolean loose) {
        used = true;
        float y = g.yaw();
        float p = g.pitch();
        reached = natural.on ? glide(yaw, pitch, loose) : step(yaw, pitch);
        turned = Math.max(turned, Math.max(Math.abs(g.yaw() - y), Math.abs(g.pitch() - p)));
        return reached;
    }

    private boolean step(double yaw, double pitch) {
        goalYaw = yaw;
        goalPitch = pitch;
        offYaw = 0;
        offPitch = 0;
        double dy = left(yaw);
        double dp = pitch - g.pitch();
        double size = Math.max(Math.abs(dy), Math.abs(dp));
        if (size < 0.05) {
            setYaw = g.yaw();
            setPitch = g.pitch();
            return true;
        }
        double part = Math.min(size, Math.max(8, Math.min(MAX_TURN, size * 0.6))) / size;
        look(g.yaw() + dy * part, g.pitch() + dp * part);
        return part >= 1;
    }

    private boolean glide(double yaw, double pitch, boolean loose) {
        // Einem Mob oder Wegpunkt, der sich langsam verschiebt, folgt dieselbe Bewegung.
        if (!moving || Math.abs(wrap(yaw - goalYaw)) > 12 || Math.abs(pitch - goalPitch) > 12) {
            begin(yaw, pitch, loose);
        } else if (!loose) {
            offYaw = 0;
            offPitch = 0;
        } else if (reached) {
            wander(null);
        }
        goalYaw = yaw;
        goalPitch = pitch;
        double dy = left(yaw + offYaw + overYaw);
        double dp = clamp(pitch + offPitch + overPitch) - g.pitch();
        double rest = Math.hypot(dy, dp);
        boolean over = overYaw != 0 || overPitch != 0;
        if (rest < (over ? 0.6 : DONE)) {
            if (over) {
                overYaw = 0;
                overPitch = 0;
                return false;
            }
            look(g.yaw() + dy, g.pitch() + dp);
            vYaw = 0;
            vPitch = 0;
            return true;
        }
        // Höchstens so schnell, dass die Figur noch weich bremsen kann.
        double speed = Math.min(max, Math.min(Math.sqrt(max * rest / 2), Math.max(DONE, rest * 0.55)));
        double ay = dy / rest * speed - vYaw;
        double ap = dp / rest * speed - vPitch;
        double change = Math.hypot(ay, ap);
        double limit = Math.max(1, max / 3);
        double part = change > limit ? limit / change : 1;
        vYaw += ay * part;
        vPitch += ap * part;
        look(g.yaw() + vYaw, g.pitch() + vPitch);
        return false;
    }

    private void begin(double yaw, double pitch, boolean loose) {
        if (!moving) {
            vYaw = 0;
            vPitch = 0;
        }
        moving = true;
        drift = 0;
        calm = pause();
        max = Math.max(1, natural.speed.any(random) / 20);
        double[] off = loose ? deviation(0) : new double[2];
        offYaw = off[0];
        offPitch = off[1];
        double dy = left(yaw + offYaw);
        double dp = clamp(pitch + offPitch) - g.pitch();
        double size = Math.hypot(dy, dp);
        double beyond = size > 20 && random.nextDouble() < 0.35 ? 0.02 + 0.03 * random.nextDouble() : 0;
        overYaw = dy * beyond;
        overPitch = dp * beyond;
        if (size > 5) {
            // Ein kleiner Schubs zur Seite ergibt einen Bogen statt einer Linie.
            double side = (random.nextDouble() - 0.5) * Math.min(max, size * 0.1);
            vYaw += -dp / size * side;
            vPitch += dy / size * side;
        }
    }

    /**
     * Zufällige kleine Abweichung.
     *
     * @param side 1 nur nach rechts, -1 nur nach links, 0 egal
     */
    private double[] deviation(int side) {
        double size = Math.min(most, natural.offset.any(random));
        double way = random.nextDouble() * Math.PI * 2;
        double yaw = side == 0 ? Math.cos(way) : side * (0.5 + 0.5 * random.nextDouble());
        return new double[] {yaw * size, Math.sin(way) * size * 0.7};
    }

    // ---------------------------------------------------------------- wandern

    /** Zu Beginn jedes Ticks. */
    void beginTick() {
        turned = 0;
    }

    /**
     * Einmal je Tick nach den Skripten. Während die Figur läuft oder abbaut, wandert der Blick mit
     * natürlichen Bewegungen ein wenig umher, so wie bei einer Hand an der Maus.
     *
     * @param side wohin er dabei am besten ausweicht, siehe {@link #deviation}
     */
    void endTick(boolean mayWander, int side, Keeps keeps) {
        if (used) {
            used = false;
            return;
        }
        moving = false;
        if (!natural.on || !mayWander) {
            drift = 0;
            return;
        }
        if (!reached || !untouched()) {
            // Der Spieler schaut selbst irgendwohin. Von dort aus geht es weiter.
            goalYaw = g.yaw();
            goalPitch = g.pitch();
            offYaw = 0;
            offPitch = 0;
            setYaw = g.yaw();
            setPitch = g.pitch();
            reached = true;
            drift = 0;
            calm = 40;
            return;
        }
        prefer = side;
        if (side != 0 && (drift == 0 ? offYaw : toYaw) * side <= 0) {
            // Von der Linie abgekommen: nicht erst später, sondern gleich gegenlenken.
            drift = 0;
            calm = Math.min(calm, 3);
        }
        if (wander(keeps)) {
            look(goalYaw + offYaw, goalPitch + offPitch);
        }
    }

    /** Verschiebt die Abweichung ein kleines Stück. Liefert true, wenn sich etwas geändert hat. */
    private boolean wander(Keeps keeps) {
        if (drift == 0) {
            if (--calm > 0) {
                return false;
            }
            double[] to = deviation(prefer);
            prefer = 0;
            toYaw = to[0];
            toPitch = to[1];
            drift = (0.1 + 0.4 * random.nextDouble()) * Math.max(1, natural.offset.to() / 2);
        }
        double dy = toYaw - offYaw;
        double dp = toPitch - offPitch;
        double rest = Math.hypot(dy, dp);
        double part = rest <= drift ? 1 : drift / rest;
        double yaw = offYaw + dy * part;
        double pitch = offPitch + dp * part;
        if (keeps != null && !keeps.test(goalYaw + yaw, clamp(goalPitch + pitch))) {
            drift = 0;
            calm = 5;
            return false;
        }
        offYaw = yaw;
        offPitch = pitch;
        if (part >= 1) {
            drift = 0;
            calm = pause();
        }
        return true;
    }

    private int pause() {
        return 15 + random.nextInt(60);
    }
}
