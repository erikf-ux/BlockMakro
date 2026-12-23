package de.blockmakro.core.ui;

import static de.blockmakro.core.Txt.of;

import de.blockmakro.core.Range;
import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.InputDef.Kind;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import de.blockmakro.core.run.Engine;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Der Blockeditor. Er zeichnet auf eine {@link Canvas} und bekommt Maus und Tastatur gemeldet,
 * weiß aber nichts von Minecraft. Dadurch ist er in jeder Version derselbe.
 */
public final class Editor {
    static final int BAR_H = 24;
    static final int STATUS_H = 16;
    private static final int BANNER_H = 20;
    private static final int HINT_AFTER_MS = 500;

    final Host host;
    public final Engine engine;
    public final Settings settings;
    final Projects store;
    final Labels labels;
    final Ui ui = new Ui();
    final Workspace work;
    final Palette palette;
    final Dialogs dialogs;
    final Tutorial tutorial;

    private int width = 640;
    private int height = 360;
    private double mouseX;
    private double mouseY;
    private Popup popup;
    private SlotEdit slot;
    private Press press;
    private boolean panning;
    private String toast;
    private long toastUntil;
    private Block hintBlock;
    private long hintSince;
    private int savedChanges;
    private long lastChange;
    private int seenChanges;

    /** Eintrag eines Aufklappmenüs. */
    record Entry(String text, Runnable action, boolean checked, boolean danger) {
        Entry(String text, Runnable action) {
            this(text, action, false, false);
        }
    }

    private record Popup(int x, int y, List<Entry> entries) {
    }

    /** Gedrückte Maustaste, aus der noch ein Klick oder ein Ziehen werden kann. */
    private record Press(double x, double y, Box block, Box template, boolean single) {
    }

    /** Feld, in das gerade getippt wird, mit dem Wert und dem Text von vorher. */
    private record SlotEdit(int blockId, InputDef in, Field field, String value, String shown) {
    }

    public Editor(Host host, Engine engine, Settings settings, Projects store) {
        this.host = host;
        this.engine = engine;
        this.settings = settings;
        this.store = store;
        this.labels = new Labels(host, settings.lang);
        this.work = new Workspace(labels, new Project("Projekt"));
        this.palette = new Palette(this);
        this.dialogs = new Dialogs(this);
        this.tutorial = new Tutorial(this);
        loadLast();
    }

    private void loadLast() {
        String name = settings.project;
        if (!name.isEmpty() && store.exists(name)) {
            openProject(name);
            return;
        }
        Project p = new Project(store.free(labels.get(of("Mein Makro", "My macro"))));
        openNew(p);
    }

    // ---------------------------------------------------------------- Projekte

    void openProject(String name) {
        saveNow();
        try {
            use(store.load(name));
        } catch (IOException e) {
            toast(labels.get(of("Konnte nicht öffnen: ", "Could not open: ")) + e.getMessage());
        }
    }

    void openNew(Project p) {
        saveNow();
        use(p);
    }

    private void use(Project p) {
        engine.stop(null);
        engine.clearNotice();
        work.open(p);
        savedChanges = work.changes;
        seenChanges = work.changes;
        settings.project = p.name;
        settings.save();
    }

    /** Legt ein Beispiel als neues Projekt an und öffnet es. */
    void openExample(Examples.Example example) {
        Project p = example.create(settings.lang);
        p.name = store.free(labels.get(example.title()));
        openNew(p);
        work.changes++;
        saveNow();
        work.showAll();
    }

    /** Speichert, wenn sich etwas geändert hat. */
    public void saveNow() {
        if (work.changes == savedChanges) {
            return;
        }
        try {
            store.save(work.project);
            savedChanges = work.changes;
            settings.project = work.project.name;
            settings.save();
        } catch (IOException e) {
            toast(labels.get(of("Speichern hat nicht geklappt: ", "Could not save: ")) + e.getMessage());
        }
    }

    boolean saved() {
        return work.changes == savedChanges;
    }

    /** Projekt, das zuletzt bearbeitet wurde. Es lässt sich auch ohne Editor starten. */
    public Project project() {
        return work.project;
    }

    /** Beim Öffnen aufrufen. */
    public void opened() {
        labels.forgetNames();
        work.touch();
        revealNotice();
    }

    public void closed() {
        commitSlot();
        if (work.dragging()) {
            work.revert();
        }
        popup = null;
        dialogs.close();
        press = null;
        panning = false;
        saveNow();
    }

    void toast(String text) {
        toast = text;
        toastUntil = System.currentTimeMillis() + 3500;
    }

    void setLanguage(de.blockmakro.core.Lang lang) {
        settings.lang = lang;
        labels.lang = lang;
        work.touch();
        settings.save();
    }

    // ---------------------------------------------------------------- Starten

    /** Sind Makros hier erlaubt? Auf fremden Servern erst nach dem Freischalten. */
    public static boolean allowed(Host host, Settings settings) {
        return host.server() == null || settings.servers.contains(host.server());
    }

