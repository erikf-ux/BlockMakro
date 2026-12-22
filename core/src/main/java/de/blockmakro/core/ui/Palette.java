package de.blockmakro.core.ui;

import static de.blockmakro.core.Txt.of;

import de.blockmakro.core.lib.Library;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.BlockDef;
import de.blockmakro.core.model.Category;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.Proc;
import de.blockmakro.core.model.Project;
import java.util.ArrayList;
import java.util.List;

/** Linke Seite des Editors: Kategorien, Suche und die Vorlagen zum Herausziehen. */
final class Palette {
    static final int CATEGORY_W = 98;
    private static final int GAP = 9;

    private final Editor editor;
    final Field search = Field.any("", 30);
    boolean searching;
    Category category = Category.EVENTS;
    int left;
    int top;
    int width;
    int height;
    private final List<Box> boxes = new ArrayList<>();
    private Box hovered;

    Palette(Editor editor) {
        this.editor = editor;
    }

    int right() {
        return left + CATEGORY_W + width;
    }

    boolean contains(double x, double y) {
        return x < right() && y >= top && y < top + height;
    }

    /** Vorlage unter der Maus oder null. */
    Box at(double x, double y) {
        if (x < left + CATEGORY_W || x >= right() || y < top + 24) {
            return null;
        }
        for (Box b : boxes) {
            if (b.hit(x, y)) {
                return b;
            }
        }
        return null;
    }

    Box hovered() {
        return hovered;
    }

    void show(Category c) {
        category = c;
        searching = false;
        search.clear();
        editor.ui.scrollTo("palette", 0);
    }

    void render(Ui ui) {
        Painter p = ui.p;
        Theme t = p.theme;
        Labels labels = editor.labels;
        p.fill(left, top, CATEGORY_W + width, height, t.panel());
        categories(ui);
        int x = left + CATEGORY_W;
        p.fill(x, top, 1, height, t.line());
        p.fill(x + width - 1, top, 1, height, t.line());

        // Suchfeld
        ui.field(search, x + 6, top + 5, width - 12, 16, searching, () -> searching = true);
        if (search.text.isEmpty() && !searching) {
            p.icon(Painter.SEARCH, x + 12, top + 9, t.muted());
            p.text(labels.get(of("Block suchen", "Find a block")), x + 23, top + 9, 0xFF5F6B85);
        }

        int listTop = top + 26;
        int listH = height - 26;
        p.c.clip(x, listTop, x + width - 1, listTop + listH);
        int scroll = ui.scroll("palette", x, listTop, width - 1, listH, contentHeight());
        boxes.clear();
        int y = listTop + 6 - scroll;
        y = extras(ui, x, y);
        for (Block b : templates()) {
            Box box = Box.of(b, labels);
            boolean toggle = b.def.op.equals("var.get") || b.def.op.equals("list.get");
            box.moveTo(x + (toggle ? 24 : 8), y);
            boxes.add(box);
            if (toggle) {
                toggle(ui, b, x + 8, y);
            }
            y += box.stackHeight() + GAP;
        }
        BlockPainter blocks = new BlockPainter(p, labels, id -> false, 0, 0);
        for (Box b : boxes) {
            blocks.stack(b, listTop, listTop + listH);
        }
        if (boxes.isEmpty() && !search.text.isEmpty()) {
            p.paragraph(labels.get(of("Nichts gefunden. Probiere ein anderes Wort.", "Nothing found. Try another word.")),
                    x + 10, y, width - 20, t.muted());
        }
        p.c.unclip();
        hovered = ui.live && ui.my >= listTop ? at(ui.mx, ui.my) : null;
    }

    private void categories(Ui ui) {
        Painter p = ui.p;
        int rowH = Math.min(22, Math.max(15, (height - 8) / Category.values().length));
        int y = top + 4;
        for (Category c : Category.values()) {
            boolean on = c == category && search.text.isEmpty();
            boolean hot = ui.over(left, y, CATEGORY_W, rowH);
            if (on || hot) {
                p.fill(left, y, CATEGORY_W, rowH, on ? p.theme.work() : p.theme.hover());
            }
            if (on) {
                p.fill(left, y, 3, rowH, c.color);
            }
            p.round(left + 8, y + (rowH - 9) / 2, 9, 9, c.color);
            p.text(editor.labels.get(c.title), left + 21, y + (rowH - 7) / 2, p.theme.panelText());
            ui.zone(left, y, CATEGORY_W, rowH, () -> show(c));
            y += rowH;
        }
    }

