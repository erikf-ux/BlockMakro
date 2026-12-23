package de.blockmakro.core.act;

import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Hit;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/**
 * Schaut einen Block an und baut ihn ab, mit der normalen Abbauzeit des Werkzeugs.
 * Gras, Laub oder Blumen, die davor im Weg sind, werden mit abgebaut.
 */
public final class Dig implements Task {
    /** Stellen im Block, die der Reihe nach angeschaut werden: Mitte, unten, dann die sechs Seiten. */
    private static final double[][] POINTS = {{0.5, 0.5, 0.5}, {0.5, 0.06, 0.5}, {0.5, 0.97, 0.5}, {0.5, 0.03, 0.5},
        {0.03, 0.5, 0.5}, {0.97, 0.5, 0.5}, {0.5, 0.5, 0.03}, {0.5, 0.5, 0.97},
        {0.1, 0.9, 0.1}, {0.9, 0.9, 0.1}, {0.1, 0.9, 0.9}, {0.9, 0.9, 0.9}};
    /** Selbst Obsidian von Hand dauert nur gut vier Minuten. */
    private static final int LIMIT = 20 * 300;

    private final String where;
    private int[] pos;
    private String id;
    private double[] aim;
    private int ticks;
    private int idle;
    private Dig inTheWay;
    private int cleared;

    public Dig(String where) {
        this.where = where;
    }

    public Dig(int x, int y, int z) {
        this.where = null;
        this.pos = new int[] {x, y, z};
    }

    @Override
    public boolean tick(Ctx c) {
        GameApi g = c.game;
        if (pos == null) {
            pos = View.spot(g, where);
            if (pos == null) {
                return true;
            }
        }
        BlockInfo b = g.block(pos[0], pos[1], pos[2]);
        if (id == null) {
            if (b.empty()) {
                return true;
            }
            if (b.hardness() < 0 && !g.creative()) {
                throw new MacroError(Txt.of("Lässt sich nicht abbauen: {0}", "Cannot be mined: {0}").with(g.name(b.id())));
            }
            id = b.id();
        } else if (!b.id().equals(id)) {
            return true;
        }
        if (++ticks > LIMIT) {
            throw new MacroError("Das Abbauen dauert zu lange. Hast du das richtige Werkzeug?",
                    "Mining takes too long. Do you have the right tool?");
        }
        if (inTheWay != null) {
            if (!inTheWay.tick(c)) {
                return false;
            }
            inTheWay = null;
            aim = null;
        }
        Hit hit = g.target();
        if (hit != null && hit.at(pos[0], pos[1], pos[2])) {
            idle = 0;
            c.engine.mine();
            if (!g.block(pos[0], pos[1], pos[2]).id().equals(id)) {
                return true;
            }
            // Natürlich dreht sich die Figur noch zu Ende, statt am Rand des Blocks stehen zu bleiben.
            if (c.engine.natural.on && aim != null && View.aim(c.engine, aim)) {
                aim = null;
            }
            return false;
        }
        if (aim == null || idle % 10 == 9) {
            aim = aim(c.engine, pos);
        }
        if (aim == null) {
            clearTheWay(g);
            return false;
        }
        if (View.aim(c.engine, aim) && ++idle > 60) {
            throw new MacroError("Etwas steht zwischen dir und dem Block.", "Something is between you and the block.");
        }
        return false;
    }

    private void clearTheWay(GameApi g) {
        if (View.eyeDistance(g, pos[0], pos[1], pos[2]) > g.reach()) {
            throw View.tooFar();
        }
        Hit h = g.ray(pos[0] + 0.5, pos[1] + 0.5, pos[2] + 0.5);
        if (h != null && h.isBlock() && cleared++ < 8) {
            BlockInfo b = g.block(h.x(), h.y(), h.z());
            if (b.hardness() >= 0 && b.hardness() <= 0.3) {
                inTheWay = new Dig(h.x(), h.y(), h.z());
                return;
            }
        }
        throw new MacroError("Der Block ist verdeckt, du kannst ihn von hier nicht sehen.",
                "The block is hidden, you cannot see it from here.");
    }

    /** Stelle, die man anschauen muss, um den Block zu treffen, oder null. */
    static double[] aim(GameApi g, int[] p) {
        if (View.eyeDistance(g, p[0], p[1], p[2]) > g.reach() + 0.01) {
            return null;
        }
        for (double[] q : POINTS) {
            double[] at = {p[0] + q[0], p[1] + q[1], p[2] + q[2]};
            Hit h = g.ray(at[0], at[1], at[2]);
            if (h != null && h.at(p[0], p[1], p[2])) {
                return at;
            }
        }
        return null;
    }

    /** Wie oben, mit natürlichen Bewegungen aber jedes Mal eine andere sichtbare Stelle. */
    static double[] aim(Engine e, int[] p) {
        double[] exact = aim(e.game, p);
        for (int i = 0; i < 8 && exact != null && e.natural.on; i++) {
            double[] at = {p[0] + any(e), p[1] + any(e), p[2] + any(e)};
            Hit h = e.game.ray(at[0], at[1], at[2]);
            if (h != null && h.at(p[0], p[1], p[2])) {
                return at;
            }
        }
        return exact;
    }

    private static double any(Engine e) {
        return 0.15 + 0.7 * e.random.nextDouble();
    }

    @Override
    public void end(Ctx c) {
        c.game.stopMining();
    }
}