    void start() {
        commitSlot();
        if (!allowed(host, settings)) {
            dialogs.server();
            return;
        }
        saveNow();
        engine.start(work.project);
        tutorial.started();
        if (settings.closeOnStart && engine.state() == Engine.State.RUNNING && tutorial.done()) {
            host.close();
        }
        revealNotice();
    }

    private void startAt(int blockId) {
        if (!allowed(host, settings)) {
            dialogs.server();
            return;
        }
        engine.startAt(work.project, blockId);
    }

    private void step() {
        commitSlot();
        if (!allowed(host, settings)) {
            dialogs.server();
            return;
        }
        engine.step(work.project);
    }

    private void revealNotice() {
        Engine.Notice n = engine.notice();
        if (n != null && n.blockId() != 0) {
            work.reveal(n.blockId());
        }
    }

    // ---------------------------------------------------------------- Zeichnen

    public void resize(int w, int h) {
        width = w;
        height = h;
    }

    private void arrange() {
        boolean banner = !allowed(host, settings);
        int top = BAR_H + (banner ? BANNER_H : 0);
        palette.left = 0;
        palette.top = top;
        palette.width = Math.max(130, Math.min(210, width / 4));
        palette.height = height - top;
        work.left = palette.right();
        work.top = top;
        work.width = width - work.left;
        work.height = height - top - STATUS_H;
    }

    public void render(Canvas c, double mx, double my) {
        mouseX = mx;
        mouseY = my;
        arrange();
        if (work.dragging()) {
            edgeScroll();
        }
        if (work.changes != seenChanges) {
            seenChanges = work.changes;
            lastChange = System.currentTimeMillis();
        } else if (!saved() && System.currentTimeMillis() - lastChange > 1500) {
            saveNow();
        }
        Theme theme = settings.dark ? Theme.DARK : Theme.LIGHT;
        Painter p = new Painter(c, host, theme);
        ui.begin(p, mx, my);
        ui.live = popup == null && !dialogs.isOpen() && !work.dragging();

        Engine.Notice notice = engine.notice();
        int errorId = notice != null && notice.error() ? notice.blockId() : 0;
        BlockPainter blocks = new BlockPainter(p, labels, engine::active, errorId, work.selected);
        // Während das Makro läuft, scheint das Spiel durch.
        boolean running = engine.state() == Engine.State.RUNNING;
        work.render(p, blocks, running ? theme.work() & 0xFFFFFF | 0x70000000 : theme.work());
        renderSlot(p);
        if (work.project.scripts.isEmpty() && !work.dragging()) {
            emptyHint(p);
        }
        palette.render(ui);
        bar(theme);
        status(theme, notice);
        if (errorId != 0) {
            bubble(p, notice);
        }
        tutorial.render(ui);

        Box hover = palette.hovered();
        if (hover != null && ui.live) {
            // Breite Vorlagen ragen beim Überfahren aus der Palette heraus.
            c.layer();
            new BlockPainter(p, labels, id -> false, 0, 0).stack(hover, 0, height);
        }
        if (work.dragging()) {
            if (palette.contains(mx, my)) {
                c.layer();
                p.fill(palette.left, palette.top, palette.right(), palette.height, 0xC0C0392B);
                p.icon(Painter.TRASH, palette.right() / 2 - 3, palette.top + palette.height / 2 - 14, Theme.WHITE);
                p.center(labels.get(of("Loslassen zum Löschen", "Release to delete")), palette.left,
                        palette.top + palette.height / 2, palette.right(), Theme.WHITE);
            }
            work.renderDragged(p, blocks);
        }
        dialogs.render(ui, width, height, theme);
        if (popup != null) {
            ui.cover();
            renderPopup();
        }
        hint(p, hover);
        if (toast != null && System.currentTimeMillis() < toastUntil) {
            c.layer();
            int w = Math.min(width - 20, host.textWidth(toast) + 20);
            p.round((width - w) / 2, height - 46, w, 18, 0xF022304F);
            p.center(p.fit(toast, w - 12), (width - w) / 2, height - 41, w, Theme.WHITE);
        }
    }

