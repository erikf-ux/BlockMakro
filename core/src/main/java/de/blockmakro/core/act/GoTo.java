package de.blockmakro.core.act;

import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Head;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Läuft mit Wegsuche zu einem Ziel und weicht dabei Hindernissen aus. */
public final class GoTo implements Task {
    private static final int NODES_PER_TICK = 900;
    private static final int MAX_NODES = 40000;
    /** So viele Blöcke kommen höchstens als Ziel infrage, die nächsten zuerst. */
    private static final int MAX_TARGETS = 150;

    /** Es gibt keinen Weg zum Ziel. */
    static final class NoWay extends MacroError {
        NoWay(String de, String en) {
            super(de, en);
        }
    }

    private final PathFinder.Goal goal;
    private final int maxNodes;
    /** Am Ende genau in die Blockmitte stellen? Sonst rutscht die Figur mit Schwung noch etwas weiter. */
    private final boolean exact;
    private PathFinder finder;
    private List<PathFinder.Node> path;
    private boolean partial;
    private int at;
    private int stuck;
    private int plans;
    private double best = Double.MAX_VALUE;
    private double yaw = Double.NaN;
    private Walk.Straight end;

    private GoTo(PathFinder.Goal goal, boolean exact, int maxNodes) {
        this.goal = goal;
        this.exact = exact;
        this.maxNodes = maxNodes;
    }

    public static Task position(int x, int y, int z) {
        return new GoTo(PathFinder.exactly(x, y, z), true, MAX_NODES);
    }

    /** Läuft auf oder direkt neben diesen Block. */
    static Task beside(int[] p) {
        return new GoTo(PathFinder.near(p[0] + 0.5, p[1], p[2] + 0.5, 1.2), false, MAX_NODES);
    }

    /** Läuft direkt neben eine dieser Stellen, aber nicht hinein. Sie sind nach Entfernung sortiert. */
    static Task aside(List<int[]> targets) {
        return new GoTo(PathFinder.aside(targets.subList(0, Math.min(MAX_TARGETS, targets.size()))), true, MAX_NODES);
    }

    /** Läuft in dieses Rechteck, mit den Füßen auf dieser Höhe. */
    static Task onto(int[] min, int[] max, int feet) {
        return new GoTo(PathFinder.onto(min, max, feet), true, MAX_NODES);
    }

    /** So weit weg darf ein Block nach dem Hinlaufen noch sein. */
    static double reach(GameApi g) {
        return Math.min(4.2, g.reach() - 0.3);
    }

    /** Läuft so weit, bis einer dieser Blöcke in Reichweite ist. Sie sind nach Entfernung sortiert. */
    static Task toReach(GameApi g, List<int[]> targets) {
        return new GoTo(PathFinder.reach(targets.subList(0, Math.min(MAX_TARGETS, targets.size())), reach(g)), false, MAX_NODES);
    }

    @Override
    public boolean tick(Ctx c) {
        GameApi g = c.game;
        if (end != null) {
            return end.tick(g, c.engine);
        }
        if (path == null && !plan(g, c.engine)) {
            return false;
        }
        if (at >= path.size()) {
            if (partial) {
                path = null;
                finder = null;
                return false;
            }
            if (!exact) {
                return true;
            }
            PathFinder.Node last = path.get(path.size() - 1);
            end = new Walk.Straight(last.x + 0.5 + Walk.stray(c.engine), last.z + 0.5 + Walk.stray(c.engine), Walk.STOP);
            return false;
        }
        follow(g, c.engine);
        return false;
    }

    private boolean plan(GameApi g, Engine e) {
        if (finder == null) {
            if (!g.onGround() && !g.inWater()) {
                return false; // erst landen
            }
            if (++plans > 12) {
                throw new NoWay("Ich komme auf diesem Weg nicht weiter.", "I am stuck on this path.");
            }
            finder = new PathFinder(g, goal, maxNodes);
        }
        if (g.inWater()) {
            e.hold(Key.JUMP); // beim Nachdenken nicht untergehen
        }
        if (!finder.work(NODES_PER_TICK)) {
            return false;
        }
        path = finder.path();
        partial = !finder.complete();
        if (path == null) {
            throw new NoWay("Ich finde keinen Weg dorthin.", "I cannot find a way there.");
        }
        at = 1;
        stuck = 0;
        best = Double.MAX_VALUE;
        return true;
    }

