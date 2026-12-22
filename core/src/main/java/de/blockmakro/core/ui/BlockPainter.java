package de.blockmakro.core.ui;

import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.Shape;
import java.util.function.IntPredicate;

/** Zeichnet Blöcke in den Farben ihrer Kategorie. */
final class BlockPainter {
    private final Painter p;
    private final Labels labels;
    /** Welche Blöcke gerade ausgeführt werden. */
    private final IntPredicate active;
    /** Nummer des Blocks mit einem Fehler oder 0. */
    private final int errorId;
    /** Nummer des ausgewählten Blocks oder 0. */
    private final int selectedId;

    BlockPainter(Painter p, Labels labels, IntPredicate active, int errorId, int selectedId) {
        this.p = p;
        this.labels = labels;
        this.active = active;
        this.errorId = errorId;
        this.selectedId = selectedId;
    }

    /** Zeichnet einen Stapel. Was außerhalb des sichtbaren Bereichs liegt, wird übersprungen. */
    void stack(Box first, int minY, int maxY) {
        for (Box b = first; b != null; b = b.next) {
            if (b.y - Box.DOME < maxY && b.y + b.h + Box.BUMP_H > minY) {
                block(b, minY, maxY);
            }
        }
    }

    private void block(Box b, int minY, int maxY) {
        Shape shape = b.block.def.shape;
        int color = b.block.def.cat.color;
        if (b.block.raw != null) {
            color = 0xFF7A7F8A;
        }
        int id = b.block.id;
        int mark = id == errorId && id != 0 ? Theme.RED : active.test(id) ? Theme.GLOW : id == selectedId && id != 0 ? p.theme.panelText() : 0;
        if (shape == Shape.REPORTER) {
            if (mark != 0) {
                p.pill(b.x - 2, b.y - 2, b.w + 4, b.h + 4, mark);
            }
            p.pill(b.x, b.y, b.w, b.h, Theme.dark(color, 0.3));
            p.pill(b.x + 1, b.y + 1, b.w - 2, b.h - 2, color);
        } else if (shape == Shape.BOOLEAN) {
            if (mark != 0) {
                p.hex(b.x - 3, b.y - 2, b.w + 6, b.h + 4, mark);
            }
            p.hex(b.x, b.y, b.w, b.h, Theme.dark(color, 0.3));
            p.hex(b.x + 1, b.y + 1, b.w - 2, b.h - 2, color);
        } else {
            command(b, color, mark);
        }
        for (Box.Part part : b.parts) {
            if (part.plug != null) {
                block(part.plug, minY, maxY);
            } else {
                part(b, part, color);
            }
        }
        for (Box c : b.branch) {
            if (c != null) {
                stack(c, minY, maxY);
            }
        }
    }

    private void command(Box b, int color, int mark) {
        int light = Theme.light(color, 0.28);
        int dark = Theme.dark(color, 0.32);
        boolean hat = b.block.def.shape == Shape.HAT;
        boolean notch = b.block.def.takesPrev();
        boolean bump = b.block.def.takesNext();
        int rows = b.rowY.length;
        int bodyTop = b.y + (hat ? Box.DOME : 0);
        if (mark != 0) {
            int markH = b.branch.length > 0 ? b.rowH[0] : b.h;
            p.fill(b.x - 2, b.y - 2, b.w + 4, markH + 4, mark);
        }
        if (hat) {
            p.fill(b.x + 5, b.y, 38, 1, light);
            p.fill(b.x + 3, b.y + 1, 43, 2, color);
            p.fill(b.x + 1, b.y + 3, 49, 3, color);
        }
        for (int row = 0; row < rows; row++) {
            int top = row == 0 ? bodyTop : b.y + b.rowY[row];
            boolean inner = row < b.branch.length;
            // Erste Zeile hat oben die Kerbe des Vorgängers, weitere die des Zweigs darüber.
            int cut = row > 0 ? Box.ARM + Box.BUMP_X : notch ? Box.BUMP_X : -1;
            bar(b.x, top, b.w, b.rowH[row] - (hat && row == 0 ? 0 : 0), color, light, dark, row > 0 ? Box.ARM : 0, cut,
                    inner ? Box.ARM : 0, inner || b.branch.length > 0 || bump, row == 0 && !hat);
            if (inner) {
                int by = b.y + b.branchY[row];
                p.fill(b.x, by, Box.ARM, b.branchH[row], color);
                p.fill(b.x + Box.ARM - 1, by, 1, b.branchH[row], dark);
                p.fill(b.x + Box.ARM + Box.BUMP_X, by, Box.BUMP_W, Box.BUMP_H, color);
                p.fill(b.x + Box.ARM + Box.BUMP_X, by + Box.BUMP_H - 1, Box.BUMP_W, 1, dark);
            }
        }
        if (b.branch.length > 0) {
            bar(b.x, b.y + b.h - Box.FOOT, b.w, Box.FOOT, color, light, dark, Box.ARM, Box.ARM + Box.BUMP_X, 0, bump, false);
        }
        if (bump) {
            p.fill(b.x + Box.BUMP_X, b.y + b.h, Box.BUMP_W, Box.BUMP_H, color);
            p.fill(b.x + Box.BUMP_X, b.y + b.h + Box.BUMP_H - 1, Box.BUMP_W, 1, dark);
        }
    }

