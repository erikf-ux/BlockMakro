package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import java.util.HashMap;
import java.util.Map;

/**
 * Geht reihum zu allen passenden Mobs und klickt jeden einmal rechts, zum Beispiel zum Füttern, Scheren
 * oder Melken. Unerreichbare werden ausgelassen.
 */
public final class Herd extends Job {
    /** So oft läuft die Figur zu einem Mob oder klickt daneben, bevor sie ihn auslässt. */
    private static final int TRIES = 6;

    private final String mob;
    private final double radius;
    private final String item;
    /** Versuche je Mob. Wer dran war, ist fertig. */
    private final Map<Object, Integer> tries = new HashMap<>();
    private double[] start;
    private Object goal;
    private boolean used;

    public Herd(String mob, double radius, String item) {
        this.mob = mob;
        this.radius = radius;
        this.item = item;
    }

    @Override
    void failed(MacroError e) {
        tries.put(goal, TRIES);
    }

    /** Der Umkreis zählt ab dem Startpunkt, sonst liefe die Figur einer Herde immer weiter hinterher. */
    private boolean near(Mob m) {
        return Math.hypot(m.x() - start[0], m.z() - start[1]) <= radius;
    }

    private boolean open(Mob m) {
        return m.matches(mob) && m.type() != Mob.Type.PLAYER && near(m) && tries.getOrDefault(m.handle(), 0) < TRIES;
    }

    @Override
    boolean plan(Ctx c) {
        GameApi g = c.game;
        if (start == null) {
            start = new double[] {g.x(), g.z()};
        }
        Mob next = Use.nearest(g, this::open, radius * 2 + 8);
        if (next == null || used && Hands.count(g, item) == 0) {
            return true;
        }
        if (!Hands.holdItem(g, item)) {
            return false;
        }
        goal = next.handle();
        tries.merge(goal, 1, Integer::sum);
        if (Math.hypot(next.x() - g.x(), next.z() - g.z()) > 2.2 || Math.abs(next.y() - g.y()) >= 2) {
            Object who = goal;
            go(GoTo.mob(m -> m.handle().equals(who) && near(m), radius * 2 + 8));
        } else {
            go(Use.mob(this::open, 4, Use.With.USE, m -> {
                tries.put(m.handle(), TRIES);
                used = true;
            }));
        }
        return false;
    }
}