    private void follow(GameApi g, Engine e) {
        PathFinder.Node n = path.get(at);
        double dx = n.x + 0.5 - g.x();
        double dz = n.z + 0.5 - g.z();
        double climb = n.feet - g.y();
        double distance = Math.hypot(dx, dz);
        boolean last = at == path.size() - 1;
        if (distance < (last ? 0.3 : 0.42) && (Math.abs(climb) < 0.7 || g.inWater())) {
            at++;
            stuck = 0;
            best = Double.MAX_VALUE;
            return;
        }
        // Auf gerader Strecke weiter vorausschauen, dann läuft die Figur ruhiger.
        PathFinder.Node ahead = path.get(straightEnd());
        if (Double.isNaN(yaw) || distance >= 0.15 || ahead != n) {
            yaw = Math.toDegrees(Math.atan2(-(ahead.x + 0.5 - g.x()), ahead.z + 0.5 - g.z()));
        }
        e.head.steer(yaw, 12);
        double off = Math.abs(Head.wrap(yaw - g.yaw()));
        if (off < e.head.aside()) {
            e.hold(Key.FORWARD);
        }
        if (distance < best - 0.05) {
            best = distance;
            stuck = 0;
        } else if (off < e.head.aside() && ++stuck > 45) {
            path = null;
            finder = null;
            return;
        }
        if (g.inWater() || climb > 0.6 && distance < 1.35 && g.onGround() && off < 30) {
            e.hold(Key.JUMP);
        }
    }

    /** Letzter Wegpunkt, der noch auf derselben geraden, ebenen Linie liegt. */
    private int straightEnd() {
        int i = at;
        PathFinder.Node a = path.get(at - 1);
        PathFinder.Node b = path.get(at);
        while (i + 1 < path.size() && i - at < 6) {
            PathFinder.Node c = path.get(i);
            PathFinder.Node d = path.get(i + 1);
            if (d.x - c.x != b.x - a.x || d.z - c.z != b.z - a.z || Math.abs(d.feet - c.feet) > 0.6) {
                break;
            }
            i++;
        }
        return i;
    }

    // ---------------------------------------------------------------- Blöcke und Mobs suchen

    /** Sucht passende Blöcke im Umkreis, nächste zuerst. */
    static final class Search {
        private final String pattern;
        private final int radius;
        private final int height;
        private final int[] center;
        private int index;
        final List<int[]> found = new ArrayList<>();

        Search(GameApi g, String pattern, double radius) {
            this.pattern = pattern;
            this.radius = (int) Math.max(1, Math.min(32, Math.round(radius)));
            this.height = Math.min(this.radius, 12);
            this.center = View.feet(g);
        }

        /** Prüft höchstens so viele Blöcke. Liefert true, wenn alles abgesucht ist. */
        boolean work(GameApi g, int count) {
            int width = radius * 2 + 1;
            int total = width * width * (height * 2 + 1);
            for (; index < total && count > 0; index++, count--) {
                int x = center[0] - radius + index % width;
                int z = center[2] - radius + index / width % width;
                int y = center[1] - height + index / width / width;
                if (!g.block(x, y, z).air() && g.fits(pattern, x, y, z)) {
                    found.add(new int[] {x, y, z});
                }
            }
            if (index < total) {
                return false;
            }
            found.sort(Comparator.comparingDouble(p -> Math.hypot(Math.hypot(p[0] - center[0], p[2] - center[2]),
                    p[1] - center[1])));
            return true;
        }
    }

    public static boolean isNear(GameApi g, String pattern, double radius) {
        Search s = new Search(g, pattern, Math.min(16, radius));
        s.work(g, Integer.MAX_VALUE);
        return !s.found.isEmpty();
    }

