package de.blockmakro.core.ui;

import static de.blockmakro.core.Txt.of;

import de.blockmakro.core.Txt;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.Category;
import de.blockmakro.core.model.Project;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Führt Schritt für Schritt zum ersten eigenen Makro. Jeder Schritt erkennt selbst, wann er geschafft ist. */
final class Tutorial {
    enum Spot { START, NONE }

    private record Step(Txt text, Category category, Spot spot, Predicate<Tutorial> done) {
    }

    private static final List<Step> STEPS = List.of(
            new Step(of("Willkommen! Hier steuerst du deine Figur mit Blöcken. In ein paar Schritten baust du dein erstes Makro.",
                    "Welcome! Here you control your character with blocks. You will build your first macro in a few steps."),
                    null, Spot.NONE, null),
            new Step(of("Öffne „Ereignisse“ und ziehe „wenn Makro startet“ auf die große Fläche.",
                    "Open “Events” and drag “when macro starts” onto the large area."),
                    Category.EVENTS, Spot.NONE, t -> t.any(b -> b.def.op.equals("event.start"))),
            new Step(of("Öffne „Bewegung“ und hänge „gehe vorwärts 1 Blöcke“ unten an den Startblock. Er rastet ein.",
                    "Open “Movement” and attach “walk forward 1 blocks” below the start block. It snaps into place."),
                    Category.MOVE, Spot.NONE, t -> t.any(b -> b.def.op.equals("move.walk") && t.underStart(b))),
            new Step(of("Klicke in dem Block auf die 1 und tippe 3.", "Click the 1 in that block and type 3."),
                    null, Spot.NONE, t -> t.any(b -> b.def.op.equals("move.walk") && t.underStart(b)
                            && !b.lit.getOrDefault("n", "1").equals("1") && !b.lit.getOrDefault("n", "").isBlank())),
            new Step(of("Klicke oben auf „Start“. Deine Figur läuft los, du siehst sie hinter den Blöcken.",
                    "Click “Start” at the top. Your character starts walking, you can see it behind the blocks."),
                    null, Spot.START, t -> t.started),
            new Step(of("Jetzt eine Schleife: Ziehe aus „Steuerung“ den Block „solange … wiederhole“ unter deinen Laufblock.",
                    "Now a loop: drag “while … repeat” from “Control” below your walking block."),
                    Category.CONTROL, Spot.NONE, t -> t.any(b -> b.def.op.equals("ctl.while"))),
            new Step(of("Die Schleife braucht eine Bedingung. Ziehe aus „Sensoren“ den Block „ist Block vorne frei?“ in das leere Sechseck.",
                    "The loop needs a condition. Drag “is block in front free?” from “Sensors” into the empty hexagon."),
                    Category.SENSE, Spot.NONE, t -> t.any(b -> b.def.op.equals("ctl.while") && b.plug.containsKey("c"))),
            new Step(of("Lege noch „gehe vorwärts 1 Blöcke“ in die Schleife hinein. Dann läuft die Figur, solange der Weg frei ist.",
                    "Put another “walk forward 1 blocks” inside the loop. The character then walks as long as the way is free."),
                    Category.MOVE, Spot.NONE, t -> t.any(b -> b.def.op.equals("move.walk") && t.insideWhile(b))),
            new Step(of("Geschafft! Unter „?“ findest du fertige Beispiele. Oben schaltest du von „Einsteiger“ auf „Alle Blöcke“ um.",
                    "Done! You will find ready-made examples under “?”. At the top you can switch from “Beginner” to “All blocks”."),
                    null, Spot.NONE, null));

    private final Editor editor;
    private final Map<Spot, int[]> spots = new EnumMap<>(Spot.class);
    private boolean started;

    Tutorial(Editor editor) {
        this.editor = editor;
    }

    boolean done() {
        return editor.settings.lesson < 0 || editor.settings.lesson >= STEPS.size();
    }

    void begin() {
        go(0);
    }

