package de.blockmakro.core.ui;

import static de.blockmakro.core.Txt.of;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Lang;
import de.blockmakro.core.Txt;
import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.InputDef.Kind;
import de.blockmakro.core.model.Proc;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Alle Fenster des Editors. Es ist immer höchstens eines offen. */
final class Dialogs {
    private final Editor editor;
    private Dialog open;

    Dialogs(Editor editor) {
        this.editor = editor;
    }

    private abstract static class Dialog {
        final Txt title;
        final int w;
        final int h;
        /** Feld, in das getippt wird. */
        Field focus;

        Dialog(Txt title, int w, int h) {
            this.title = title;
            this.w = w;
            this.h = h;
        }

        abstract void body(Ui ui, int x, int y, int bw, int bh);

        void enter() {
        }

        /** Liefert true, wenn das Fenster die Taste selbst verwendet. */
        boolean key(Keys.Press k) {
            return false;
        }

        void changed() {
        }
    }

    boolean isOpen() {
        return open != null;
    }

    void close() {
        open = null;
    }

    private String t(String de, String en) {
        return editor.labels.get(of(de, en));
    }

    private int width(String s) {
        return editor.host.textWidth(s);
    }

    void render(Ui ui, int width, int height, Theme theme) {
        if (open == null) {
            return;
        }
        Dialog d = open;
        ui.cover();
        Painter p = ui.p;
        p.fill(0, 0, width, height, theme.shade());
        int w = Math.min(d.w, width - 10);
        int h = Math.min(d.h, height - 10);
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        p.box(x, y, w, h, theme.panel(), theme.line());
        p.text(editor.labels.get(d.title), x + 12, y + 9, theme.panelText());
        ui.plain(x + w - 21, y + 5, 16, 14, Painter.CLOSE, "", false, null, this::close);
        p.fill(x + 1, y + 23, w - 2, 1, theme.line());
        d.body(ui, x + 12, y + 32, w - 24, h - 42);
    }

    void keyPressed(Keys.Press k) {
        Dialog d = open;
        if (d.key(k)) {
            return;
        }
        if (k.key() == Keys.ESCAPE) {
            close();
        } else if (k.key() == Keys.ENTER) {
            d.enter();
        } else if (d.focus != null && d.focus.key(k, editor.host)) {
            d.changed();
        }
    }

    void typed(int codePoint) {
        if (open != null && open.focus != null) {
            open.focus.typed(codePoint);
            open.changed();
        }
    }

    // ---------------------------------------------------------------- Namen und Fragen

