package de.blockmakro.core.ui;

import de.blockmakro.core.lib.Library;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import de.blockmakro.core.model.Shape;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/**
 * Die Arbeitsfläche: Lage der Skripte, Ziehen und Einrasten, Rückgängig, Zoom.
 * Kennt keine Knöpfe und Fenster, die gehören zum {@link Editor}.
 */
final class Workspace {
    static final double MIN_ZOOM = 0.5;
    static final double MAX_ZOOM = 2;
    private static final int UNDO_LIMIT = 100;
    /** Wie nah man für das Einrasten kommen muss, in Pixeln bei Zoom 1. */
    private static final int SNAP_X = 26;
    private static final int SNAP_Y = 15;

    enum SnapKind { BELOW, ABOVE, BRANCH, WRAP, SLOT }

    /** Stelle, an der der gezogene Block einrasten würde. */
    record Snap(SnapKind kind, Block target, int branch, String slot, int x, int y, int w, int h) {
    }

    private final Labels labels;
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private String current;
    Project project;
    /** Bildschirmbereich der Arbeitsfläche. */
    int left;
    int top;
    int width = 400;
    int height = 300;
    /** Zuletzt angeklickter Block oder 0. */
    int selected;
    /** Zählt gespeicherte Änderungen, damit der Editor weiß, wann er sichern muss. */
    int changes;

    private final List<Box> boxes = new ArrayList<>();
    private boolean stale = true;

    private Block dragged;
    private Box draggedBox;
    private double grabX;
    private double grabY;
    private Snap snap;

    Workspace(Labels labels, Project project) {
        this.labels = labels;
        open(project);
    }

    void open(Project p) {
        project = p;
        undo.clear();
        redo.clear();
        current = snapshot();
        selected = 0;
        dragged = null;
        snap = null;
        stale = true;
    }

    // ---------------------------------------------------------------- Koordinaten

    double toWorldX(double screenX) {
        return (screenX - left) / project.zoom + project.viewX;
    }

    double toWorldY(double screenY) {
        return (screenY - top) / project.zoom + project.viewY;
    }

    int toScreenX(double worldX) {
        return (int) Math.round((worldX - project.viewX) * project.zoom) + left;
    }

    int toScreenY(double worldY) {
        return (int) Math.round((worldY - project.viewY) * project.zoom) + top;
    }

    boolean contains(double x, double y) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    void pan(double dx, double dy) {
        project.viewX -= dx / project.zoom;
        project.viewY -= dy / project.zoom;
        limitView();
    }

    /** Verhindert, dass man die Blöcke ganz aus den Augen verliert. */
    private void limitView() {
        layout();
        double minX = 0;
        double minY = 0;
        double maxX = 0;
        double maxY = 0;
        for (Box b : boxes) {
            minX = Math.min(minX, b.x);
            minY = Math.min(minY, b.y);
            maxX = Math.max(maxX, b.x + b.stackWidth());
            maxY = Math.max(maxY, b.y + b.stackHeight());
        }
        double seenW = width / project.zoom;
        double seenH = height / project.zoom;
        project.viewX = Math.max(minX - seenW + 60, Math.min(maxX - 30, project.viewX));
        project.viewY = Math.max(minY - seenH + 60, Math.min(maxY - 20, project.viewY));
    }