    private void bar(Theme theme) {
        Painter p = ui.p;
        p.fill(0, 0, width, BAR_H, theme.bar());
        int x = 5;
        String name = p.fit(work.project.name + (saved() ? "" : " *"), Math.max(60, width / 6));
        int w = host.textWidth(name) + 24;
        ui.button(x, 4, w, 16, Painter.FOLDER, name, 0xFF3A4C74, true,
                labels.get(of("Projekte öffnen, kopieren und teilen", "Open, copy and share projects")), dialogs::projects);
        x += w + 10;

        Engine.State state = engine.state();
        String start = labels.get(of("Start", "Start"));
        w = host.textWidth(start) + 24;
        ui.button(x, 4, w, 16, Painter.PLAY, start, Theme.GREEN, true,
                labels.get(of("Makro von vorn starten", "Start the macro from the beginning")), this::start);
        tutorial.mark(Tutorial.Spot.START, x, 4, w, 16);
        x += w + 4;
        boolean paused = state == Engine.State.PAUSED;
        ui.button(x, 4, 20, 16, paused ? Painter.PLAY : Painter.PAUSE, "", Theme.AMBER, state != Engine.State.IDLE,
                labels.get(paused ? of("Weiter", "Resume") : of("Pause", "Pause")), () -> {
                    if (engine.state() == Engine.State.PAUSED) {
                        engine.resume();
                    } else {
                        engine.pause();
                    }
                });
        x += 24;
        ui.button(x, 4, 20, 16, Painter.STOP, "", Theme.RED, state != Engine.State.IDLE,
                labels.get(of("Stopp: alles anhalten", "Stop everything")),
                () -> engine.stop(of("Gestoppt.", "Stopped.")));
        x += 24;
        ui.button(x, 4, 20, 16, Painter.STEP, "", Theme.BLUE, state != Engine.State.RUNNING,
                labels.get(of("Einzelschritt: nur den nächsten Block ausführen", "Single step: run only the next block")), this::step);
        x += 30;
        ui.button(x, 4, 20, 16, Painter.UNDO, "", 0xFF3A4C74, work.canUndo(),
                labels.get(of("Rückgängig (Strg+Z)", "Undo (Ctrl+Z)")), work::undo);
        x += 24;
        ui.button(x, 4, 20, 16, Painter.REDO, "", 0xFF3A4C74, work.canRedo(),
                labels.get(of("Wiederholen (Strg+Y)", "Redo (Ctrl+Y)")), work::redo);

        int right = width - 25;
        ui.button(right, 4, 20, 16, Painter.CLOSE, "", 0xFF3A4C74, true, labels.get(of("Editor schließen (Esc)", "Close editor (Esc)")),
                host::close);
        right -= 24;
        ui.button(right, 4, 20, 16, Painter.GEAR, "", 0xFF3A4C74, true, labels.get(of("Einstellungen", "Settings")), dialogs::settings);
        right -= 24;
        ui.button(right, 4, 20, 16, Painter.HELP, "", 0xFF3A4C74, true, labels.get(of("Hilfe, Tutorial und Beispiele",
                "Help, tutorial and examples")), dialogs::help);
        String mode = labels.get(settings.easy ? of("Einsteiger", "Beginner") : of("Alle Blöcke", "All blocks"));
        w = host.textWidth(mode) + 14;
        right -= w + 8;
        if (right > x + 26) {
            ui.button(right, 4, w, 16, null, mode, 0xFF3A4C74, true,
                    labels.get(of("Zwischen wenigen und allen Blöcken wechseln", "Switch between a few and all blocks")), () -> {
                        settings.easy = !settings.easy;
                        settings.save();
                    });
        }
        if (!allowed(host, settings)) {
            p.fill(0, BAR_H, width, BANNER_H, 0xFFFFE8B8);
            String text = labels.get(of("Auf diesem Server sind Makros gesperrt, weil viele Server sie verbieten.",
                    "Macros are locked on this server because many servers forbid them."));
            String unlock = labels.get(of("Freischalten …", "Unlock …"));
            int bw = host.textWidth(unlock) + 12;
            p.text(p.fit(text, width - bw - 24), 8, BAR_H + 6, 0xFF6B4300);
            ui.button(width - bw - 6, BAR_H + 3, bw, 14, null, unlock, Theme.AMBER, true, null, dialogs::server);
        }
    }

    private void status(Theme theme, Engine.Notice notice) {
        Painter p = ui.p;
        int y = height - STATUS_H;
        int x = work.left;
        p.fill(x, y, width - x, STATUS_H, theme.panel());
        p.fill(x, y, width - x, 1, theme.line());
        String text;
        int color = theme.muted();
        switch (engine.state()) {
            case RUNNING -> {
                text = labels.get(engine.running() == 0 ? of("Läuft und wartet auf ein Ereignis", "Running, waiting for an event")
                        : of("Läuft", "Running"));
                color = Theme.GREEN;
            }
            case PAUSED -> {
                text = labels.get(of("Pause", "Paused"));
                color = Theme.AMBER;
            }
            default -> {
                int n = work.project.blockCount();
                text = notice != null ? labels.get(notice.text())
                        : labels.get(n == 1 ? of("1 Block", "1 block") : of(n + " Blöcke", n + " blocks"));
                color = notice != null && notice.error() ? settings.dark ? 0xFFFF8A7A : Theme.RED : color;
            }
        }
        String zoom = Math.round(work.project.zoom * 100) + " %";
        int right = width - 18;
        ui.plain(right, y + 2, 14, 12, Painter.CENTER, "", false, labels.get(of("Alles zeigen", "Show everything")), work::showAll);
        right -= 16;
        ui.plain(right, y + 2, 14, 12, Painter.PLUS, "", false, labels.get(of("Größer (Strg und Mausrad)", "Larger (Ctrl and mouse wheel)")),
                () -> work.zoom(1.2, work.left + work.width / 2.0, work.top + work.height / 2.0));
        right -= 34;
        p.center(zoom, right, y + 5, 34, theme.muted());
        right -= 16;
        ui.plain(right, y + 2, 14, 12, Painter.MINUS, "", false, labels.get(of("Kleiner", "Smaller")),
                () -> work.zoom(1 / 1.2, work.left + work.width / 2.0, work.top + work.height / 2.0));
        p.text(p.fit(text, right - x - 14), x + 7, y + 5, color);
    }