    /**
     * Ein waagerechter Balken mit heller Oberkante und dunkler Unterkante.
     *
     * @param lightFrom ab hier ist die Oberkante sichtbar, links davon geht der Arm weiter
     * @param cut Beginn der Kerbe in der Oberkante oder -1
     * @param darkFrom ab hier ist die Unterkante sichtbar
     */
    private void bar(int x, int y, int w, int h, int color, int light, int dark, int lightFrom, int cut, int darkFrom,
            boolean openBelow, boolean roundTop) {
        int left = roundTop ? 1 : 0;
        if (cut >= 0) {
            p.fill(x + left, y, cut - left, Box.BUMP_H, color);
            p.fill(x + cut + Box.BUMP_W, y, w - cut - Box.BUMP_W - 1, Box.BUMP_H, color);
            p.fill(x, y + 1, 1, Box.BUMP_H - 1, color);
            p.fill(x + w - 1, y + 1, 1, Box.BUMP_H - 1, color);
            p.fill(x, y + Box.BUMP_H, w, h - Box.BUMP_H - 1, color);
            p.fill(x + Math.max(lightFrom, left), y, cut - Math.max(lightFrom, left), 1, light);
            p.fill(x + cut + Box.BUMP_W, y, w - cut - Box.BUMP_W - 1, 1, light);
        } else {
            p.fill(x + left, y, w - left - 1, 1, color);
            p.fill(x, y + 1, w, h - 2, color);
            p.fill(x + Math.max(lightFrom, 51), y, w - Math.max(lightFrom, 51) - 1, 1, light);
        }
        p.fill(x, y + h - 1, w, 1, color);
        p.fill(x + Math.max(darkFrom, 1), y + h - 1, w - Math.max(darkFrom, 1) - 1, 1, dark);
    }

    private void part(Box b, Box.Part part, int color) {
        int x = b.x + part.x;
        int y = b.y + part.y;
        if (part.param != null) {
            int inner = Theme.light(color, 0.12);
            if (part.paramBool) {
                p.hex(x, y, part.w, part.h, Theme.dark(color, 0.35));
                p.hex(x + 1, y + 1, part.w - 2, part.h - 2, inner);
            } else {
                p.pill(x, y, part.w, part.h, Theme.dark(color, 0.35));
                p.pill(x + 1, y + 1, part.w - 2, part.h - 2, inner);
            }
            p.text(part.text, x + 6, y + 2, Theme.WHITE);
            return;
        }
        if (part.in == null) {
            p.text(part.text, x, y + 2, Theme.WHITE);
            return;
        }
        InputDef in = part.in;
        String value = b.block.lit.getOrDefault(in.name(), "");
        switch (in.kind()) {
            case NUM, TEXT -> {
                p.pill(x, y, part.w, part.h, Theme.WHITE);
                p.center(part.text, x, y + 2, part.w, 0xFF22304F);
            }
            case BOOL -> p.hex(x, y, part.w, part.h, Theme.dark(color, 0.35));
            case ITEM, BLOCK, MOB -> {
                boolean known = labels.known(in.kind(), value);
                p.box(x, y, part.w, part.h, Theme.WHITE, known ? Theme.WHITE : Theme.RED);
                if (!known) {
                    p.icon(Painter.HELP, x + 4, y + 3, Theme.RED);
                } else if (in.kind() == InputDef.Kind.MOB || value.startsWith("#") || value.equals("*")) {
                    p.round(x + 3, y + 3, 7, 6, color);
                } else {
                    p.item(value, x + 2, y + 1, 10);
                }
                p.text(part.text, x + 14, y + 2, known ? 0xFF22304F : Theme.RED);
                p.icon(Painter.ARROW, x + part.w - 9, y + 5, 0xFF8A94AB);
            }
            default -> {
                p.box(x, y, part.w, part.h, Theme.dark(color, 0.22), Theme.dark(color, 0.4));
                p.text(part.text, x + 5, y + 2, Theme.WHITE);
                p.icon(Painter.ARROW, x + part.w - 10, y + 5, Theme.light(color, 0.6));
            }
        }
    }
}
