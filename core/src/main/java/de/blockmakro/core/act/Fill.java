package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Füllt einen Bereich Schicht für Schicht von unten nach oben, zum Beispiel für einen Boden, eine Mauer oder
 * ein Loch. Was dort schon steht, bleibt.
 *
 * <p>In jeder Schicht kommt die Stelle zuletzt dran, auf der die Figur steht: Sie springt und setzt den Block
 * unter sich. So wächst sie mit nach oben und braucht kein Gerüst. Über einem Abgrund baut sie schleichend
 * vom Rand aus weiter.
 */
public final class Fill extends Job {
    private static final int MAX_SIDE = 64;
    /** So oft kommt eine Stelle dran. Sand über einem Abgrund fiele sonst endlos hinunter. */
    private static final int TRIES = 3;

    private final int[] min;
    private final int[] max;
    private final String item;
    private final List<int[]> open = new ArrayList<>();
    private final Map<List<Integer>, Integer> tries = new HashMap<>();
    /** Was von hier aus nicht ging, zum Beispiel weil eine Kante im Weg ist. Erst woanders lohnt ein neuer Versuch. */
    private final Set<int[]> hidden = new HashSet<>();
    private int[] goal;
    private int y;
    private boolean scanned;
    private boolean climbing;
    private boolean centered;
    private int walks;
    private boolean built;
    private int misses;
    private MacroError problem;

    public Fill(int[] a, int[] b, String item) {
        min = new int[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2])};
        max = new int[] {Math.max(a[0], b[0]), Math.max(a[1], b[1]), Math.max(a[2], b[2])};
        if (max[0] - min[0] >= MAX_SIDE || max[1] - min[1] >= MAX_SIDE || max[2] - min[2] >= MAX_SIDE) {
            throw new MacroError("Der Bereich ist zu groß. Höchstens 64 Blöcke je Richtung gehen auf einmal.",
                    "The area is too large. At most 64 blocks in each direction work at once.");
        }
        this.item = item;
        y = min[1];
    }

    @Override
    void failed(MacroError e) {
        if (goal != null) {
            hidden.add(goal);
            if (!built && ++misses >= 5) {
                throw e; // mit diesem Item geht hier wohl gar nichts
            }
        } else if (!climbing) {
            problem = e;
            open.clear(); // den Rest dieser Schicht erreicht die Figur nicht
        }
    }

    @Override
    boolean plan(Ctx c) {
        GameApi g = c.game;
        if (!g.onGround() && !g.inWater()) {
            return false;
        }
        climbing = false;
        built |= goal != null && !free(g, goal);
        if (!scanned) {
            if (y > max[1]) {
                if (!built && problem != null) {
                    throw problem;
                }
                return true;
            }
            for (int x = min[0]; x <= max[0]; x++) {
                for (int z = min[2]; z <= max[2]; z++) {
                    open.add(new int[] {x, y, z});
                }
            }
            scanned = true;
            if (y > min[1] && y < max[1]) {
                // Rechtzeitig auf die fertige Schicht steigen. Von unten käme die Figur bald nicht mehr heran.
                climbing = true;
                walk(GoTo.onto(min, max, y));
                return false;
            }
        }
        open.removeIf(p -> !free(g, p) || tries.getOrDefault(List.of(p[0], p[1], p[2]), 0) >= TRIES);
        if (open.isEmpty()) {
            y++;
            scanned = false;
            walks = 0;
            return false;
        }
        if (!Hands.holdItem(g, item)) {
            return false;
        }
        List<int[]> others = open.stream().filter(p -> !inside(g, p)).toList();
        Comparator<int[]> distance = Comparator.comparingDouble(p -> View.eyeDistance(g, p[0], p[1], p[2]));
        // Das Entfernteste zuerst, sonst verdecken die neuen Blöcke den Boden dahinter.
        int[] next = others.stream().filter(p -> !hidden.contains(p) && View.eyeDistance(g, p[0], p[1], p[2]) <= GoTo.reach(g))
                .sorted(distance.reversed()).filter(p -> Use.canPlace(g, p)).findFirst().orElse(null);
        if (next != null) {
            build(next, Use.placeAt(item, next[0], next[1], next[2]));
        } else if (others.isEmpty()) {
            above(g, open.stream().min(Comparator.comparingDouble(
                    p -> Math.hypot(p[0] + 0.5 - g.x(), p[2] + 0.5 - g.z()))).orElseThrow());
        } else if (!overTheEdge(g, others)) {
            if (++walks > 3) {
                int[] near = others.stream().min(distance).orElseThrow();
                tries.put(List.of(near[0], near[1], near[2]), TRIES);
                walks = 0;
            } else {
                walk(GoTo.aside(others.stream().sorted(distance).toList()));
            }
        }
        return false;
    }

    private void build(int[] p, Task task) {
        tries.merge(List.of(p[0], p[1], p[2]), 1, Integer::sum);
        goal = p;
        walks = 0;
        centered = false;
        go(task);
    }

    private void walk(Task task) {
        goal = null;
        hidden.clear();
        go(task);
    }

    /** Nur noch die Stellen sind frei, in denen die Figur selbst steht. Die nächste davon ist {@code p}. */
    private void above(GameApi g, int[] p) {
        int[] feet = View.feet(g);
        if (!centered) {
            centered = true;
            walk(Walk.to(p[0] + 0.5, p[2] + 0.5));
        } else if (Arrays.equals(p, feet) && g.block(p[0], p[1] + 2, p[2]).passable()) {
            build(p, Build.pillar(1, item));
        } else {
            // Kein Platz zum Springen: hinausgehen und von dort bauen.
            for (int[] o : open) {
                tries.merge(List.of(o[0], o[1], o[2]), 1, Integer::sum);
            }
            walk(GoTo.aside(List.copyOf(open)));
        }
    }

    /** Baut an die Seite des Blocks unter den Füßen, wenn dort eine Stelle ohne Halt liegt. */
    private boolean overTheEdge(GameApi g, List<int[]> cells) {
        int[] feet = View.feet(g);
        if (g.block(feet[0], feet[1] - 1, feet[2]).passable()) {
            return false;
        }
        for (int d = 0; d < 4; d++) {
            for (int[] p : cells) {
                if (p[0] == feet[0] + View.DX[d] && p[1] == feet[1] - 1 && p[2] == feet[2] + View.DZ[d]
                        && g.block(p[0], p[1] + 1, p[2]).passable() && g.block(p[0], p[1] + 2, p[2]).passable()) {
                    build(p, Build.bridge(d, 1, item));
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean free(GameApi g, int[] p) {
        BlockInfo b = g.block(p[0], p[1], p[2]);
        return b.replaceable() && !b.lava();
    }

    /** Steht die Figur ganz oder teilweise in dieser Stelle? */
    private static boolean inside(GameApi g, int[] p) {
        double half = 0.31;
        return g.x() + half > p[0] && g.x() - half < p[0] + 1 && g.z() + half > p[2] && g.z() - half < p[2] + 1
                && g.y() + 1.8 > p[1] && g.y() < p[1] + 1;
    }
}