    private void emptyHint(Painter p) {
        String text = labels.get(of("Ziehe Blöcke von links hierher.", "Drag blocks from the left to here."));
        p.center(text, work.left, work.top + work.height / 2 - 4, work.width, p.theme.muted());
    }

    /** Fehlermeldung direkt am Block. */
    private void bubble(Painter p, Engine.Notice notice) {
        Box b = work.find(notice.blockId());
        if (b == null) {
            return;
        }
        List<String> lines = Painter.wrap(host, labels.get(notice.text()), 170);
        int w = 24;
        for (String s : lines) {
            w = Math.max(w, host.textWidth(s) + 16);
        }
        int h = lines.size() * 10 + 8;
        int x = Math.max(work.left + 4, Math.min(width - w - 4, work.toScreenX(b.x) + 6));
        int y = work.toScreenY(b.y + (b.block.def.isReporter() ? b.h : b.rowY[0] + b.rowH[0])) + 7;
        if (y < work.top || y + h > work.top + work.height) {
            y = Math.max(work.top + 4, Math.min(work.top + work.height - h - 4, y));
        }
        p.c.layer();
        for (int i = 0; i < 5; i++) {
            p.fill(x + 12 - i, y - 5 + i, 1 + 2 * i, 1, Theme.RED);
        }
        p.box(x, y, w, h, 0xFFFFF1EF, Theme.RED);
        int ty = y + 5;
        for (String s : lines) {
            p.text(s, x + 8, ty, 0xFF7A1F14);
            ty += 10;
        }
        ui.zone(x, y, w, h, engine::clearNotice);
    }

    private void hint(Painter p, Box palettBlock) {
        String text = ui.tip;
        Block over = null;
        if (text == null && popup == null && !dialogs.isOpen() && !work.dragging() && slot == null && press == null) {
            Box b = palettBlock != null ? palettBlock : work.contains(mouseX, mouseY) && ui.live ? work.at(mouseX, mouseY) : null;
            over = b == null ? null : b.block;
        }
        if (over != hintBlock) {
            hintBlock = over;
            hintSince = System.currentTimeMillis();
        }
        if (over != null && System.currentTimeMillis() - hintSince > HINT_AFTER_MS) {
            text = labels.get(over.def.help);
        }
        if (text == null || text.isEmpty()) {
            return;
        }
        List<String> lines = Painter.wrap(host, text, 190);
        int w = 0;
        for (String s : lines) {
            w = Math.max(w, host.textWidth(s) + 12);
        }
        int h = lines.size() * 10 + 7;
        int x = (int) Math.max(3, Math.min(width - w - 3, mouseX + 10));
        int y = (int) (mouseY + 16 + h > height ? mouseY - h - 6 : mouseY + 16);
        p.c.layer();
        p.box(x, y, w, h, 0xF522304F, 0xFF52638C);
        int ty = y + 4;
        for (String s : lines) {
            p.text(s, x + 6, ty, Theme.WHITE);
            ty += 10;
        }
    }

    private void edgeScroll() {
        if (!work.contains(mouseX, mouseY)) {
            return;
        }
        int edge = 22;
        double dx = mouseX > work.left + work.width - edge ? -5 : 0;
        double dy = mouseY < work.top + edge ? 5 : mouseY > work.top + work.height - edge ? -5 : 0;
        if (dx != 0 || dy != 0) {
            work.pan(dx, dy);
            work.drag(mouseX, mouseY);
        }
    }

    // ---------------------------------------------------------------- Aufklappmenü

    void openPopup(double x, double y, List<Entry> entries) {
        popup = new Popup((int) x, (int) y, entries);
        ui.scrollTo("popup", 0);
    }

    private void renderPopup() {
        Painter p = ui.p;
        int w = 70;
        for (Entry e : popup.entries) {
            w = Math.max(w, host.textWidth(e.text) + 28);
        }
        w = Math.min(w, 240);
        int row = 14;
        int content = popup.entries.size() * row;
        int h = Math.min(content + 6, Math.max(60, Math.min(230, height - 30)));
        int x = Math.max(3, Math.min(width - w - 3, popup.x));
        int y = popup.y + h > height - 3 ? Math.max(3, popup.y - h - 16) : popup.y;
        p.round(x + 2, y + 2, w, h, 0x30000000);
        p.box(x, y, w, h, p.theme.panel(), p.theme.line());
        int scroll = ui.scroll("popup", x + 1, y + 3, w - 2, h - 6, content);
        p.c.clip(x + 1, y + 3, x + w - 1, y + h - 3);
        int ry = y + 3 - scroll;
        for (Entry e : popup.entries) {
            if (ry + row > y && ry < y + h) {
                boolean hot = ui.over(x, Math.max(ry, y + 3), w, row) && mouseY < y + h - 3;
                if (hot) {
                    p.fill(x + 2, ry, w - 4, row, p.theme.hover());
                }
                if (e.checked) {
                    p.icon(Painter.CHECK, x + 6, ry + 4, Theme.BLUE);
                }
                p.text(p.fit(e.text, w - 24), x + 17, ry + 3, e.danger ? Theme.RED : p.theme.panelText());
                ui.zone(x, Math.max(ry, y + 3), w, Math.min(row, y + h - 3 - ry), () -> {
                    popup = null;
                    host.clickSound();
                    e.action.run();
                });
            }
            ry += row;
        }
        p.c.unclip();
    }

