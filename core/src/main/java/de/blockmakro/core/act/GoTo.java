package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Läuft mit Wegsuche zu einem Ziel und weicht dabei Hindernissen aus. */
public final class GoTo implements Task {
    private static final int NODES_PER_TICK = 900;
    private static final int MAX_NODES = 40000;

    private final PathFinder.Goal goal;
    /** Am Ende genau in die Blockmitte stellen? */
    private final boolean exact;
    private PathFinder finder;
    private List<PathFinder.Node> path;
    private boolean partial;
    private int at;
    private int stuck;
    private int plans;
    private double best = Double.MAX_VALUE;
    private Walk.Straight end;

    private GoTo(PathFinder.Goal goal, boolean exact) {
        this.goal = goal;
        this.exact = exact;
    }

    public static Task position(int x, int y, int z) {
        return new GoTo(PathFinder.exactly(x, y, z), true);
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
            end = new Walk.Straight(last.x + 0.5, last.z + 0.5, 0.15);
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
                throw new MacroError("Ich komme auf diesem Weg nicht weiter.", "I am stuck on this path.");
            }
            finder = new PathFinder(g, goal, MAX_NODES);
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
            throw new MacroError("Ich finde keinen Weg dorthin.", "I cannot find a way there.");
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
        if (distance < best - 0.05) {
            best = distance;
            stuck = 0;
        } else if (++stuck > 45) {
            path = null;
            finder = null;
            return;
        }
        // Auf gerader Strecke weiter vorausschauen, dann läuft die Figur ruhiger.
        PathFinder.Node ahead = path.get(straightEnd());
        double yaw = distance < 0.15 && ahead == n ? g.yaw()
                : Math.toDegrees(Math.atan2(-(ahead.x + 0.5 - g.x()), ahead.z + 0.5 - g.z()));
        View.turn(g, yaw, 12);
        double off = Math.abs(View.wrap(yaw - g.yaw()));
        if (off < 45) {
            e.hold(Key.FORWARD);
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
        private final List<int[]> found = new ArrayList<>();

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
                BlockInfo b = g.block(x, y, z);
                if (!b.air() && Ids.matches(pattern, b.id())) {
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
                    List<int[]> nearest = search.found.subList(0, Math.min(40, search.found.size()));
                    walk = new GoTo(PathFinder.reach(nearest, Math.min(4.2, g.reach() - 0.3)), false);
                }
                if (!arrived && !walk.tick(c)) {
                    return false;
                }
                arrived = true;
                int[] p = reachable(g);
                if (!dig) {
                    return p == null || View.turnTo(g, new double[] {p[0] + 0.5, p[1] + 0.5, p[2] + 0.5});
                }
                if (p == null) {
                    p = closest(g);
                }
                digging = new Dig(p[0], p[1], p[2]);
                return false;
            }

            private int[] reachable(GameApi g) {
                return search.found.stream().limit(40).filter(p -> Dig.aim(g, p) != null)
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

    /** Läuft zum nächsten Mob oder Item und folgt ihm, wenn er weitergeht. */
    public static Task mob(String pattern, double radius) {
        return new Task() {
            private GoTo walk;
            private double px;
            private double pz;
            private int ticks;
            private int rounds;

            @Override
            public boolean tick(Ctx c) {
                GameApi g = c.game;
                Mob m = Use.nearest(g, pattern, radius);
                if (m == null) {
                    return true;
                }
                boolean item = m.type() == Mob.Type.ITEM;
                if (Math.hypot(m.x() - g.x(), m.z() - g.z()) <= (item ? 0.7 : 2) && Math.abs(m.y() - g.y()) < 2) {
                    return !item || ++ticks > 15; // Items brauchen einen Moment zum Einsammeln
                }
                if (walk == null || Math.hypot(m.x() - px, m.z() - pz) > 1.5) {
                    px = m.x();
                    pz = m.z();
                    walk = new GoTo(PathFinder.near(px, m.y(), pz, item ? 0.75 : 1.8), false);
                }
                if (walk.tick(c)) {
                    if (item || ++rounds > 3) {
                        return true;
                    }
                    walk = null;
                }
                return ++ticks > 20 * 60;
            }
        };
    }
}
