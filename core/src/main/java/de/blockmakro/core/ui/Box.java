package de.blockmakro.core.ui;

import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.Shape;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Lage und Größe eines Blocks auf der Arbeitsfläche. Wird bei jeder Änderung neu berechnet. */
final class Box {
    /** Höhe eines leeren Eingabefelds. */
    static final int SLOT = 12;
    /** Breite des Arms links neben einem Zweig. */
    static final int ARM = 9;
    static final int FOOT = 11;
    static final int EMPTY_BRANCH = 14;
    static final int BUMP_X = 10;
    static final int BUMP_W = 12;
    static final int BUMP_H = 3;
    static final int DOME = 6;
    private static final int GAP = 4;
    private static final int PAD = 7;
    private static final int MAX_TEXT = 130;

    /** Text, Eingabefeld oder Parameter in einer Zeile. Koordinaten relativ zum Block. */
    static final class Part {
        final InputDef in;
        final String text;
        /** Name des Parameters in der Definition eines eigenen Blocks. */
        final String param;
        final boolean paramBool;
        Box plug;
        int x;
        int y;
        int w;
        int h;

        Part(InputDef in, String text, String param, boolean paramBool) {
            this.in = in;
            this.text = text;
            this.param = param;
            this.paramBool = paramBool;
        }
    }

    final Block block;
    final List<Part> parts = new ArrayList<>();
    final int[] rowY;
    final int[] rowH;
    final int[] branchY;
    final int[] branchH;
    final Box[] branch;
    Box next;
    int x;
    int y;
    int w;
    int h;

    private Box(Block block) {
        this.block = block;
        int rows = Math.max(1, block.def.rows.size());
        rowY = new int[rows];
        rowH = new int[rows];
        branchY = new int[block.branch.length];
        branchH = new int[block.branch.length];
        branch = new Box[block.branch.length];
    }

    /** Höhe samt allen folgenden Blöcken. */
    int stackHeight() {
        int sum = 0;
        for (Box b = this; b != null; b = b.next) {
            sum += b.h;
        }
        return sum;
    }

    /** Größte Breite samt allen folgenden Blöcken. */
    int stackWidth() {
        int max = 0;
        for (Box b = this; b != null; b = b.next) {
            max = Math.max(max, b.w);
            for (Box c : b.branch) {
                max = Math.max(max, c == null ? 0 : ARM + c.stackWidth());
            }
        }
        return max;
    }

    /** Besucht diesen Block, dann seine Eingaben und Zweige, dann die folgenden. */
    void forEach(Consumer<Box> visitor) {
        for (Box b = this; b != null; b = b.next) {
            visitor.accept(b);
            for (Part p : b.parts) {
                if (p.plug != null) {
                    p.plug.forEach(visitor);
                }
            }
            for (Box c : b.branch) {
                if (c != null) {
                    c.forEach(visitor);
                }
            }
        }
    }

    void moveTo(int nx, int ny) {
        x = nx;
        y = ny;
        for (Part p : parts) {
            if (p.plug != null) {
                p.plug.moveTo(nx + p.x, ny + p.y);
            }
        }
        for (int i = 0; i < branch.length; i++) {
            if (branch[i] != null) {
                branch[i].moveTo(nx + ARM, ny + branchY[i]);
            }
        }
        if (next != null) {
            next.moveTo(nx, ny + h);
        }
    }

    /** Liegt der Punkt auf dem Block selbst, nicht nur in der Lücke eines Zweigs? */
    boolean hit(double px, double py) {
        double dx = px - x;
        double dy = py - y;
        if (dx < 0 || dx >= w || dy < 0 || dy >= h) {
            return false;
        }
        for (int i = 0; i < branchY.length; i++) {
            if (dy >= branchY[i] && dy < branchY[i] + branchH[i]) {
                return dx < ARM;
            }
        }
        return true;
    }

    Part partAt(double px, double py) {
        for (Part p : parts) {
            if ((p.in != null || p.param != null) && px >= x + p.x && px < x + p.x + p.w && py >= y + p.y && py < y + p.y + p.h) {
                return p;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- Berechnung

    static Box of(Block first, Labels labels) {
        Box head = null;
        Box last = null;
        for (Block b = first; b != null; b = b.next) {
            Box box = new Box(b);
            box.measure(labels);
            if (last == null) {
                head = box;
            } else {
                last.next = box;
            }
            last = box;
        }
        return head;
    }

    private void measure(Labels labels) {
        Shape shape = block.def.shape;
        boolean reporter = block.def.isReporter();
        int top = shape == Shape.HAT ? DOME : 0;
        int width = 0;
        for (int row = 0; row < rowY.length; row++) {
            List<Part> line = labels.parts(block, row);
            int inner = SLOT;
            for (Part p : line) {
                Block plug = p.in == null ? null : block.plug.get(p.in.name());
                if (plug != null) {
                    p.plug = Box.of(plug, labels);
                    p.w = p.plug.w;
                    p.h = p.plug.h;
                } else {
                    size(p, labels);
                }
                inner = Math.max(inner, p.h);
            }
            rowY[row] = top;
            rowH[row] = inner + (reporter ? 4 : 8);
            int side = shape == Shape.BOOLEAN ? Painter.hexInset(rowH[row]) + 3 : PAD;
            int at = side;
            for (Part p : line) {
                if (at > side && p.in == null && p.text.startsWith(",")) {
                    at -= GAP - 1; // ein Komma gehört dicht an das Feld davor
                }
                p.x = at;
                p.y = top + (rowH[row] - p.h) / 2;
                at += p.w + GAP;
            }
            width = Math.max(width, at - GAP + side);
            parts.addAll(line);
            top += rowH[row];
            if (row < branch.length) {
                branch[row] = block.branch[row] == null ? null : Box.of(block.branch[row], labels);
                branchY[row] = top;
                branchH[row] = branch[row] == null ? EMPTY_BRANCH : branch[row].stackHeight();
                top += branchH[row];
            }
        }
        if (branch.length > 0) {
            top += FOOT;
        }
        w = Math.max(width, reporter ? 18 : branch.length > 0 ? 72 : shape == Shape.HAT ? 60 : 40);
        h = top;
    }

    private static void size(Part p, Labels labels) {
        p.h = SLOT;
        int text = labels.width(p.text);
        if (p.param != null) {
            p.w = text + 12;
        } else if (p.in == null) {
            p.w = text;
        } else {
            p.w = switch (p.in.kind()) {
                case NUM, TEXT -> Math.max(18, text + 10);
                case BOOL -> 24;
                case ITEM, BLOCK, MOB -> text + 28;
                default -> text + 18;
            };
        }
    }

    static String shorten(Host host, String s) {
        return Painter.fit(host, s, MAX_TEXT);
    }
}