    // ---------------------------------------------------------------- Felder in Blöcken

    private void renderSlot(Painter p) {
        if (slot == null) {
            return;
        }
        Box b = work.find(slot.blockId);
        Box.Part part = b == null ? null : partOf(b, slot.in.name());
        if (part == null) {
            slot = null;
            return;
        }
        double z = work.project.zoom;
        p.c.clip(work.left, work.top, work.left + work.width, work.top + work.height);
        p.c.push(work.left - work.project.viewX * z, work.top - work.project.viewY * z, z);
        p.pill(b.x + part.x - 1, b.y + part.y - 1, part.w + 2, part.h + 2, Theme.BLUE);
        p.pill(b.x + part.x, b.y + part.y, part.w, part.h, Theme.WHITE);
        slot.field.render(p, b.x + part.x + 5, b.y + part.y + 2, part.w - 8, 0xFF22304F, true);
        p.c.pop();
        p.c.unclip();
        if (slot.in.kind() == Kind.NUM) {
            rangeHint(p, work.toScreenX(b.x + part.x), work.toScreenY(b.y + part.y + part.h) + 5);
        }
    }

    /** Erklärt beim Tippen einer Zahl, dass auch Bereiche gehen. */
    private void rangeHint(Painter p, int x, int y) {
        Range range = Range.parse(slot.field.text);
        String text = labels.get(range == null ? of("Auch möglich: 2 bis 5", "Also possible: 2 to 5")
                : of("Jedes Mal zufällig von {0} bis {1}", "Random every time, from {0} to {1}").with(range.from(), range.to()));
        int w = host.textWidth(text) + 12;
        int left = Math.max(work.left + 3, Math.min(width - w - 3, x));
        p.c.layer();
        p.box(left, y, w, 15, range == null ? 0xF522304F : 0xF51E5A33, range == null ? 0xFF52638C : 0xFF5BD37A);
        p.text(text, left + 6, y + 4, Theme.WHITE);
    }

    private static Box.Part partOf(Box b, String input) {
        for (Box.Part part : b.parts) {
            if (part.in != null && part.in.name().equals(input)) {
                return part;
            }
        }
        return null;
    }

    private void commitSlot() {
        if (slot != null) {
            Block b = work.project.find(slot.blockId);
            if (b != null && slot.in.kind() == Kind.NUM) {
                boolean same = slot.field.text.equals(slot.shown) && !slot.shown.isBlank();
                b.lit.put(slot.in.name(), same ? slot.value : Range.clean(slot.field.text, settings.lang));
            }
            slot = null;
            work.commit();
        }
    }

    private void slotChanged() {
        Block b = work.project.find(slot.blockId);
        if (b != null) {
            b.lit.put(slot.in.name(), slot.field.text);
            work.touch();
        }
    }

    private void editSlot(Block b, InputDef in) {
        String value = b.lit.getOrDefault(in.name(), "");
        String shown = labels.value(in, value);
        slot = new SlotEdit(b.id, in, in.kind() == Kind.NUM ? Field.number(shown) : Field.any(shown, 200), value, shown);
        work.selected = b.id;
    }

    /** Springt mit Tab zum nächsten Textfeld im selben Skript. */
    private void nextSlot() {
        int id = slot.blockId;
        String name = slot.in.name();
        commitSlot();
        Box current = work.find(id);
        if (current == null) {
            return;
        }
        Block root = current.block.root();
        List<Object[]> fields = new ArrayList<>();
        root.forEach(b -> {
            for (InputDef in : b.inputs()) {
                if (in.typed() && !b.plug.containsKey(in.name())) {
                    fields.add(new Object[] {b, in});
                }
            }
        });
        for (int i = 0; i < fields.size(); i++) {
            Block b = (Block) fields.get(i)[0];
            if (b.id == id && ((InputDef) fields.get(i)[1]).name().equals(name)) {
                Object[] next = fields.get((i + 1) % fields.size());
                editSlot((Block) next[0], (InputDef) next[1]);
                return;
            }
        }
    }