    /** Knöpfe und Hinweise über den Vorlagen. */
    private int extras(Ui ui, int x, int y) {
        if (!search.text.isEmpty()) {
            return y;
        }
        Project project = editor.work.project;
        Labels l = editor.labels;
        if (category == Category.VARS || category == Category.LISTS || category == Category.OWN) {
            boolean list = category == Category.LISTS;
            String label = l.get(category == Category.OWN ? of("Neuer Block", "New block")
                    : list ? of("Neue Liste", "New list") : of("Neue Variable", "New variable"));
            ui.button(x + 8, y, width - 18, 16, Painter.PLUS, label, category.color, true, null, () -> {
                if (category == Category.OWN) {
                    editor.dialogs.ownBlock(null);
                } else {
                    editor.dialogs.newName(list ? InputDef.Kind.LIST : InputDef.Kind.VAR, null);
                }
            });
            y += 22;
            boolean empty = category == Category.OWN ? project.procs.isEmpty() : (list ? project.lists : project.vars).isEmpty();
            if (empty) {
                String hint = l.get(category == Category.OWN
                        ? of("Fasse mehrere Blöcke zu einem eigenen zusammen und benutze ihn immer wieder.",
                                "Combine several blocks into one of your own and use it again and again.")
                        : list ? of("Eine Liste merkt sich viele Werte hintereinander.", "A list remembers many values in a row.")
                        : of("Eine Variable merkt sich einen Wert, zum Beispiel einen Zähler.",
                                "A variable remembers a value, for example a counter."));
                y = ui.p.paragraph(hint, x + 10, y, width - 22, ui.p.theme.muted()) + 4;
            }
        }
        return y;
    }

    private void toggle(Ui ui, Block b, int x, int y) {
        boolean list = b.def.op.equals("list.get");
        Project.Var v = Project.find(list ? editor.work.project.lists : editor.work.project.vars, b.lit.get(list ? "l" : "v"));
        if (v == null) {
            return;
        }
        ui.p.box(x, y + 3, 10, 10, v.show ? Theme.BLUE : ui.p.theme.field(), v.show ? Theme.BLUE : ui.p.theme.muted());
        if (v.show) {
            ui.p.icon(Painter.CHECK, x + 2, y + 5, Theme.WHITE);
        }
        if (ui.over(x, y + 3, 10, 10)) {
            ui.tip = editor.labels.get(of("Im Spiel anzeigen", "Show in the game"));
        }
        ui.zone(x - 2, y + 1, 14, 14, () -> {
            v.show = !v.show;
            editor.work.commit();
        });
    }

    private int contentHeight() {
        int h = 12;
        if (search.text.isEmpty() && (category == Category.VARS || category == Category.LISTS || category == Category.OWN)) {
            h += 22;
        }
        for (Block b : templates()) {
            h += Box.of(b, editor.labels).stackHeight() + GAP;
        }
        return h;
    }

    private List<Block> templates() {
        Project project = editor.work.project;
        List<Block> out = new ArrayList<>();
        if (!search.text.isEmpty()) {
            for (BlockDef d : editor.labels.search(search.text, false)) {
                boolean needsVar = d.cat == Category.VARS && project.vars.isEmpty();
                boolean needsList = d.cat == Category.LISTS && project.lists.isEmpty();
                if (!needsVar && !needsList && !d.op.equals("var.get") && !d.op.equals("list.get")) {
                    out.add(Workspace.template(project, d.op));
                }
            }
            return out;
        }
        if (category == Category.VARS) {
            project.vars.forEach(v -> out.add(new Block(0, Library.get("var.get")).with("v", v.name)));
        } else if (category == Category.LISTS) {
            project.lists.forEach(v -> out.add(new Block(0, Library.get("list.get")).with("l", v.name)));
        } else if (category == Category.OWN) {
            for (Proc proc : project.procs) {
                Block b = new Block(0, Library.get("own.call"));
                Project.bind(b, proc);
                out.add(b);
            }
            if (!project.procs.isEmpty()) {
                out.add(new Block(0, Library.get("own.return")));
            }
            return out;
        }
        if ((category == Category.VARS || category == Category.LISTS) && out.isEmpty()) {
            return out;
        }
        for (BlockDef d : Library.all()) {
            boolean shown = d.cat == category && (d.easy || !editor.settings.easy || category == Category.LISTS);
            if (shown && !d.op.equals("var.get") && !d.op.equals("list.get")) {
                out.add(Workspace.template(project, d.op));
            }
        }
        return out;
    }
}