    /** Läuft zum nächsten passenden Block. Mit {@code dig} baut er ihn auch ab. */
    public static Task block(String pattern, double radius, boolean dig) {
        return new Task() {
            private Search search;
            private Task walk;
            private Dig digging;
            private double[] look;
            private boolean arrived;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                if (digging != null) {
                    return digging.tick(c);
                }
                if (search == null) {
                    search = new Search(g, pattern, radius);
                }
                if (walk == null) {
                    if (!search.work(g, 5000)) {
                        return false;
                    }
                    if (search.found.isEmpty()) {
                        throw new MacroError(Txt.of("Nicht in der Nähe gefunden: {0}", "Not found nearby: {0}")
                                .with(Hands.label(g, pattern)));
                    }
                    if (reachable(g) != null) {
                        arrived = true;
                    }
                    walk = toReach(g, search.found);
                }
                try {
                    if (!arrived && !walk.tick(c)) {
                        return false;
                    }
                } catch (NoWay e) {
                    throw new MacroError(Txt.of("In der Nähe, aber nicht erreichbar: {0}", "Nearby, but out of reach: {0}")
                            .with(Hands.label(g, pattern)));
                }
                arrived = true;
                int[] p = reachable(g);
                if (!dig) {
                    if (p != null && look == null) {
                        look = Dig.aim(c.engine, p);
                    }
                    return look == null || View.aim(c.engine, look);
                }
                if (p == null) {
                    p = closest(g);
                }
                digging = new Dig(p[0], p[1], p[2]);
                return false;
            }

            private int[] reachable(GameApi g) {
                return search.found.stream().filter(p -> Dig.aim(g, p) != null)
                        .min(Comparator.comparingDouble(p -> View.eyeDistance(g, p[0], p[1], p[2]))).orElse(null);
            }

            private int[] closest(GameApi g) {
                return search.found.stream()
                        .min(Comparator.comparingDouble(p -> View.eyeDistance(g, p[0], p[1], p[2]))).orElseThrow();
            }

            @Override
            public void end(Ctx c) {
                c.game.stopMining();
            }
        };
    }

    /** Drei Mal so weit außen herum reicht. Mehr würde bei jedem unerreichbaren Ziel lange aufhalten. */
    private static int nodes(double radius) {
        return (int) Math.min(MAX_NODES, 1500 + 30 * radius * radius);
    }

    /** Läuft zum nächsten Mob und folgt ihm, wenn er weitergeht. Unerreichbare werden übersprungen. */
    public static Task mob(String pattern, double radius) {
        return pattern.equals("#item") ? collect(radius, 1) : mob(m -> m.matches(pattern), radius);
    }

    static Task mob(Predicate<Mob> who, double radius) {
        return new Task() {
            private final Set<Object> unreachable = new HashSet<>();
            private GoTo walk;
            private double px;
            private double pz;
            private int ticks;
            private int rounds;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                Mob m = nearest(g);
                if (m == null || Math.hypot(m.x() - g.x(), m.z() - g.z()) <= 2 && Math.abs(m.y() - g.y()) < 2) {
                    return true;
                }
                if (walk == null || Math.hypot(m.x() - px, m.z() - pz) > 1.5) {
                    px = m.x();
                    pz = m.z();
                    walk = new GoTo(PathFinder.near(px, m.y(), pz, 1.8), false, nodes(radius));
                }
                try {
                    if (walk.tick(c)) {
                        if (++rounds > 3) {
                            return true;
                        }
                        walk = null;
                    }
                } catch (NoWay e) {
                    unreachable.add(m.handle());
                    walk = null;
                    if (nearest(g) == null) {
                        throw e;
                    }
                }
                return ++ticks > 20 * 60;
            }

            private Mob nearest(GameApi g) {
                for (Mob m : g.mobs(radius)) {
                    if (who.test(m) && !unreachable.contains(m.handle())) {
                        return m;
                    }
                }
                return null;
            }
        };
    }

    /** Sammelt so viele Items vom Boden ein, das nächste zuerst. Unerreichbare, etwa oben im Laub, bleiben liegen. */
    public static Task collect(double radius, int max) {
        return new Task() {
            private final Set<Object> unreachable = new HashSet<>();
            private Object goal;
            private GoTo walk;
            private double px;
            private double pz;
            private boolean arrived;
            private int waited;
            private int ticks;
            private int count;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                Mob m = null;
                Mob nearest = null;
                for (Mob o : g.mobs(radius + 4)) {
                    if (o.type() != Mob.Type.ITEM) {
                        continue;
                    }
                    if (o.handle().equals(goal)) {
                        m = o;
                    } else if (nearest == null && o.distance() <= radius && !unreachable.contains(o.handle())) {
                        nearest = o;
                    }
                }
                if (m == null) {
                    // Das Ziel ist weg, also eingesammelt. Weiter mit dem nächsten.
                    if (goal != null && ++count >= max || nearest == null) {
                        return true;
                    }
                    m = nearest;
                    goal = m.handle();
                    walk = null;
                    arrived = false;
                    waited = 0;
                    ticks = 0;
                }
                if (arrived || Math.hypot(m.x() - g.x(), m.z() - g.z()) <= 0.7 && Math.abs(m.y() - g.y()) < 2) {
                    return ++waited > 45; // Selbst Weggeworfenes ist nach zwei Sekunden aufgehoben, sonst ist kein Platz.
                }
                if (walk == null || Math.hypot(m.x() - px, m.z() - pz) > 1.5) {
                    px = m.x();
                    pz = m.z();
                    walk = new GoTo(PathFinder.near(px, m.y(), pz, 0.75), false, nodes(radius));
                }
                try {
                    arrived = walk.tick(c);
                } catch (NoWay e) {
                    unreachable.add(goal);
                    goal = null;
                }
                return ++ticks > 20 * 60;
            }
        };
    }
}