    private void openSlot(Block b, InputDef in, double x, double y) {
        work.selected = b.id;
        String value = b.lit.getOrDefault(in.name(), "");
        switch (in.kind()) {
            case NUM, TEXT -> editSlot(b, in);
            case BOOL -> toast(labels.get(of("Hier passt ein sechseckiger Block hinein, zum Beispiel aus „Sensoren“.",
                    "A hexagonal block goes here, for example from “Sensors”.")));
            case MENU -> {
                List<Entry> entries = new ArrayList<>();
                for (InputDef.Opt o : in.options()) {
                    entries.add(new Entry(labels.get(o.label()), () -> set(b, in, o.id()), o.id().equals(value), false));
                }
                openPopup(x, y, entries);
            }
            case ITEM, BLOCK, MOB -> dialogs.pick(in, value, v -> set(b, in, v));
            case KEY -> dialogs.key(v -> set(b, in, v));
            case VAR, LIST, MSG -> openNames(b, in, value, x, y);
        }
    }

    private void openNames(Block b, InputDef in, String value, double x, double y) {
        Project project = work.project;
        List<Entry> entries = new ArrayList<>();
        List<String> names = switch (in.kind()) {
            case VAR -> project.vars.stream().map(v -> v.name).toList();
            case LIST -> project.lists.stream().map(v -> v.name).toList();
            default -> project.messages();
        };
        for (String n : names) {
            entries.add(new Entry(n, () -> set(b, in, n), n.equals(value), false));
        }
        entries.add(new Entry(labels.get(of("Neu …", "New …")), () -> dialogs.newName(in.kind(), n -> set(b, in, n))));
        if (!value.isEmpty()) {
            entries.add(new Entry(labels.get(of("Umbenennen …", "Rename …")), () -> dialogs.rename(in.kind(), value)));
        }
        openPopup(x, y, entries);
    }

    private void set(Block b, InputDef in, String value) {
        Block now = work.project.find(b.id);
        if (now != null) {
            now.lit.put(in.name(), value);
            work.commit();
        }
    }

    // ---------------------------------------------------------------- Maus

    /** @param button 0 links, 1 rechts, 2 Mitte */
    public void mouseDown(double x, double y, int button, boolean ctrl, boolean shift) {
        mouseX = x;
        mouseY = y;
        if (popup != null) {
            if (!ui.click(x, y)) {
                popup = null;
            }
            return;
        }
        if (dialogs.isOpen()) {
            if (button == 0) {
                ui.click(x, y);
            }
            return;
        }
        if (slot != null) {
            Box b = work.find(slot.blockId);
            Box.Part part = b == null ? null : partOf(b, slot.in.name());
            double wx = work.toWorldX(x);
            double wy = work.toWorldY(y);
            if (part != null && b.partAt(wx, wy) == part) {
                slot.field.click(host, wx - b.x - part.x - 5);
                return;
            }
            commitSlot();
        }
        if (button == 2) {
            panning = work.contains(x, y);
            return;
        }
        boolean wasSearching = palette.searching;
        palette.searching = false;
        if (button == 0 && ui.click(x, y)) {
            return;
        }
        if (palette.contains(x, y)) {
            Box template = palette.at(x, y);
            if (template != null && button == 0) {
                press = new Press(x, y, null, template, false);
            } else if (template != null && button == 1) {
                paletteMenu(template.block, x, y);
            } else {
                palette.searching = wasSearching && template == null;
            }
            return;
        }
        if (!work.contains(x, y)) {
            return;
        }
        Box b = work.at(x, y);
        if (button == 1) {
            if (b != null) {
                blockMenu(b.block, x, y);
            } else {
                workspaceMenu(x, y);
            }
        } else if (b != null) {
            press = new Press(x, y, b, null, ctrl || shift);
        } else {
            work.selected = 0;
            panning = true;
        }
    }

    public void mouseMove(double x, double y) {
        double dx = x - mouseX;
        double dy = y - mouseY;
        mouseX = x;
        mouseY = y;
        if (panning) {
            work.pan(dx, dy);
            return;
        }
        if (press != null && !work.dragging() && Math.hypot(x - press.x, y - press.y) > 3) {
            beginDrag();
        }
        if (work.dragging()) {
            work.drag(x, y);
        }
    }

    private void beginDrag() {
        Press from = press;
        if (from.template != null) {
            Block copy = work.project.copy(from.template.block, false);
            work.begin(copy, from.x - from.template.x, from.y - from.template.y);
            return;
        }
        Box b = from.block;
        double wx = work.toWorldX(from.x);
        double wy = work.toWorldY(from.y);
        Box.Part part = b.partAt(wx, wy);
        if (part != null && part.param != null) {
            Block arg = work.project.create(part.paramBool ? "own.argbool" : "own.arg").with("name", part.param);
            work.begin(arg, wx - b.x - part.x, wy - b.y - part.y);
            return;
        }
        work.pick(b, from.x, from.y, from.single);
    }

