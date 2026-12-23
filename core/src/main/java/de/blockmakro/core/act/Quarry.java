package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Baut einen ganzen Bereich Schicht für Schicht von oben nach unten ab, immer mit dem besten Werkzeug.
 * Blöcke neben Lava und Unerreichbares bleiben stehen, und über einem Abgrund gräbt sich die Figur nicht
 * den Boden unter den Füßen weg.
 */
public final class Quarry extends Job {
    private static final int MAX_SIDE = 64;

    private final int[] min;
    private final int[] max;
    private final List<int[]> open = new ArrayList<>();
    /** Was sich nicht abbauen ließ. Es kommt kein zweites Mal dran. */
    private final Set<List<Integer>> skipped = new HashSet<>();
    private int y;
    private boolean scanned;
    /** Nachrutschender Sand füllt eine Schicht manchmal noch einmal auf. */
    private int rounds;
    private int walks;
    private int[] target;
    private boolean dug;
    private MacroError problem;

    public Quarry(int[] a, int[] b) {
        min = new int[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2])};
        max = new int[] {Math.max(a[0], b[0]), Math.max(a[1], b[1]), Math.max(a[2], b[2])};
        if (max[0] - min[0] >= MAX_SIDE || max[2] - min[2] >= MAX_SIDE) {
            throw new MacroError("Der Bereich ist zu groß. Höchstens 64 x 64 Blöcke gehen auf einmal.",
                    "The area is too large. At most 64 x 64 blocks work at once.");
        }
        y = max[1];
    }

    @Override
    void failed(MacroError e) {
        if (e instanceof GoTo.NoWay) {
            problem = e;
            List.copyOf(open).forEach(this::skip);
        }
    }

    private void skip(int[] p) {
        open.remove(p);
        skipped.add(List.of(p[0], p[1], p[2]));
    }

    @Override
    boolean plan(Ctx c) {
        GameApi g = c.game;
        if (target != null) {
            int[] p = target;
            target = null;
            dug = true;
            go(new Dig(p[0], p[1], p[2]));
            return false;
        }
        if (!scanned) {
            if (y < min[1]) {
                if (!dug && problem != null) {
                    throw problem; // gar nichts erreicht
                }
                return true;
            }
            scan(g);
            scanned = true;
        }
        open.removeIf(p -> !wanted(g, p));
        if (open.isEmpty()) {
            scan(g);
            if (open.isEmpty() || ++rounds > 3) {
                open.clear();
                y--;
                rounds = 0;
                scanned = false;
            }
            return false;
        }
        int[] feet = View.feet(g);
        Comparator<int[]> order = Comparator.comparingDouble(
                p -> View.eyeDistance(g, p[0], p[1], p[2]) + (under(p, feet) ? 100 : 0));
        int[] next = open.stream().filter(p -> Dig.aim(g, p) != null).min(order).orElse(null);
        if (next == null) {
            if (++walks > 3) {
                skip(open.stream().min(order).orElseThrow());
                walks = 0;
            } else {
                go(GoTo.toReach(g, open.stream().sorted(order).toList()));
            }
        } else if (under(next, feet) && deep(g, next)) {
            skip(next);
        } else {
            walks = 0;
            open.remove(next);
            target = next;
            go(x -> Hands.hold(x.game, Hands.bestTool(x.game, next)));
        }
        return false;
    }

    /** Merkt sich alles, was in dieser Schicht noch steht. */
    private void scan(GameApi g) {
        for (int x = min[0]; x <= max[0]; x++) {
            for (int z = min[2]; z <= max[2]; z++) {
                int[] p = {x, y, z};
                if (wanted(g, p) && !skipped.contains(List.of(x, y, z))) {
                    open.add(p);
                }
            }
        }
    }

    private static boolean wanted(GameApi g, int[] p) {
        BlockInfo b = g.block(p[0], p[1], p[2]);
        if (b.empty() || b.hardness() < 0 && !g.creative()) {
            return false;
        }
        for (int[] f : GameApi.FACES) {
            if (g.block(p[0] + f[0], p[1] + f[1], p[2] + f[2]).lava()) {
                return false;
            }
        }
        return true;
    }

    private static boolean under(int[] p, int[] feet) {
        return p[0] == feet[0] && p[2] == feet[2] && p[1] < feet[1];
    }

    /** Ginge es unter diesem Block mehr als drei Blöcke tief hinunter? */
    private static boolean deep(GameApi g, int[] p) {
        for (int down = 1; down <= 3; down++) {
            BlockInfo b = g.block(p[0], p[1] - down, p[2]);
            if (b.lava() || b.harmful()) {
                return true;
            }
            if (!b.passable() || b.water()) {
                return false;
            }
        }
        return true;
    }
}