    void zoom(double factor, double screenX, double screenY) {
        double wx = toWorldX(screenX);
        double wy = toWorldY(screenY);
        double z = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, project.zoom * factor));
        project.zoom = Math.abs(z - 1) < 0.06 ? 1 : z;
        project.viewX = wx - (screenX - left) / project.zoom;
        project.viewY = wy - (screenY - top) / project.zoom;
        limitView();
    }

    /** Zeigt alle Skripte, verkleinert dafür höchstens. */
    void showAll() {
        layout();
        if (boxes.isEmpty()) {
            project.viewX = 0;
            project.viewY = 0;
            project.zoom = 1;
            return;
        }
        int x0 = Integer.MAX_VALUE;
        int y0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int y1 = Integer.MIN_VALUE;
        for (Box b : boxes) {
            x0 = Math.min(x0, b.x);
            y0 = Math.min(y0, b.y);
            x1 = Math.max(x1, b.x + b.stackWidth());
            y1 = Math.max(y1, b.y + b.stackHeight());
        }
        double z = Math.min((width - 30.0) / (x1 - x0), (height - 40.0) / (y1 - y0));
        project.zoom = Math.max(MIN_ZOOM, Math.min(1, z));
        project.viewX = x0 - 15 / project.zoom;
        project.viewY = y0 - 15 / project.zoom;
    }

    /** Rollt nur so weit, dass der Block zu sehen ist. */
    void reveal(int blockId) {
        Box b = find(blockId);
        if (b == null) {
            return;
        }
        double seenW = width / project.zoom;
        double seenH = height / project.zoom;
        if (b.x < project.viewX || b.x + 60 > project.viewX + seenW) {
            project.viewX = b.x - 40;
        }
        if (b.y < project.viewY || b.y + b.rowH[0] + 40 > project.viewY + seenH) {
            project.viewY = b.y - seenH / 3;
        }
    }

    // ---------------------------------------------------------------- Lage der Blöcke

    void touch() {
        stale = true;
    }

    private void layout() {
        if (!stale) {
            return;
        }
        stale = false;
        boxes.clear();
        for (Block s : project.scripts) {
            Box b = Box.of(s, labels);
            b.moveTo((int) Math.round(s.x), (int) Math.round(s.y));
            boxes.add(b);
        }
    }

    List<Box> boxes() {
        layout();
        return boxes;
    }

    Box find(int blockId) {
        Box[] hit = new Box[1];
        for (Box s : boxes()) {
            s.forEach(b -> {
                if (b.block.id == blockId) {
                    hit[0] = b;
                }
            });
        }
        return hit[0];
    }

    /** Oberster Block unter einem Bildschirmpunkt. */
    Box at(double screenX, double screenY) {
        double x = toWorldX(screenX);
        double y = toWorldY(screenY);
        Box[] hit = new Box[1];
        for (Box s : boxes()) {
            s.forEach(b -> {
                if (b.hit(x, y)) {
                    hit[0] = b;
                }
            });
        }
        return hit[0];
    }

    // ---------------------------------------------------------------- Rückgängig

    private String snapshot() {
        double x = project.viewX;
        double y = project.viewY;
        double z = project.zoom;
        project.viewX = 0;
        project.viewY = 0;
        project.zoom = 1;
        String s = ProjectIO.write(project);
        project.viewX = x;
        project.viewY = y;
        project.zoom = z;
        return s;
    }

    /** Nach jeder abgeschlossenen Änderung aufrufen. */
    void commit() {
        ProjectIO.addMissingNames(project);
        stale = true;
        String now = snapshot();
        if (now.equals(current)) {
            return;
        }
        undo.push(current);
        if (undo.size() > UNDO_LIMIT) {
            undo.removeLast();
        }
        redo.clear();
        current = now;
        changes++;
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    void undo() {
        if (canUndo()) {
            redo.push(current);
            restore(undo.pop());
        }
    }

    void redo() {
        if (canRedo()) {
            undo.push(current);
            restore(redo.pop());
        }
    }

    private void restore(String json) {
        Project p = ProjectIO.read(json);
        p.name = project.name;
        p.viewX = project.viewX;
        p.viewY = project.viewY;
        p.zoom = project.zoom;
        project = p;
        current = json;
        dragged = null;
        snap = null;
        stale = true;
        changes++;
    }

    /** Verwirft alles seit der letzten abgeschlossenen Änderung. */
    void revert() {
        int before = changes;
        restore(current);
        changes = before;
    }

    // ---------------------------------------------------------------- Ziehen

    boolean dragging() {
        return dragged != null;
    }

    Block dragged() {
        return dragged;
    }

    Snap snap() {
        return snap;
    }

    /** Nimmt einen Block von der Fläche auf, mit {@code single} ohne die folgenden. */
    void pick(Box box, double screenX, double screenY, boolean single) {
        double wx = toWorldX(screenX);
        double wy = toWorldY(screenY);
        Block b = box.block;
        int x = box.x;
        int y = box.y;
        if (single && b.next != null) {
            Block rest = b.next;
            rest.detach();
            if (b.def.takesPrev()) {
                replace(b, rest);
            } else {
                addScript(rest, x, y + box.h);
            }
        }
        lift(b);
        begin(b, wx - x, wy - y);
    }

    /** Setzt an die Stelle von a den Block b. */
    private void replace(Block a, Block b) {
        Block parent = a.parent;
        if (parent == null) {
            int i = project.scripts.indexOf(a);
            project.scripts.set(i, b);
            b.x = a.x;
            b.y = a.y;
            return;
        }
        if (parent.next == a) {
            a.detach();
            parent.setNext(b);
        } else {
            for (int i = 0; i < parent.branch.length; i++) {
                if (parent.branch[i] == a) {
                    a.detach();
                    parent.setBranch(i, b);
                    return;
                }
            }
        }
    }

    private void lift(Block b) {
        if (b.parent == null) {
            project.scripts.remove(b);
        } else {
            b.detach();
        }
        stale = true;
    }

    /** Beginnt, einen neuen Block aus der Palette zu ziehen. */
    void begin(Block b, double offsetX, double offsetY) {
        dragged = b;
        draggedBox = Box.of(b, labels);
        grabX = offsetX;
        grabY = offsetY;
        selected = b.id;
        snap = null;
        stale = true;
    }

    void drag(double screenX, double screenY) {
        draggedBox.moveTo((int) Math.round(toWorldX(screenX) - grabX), (int) Math.round(toWorldY(screenY) - grabY));
        snap = contains(screenX, screenY) ? findSnap(toWorldX(screenX), toWorldY(screenY)) : null;
    }

    Box draggedBox() {
        return draggedBox;
    }

    /** Legt den gezogenen Block ab. */
    void drop() {
        Block b = dragged;
        Snap s = snap;
        dragged = null;
        snap = null;
        if (s == null) {
            addScript(b, draggedBox.x, draggedBox.y);
        } else {
            attach(b, s);
        }
        commit();
    }

    /** Wirft den gezogenen Block weg. */
    void discard() {
        dragged = null;
        snap = null;
        commit();
    }

    private void addScript(Block b, double x, double y) {
        b.parent = null;
        b.x = x;
        b.y = y;
        project.scripts.add(b);
    }

    private void attach(Block b, Snap s) {
        Block t = s.target;
        switch (s.kind) {
            case SLOT -> {
                Block old = t.plug.get(s.slot);
                if (old != null) {
                    old.detach();
                    addScript(old, s.x + 24, s.y + 28);
                }
                t.with(s.slot, b);
            }
            case BELOW -> {
                Block rest = t.next;
                if (rest != null) {
                    rest.detach();
                }
                t.setNext(b);
                appendRest(b, rest, s);
            }
            case BRANCH -> {
                Block rest = t.branch[s.branch];
                if (rest != null) {
                    rest.detach();
                }
                t.setBranch(s.branch, b);
                appendRest(b, rest, s);
            }
            case ABOVE -> {
                double x = t.x;
                double y = t.y - draggedBox.stackHeight();
                project.scripts.remove(t);
                b.tail().setNext(t);
                addScript(b, x, y);
            }
            case WRAP -> {
                if (t.parent == null) {
                    project.scripts.remove(t);
                    addScript(b, t.x - Box.ARM, t.y - Box.of(b, labels).branchY[0]);
                } else {
                    Block parent = t.parent;
                    int branch = Arrays.asList(parent.branch).indexOf(t);
                    t.detach();
                    if (branch >= 0) {
                        parent.setBranch(branch, b);
                    } else {
                        parent.setNext(b);
                    }
                }
                b.setBranch(0, t);
            }
        }
    }

    /** Hängt die verdrängten Blöcke hinten an, notfalls in den leeren Zweig oder daneben. */
    private void appendRest(Block first, Block rest, Snap s) {
        if (rest == null) {
            return;
        }
        Block tail = first.tail();
        if (tail.def.takesNext()) {
            tail.setNext(rest);
        } else if (tail.branch.length > 0 && tail.branch[0] == null) {
            tail.setBranch(0, rest);
        } else {
            addScript(rest, s.x + 40, s.y + 60);
        }
    }

    // ---------------------------------------------------------------- Einrasten

    private Snap findSnap(double mouseX, double mouseY) {
        layout();
        return dragged.def.isReporter() ? findSlot(mouseX, mouseY) : findPlace();
    }

    private Snap findSlot(double mouseX, double mouseY) {
        Snap[] best = new Snap[1];
        double[] nearest = {18};
        for (Box script : boxes) {
            script.forEach(b -> {
                for (Box.Part part : b.parts) {
                    if (part.in == null || !part.in.accepts(dragged.def)) {
                        continue;
                    }
                    int x = b.x + part.x;
                    int y = b.y + part.y;
                    // Entscheidend ist der linke Rand des Blocks oder der Mauszeiger, je nachdem was näher ist.
                    double byEdge = distance(draggedBox.x + 6, draggedBox.y + draggedBox.h / 2.0, x, y, part.w, part.h);
                    double byMouse = distance(mouseX, mouseY, x, y, part.w, part.h);
                    // Bei verschachtelten Feldern gewinnt das innere, denn es kommt später und ist gleich nah.
                    double d = Math.min(byEdge, byMouse);
                    if (d <= nearest[0]) {
                        nearest[0] = d;
                        best[0] = new Snap(SnapKind.SLOT, b.block, 0, part.in.name(), x, y, part.w, part.h);
                    }
                }
            });
        }
        return best[0];
    }

    private static double distance(double px, double py, int x, int y, int w, int h) {
        double dx = Math.max(0, Math.max(x - px, px - x - w));
        double dy = Math.max(0, Math.max(y - py, py - y - h));
        return Math.hypot(dx, dy);
    }

    private Snap findPlace() {
        Snap[] best = new Snap[1];
        double[] nearest = {Double.MAX_VALUE};
        boolean up = dragged.def.takesPrev();
        Block tail = dragged.tail();
        boolean wraps = up && dragged.next == null && dragged.branch.length > 0 && dragged.branch[0] == null;
        int height = draggedBox.stackHeight();
        for (Box script : boxes) {
            script.forEach(b -> {
                Block t = b.block;
                if (up && t.def.takesNext()) {
                    consider(best, nearest, SnapKind.BELOW, t, 0, b.x, b.y + b.h, draggedBox.x, draggedBox.y, b.w);
                }
                if (up) {
                    for (int i = 0; i < b.branch.length; i++) {
                        consider(best, nearest, SnapKind.BRANCH, t, i, b.x + Box.ARM, b.y + b.branchY[i],
                                draggedBox.x, draggedBox.y, b.w - Box.ARM);
                    }
                }
                if (t.def.takesPrev() && wraps) {
                    consider(best, nearest, SnapKind.WRAP, t, 0, b.x, b.y, draggedBox.x + Box.ARM,
                            draggedBox.y + draggedBox.branchY[0], b.w);
                }
                if (t.parent == null && t.def.takesPrev() && tail.def.takesNext()) {
                    consider(best, nearest, SnapKind.ABOVE, t, 0, b.x, b.y, draggedBox.x, draggedBox.y + height, b.w);
                }
            });
        }
        return best[0];
    }

    private static void consider(Snap[] best, double[] nearest, SnapKind kind, Block target, int branch,
            int x, int y, int px, int py, int w) {
        int dx = Math.abs(px - x);
        int dy = Math.abs(py - y);
        if (dx > SNAP_X || dy > SNAP_Y) {
            return;
        }
        double d = Math.hypot(dx, dy * 1.5);
        if (d < nearest[0]) {
            nearest[0] = d;
            best[0] = new Snap(kind, target, branch, null, x, y, Math.max(40, w), 0);
        }
    }

    // ---------------------------------------------------------------- Bearbeiten

    /** Löscht einen Block, mit {@code single} rücken die folgenden nach. */
    void delete(Block b, boolean single) {
        if (single && b.next != null && b.def.takesPrev()) {
            Block rest = b.next;
            rest.detach();
            replace(b, rest);
        } else if (single && b.next != null) {
            Block rest = b.next;
            rest.detach();
            addScript(rest, b.x, b.y + 30);
        }
        if (b.parent != null) {
            b.detach();
        } else {
            project.scripts.remove(b);
        }
        selected = 0;
    }

    Block duplicate(Block b) {
        Box box = find(b.id);
        Block copy = project.copy(b, false);
        addScript(copy, (box == null ? 0 : box.x) + 24, (box == null ? 0 : box.y) + 24);
        selected = copy.id;
        return copy;
    }

    /** Fügt Blöcke aus der Zwischenablage ein. */
    boolean paste(String text, double screenX, double screenY) {
        Block b = ProjectIO.readChain(text, project);
        if (b == null) {
            return false;
        }
        addScript(b, toWorldX(screenX), toWorldY(screenY));
        selected = b.id;
        return true;
    }

    /** Fügt einen neuen Block hinzu, ohne dass man ihn ziehen muss. */
    void addAtFreeSpot(Block b) {
        layout();
        Block sel = project.find(selected);
        if (sel != null && !b.def.isReporter() && b.def.takesPrev()) {
            Block tail = sel.def.isReporter() ? null : sel;
            if (tail != null && tail.def.takesNext() && tail.next == null) {
                tail.setNext(b);
                selected = b.id;
                return;
            }
        }
        int y = 30;
        int x = 30;
        for (Box box : boxes) {
            y = Math.max(y, box.y + box.stackHeight() + 24);
            x = Math.min(x, Math.max(20, box.x));
        }
        addScript(b, x, boxes.isEmpty() ? project.viewY + 30 : y);
        selected = b.id;
        stale = true;
        reveal(b.id);
    }

    /** Ordnet alle Skripte untereinander und in Spalten. */
    void tidy() {
        layout();
        List<Box> sorted = new ArrayList<>(boxes);
        sorted.sort(Comparator.<Box>comparingInt(b -> b.x / 200).thenComparingInt(b -> b.y));
        int limit = (int) Math.max(360, height / project.zoom);
        int x = 30;
        int y = 30;
        int wide = 0;
        for (Box b : sorted) {
            if (y > 30 && y + b.stackHeight() > limit) {
                x += wide + 40;
                y = 30;
                wide = 0;
            }
            b.block.x = x;
            b.block.y = y;
            y += b.stackHeight() + 28;
            wide = Math.max(wide, b.stackWidth());
        }
        stale = true;
        commit();
        showAll();
    }

    // ---------------------------------------------------------------- Zeichnen

    void render(Painter p, BlockPainter blocks, int background) {
        p.c.clip(left, top, left + width, top + height);
        p.fill(left, top, width, height, background);
        dots(p);
        p.c.push(left - project.viewX * project.zoom, top - project.viewY * project.zoom, project.zoom);
        int minY = (int) project.viewY - 10;
        int maxY = (int) (project.viewY + height / project.zoom) + 10;
        for (Box b : boxes()) {
            if (b.y < maxY) {
                blocks.stack(b, minY, maxY);
            }
        }
        if (snap != null) {
            p.c.layer();
            if (snap.kind == SnapKind.SLOT) {
                boolean bool = dragged.def.shape == Shape.BOOLEAN;
                if (bool) {
                    p.hex(snap.x - 3, snap.y - 2, snap.w + 6, snap.h + 4, Theme.GLOW);
                } else {
                    p.pill(snap.x - 2, snap.y - 2, snap.w + 4, snap.h + 4, Theme.GLOW);
                }
            } else {
                p.fill(snap.x, snap.y - 2, snap.w, 4, Theme.GLOW);
                p.fill(snap.x + Box.BUMP_X, snap.y + 2, Box.BUMP_W, Box.BUMP_H, Theme.GLOW);
            }
        }
        p.c.pop();
        p.c.unclip();
    }

    private void dots(Painter p) {
        double step = 24 * project.zoom * (project.zoom < 0.75 ? 2 : 1);
        double startX = -(project.viewX * project.zoom % step);
        double startY = -(project.viewY * project.zoom % step);
        for (double y = startY; y < height; y += step) {
            for (double x = startX; x < width; x += step) {
                if (x >= 0 && y >= 0) {
                    p.fill(left + (int) x, top + (int) y, 1, 1, p.theme.dot());
                }
            }
        }
    }

    void renderDragged(Painter p, BlockPainter blocks) {
        if (dragged == null) {
            return;
        }
        p.c.layer();
        p.c.push(left - project.viewX * project.zoom, top - project.viewY * project.zoom, project.zoom);
        blocks.stack(draggedBox, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2);
        p.c.pop();
    }

    /** Vorlage für die Palette, mit sinnvoll vorbelegten Namen. */
    static Block template(Project project, String op) {
        Block b = new Block(0, Library.get(op));
        for (InputDef in : b.def.inputs) {
            if (!in.def().isEmpty()) {
                continue;
            }
            if (in.kind() == InputDef.Kind.VAR && !project.vars.isEmpty()) {
                b.lit.put(in.name(), project.vars.get(0).name);
            } else if (in.kind() == InputDef.Kind.LIST && !project.lists.isEmpty()) {
                b.lit.put(in.name(), project.lists.get(0).name);
            }
        }
        return b;
    }
}