    public void mouseUp(double x, double y, int button) {
        mouseX = x;
        mouseY = y;
        panning = false;
        Press from = press;
        press = null;
        if (work.dragging()) {
            if (palette.contains(x, y)) {
                deleteDragged();
            } else {
                work.drop();
            }
            return;
        }
        if (from == null || button != 0) {
            return;
        }
        if (from.template != null) {
            // Ein Klick ohne Ziehen legt den Block auf die Fläche.
            work.addAtFreeSpot(work.project.copy(from.template.block, false));
            work.commit();
            return;
        }
        Box b = from.block;
        Box.Part part = b.partAt(work.toWorldX(x), work.toWorldY(y));
        work.selected = b.block.id;
        if (part != null && part.in != null && part.plug == null) {
            openSlot(b.block, part.in, work.toScreenX(b.x + part.x), work.toScreenY(b.y + part.y + part.h) + 2);
        }
    }

    public void wheel(double x, double y, double amount, boolean ctrl, boolean shift) {
        if (ui.wheel(x, y, amount) || popup != null || dialogs.isOpen()) {
            return;
        }
        if (work.contains(x, y)) {
            if (ctrl) {
                work.zoom(amount > 0 ? 1.15 : 1 / 1.15, x, y);
            } else if (shift) {
                work.pan(amount * 30, 0);
            } else {
                work.pan(0, amount * 30);
            }
        }
    }

    // ---------------------------------------------------------------- Menüs

    private void deleteDragged() {
        Block b = work.dragged();
        if (usedDefinition(b)) {
            work.revert();
            return;
        }
        if (b.def.op.equals("own.define")) {
            work.project.procs.remove(b.proc);
        }
        work.discard();
    }

    /** Eine Definition darf erst weg, wenn ihr Block nirgends mehr vorkommt. */
    private boolean usedDefinition(Block b) {
        if (!b.def.op.equals("own.define")) {
            return false;
        }
        boolean[] used = new boolean[1];
        work.project.forEach(o -> used[0] |= o.proc == b.proc && o.def.op.equals("own.call"));
        if (used[0]) {
            toast(labels.get(of("Dein Block wird noch benutzt. Lösche zuerst die Stellen, an denen er vorkommt.",
                    "Your block is still in use. Delete the places where it is used first.")));
        }
        return used[0];
    }

    private void delete(int id, boolean single) {
        Block b = work.project.find(id);
        if (b == null || usedDefinition(b)) {
            return;
        }
        if (b.def.op.equals("own.define")) {
            work.project.procs.remove(b.proc);
        }
        work.delete(b, single);
        work.commit();
    }

    private void duplicate(int id) {
        Block b = work.project.find(id);
        if (b != null && !b.def.op.equals("own.define")) {
            work.duplicate(b);
            work.commit();
        }
    }

    private void copy(int id, boolean all) {
        Block b = work.project.find(id);
        if (b != null) {
            host.setClipboard(ProjectIO.writeChain(b, all));
            toast(labels.get(of("Kopiert.", "Copied.")));
        }
    }

    private void paste(double x, double y) {
        if (work.paste(host.clipboard(), x, y)) {
            work.commit();
        } else {
            toast(labels.get(of("In der Zwischenablage sind keine Blöcke.", "There are no blocks on the clipboard.")));
        }
    }

    private void blockMenu(Block b, double x, double y) {
        work.selected = b.id;
        int id = b.id;
        List<Entry> e = new ArrayList<>();
        if (!b.root().def.isReporter() && !b.root().def.op.equals("own.define")) {
            e.add(new Entry(labels.get(of("Diesen Stapel ausführen", "Run this stack")), () -> startAt(id)));
        }
        if (b.def.op.equals("own.define")) {
            e.add(new Entry(labels.get(of("Block bearbeiten …", "Edit block …")), () -> dialogs.ownBlock(b.proc)));
        } else {
            e.add(new Entry(labels.get(of("Verdoppeln", "Duplicate")), () -> duplicate(id)));
        }
        e.add(new Entry(labels.get(of("Kopieren", "Copy")), () -> copy(id, false)));
        if (b.next != null) {
            e.add(new Entry(labels.get(of("Ab hier alles kopieren", "Copy from here on")), () -> copy(id, true)));
        }
        e.add(new Entry(labels.get(of("Löschen", "Delete")), () -> delete(id, true), false, true));
        if (b.next != null) {
            e.add(new Entry(labels.get(of("Ab hier alles löschen", "Delete from here on")), () -> delete(id, false), false, true));
        }
        openPopup(x, y, e);
    }

    private void workspaceMenu(double x, double y) {
        List<Entry> e = new ArrayList<>();
        e.add(new Entry(labels.get(of("Einfügen", "Paste")), () -> paste(x, y)));
        e.add(new Entry(labels.get(of("Aufräumen", "Tidy up")), work::tidy));
        e.add(new Entry(labels.get(of("Alles zeigen", "Show everything")), work::showAll));
        if (!work.project.scripts.isEmpty()) {
            e.add(new Entry(labels.get(of("Alle Blöcke löschen", "Delete all blocks")), () -> dialogs.confirm(
                    of("Alle Blöcke löschen?", "Delete all blocks?"),
                    of("Mit „Rückgängig“ holst du sie zurück.", "“Undo” brings them back."), of("Löschen", "Delete"), () -> {
                        work.project.scripts.clear();
                        work.project.procs.clear();
                        work.commit();
                    }), false, true));
        }
        openPopup(x, y, e);
    }