    /** Fragt nach einem Text. {@code check} liefert eine Beschwerde oder null, wenn alles stimmt. */
    private void prompt(Txt title, String value, Txt ok, java.util.function.Function<String, Txt> check, Consumer<String> then) {
        Field f = Field.any(value, 40);
        open = new Dialog(title, 260, 92) {
            private Txt problem;

            {
                focus = f;
            }

            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                ui.field(f, x, y, bw, 18, true, () -> { });
                if (problem != null) {
                    ui.p.text(ui.p.fit(editor.labels.get(problem), bw), x, y + 22, Theme.RED);
                }
                String label = editor.labels.get(ok);
                ui.button(x + bw - width(label) - 20, y + bh - 14, width(label) + 20, 16, null, label, Theme.BLUE, true, null, this::enter);
            }

            @Override
            void enter() {
                String v = f.text.trim();
                problem = v.isEmpty() ? of("Bitte einen Namen eingeben.", "Please enter a name.") : check.apply(v);
                if (problem == null) {
                    close();
                    then.accept(v);
                }
            }

            @Override
            void changed() {
                problem = null;
            }
        };
    }

    void confirm(Txt title, Txt text, Txt yes, Runnable action) {
        open = new Dialog(title, 270, 100) {
            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                ui.p.paragraph(editor.labels.get(text), x, y, bw, ui.p.theme.panelText());
                String label = editor.labels.get(yes);
                int at = x + bw - width(label) - 20;
                ui.button(at, y + bh - 14, width(label) + 20, 16, null, label, Theme.RED, true, null, this::enter);
                String no = t("Abbrechen", "Cancel");
                ui.plain(at - width(no) - 24, y + bh - 14, width(no) + 18, 16, null, no, false, null, Dialogs.this::close);
            }

            @Override
            void enter() {
                close();
                action.run();
            }
        };
    }

    void newName(Kind kind, Consumer<String> then) {
        Project project = editor.work.project;
        Txt title = switch (kind) {
            case VAR -> of("Neue Variable", "New variable");
            case LIST -> of("Neue Liste", "New list");
            default -> of("Neue Nachricht", "New message");
        };
        prompt(title, "", of("Anlegen", "Create"), v -> taken(kind, v), v -> {
            if (kind == Kind.VAR) {
                project.vars.add(new Project.Var(v, true));
            } else if (kind == Kind.LIST) {
                project.lists.add(new Project.Var(v, false));
            }
            if (then != null) {
                then.accept(v);
            }
            editor.work.commit();
        });
    }

    void rename(Kind kind, String from) {
        prompt(of("Umbenennen", "Rename"), from, of("Umbenennen", "Rename"), v -> v.equals(from) ? null : taken(kind, v), v -> {
            editor.work.project.rename(kind, from, v);
            editor.work.commit();
        });
    }

    private Txt taken(Kind kind, String name) {
        Project p = editor.work.project;
        boolean used = kind == Kind.VAR ? Project.find(p.vars, name) != null
                : kind == Kind.LIST ? Project.find(p.lists, name) != null : p.messages().contains(name);
        return used ? of("Diesen Namen gibt es schon.", "This name is already in use.") : null;
    }

    // ---------------------------------------------------------------- Auswahl von Items, Blöcken, Mobs

    void pick(InputDef in, String value, Consumer<String> then) {
        Host.Catalog which = Labels.catalog(in.kind());
        List<Host.Entry> all = new ArrayList<>();
        in.options().forEach(o -> all.add(new Host.Entry(o.id(), editor.labels.get(o.label()))));
        Map<String, Txt> groups = new LinkedHashMap<>(which == Host.Catalog.MOBS ? Ids.MOB_GROUPS : Ids.GROUPS);
        if (which != Host.Catalog.MOBS) {
            groups.putAll(which == Host.Catalog.ITEMS ? Ids.ITEM_GROUPS : Ids.BLOCK_GROUPS);
        }
        groups.forEach((id, name) -> all.add(new Host.Entry(id, editor.labels.get(name))));
        all.addAll(editor.host.catalog(which));
        Txt title = switch (which) {
            case ITEMS -> of("Item wählen", "Choose an item");
            case BLOCKS -> of("Block wählen", "Choose a block");
            case MOBS -> of("Mob wählen", "Choose a mob");
        };
        Field query = Field.any("", 30);
        editor.ui.scrollTo("pick", 0);
        open = new Dialog(title, 270, 260) {
            private List<Host.Entry> shown = all;

            {
                focus = query;
            }

            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                Painter p = ui.p;
                ui.field(query, x, y, bw, 18, true, () -> { });
                if (query.text.isEmpty()) {
                    p.text(t("Tippen zum Suchen", "Type to search"), x + 8, y + 5, 0xFF5F6B85);
                }
                int top = y + 23;
                int h = bh - 23;
                int row = 18;
                int scroll = ui.scroll("pick", x, top, bw, h, shown.size() * row);
                p.c.clip(x, top, x + bw, top + h);
                for (int i = scroll / row; i < shown.size() && i * row - scroll < h; i++) {
                    Host.Entry e = shown.get(i);
                    int ry = top + i * row - scroll;
                    boolean enters = i == 0 && !query.text.isBlank(); // den nimmt die Eingabetaste
                    boolean hot = enters || ui.over(x, Math.max(ry, top), bw - 5, row) && ui.my < top + h;
                    if (hot || e.id().equals(value)) {
                        p.round(x, ry, bw - 5, row, hot ? p.theme.hover() : Theme.mix(p.theme.panel(), Theme.BLUE, 0.2));
                    }
                    if (which == Host.Catalog.MOBS || e.id().startsWith("#") || e.id().equals(Ids.ANY)) {
                        p.round(x + 5, ry + 5, 8, 8, which == Host.Catalog.MOBS ? 0xFF0B7F93 : Theme.BLUE);
                    } else {
                        p.c.item(e.id(), x + 2, ry + 1);
                    }
                    p.text(p.fit(e.name(), bw - 32), x + 22, ry + 6, p.theme.panelText());
                    int zy = Math.max(ry, top);
                    ui.zone(x, zy, bw - 5, Math.min(ry + row, top + h) - zy, () -> choose(e.id()));
                }
                p.c.unclip();
                if (shown.isEmpty()) {
                    p.text(t("Nichts gefunden.", "Nothing found."), x + 4, top + 6, p.theme.muted());
                }
            }

            private void choose(String id) {
                close();
                then.accept(id);
            }

            @Override
            void enter() {
                if (query.text.isBlank()) {
                    close();
                } else if (!shown.isEmpty()) {
                    choose(shown.get(0).id());
                }
            }

            @Override
            void changed() {
                String q = query.text.toLowerCase(Locale.ROOT).trim();
                shown = all.stream().filter(e -> rank(e, q) >= 0).sorted(Comparator.comparingInt(e -> rank(e, q))).toList();
                editor.ui.scrollTo("pick", 0);
            }
        };
    }

    /** Wie gut ein Eintrag zum Suchtext passt: 0 = genau, 1 = Anfang, 2 = Wortanfang, 3 = mittendrin, 4 = nur die Id, -1 = nicht. */
    private static int rank(Host.Entry e, String q) {
        String name = e.name().toLowerCase(Locale.ROOT);
        if (name.equals(q)) {
            return 0;
        }
        if (name.startsWith(q)) {
            return 1;
        }
        if (name.contains(" " + q) || name.contains("-" + q)) {
            return 2;
        }
        return name.contains(q) ? 3 : e.id().contains(q.replace(' ', '_')) ? 4 : -1;
    }

    void key(Consumer<String> then) {
        open = new Dialog(of("Taste wählen", "Choose a key"), 230, 74) {
            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                ui.p.paragraph(t("Drücke jetzt die gewünschte Taste. Esc bricht ab.", "Press the key you want now. Esc cancels."),
                        x, y, bw, ui.p.theme.panelText());
            }

            @Override
            boolean key(Keys.Press k) {
                close();
                if (k.key() != Keys.ESCAPE) {
                    then.accept(k.name());
                }
                return true;
            }
        };
    }

    // ---------------------------------------------------------------- Eigener Block

    /** Legt einen eigenen Block an oder ändert ihn. */
    void ownBlock(Proc existing) {
        final class Row {
            final Field name;
            final String old;
            boolean bool;

            Row(String name, boolean bool, String old) {
                this.name = Field.any(name, 24);
                this.bool = bool;
                this.old = old;
            }
        }
        List<Row> rows = new ArrayList<>();
        if (existing != null) {
            existing.params.forEach(q -> rows.add(new Row(q.name(), q.bool(), q.name())));
        }
        Field name = Field.any(existing == null ? "" : existing.name, 40);
        Txt title = existing == null ? of("Neuer Block", "New block") : of("Block bearbeiten", "Edit block");
        open = new Dialog(title, 290, 226) {
            private Txt problem;

            {
                focus = name;
            }

            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                Painter p = ui.p;
                p.text(t("Name", "Name"), x, y + 5, p.theme.muted());
                ui.field(name, x + 40, y, bw - 40, 18, focus == name, () -> focus = name);
                p.text(t("Eingaben", "Inputs"), x, y + 28, p.theme.muted());
                int ry = y + 40;
                for (Row r : List.copyOf(rows)) {
                    ui.field(r.name, x, ry, bw - 126, 16, focus == r.name, () -> focus = r.name);
                    ui.plain(x + bw - 122, ry, 102, 16, null, r.bool ? t("wahr / falsch", "true / false")
                            : t("Zahl oder Text", "number or text"), false, null, () -> r.bool = !r.bool);
                    ui.plain(x + bw - 16, ry, 16, 16, Painter.CLOSE, "", false, t("Eingabe entfernen", "Remove input"), () -> {
                        rows.remove(r);
                        focus = name;
                    });
                    ry += 19;
                }
                if (rows.size() < 5) {
                    ui.plain(x, ry, width(t("Eingabe hinzufügen", "Add input")) + 24, 16, Painter.PLUS, t("Eingabe hinzufügen", "Add input"),
                            false, null, () -> {
                                Row r = new Row(t("Wert ", "value ") + (rows.size() + 1), false, null);
                                rows.add(r);
                                focus = r.name;
                            });
                }
                if (problem != null) {
                    p.text(p.fit(editor.labels.get(problem), bw - 80), x, y + bh - 9, Theme.RED);
                }
                String ok = t("Fertig", "Done");
                ui.button(x + bw - width(ok) - 20, y + bh - 14, width(ok) + 20, 16, null, ok, Theme.BLUE, true, null, this::enter);
            }

            @Override
            boolean key(Keys.Press k) {
                if (k.key() == Keys.TAB) {
                    List<Field> fields = new ArrayList<>(List.of(name));
                    rows.forEach(r -> fields.add(r.name));
                    focus = fields.get((fields.indexOf(focus) + 1) % fields.size());
                    return true;
                }
                return false;
            }

            @Override
            void enter() {
                if (name.text.isBlank()) {
                    problem = of("Bitte einen Namen eingeben.", "Please enter a name.");
                    return;
                }
                List<Proc.Param> params = new ArrayList<>();
                Map<String, String> renamed = new HashMap<>();
                for (Row r : rows) {
                    String n = r.name.text.trim();
                    if (n.isEmpty() || params.stream().anyMatch(q -> q.name().equals(n))) {
                        problem = of("Jede Eingabe braucht einen eigenen Namen.", "Every input needs its own name.");
                        return;
                    }
                    params.add(new Proc.Param(n, r.bool));
                    if (r.old != null) {
                        renamed.put(r.old, n);
                    }
                }
                close();
                save(existing, name.text.trim(), params, renamed);
            }
        };
    }

    private void save(Proc existing, String name, List<Proc.Param> params, Map<String, String> renamed) {
        Project project = editor.work.project;
        if (existing == null) {
            Proc proc = project.addProc(name);
            proc.params.addAll(params);
            Block define = project.create("own.define");
            define.proc = proc;
            define.x = editor.work.project.viewX + editor.work.width / project.zoom * 0.35;
            define.y = editor.work.project.viewY + 40;
            for (Box b : editor.work.boxes()) {
                define.y = Math.max(define.y, b.y + b.stackHeight() + 24);
            }
            project.scripts.add(define);
            editor.work.commit();
            editor.work.reveal(define.id);
            return;
        }
        Proc proc = project.proc(existing.id);
        if (proc == null) {
            return;
        }
        Block define = project.definition(proc);
        if (define != null) {
            List<Block> gone = new ArrayList<>();
            define.forEach(b -> {
                if (b.def.op.startsWith("own.arg")) {
                    String to = renamed.get(b.lit.get("name"));
                    boolean bool = params.stream().anyMatch(q -> q.name().equals(to) && q.bool());
                    if (to == null || bool != b.def.op.equals("own.argbool")) {
                        gone.add(b);
                    } else {
                        b.lit.put("name", to);
                    }
                }
            });
            gone.forEach(Block::detach);
        }
        proc.name = name;
        proc.params.clear();
        proc.params.addAll(params);
        project.forEach(b -> {
            if (b.proc == proc && b.def.op.equals("own.call")) {
                Map<String, String> lit = new HashMap<>(b.lit);
                Map<String, Block> plug = new HashMap<>(b.plug);
                b.lit.clear();
                b.plug.clear();
                renamed.forEach((from, to) -> {
                    if (lit.containsKey(from)) {
                        b.lit.put(to, lit.get(from));
                    }
                    Block v = plug.get(from);
                    boolean fits = v != null && b.inputs().stream().anyMatch(in -> in.name().equals(to) && in.accepts(v.def));
                    if (fits) {
                        b.plug.put(to, v);
                    }
                });
                Project.bind(b, proc);
            }
        });
        editor.work.commit();
    }

    // ---------------------------------------------------------------- Projekte

    void projects() {
        editor.saveNow();
        editor.ui.scrollTo("projects", 0);
        open = new Dialog(of("Projekte", "Projects"), 380, 270) {
            private List<Projects.Info> list = editor.store.list();

            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                Painter p = ui.p;
                int side = 128;
                int lw = bw - side - 12;
                p.box(x, y, lw, bh, p.theme.field(), p.theme.line());
                int scroll = ui.scroll("projects", x, y + 2, lw - 2, bh - 4, list.size() * 18);
                p.c.clip(x + 1, y + 1, x + lw - 1, y + bh - 1);
                int ry = y + 2 - scroll;
                for (Projects.Info i : list) {
                    boolean current = i.name().equals(editor.work.project.name);
                    boolean hot = ui.over(x, ry, lw - 5, 18) && ui.my >= y && ui.my < y + bh;
                    if (hot || current) {
                        p.fill(x + 1, ry, lw - 5, 18, current ? 0xFFD3E2FF : 0xFFEDF1F8);
                    }
                    p.text(p.fit(i.name(), lw - 24), x + 8, ry + 5, p.theme.fieldText());
                    if (ry + 18 > y && ry < y + bh) {
                        ui.zone(x, Math.max(ry, y), lw - 5, Math.min(18, y + bh - ry), () -> {
                            close();
                            if (!current) {
                                editor.openProject(i.name());
                                editor.work.showAll();
                            }
                        });
                    }
                    ry += 18;
                }
                p.c.unclip();
                if (list.isEmpty()) {
                    p.paragraph(t("Hier erscheinen deine Projekte, sobald du den ersten Block ablegst.",
                            "Your projects appear here as soon as you drop the first block."), x + 8, y + 8, lw - 16, 0xFF5F6B85);
                }
                int bx = x + bw - side;
                int by = y;
                by = action(ui, bx, by, side, t("Neues Projekt", "New project"), null, () -> newProject());
                by = action(ui, bx, by, side, t("Umbenennen", "Rename"), null, () -> renameProject());
                by = action(ui, bx, by, side, t("Verdoppeln", "Duplicate"), null, () -> duplicateProject());
                by = action(ui, bx, by, side, t("Löschen", "Delete"),
                        t("Verschiebt das offene Projekt in den Ordner „papierkorb“", "Moves the open project to the folder “papierkorb”"),
                        () -> deleteProject());
                by += 8;
                by = action(ui, bx, by, side, t("Text exportieren", "Export as text"),
                        t("Kopiert das offene Projekt in die Zwischenablage, zum Beispiel für eine Nachricht",
                                "Copies the open project to the clipboard, for example for a message"), () -> {
                            editor.host.setClipboard(ProjectIO.write(editor.work.project));
                            editor.toast(t("Projekt kopiert. Du kannst es jetzt irgendwo einfügen.",
                                    "Project copied. You can paste it anywhere now."));
                        });
                by = action(ui, bx, by, side, t("Text importieren", "Import text"),
                        t("Liest ein Projekt aus der Zwischenablage", "Reads a project from the clipboard"), () -> importProject());
                action(ui, bx, by, side, t("Ordner öffnen", "Open folder"),
                        t("Hier liegen alle Projekte als JSON-Dateien. Neue Dateien erscheinen in der Liste.",
                                "All projects are stored here as JSON files. New files appear in the list."), editor.host::openFolder);
            }

            private int action(Ui ui, int x, int y, int w, String label, String tip, Runnable run) {
                ui.plain(x, y, w, 18, null, label, false, tip, run);
                return y + 22;
            }
        };
    }

    private Txt nameTaken(String name) {
        return editor.store.exists(Projects.clean(name)) ? of("Diesen Namen gibt es schon.", "This name is already in use.") : null;
    }

    private void newProject() {
        prompt(of("Neues Projekt", "New project"), editor.store.free(t("Mein Makro", "My macro")), of("Anlegen", "Create"),
                this::nameTaken, v -> editor.openNew(new Project(Projects.clean(v))));
    }

    private void renameProject() {
        Project p = editor.work.project;
        prompt(of("Projekt umbenennen", "Rename project"), p.name, of("Umbenennen", "Rename"),
                v -> Projects.clean(v).equals(p.name) ? null : nameTaken(v), v -> {
                    String to = Projects.clean(v);
                    try {
                        editor.store.rename(p.name, to);
                        editor.work.project.name = to;
                        editor.settings.project = to;
                        editor.settings.save();
                    } catch (IOException e) {
                        editor.toast(t("Umbenennen hat nicht geklappt.", "Could not rename."));
                    }
                });
    }

    private void duplicateProject() {
        Project copy = ProjectIO.read(ProjectIO.write(editor.work.project));
        copy.name = editor.store.free(copy.name);
        close();
        editor.openNew(copy);
        editor.work.changes++;
        editor.saveNow();
        editor.toast(t("Kopie geöffnet: ", "Opened copy: ") + copy.name);
    }

    private void deleteProject() {
        String name = editor.work.project.name;
        confirm(of("Projekt löschen?", "Delete project?"),
                of("„{0}“ wandert in den Ordner „papierkorb“.", "“{0}” is moved to the folder “papierkorb”.").with(name),
                of("Löschen", "Delete"), () -> {
                    try {
                        editor.saveNow();
                        editor.store.delete(name);
                        List<Projects.Info> rest = editor.store.list();
                        if (rest.isEmpty()) {
                            editor.openNew(new Project(editor.store.free(t("Mein Makro", "My macro"))));
                        } else {
                            editor.openProject(rest.get(0).name());
                        }
                    } catch (IOException e) {
                        editor.toast(t("Löschen hat nicht geklappt.", "Could not delete."));
                    }
                });
    }

    private void importProject() {
        try {
            Project p = ProjectIO.read(editor.host.clipboard());
            p.name = editor.store.free(p.name);
            close();
            editor.openNew(p);
            editor.work.changes++;
            editor.saveNow();
            editor.work.showAll();
            editor.toast(t("Importiert: ", "Imported: ") + p.name);
        } catch (IllegalArgumentException e) {
            editor.toast(t("In der Zwischenablage ist kein Projekt.", "There is no project on the clipboard."));
        }
    }

    // ---------------------------------------------------------------- Einstellungen, Hilfe, Server

    void settings() {
        Settings s = editor.settings;
        open = new Dialog(of("Einstellungen", "Settings"), 300, 206) {
            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                Painter p = ui.p;
                p.text(t("Sprache", "Language"), x, y + 5, p.theme.muted());
                ui.plain(x + 86, y, 60, 16, null, "Deutsch", s.lang == Lang.DE, null, () -> editor.setLanguage(Lang.DE));
                ui.plain(x + 150, y, 60, 16, null, "English", s.lang == Lang.EN, null, () -> editor.setLanguage(Lang.EN));
                p.text(t("Größe", "Size"), x, y + 27, p.theme.muted());
                ui.plain(x + 86, y + 22, 16, 16, Painter.MINUS, "", false, null, () -> size(-1));
                p.center(s.size == 0 ? t("automatisch", "automatic") : s.size + "x", x + 104, y + 27, 68, p.theme.panelText());
                ui.plain(x + 174, y + 22, 16, 16, Painter.PLUS, "", false, null, () -> size(1));
                int cy = y + 48;
                ui.check(x, cy, bw, t("Einsteigermodus: nur die wichtigsten Blöcke", "Beginner mode: only the main blocks"), s.easy, () -> {
                    s.easy = !s.easy;
                    s.save();
                });
                ui.check(x, cy + 19, bw, t("Beim Start den Editor schließen", "Close the editor on start"), s.closeOnStart, () -> {
                    s.closeOnStart = !s.closeOnStart;
                    s.save();
                });
                ui.check(x, cy + 38, bw, t("Dunkle Farben", "Dark colours"), s.dark, () -> {
                    s.dark = !s.dark;
                    s.save();
                });
                int sy = cy + 62;
                String server = editor.host.server();
                if (server != null && s.servers.contains(server)) {
                    ui.plain(x, sy, bw, 16, null, t("Makros auf diesem Server wieder sperren", "Lock macros on this server again"), false,
                            null, () -> {
                                s.servers.remove(server);
                                s.save();
                                editor.engine.stop(null);
                            });
                } else {
                    p.paragraph(t("Tasten änderst du in Minecraft unter Optionen, Steuerung, Tastenbelegung.",
                            "Change keys in Minecraft under Options, Controls, Key Binds."), x, sy, bw, p.theme.muted());
                }
            }

            private void size(int by) {
                s.size = Math.max(0, Math.min(6, s.size + by));
                s.save();
            }
        };
    }

    void help() {
        editor.ui.scrollTo("help", 0);
        open = new Dialog(of("Hilfe", "Help"), 420, 300) {
            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                Painter p = ui.p;
                int left = 206;
                p.text(t("Beispiele", "Examples"), x, y, p.theme.muted());
                int top = y + 12;
                int listH = bh - 34;
                int row = 43;
                int scroll = ui.scroll("help", x, top, left + 6, listH, Examples.ALL.size() * row - 3);
                p.c.clip(x, top, x + left + 6, top + listH);
                int ry = top - scroll;
                for (Examples.Example e : Examples.ALL) {
                    int from = Math.max(ry, top);
                    int seen = Math.min(ry + row - 3, top + listH) - from;
                    if (seen > 0) {
                        boolean hot = ui.over(x, from, left, seen);
                        p.box(x, ry, left, row - 3, hot ? p.theme.hover() : p.theme.panel(), hot ? Theme.BLUE : p.theme.line());
                        p.text(editor.labels.get(e.title()), x + 7, ry + 5, p.theme.panelText());
                        List<String> lines = Painter.wrap(p.host, editor.labels.get(e.about()), left - 14);
                        for (int i = 0; i < Math.min(2, lines.size()); i++) {
                            String line = i == 1 && lines.size() > 2 ? p.fit(lines.get(i) + " …", left - 14) : lines.get(i);
                            p.text(line, x + 7, ry + 16 + i * 10, p.theme.muted());
                        }
                        if (hot) {
                            ui.tip = editor.labels.get(e.about());
                        }
                        ui.zone(x, from, left, seen, () -> {
                            close();
                            editor.openExample(e);
                            editor.toast(editor.labels.get(e.about()));
                        });
                    }
                    ry += row;
                }
                p.c.unclip();
                String tutorial = t("Tutorial starten", "Start tutorial");
                ui.button(x, y + bh - 16, left, 18, Painter.PLAY, tutorial, Theme.BLUE, true, null, () -> {
                    close();
                    editor.openNew(new Project(editor.store.free(t("Tutorial", "Tutorial"))));
                    editor.tutorial.begin();
                });
                int kx = x + left + 14;
                int kw = bw - left - 14;
                p.text(t("Bedienung", "Controls"), kx, y, p.theme.muted());
                String[][] keys = {
                    {t("Rechtsklick", "Right-click"), t("Menü zum Block", "menu for the block")},
                    {t("Mausrad", "Mouse wheel"), t("rollen", "scroll")},
                    {t("Strg + Mausrad", "Ctrl + wheel"), t("Zoom", "zoom")},
                    {t("Strg + Ziehen", "Ctrl + drag"), t("nur einen Block", "one block only")},
                    {t("Strg + Z / Y", "Ctrl + Z / Y"), t("rückgängig / wieder", "undo / redo")},
                    {t("Strg + C / V", "Ctrl + C / V"), t("kopieren / einfügen", "copy / paste")},
                    {t("Strg + D", "Ctrl + D"), t("verdoppeln", "duplicate")},
                    {t("Strg + F", "Ctrl + F"), t("Block suchen", "find a block")},
                    {t("Strg + Enter", "Ctrl + Enter"), "Start"},
                    {t("Entf", "Del"), t("löschen", "delete")}};
                int ky = y + 14;
                for (String[] k : keys) {
                    p.text(k[0], kx, ky, p.theme.panelText());
                    ky += 9;
                    p.text(p.fit(k[1], kw - 6), kx + 6, ky, p.theme.muted());
                    ky += 13;
                }
            }
        };
    }

    void server() {
        String server = editor.host.server();
        if (server == null) {
            return;
        }
        open = new Dialog(of("Makros auf diesem Server", "Macros on this server"), 300, 132) {
            @Override
            void body(Ui ui, int x, int y, int bw, int bh) {
                ui.p.paragraph(t("Viele Server verbieten Makros und sperren Spieler dafür. Schalte sie nur frei, wenn die Regeln von "
                        + server + " das erlauben.", "Many servers forbid macros and ban players for using them. Only unlock them if the rules of "
                        + server + " allow it."), x, y, bw, ui.p.theme.panelText());
                String yes = t("Ist hier erlaubt, freischalten", "It is allowed here, unlock");
                int at = x + bw - width(yes) - 16;
                ui.button(at, y + bh - 14, width(yes) + 16, 16, null, yes, Theme.AMBER, true, null, this::enterNow);
                String no = t("Abbrechen", "Cancel");
                ui.plain(x, y + bh - 14, width(no) + 16, 16, null, no, false, null, Dialogs.this::close);
            }

            private void enterNow() {
                editor.settings.servers.add(server);
                editor.settings.save();
                close();
            }
        };
    }
}