    private void go(int step) {
        started = false;
        editor.settings.lesson = step >= STEPS.size() ? -1 : step;
        editor.settings.save();
    }

    void started() {
        started = true;
    }

    /** Merkt sich, wo ein Bedienelement liegt, damit es hervorgehoben werden kann. */
    void mark(Spot spot, int x, int y, int w, int h) {
        spots.put(spot, new int[] {x, y, w, h});
    }

    private boolean any(Predicate<Block> test) {
        Project p = editor.work.project;
        boolean[] hit = new boolean[1];
        p.forEach(b -> hit[0] |= test.test(b));
        return hit[0];
    }

    private boolean underStart(Block b) {
        return b.root().def.op.equals("event.start");
    }

    private boolean insideWhile(Block b) {
        for (Block a = b; a.parent != null; a = a.parent) {
            if (a.parent.def.op.equals("ctl.while") && a.parent.branch[0] == a) {
                return true;
            }
        }
        return false;
    }

    void render(Ui ui) {
        if (done()) {
            return;
        }
        int at = editor.settings.lesson;
        Step step = STEPS.get(at);
        if (step.done != null && !editor.work.dragging() && step.done.test(this)) {
            editor.host.clickSound();
            go(at + 1);
            return;
        }
        Painter p = ui.p;
        Labels l = editor.labels;
        highlight(p, step);

        int w = Math.min(230, editor.work.width - 12);
        List<String> lines = Painter.wrap(p.host, l.get(step.text), w - 20);
        int h = lines.size() * 10 + 44;
        int x = editor.work.left + editor.work.width - w - 6;
        int y = editor.work.top + editor.work.height - h - 6;
        p.c.layer();
        p.round(x + 2, y + 2, w, h, 0x30000000);
        p.box(x, y, w, h, p.theme.panel(), Theme.BLUE);
        p.text(l.get(of("Schritt {0} von {1}", "Step {0} of {1}").with(at + 1, STEPS.size())), x + 10, y + 7, Theme.BLUE);
        // Fortschritt
        int barW = w - 20;
        p.fill(x + 10, y + 17, barW, 2, p.theme.line());
        p.fill(x + 10, y + 17, barW * (at + 1) / STEPS.size(), 2, Theme.BLUE);
        int ty = y + 24;
        for (String s : lines) {
            p.text(s, x + 10, ty, p.theme.panelText());
            ty += 10;
        }
        boolean last = at == STEPS.size() - 1;
        if (step.done == null) {
            String next = l.get(last ? of("Fertig", "Finish") : of("Los geht’s", "Let’s go"));
            int bw = p.host.textWidth(next) + 16;
            ui.button(x + w - bw - 8, y + h - 18, bw, 13, null, next, Theme.BLUE, true, null, () -> go(at + 1));
        }
        if (!last) {
            String skip = l.get(of("Tutorial beenden", "End tutorial"));
            ui.plain(x + 8, y + h - 18, p.host.textWidth(skip) + 12, 13, null, skip, false, null, () -> go(STEPS.size()));
        }
    }

    private void highlight(Painter p, Step step) {
        int[] r = null;
        if (step.category != null && editor.palette.category != step.category) {
            int row = Math.min(22, Math.max(15, (editor.palette.height - 8) / Category.values().length));
            r = new int[] {editor.palette.left, editor.palette.top + 4 + step.category.ordinal() * row, Palette.CATEGORY_W, row};
        } else if (step.spot != Spot.NONE) {
            r = spots.get(step.spot);
        }
        if (r == null) {
            return;
        }
        int glow = System.currentTimeMillis() / 400 % 2 == 0 ? Theme.GLOW : 0xFFF0A800;
        p.c.layer();
        p.fill(r[0], r[1] - 2, r[2], 2, glow);
        p.fill(r[0], r[1] + r[3], r[2], 2, glow);
        p.fill(r[0] - 2, r[1] - 2, 2, r[3] + 4, glow);
        p.fill(r[0] + r[2], r[1] - 2, 2, r[3] + 4, glow);
    }
}