    private void paletteMenu(Block template, double x, double y) {
        List<Entry> e = new ArrayList<>();
        Project project = work.project;
        if (template.def.op.equals("var.get") || template.def.op.equals("list.get")) {
            Kind kind = template.def.inputs.get(0).kind();
            String name = template.lit.get(template.def.inputs.get(0).name());
            e.add(new Entry(labels.get(of("Umbenennen …", "Rename …")), () -> dialogs.rename(kind, name)));
            e.add(new Entry(labels.get(of("Löschen", "Delete")), () -> {
                boolean[] used = new boolean[1];
                project.forEach(b -> b.inputs().forEach(in -> used[0] |= in.kind() == kind && name.equals(b.lit.get(in.name()))));
                if (used[0]) {
                    toast(labels.get(of("„{0}“ wird noch benutzt.", "“{0}” is still in use.").with(name)));
                } else {
                    List<Project.Var> list = kind == Kind.VAR ? project.vars : project.lists;
                    list.remove(Project.find(list, name));
                    work.commit();
                }
            }, false, true));
        } else if (template.def.op.equals("own.call")) {
            e.add(new Entry(labels.get(of("Bearbeiten …", "Edit …")), () -> dialogs.ownBlock(template.proc)));
            e.add(new Entry(labels.get(of("Definition zeigen", "Show definition")), () -> {
                Block d = project.definition(template.proc);
                if (d != null) {
                    work.selected = d.id;
                    work.reveal(d.id);
                }
            }));
        }
        if (!e.isEmpty()) {
            openPopup(x, y, e);
        }
    }

    // ---------------------------------------------------------------- Tastatur

    /** Liefert true, wenn der Editor die Taste verwendet hat. */
    public boolean key(Keys.Press k) {
        if (popup != null) {
            if (k.key() == Keys.ESCAPE) {
                popup = null;
            }
            return true;
        }
        if (dialogs.isOpen()) {
            dialogs.keyPressed(k);
            return true;
        }
        if (slot != null) {
            switch (k.key()) {
                case ENTER, ESCAPE -> commitSlot();
                case TAB -> nextSlot();
                default -> {
                    if (slot.field.key(k, host)) {
                        slotChanged();
                    }
                }
            }
            return true;
        }
        if (palette.searching) {
            if (k.key() == Keys.ESCAPE) {
                palette.searching = false;
                palette.search.clear();
            } else if (k.key() == Keys.ENTER) {
                palette.searching = false;
            } else {
                palette.search.key(k, host);
                ui.scrollTo("palette", 0);
            }
            return true;
        }
        if (work.dragging()) {
            if (k.key() == Keys.ESCAPE) {
                press = null;
                work.revert();
            }
            return true;
        }
        return shortcut(k);
    }

    private boolean shortcut(Keys.Press k) {
        if (k.ctrl()) {
            switch (k.key()) {
                case Z -> {
                    if (k.shift()) {
                        work.redo();
                    } else {
                        work.undo();
                    }
                }
                case Y -> work.redo();
                case C -> copy(work.selected, false);
                case X -> {
                    copy(work.selected, false);
                    delete(work.selected, true);
                }
                case V -> {
                    boolean inside = work.contains(mouseX, mouseY);
                    paste(inside ? mouseX : work.left + 40, inside ? mouseY : work.top + 40);
                }
                case D -> duplicate(work.selected);
                case F -> palette.searching = true;
                case S -> {
                    saveNow();
                    toast(labels.get(of("Gespeichert. Das passiert auch von allein.", "Saved. This also happens by itself.")));
                }
                case PLUS -> work.zoom(1.2, work.left + work.width / 2.0, work.top + work.height / 2.0);
                case MINUS -> work.zoom(1 / 1.2, work.left + work.width / 2.0, work.top + work.height / 2.0);
                case ZERO -> work.zoom(1 / work.project.zoom, work.left + work.width / 2.0, work.top + work.height / 2.0);
                case ENTER -> start();
                default -> {
                    return false;
                }
            }
            return true;
        }
        switch (k.key()) {
            case ESCAPE -> host.close();
            case DELETE, BACKSPACE -> delete(work.selected, true);
            case F1 -> dialogs.help();
            default -> {
                return false;
            }
        }
        return true;
    }

    public void typed(int codePoint) {
        if (popup != null) {
            return;
        }
        if (dialogs.isOpen()) {
            dialogs.typed(codePoint);
        } else if (slot != null) {
            slot.field.typed(codePoint);
            slotChanged();
        } else if (palette.searching) {
            palette.search.typed(codePoint);
            ui.scrollTo("palette", 0);
        }
    }

    /** Wird gerade Text eingegeben? Dann darf die Editor-Taste den Editor nicht schließen. */
    public boolean typing() {
        return slot != null || palette.searching || dialogs.isOpen();
    }
}
