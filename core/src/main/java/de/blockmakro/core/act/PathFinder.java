package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Wegsuche (A*) zu Fuß: geradeaus, schräg, einen Block hoch, bis zu drei Blöcke hinunter und
 * durch flaches Wasser. Lava und andere Gefahren werden gemieden. Die Suche läuft in Häppchen
 * über mehrere Ticks, damit das Spiel flüssig bleibt.
 */
public final class PathFinder {
    private static final double EYE = 1.62;
    private static final double SQRT2 = Math.sqrt(2);

    /** Ein Ort zum Stehen. {@code feet} ist die genaue Höhe der Füße. */
    public static final class Node {
        public final int x;
        public final int y;
        public final int z;
        public final double feet;
        private Node from;
        private double cost = Double.MAX_VALUE;
        private double total;
        private double rest;
        private boolean closed;

        Node(int x, int y, int z, double feet) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.feet = feet;
        }
    }

    /** Wohin es gehen soll. */
    public interface Goal {
        boolean reached(PathFinder finder, Node n);

        /** Geschätzter Restweg, nie größer als der echte. */
        double rest(int x, int y, int z);
    }

    private record Entry(Node node, double total) implements Comparable<Entry> {
        @Override
        public int compareTo(Entry o) {
            return Double.compare(total, o.total);
        }
    }

    private final GameApi game;
    private final Goal goal;
    private final int maxNodes;
    private final Map<Long, Node> nodes = new HashMap<>();
    private final Map<Long, BlockInfo> blocks = new HashMap<>();
    private final PriorityQueue<Entry> open = new PriorityQueue<>();
    private Node best;
    private Node startNode;
    private int visited;
    private List<Node> path;
    private boolean complete;
    private boolean finished;

    public PathFinder(GameApi game, Goal goal, int maxNodes) {
        this.game = game;
        this.goal = goal;
        this.maxNodes = maxNodes;
        startNode = findStart();
        if (startNode == null) {
            finished = true;
            return;
        }
        startNode.cost = 0;
        startNode.rest = goal.rest(startNode.x, startNode.y, startNode.z);
        startNode.total = startNode.rest;
        best = startNode;
        open.add(new Entry(startNode, startNode.total));
    }

    /** Gefundener Weg mit Start und Ziel, null wenn es keinen gibt. */
    public List<Node> path() {
        return path;
    }

    /** Führt der Weg bis ans Ziel oder nur ein Stück in die richtige Richtung? */
    public boolean complete() {
        return complete;
    }

    /** Sucht ein Stück weiter. Liefert true, wenn die Suche beendet ist. */
    public boolean work(int steps) {
        while (!finished && steps-- > 0) {
            Entry e = open.poll();
            if (e == null || visited >= maxNodes) {
                finish(best);
                break;
            }
            Node n = e.node;
            if (n.closed || e.total > n.total + 1e-9) {
                continue;
            }
            n.closed = true;
            visited++;
            if (goal.reached(this, n)) {
                complete = true;
                finish(n);
                break;
            }
            if (n.rest < best.rest) {
                best = n;
            }
            expand(n);
        }
        return finished;
    }

    private void finish(Node end) {
        finished = true;
        // Ein unvollständiger Weg lohnt sich nur, wenn er deutlich näher ans Ziel führt.
        if (!complete && startNode.rest - end.rest < 3) {
            return;
        }
        path = new ArrayList<>();
        for (Node n = end; n != null; n = n.from) {
            path.add(n);
        }
        Collections.reverse(path);
    }

    private Node findStart() {
        int[] f = View.feet(game);
        Node found = null;
        double nearest = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy >= -1; dy--) {
                    double feet = floor(f[0] + dx, f[1] + dy, f[2] + dz);
                    if (Double.isNaN(feet) || Math.abs(feet - game.y()) > 1.1) {
                        continue;
                    }
                    double d = Math.hypot(f[0] + dx + 0.5 - game.x(), f[2] + dz + 0.5 - game.z())
                            + Math.abs(feet - game.y());
                    if (d < nearest && (dx == 0 && dz == 0 || d < 1.6)) {
                        nearest = d;
                        found = node(f[0] + dx, f[1] + dy, f[2] + dz, feet);
                    }
                }
            }
        }
        return found;
    }

    private void expand(Node n) {
        boolean highJump = at(n.x, n.y + 2, n.z).passable();
        boolean[] free = new boolean[4];
        for (int d = 0; d < 4; d++) {
            int x = n.x + View.DX[d];
            int z = n.z + View.DZ[d];
            free[d] = body(x, n.y, z);
            boolean level = false;
            double feet = floor(x, n.y, z);
            if (!Double.isNaN(feet) && feet - n.feet <= 1.2) {
                level = true;
                go(n, x, n.y, z, feet, 1 + (feet - n.feet > 0.6 ? 1 : 0));
            }
            if (highJump) {
                double up = floor(x, n.y + 1, z);
                if (!Double.isNaN(up) && up - n.feet <= 1.2) {
                    go(n, x, n.y + 1, z, up, up - n.feet > 0.6 ? 2.2 : 1);
                }
            }
            if (!level && free[d]) {
                for (int down = 1; down <= 3; down++) {
                    double low = floor(x, n.y - down, z);
                    if (!Double.isNaN(low)) {
                        go(n, x, n.y - down, z, low, 1 + down * 0.4);
                        break;
                    }
                    if (!at(x, n.y - down, z).passable()) {
                        break;
                    }
                }
            }
        }
        for (int d = 0; d < 4; d++) {
            int e = (d + 1) % 4;
            if (free[d] && free[e]) {
                int x = n.x + View.DX[d] + View.DX[e];
                int z = n.z + View.DZ[d] + View.DZ[e];
                double feet = floor(x, n.y, z);
                if (!Double.isNaN(feet) && Math.abs(feet - n.feet) <= 0.6) {
                    go(n, x, n.y, z, feet, SQRT2);
                }
            }
        }
    }

    private void go(Node from, int x, int y, int z, double feet, double cost) {
        Node to = node(x, y, z, feet);
        if (to.closed) {
            return;
        }
        if (at(x, y, z).water()) {
            cost *= 2.5;
        }
        for (int d = 0; d < 4; d++) {
            if (danger(x + View.DX[d], y, z + View.DZ[d]) || danger(x + View.DX[d], y - 1, z + View.DZ[d])) {
                cost += 4;
                break;
            }
        }
        double sum = from.cost + cost;
        if (sum < to.cost - 1e-9) {
            if (to.from == null) {
                to.rest = goal.rest(x, y, z);
            }
            to.cost = sum;
            to.from = from;
            to.total = sum + to.rest;
            open.add(new Entry(to, to.total));
        }
    }

    private Node node(int x, int y, int z, double feet) {
        return nodes.computeIfAbsent(key(x, y, z), k -> new Node(x, y, z, feet));
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    BlockInfo at(int x, int y, int z) {
        return blocks.computeIfAbsent(key(x, y, z), k -> game.block(x, y, z));
    }

    private boolean danger(int x, int y, int z) {
        BlockInfo b = at(x, y, z);
        return b.lava() || b.harmful();
    }

    /** Passt die Figur auf dieser Höhe durch? */
    private boolean body(int x, int y, int z) {
        BlockInfo low = at(x, y, z);
        BlockInfo high = at(x, y + 1, z);
        return low.passable() && high.passable() && low.loaded() && !danger(x, y, z) && !danger(x, y + 1, z);
    }

    /** Höhe der Füße, wenn man hier stehen kann, sonst NaN. */
    private double floor(int x, int y, int z) {
        BlockInfo b = at(x, y, z);
        BlockInfo head = at(x, y + 1, z);
        if (!b.loaded() || !head.passable() || danger(x, y, z) || danger(x, y + 1, z)) {
            return Double.NaN;
        }
        if (b.top() > 0) {
            // Teppich, Schnee, Stufe: man steht im selben Block.
            boolean fits = b.top() < 0.6 && (b.top() <= 0.2 || at(x, y + 2, z).passable());
            return fits ? y + b.top() : Double.NaN;
        }
        if (b.water()) {
            return head.water() ? Double.NaN : y + 0.2;
        }
        BlockInfo under = at(x, y - 1, z);
        if (under.lava() || under.harmful() || under.top() < 0.6 || under.top() > 1) {
            return Double.NaN;
        }
        return y - 1 + under.top();
    }

    /** Sieht man von einem Standort aus den Block, höchstens Laub oder Gras dazwischen? */
    boolean sees(Node n, int bx, int by, int bz) {
        double x = n.x + 0.5;
        double y = n.feet + EYE;
        double z = n.z + 0.5;
        double dx = bx + 0.5 - x;
        double dy = by + 0.5 - y;
        double dz = bz + 0.5 - z;
        int steps = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) * 8);
        for (int i = 1; i <= steps; i++) {
            int cx = (int) Math.floor(x + dx * i / steps);
            int cy = (int) Math.floor(y + dy * i / steps);
            int cz = (int) Math.floor(z + dz * i / steps);
            if (cx == bx && cy == by && cz == bz) {
                return true;
            }
            BlockInfo b = at(cx, cy, cz);
            if (!b.empty() && (b.hardness() < 0 || b.hardness() > 0.3)) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- Ziele

    private static double walk(double dx, double dy, double dz) {
        double a = Math.abs(dx);
        double b = Math.abs(dz);
        return Math.max(a, b) + (SQRT2 - 1) * Math.min(a, b) + Math.abs(dy) * 0.4;
    }

    /** Genau zu diesem Block, in der Höhe höchstens einen daneben. */
    public static Goal exactly(int x, int y, int z) {
        return new Goal() {
            @Override
            public boolean reached(PathFinder f, Node n) {
                return n.x == x && n.z == z && Math.abs(n.y - y) <= 1;
            }

            @Override
            public double rest(int nx, int ny, int nz) {
                return walk(nx - x, Math.max(0, Math.abs(ny - y) - 1), nz - z);
            }
        };
    }

    /** So nah, dass man einen dieser Blöcke sehen und erreichen kann. */
    public static Goal reach(List<int[]> targets, double reach) {
        return new Goal() {
            private double distance(int[] t, double x, double y, double z) {
                double dx = t[0] + 0.5 - x;
                double dy = t[1] + 0.5 - y;
                double dz = t[2] + 0.5 - z;
                return Math.sqrt(dx * dx + dy * dy + dz * dz);
            }

            @Override
            public boolean reached(PathFinder f, Node n) {
                for (int[] t : targets) {
                    // Genau darüber zählt die Unterseite. So geht auch die Spitze einer hohen Birke.
                    double up = t[1] - n.feet - EYE;
                    boolean above = t[0] == n.x && t[2] == n.z && up > 0;
                    double far = above ? up - 0.2 : distance(t, n.x + 0.5, n.feet + EYE, n.z + 0.5);
                    if (far <= reach && f.sees(n, t[0], t[1], t[2])) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public double rest(int x, int y, int z) {
                double min = Double.MAX_VALUE;
                for (int[] t : targets) {
                    min = Math.min(min, distance(t, x + 0.5, y + EYE, z + 0.5));
                }
                return Math.max(0, min - reach) * 0.9;
            }
        };
    }

    /** Direkt neben eine dieser Stellen, höchstens einen Block höher oder tiefer, mit Blick darauf. */
    public static Goal aside(List<int[]> targets) {
        return new Goal() {
            @Override
            public boolean reached(PathFinder f, Node n) {
                for (int[] t : targets) {
                    if (Math.abs(n.x - t[0]) + Math.abs(n.z - t[2]) == 1 && Math.abs(n.feet - t[1]) <= 1.1
                            && f.sees(n, t[0], t[1], t[2])) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public double rest(int x, int y, int z) {
                double min = Double.MAX_VALUE;
                for (int[] t : targets) {
                    min = Math.min(min, walk(x - t[0], y - t[1], z - t[2]));
                }
                return Math.max(0, min - 2);
            }
        };
    }

    /** Irgendwo in dieses Rechteck, mit den Füßen genau auf dieser Höhe. */
    public static Goal onto(int[] min, int[] max, int feet) {
        return new Goal() {
            @Override
            public boolean reached(PathFinder f, Node n) {
                return outside(n.x, 0) + outside(n.z, 2) == 0 && Math.abs(n.feet - feet) < 0.6;
            }

            private int outside(int v, int axis) {
                return Math.max(0, Math.max(min[axis] - v, v - max[axis]));
            }

            @Override
            public double rest(int x, int y, int z) {
                return walk(outside(x, 0), Math.max(0, Math.abs(y - feet) - 1), outside(z, 2));
            }
        };
    }

    /** In die Nähe eines Punktes, zum Beispiel zu einem Mob. */
    public static Goal near(double x, double y, double z, double radius) {
        return new Goal() {
            @Override
            public boolean reached(PathFinder f, Node n) {
                return Math.hypot(n.x + 0.5 - x, n.z + 0.5 - z) <= radius && Math.abs(n.feet - y) <= 1.5;
            }

            @Override
            public double rest(int nx, int ny, int nz) {
                return Math.max(0, walk(nx + 0.5 - x, ny - y, nz + 0.5 - z) - radius - 1);
            }
        };
    }
}
