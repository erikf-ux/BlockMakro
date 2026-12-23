package de.blockmakro.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import de.blockmakro.core.Lang;
import de.blockmakro.core.SimGame;
import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.lib.Library;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.Category;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.run.Engine;
import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

/** Bedient den Editor wie ein Mensch: mit Maus und Tastatur. */
public class EditorTest {
    private static final int W = 960;
    private static final int H = 540;

    private Path dir;
    private TestHost host;
    private SimGame game;
    private Editor e;

    @Before
    public void setUp() throws Exception {
        dir = Files.createTempDirectory("blockmakro-test");
        host = new TestHost();
        game = new SimGame();
        Settings s = new Settings(dir.resolve("settings.json"));
        s.lesson = -1;
        s.easy = false;
        e = new Editor(host, new Engine(game), s, new Projects(dir.resolve("projekte")));
        e.resize(W, H);
        render(0, 0);
    }

    private void render(double x, double y) {
        ImageCanvas c = new ImageCanvas(W, H, 1, Color.BLACK);
        e.render(c, x, y);
        assertTrue("Zeichenbefehle nicht ausgeglichen", c.balanced());
    }

    private void drag(double x0, double y0, double x1, double y1, boolean ctrl) {
        render(x0, y0);
        e.mouseDown(x0, y0, 0, ctrl, false);
        for (int i = 1; i <= 5; i++) {
            double x = x0 + (x1 - x0) * i / 5;
            double y = y0 + (y1 - y0) * i / 5;
            e.mouseMove(x, y);
            render(x, y);
        }
        e.mouseUp(x1, y1, 0);
        render(x1, y1);
    }

    private void click(double x, double y) {
        render(x, y);
        e.mouseDown(x, y, 0, false, false);
        e.mouseUp(x, y, 0);
        render(x, y);
    }

    /** Zieht eine Vorlage so auf die Fläche, dass ihre linke obere Ecke dort landet. */
    private Block fromPalette(String op, double x, double y) {
        e.palette.show(Library.get(op).cat);
        render(0, 0);
        for (int scroll = 0; scroll < 3000; scroll += 40) {
            e.ui.scrollTo("palette", scroll);
            render(0, 0);
            for (int py = e.palette.top + 30; py < H - 20; py += 4) {
                Box b = e.palette.at(e.palette.left + Palette.CATEGORY_W + 12, py);
                if (b != null && b.block.def.op.equals(op) && b.y > e.palette.top + 30 && b.y + 10 < H) {
                    double gx = b.x + 3;
                    double gy = b.y + (b.block.def.shape == de.blockmakro.core.model.Shape.HAT ? 12 : b.h / 2.0);
                    if (b.block.branch.length > 0) {
                        gy = b.y + 6;
                    }
                    if (b.block.def.isReporter()) {
                        gx = b.x + 9;
                    }
                    int before = e.work.selected;
                    drag(gx, gy, x + gx - b.x, y + gy - b.y, false);
                    assertTrue(op + " wurde nicht gezogen", before != e.work.selected);
                    return e.work.project.find(e.work.selected);
                }
            }
        }
        throw new AssertionError("nicht in der Palette: " + op);
    }

    private double sx(Box b) {
        return e.work.toScreenX(b.x);
    }

    private double sy(Box b) {
        return e.work.toScreenY(b.y);
    }

    private Box box(Block b) {
        Box box = e.work.find(b.id);
        assertNotNull(b.def.op, box);
        return box;
    }

    private Block below(Block b, String op) {
        Box at = box(b);
        return fromPalette(op, sx(at) + 5, sy(at) + at.h + 4);
    }

    private Block inside(Block b, int branch, String op) {
        Box at = box(b);
        return fromPalette(op, sx(at) + Box.ARM + 4, sy(at) + at.branchY[branch] + 3);
    }

    private Block into(Block b, String slot, String op) {
        Box at = box(b);
        for (Box.Part p : at.parts) {
            if (p.in != null && p.in.name().equals(slot)) {
                return fromPalette(op, sx(at) + p.x + 2, sy(at) + p.y - 1);
            }
        }
        throw new AssertionError("kein Feld " + slot);
    }

    private Block hat() {
        return fromPalette("event.start", e.work.left + 40, e.work.top + 40);
    }

    private void type(String s) {
        s.codePoints().forEach(e::typed);
    }

    private void press(Keys k, boolean ctrl) {
        e.key(new Keys.Press(k, "", ctrl, false));
        render(0, 0);
    }

    // ---------------------------------------------------------------- Bauen

    @Test
    public void buildsAWholeWhileMacroByMouseAndRunsIt() {
        Block hat = hat();
        Block loop = below(hat, "ctl.while");
        Block free = into(loop, "c", "sen.free");
        Block walk = inside(loop, 0, "move.walk");
        Block mine = below(loop, "act.mine");
        assertEquals(1, e.work.project.scripts.size());
        assertSame(loop, hat.next);
        assertSame(free, loop.plug.get("c"));
        assertSame(walk, loop.branch[0]);
        assertSame(mine, loop.next);

        game.set(0, 64, 4, "dirt");
        e.start();
        for (int i = 0; i < 400 && e.engine.state() == Engine.State.RUNNING; i++) {
            e.engine.tick();
            game.physics();
        }
        assertEquals("läuft bis vor den Block", 3.5, game.pz, 0.15);
        assertEquals("und baut ihn ab", "air", game.id(0, 64, 4));
        assertEquals("Editor schließt beim Start", 1, host.closed);
    }

    @Test
    public void insertingInTheMiddleKeepsTheRest() {
        Block hat = hat();
        Block first = below(hat, "move.walk");
        Block last = below(first, "move.jump");
        Block mid = below(first, "act.eat");
        assertSame(mid, first.next);
        assertSame(last, mid.next);
        assertEquals(1, e.work.project.scripts.size());
    }

    @Test
    public void loopWrapsAroundExistingBlocks() {
        Block hat = hat();
        Block walk = below(hat, "move.walk");
        Block jump = below(walk, "move.jump");
        Box at = box(walk);
        // Die Öffnung der Schleife genau auf den Laufblock setzen
        Block loop = fromPalette("ctl.repeat", sx(at) - Box.ARM + 2, sy(at) - 20 + 2);
        assertSame(loop, hat.next);
        assertSame(walk, loop.branch[0]);
        assertSame(jump, walk.next);
    }

    @Test
    public void attachesAboveAScript() {
        Block walk = fromPalette("move.walk", e.work.left + 60, e.work.top + 140);
        Box at = box(walk);
        Block hat = fromPalette("event.start", sx(at) + 3, sy(at) - 26 - 2);
        assertSame(walk, hat.next);
        assertEquals(1, e.work.project.scripts.size());
    }

    @Test
    public void roundBlocksDoNotFitIntoConditions() {
        Block loop = fromPalette("ctl.while", e.work.left + 60, e.work.top + 60);
        Block pos = into(loop, "c", "sen.pos");
        assertTrue(loop.plug.isEmpty());
        assertTrue(e.work.project.scripts.contains(pos));
    }

    @Test
    public void droppingOnAFilledSlotReleasesTheOldBlock() {
        Block wait = fromPalette("ctl.wait", e.work.left + 60, e.work.top + 60);
        Block add = into(wait, "n", "op.add");
        assertSame(add, wait.plug.get("n"));
        Box b = box(add);
        Block random = fromPalette("op.random", sx(b) - 4, sy(b) + 1);
        assertSame(random, wait.plug.get("n"));
        assertTrue(e.work.project.scripts.contains(add));
        assertNull(add.parent);
        assertEquals("getippter Wert bleibt darunter erhalten", "1", wait.lit.get("n"));
    }

    @Test
    public void nestedConditionsGrow() {
        Block loop = fromPalette("ctl.while", e.work.left + 60, e.work.top + 60);
        Block and = into(loop, "c", "op.and");
        Block not = into(and, "a", "op.not");
        Block full = into(not, "a", "sen.full");
        Block less = into(and, "b", "op.lt");
        assertSame(and, loop.plug.get("c"));
        assertSame(not, and.plug.get("a"));
        assertSame(full, not.plug.get("a"));
        assertSame(less, and.plug.get("b"));
        assertTrue(box(loop).w > box(and).w);
    }

    // ---------------------------------------------------------------- Ändern

    @Test
    public void typingIntoANumberField() {
        Block walk = fromPalette("move.walk", e.work.left + 60, e.work.top + 60);
        clickSlot(walk, "n");
        press(Keys.A, true);
        type("1x5"); // Buchstaben werden bei Zahlen ignoriert
        press(Keys.ENTER, false);
        assertEquals("15", walk.lit.get("n"));
        clickSlot(walk, "n");
        press(Keys.A, true);
        press(Keys.BACKSPACE, false);
        press(Keys.ENTER, false);
        assertEquals("leer wird 0", "0", walk.lit.get("n"));
    }

    private String typed(Block b, String slot, String text) {
        clickSlot(b, slot);
        press(Keys.A, true);
        type(text);
        render(0, 0); // mit dem Hinweis unter dem Feld
        press(Keys.ENTER, false);
        return b.lit.get(slot);
    }

    @Test
    public void numberFieldsTakeRanges() {
        Block walk = fromPalette("move.walk", e.work.left + 60, e.work.top + 60);
        assertEquals("2 bis 5", typed(walk, "n", "2-5"));
        assertEquals("0,5 bis 1.5", typed(walk, "n", "0,5 to 1.5"));
        assertEquals("nur halb getippt", "3", typed(walk, "n", "3 bi"));
        assertEquals("-4", typed(walk, "n", "-4"));
        assertEquals("-4 bis 4", typed(walk, "n", "-4 - 4"));
        assertEquals("0", typed(walk, "n", "bis"));
        assertEquals("andere Buchstaben kommen nicht an", "12", typed(walk, "n", "1axyz2"));
        e.setLanguage(Lang.EN);
        assertEquals("7 to 9", typed(walk, "n", "7-9"));
        e.setLanguage(Lang.DE);
        assertEquals("7 bis 9", e.labels.value(walk.def.input("n"), walk.lit.get("n")));
    }

    @Test
    public void justLookingIntoAFieldChangesNothing() {
        Block offset = fromPalette("nat.offset", e.work.left + 60, e.work.top + 60);
        assertEquals("deutsches Komma", "0,5", e.labels.value(offset.def.input("a"), offset.lit.get("a")));
        int changes = e.work.changes;
        clickSlot(offset, "a");
        press(Keys.ENTER, false);
        assertEquals("0.5", offset.lit.get("a"));
        assertEquals("kein Schritt zum Rückgängigmachen", changes, e.work.changes);
        assertEquals("0,7", typed(offset, "a", "0,7"));
        assertEquals(changes + 1, e.work.changes);
    }

    private void clickSlot(Block b, String slot) {
        Box at = box(b);
        for (Box.Part p : at.parts) {
            if (p.in != null && p.in.name().equals(slot)) {
                click(sx(at) + p.x + p.w / 2.0, sy(at) + p.y + p.h / 2.0);
            }
        }
    }

    @Test
    public void menuSelectsAnOption() {
        Block mine = fromPalette("act.mine", e.work.left + 60, e.work.top + 60);
        clickSlot(mine, "where");
        Box at = box(mine);
        Box.Part part = at.parts.get(1);
        // zweiter Eintrag der Liste: vorne oben
        click(sx(at) + part.x + 20, sy(at) + part.y + part.h + 2 + 3 + 14 + 7);
        assertEquals("front_up", mine.lit.get("where"));
    }

    @Test
    public void itemPickerSearchesByGermanName() {
        Block place = fromPalette("act.place", e.work.left + 60, e.work.top + 60);
        clickSlot(place, "item");
        assertTrue(e.dialogs.isOpen());
        type("eichenh");
        press(Keys.ENTER, false);
        assertFalse(e.dialogs.isOpen());
        assertEquals("oak_planks", place.lit.get("item"));
    }

    @Test
    public void keyIsChosenByPressingIt() {
        Block hat = fromPalette("event.key", e.work.left + 60, e.work.top + 60);
        clickSlot(hat, "key");
        e.key(new Keys.Press(Keys.OTHER, "key.keyboard.g", false, false));
        assertEquals("key.keyboard.g", hat.lit.get("key"));
        clickSlot(hat, "key");
        e.key(new Keys.Press(Keys.ESCAPE, "key.keyboard.escape", false, false));
        assertEquals("key.keyboard.g", hat.lit.get("key"));
    }

    @Test
    public void draggingTakesFollowersAlongButCtrlTakesOnlyOne() {
        Block hat = hat();
        Block a = below(hat, "move.walk");
        Block b = below(a, "move.jump");
        Box at = box(a);
        drag(sx(at) + 3, sy(at) + 5, sx(at) + 303, sy(at) + 205, false);
        assertNull(hat.next);
        assertSame(b, a.next);
        press(Keys.Z, true);
        Project p = e.work.project;
        Block hat2 = p.scripts.get(0);
        at = box(hat2.next);
        drag(sx(at) + 3, sy(at) + 5, sx(at) + 303, sy(at) + 205, true);
        assertEquals("move.jump", hat2.next.def.op);
        assertEquals(2, p.scripts.size());
    }

    @Test
    public void palettteIsTheBinAndUndoBringsBack() {
        Block hat = hat();
        Block walk = below(hat, "move.walk");
        Box at = box(walk);
        drag(sx(at) + 3, sy(at) + 5, 60, 300, false);
        assertEquals(1, e.work.project.blockCount());
        press(Keys.Z, true);
        assertEquals(2, e.work.project.blockCount());
        press(Keys.Z, true);
        press(Keys.Z, true);
        assertEquals(0, e.work.project.blockCount());
        press(Keys.Y, true);
        press(Keys.Y, true);
        assertEquals("move.walk", e.work.project.scripts.get(0).next.def.op);
    }

    @Test
    public void escapeCancelsADrag() {
        Block hat = hat();
        below(hat, "move.walk");
        Box at = box(hat);
        render(sx(at) + 3, sy(at) + 12);
        e.mouseDown(sx(at) + 3, sy(at) + 12, 0, false, false);
        e.mouseMove(sx(at) + 200, sy(at) + 200);
        render(sx(at) + 200, sy(at) + 200);
        press(Keys.ESCAPE, false);
        e.mouseUp(sx(at) + 200, sy(at) + 200, 0);
        assertEquals(2, e.work.project.blockCount());
        assertEquals(1, e.work.project.scripts.size());
        assertEquals(0, host.closed);
    }

    @Test
    public void copyPasteDuplicateDelete() {
        Block hat = hat();
        Block walk = below(hat, "move.walk");
        e.work.selected = walk.id;
        press(Keys.C, true);
        press(Keys.V, true);
        press(Keys.D, true);
        assertEquals(4, e.work.project.blockCount());
        press(Keys.DELETE, false);
        assertEquals(3, e.work.project.blockCount());
        host.clipboard = "irgendwas";
        press(Keys.V, true);
        assertEquals(3, e.work.project.blockCount());
    }

    // ---------------------------------------------------------------- Projekte

    @Test
    public void savesByItselfAndReopensTheLastProject() {
        Block hat = hat();
        Block walk = below(hat, "move.walk");
        clickSlot(walk, "n");
        press(Keys.A, true);
        type("7");
        e.closed(); // schließt auch das offene Textfeld
        Editor again = new Editor(host, new Engine(game), new Settings(dir.resolve("settings.json")),
                new Projects(dir.resolve("projekte")));
        assertEquals("7", again.work.project.scripts.get(0).next.lit.get("n"));
        assertEquals(e.work.project.name, again.work.project.name);
    }

    @Test
    public void exportAndImportAsText() {
        hat();
        host.clipboard = de.blockmakro.core.model.ProjectIO.write(e.work.project);
        String old = e.work.project.name;
        e.dialogs.projects();
        render(0, 0);
        clickButton("Text importieren");
        assertFalse(old.equals(e.work.project.name));
        assertEquals(1, e.work.project.blockCount());
        assertEquals(2, e.store.list().size());
    }

    private void clickButton(String label) {
        // Beschriftung suchen: jeden Punkt des Fensters testen wäre langsam, deshalb über den Text
        FindText c = new FindText(label);
        e.render(c, 0, 0);
        assertTrue("Knopf fehlt: " + label, c.x >= 0);
        click(c.x + 2, c.y + 2);
    }

    /** Merkt sich, wo ein Text gezeichnet wurde. */
    private static final class FindText implements Canvas {
        final String wanted;
        int x = -1;
        int y;

        FindText(String wanted) {
            this.wanted = wanted;
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int argb) {
        }

        @Override
        public void text(String s, int tx, int ty, int argb, boolean shadow) {
            if (s.equals(wanted)) {
                x = tx;
                y = ty;
            }
        }

        @Override
        public void push(double dx, double dy, double scale) {
        }

        @Override
        public void pop() {
        }

        @Override
        public void clip(int x0, int y0, int x1, int y1) {
        }

        @Override
        public void unclip() {
        }

        @Override
        public void layer() {
        }

        @Override
        public void item(String id, int ix, int iy) {
        }
    }

    @Test
    public void variablesAreCreatedRenamedAndProtected() {
        e.palette.show(Category.VARS);
        render(0, 0);
        clickButton("Neue Variable");
        type("Schritte");
        press(Keys.ENTER, false);
        assertEquals("Schritte", e.work.project.vars.get(0).name);
        Block set = fromPalette("var.set", e.work.left + 60, e.work.top + 60);
        assertEquals("Schritte", set.lit.get("v"));
        e.dialogs.rename(de.blockmakro.core.model.InputDef.Kind.VAR, "Schritte");
        press(Keys.A, true);
        type("Runden");
        press(Keys.ENTER, false);
        assertEquals("Runden", set.lit.get("v"));
        assertEquals("Runden", e.work.project.vars.get(0).name);
    }

    @Test
    public void ownBlockIsDefinedUsedAndEdited() {
        e.palette.show(Category.OWN);
        render(0, 0);
        clickButton("Neuer Block");
        type("Gang");
        clickButton("Eingabe hinzufügen");
        press(Keys.A, true);
        type("Länge");
        press(Keys.ENTER, false);
        assertEquals(1, e.work.project.procs.size());
        Block define = e.work.project.scripts.get(0);
        assertEquals("Länge", define.proc.params.get(0).name());
        // Parameter aus der Definition ziehen
        Block loop = below(define, "ctl.repeat");
        Box d = box(define);
        Box.Part pill = d.parts.get(2);
        Box l = box(loop);
        Box.Part n = l.parts.get(1);
        drag(sx(d) + pill.x + 8, sy(d) + pill.y + 6, sx(l) + n.x + 10, sy(l) + n.y + 6, false);
        Block arg = loop.plug.get("n");
        assertEquals("own.arg", arg.def.op);
        assertEquals("Länge", arg.lit.get("name"));
        Block call = fromPalette("own.call", e.work.left + 60, e.work.top + 300);
        call.with("Länge", "12");
        // Umbenennen ändert Aufruf und Benutzung
        e.dialogs.ownBlock(define.proc);
        render(0, 0);
        press(Keys.TAB, false);
        press(Keys.A, true);
        type("Tiefe");
        press(Keys.ENTER, false);
        assertEquals("Tiefe", loop.plug.get("n").lit.get("name"));
        assertEquals("12", call.lit.get("Tiefe"));
        assertFalse(call.lit.containsKey("Länge"));
    }

    @Test
    public void usedDefinitionCannotBeDeleted() {
        e.palette.show(Category.OWN);
        render(0, 0);
        clickButton("Neuer Block");
        type("A");
        press(Keys.ENTER, false);
        Block define = e.work.project.scripts.get(0);
        fromPalette("own.call", e.work.left + 60, e.work.top + 300);
        Box d = box(define);
        drag(sx(d) + 3, sy(d) + 12, 60, 300, false);
        assertEquals("noch benutzt, bleibt", 2, e.work.project.scripts.size());
        assertEquals(1, e.work.project.procs.size());
    }

    // ---------------------------------------------------------------- Schutz und Hilfe

    @Test
    public void foreignServersAreLockedUntilUnlocked() {
        hat();
        host.server = "mc.beispiel.de";
        render(0, 0);
        e.start();
        assertEquals(Engine.State.IDLE, e.engine.state());
        assertTrue(e.dialogs.isOpen());
        render(0, 0);
        clickButton("Ist hier erlaubt, freischalten");
        assertTrue(Editor.allowed(host, e.settings));
        assertTrue(new Settings(dir.resolve("settings.json")).servers.contains("mc.beispiel.de"));
        host.server = "anderer.server";
        assertFalse("gilt nur für diesen einen Server", Editor.allowed(host, e.settings));
    }

    @Test
    public void tutorialFollowsTheActions() {
        e.openNew(new Project("T"));
        e.tutorial.begin();
        render(0, 0);
        clickButton("Los geht’s");
        assertEquals(1, e.settings.lesson);
        Block hat = hat();
        assertEquals(2, e.settings.lesson);
        Block walk = below(hat, "move.walk");
        assertEquals(3, e.settings.lesson);
        clickSlot(walk, "n");
        press(Keys.A, true);
        type("3");
        press(Keys.ENTER, false);
        assertEquals(4, e.settings.lesson);
        e.start();
        assertEquals("im Tutorial bleibt der Editor offen", 0, host.closed);
        render(0, 0);
        assertEquals(5, e.settings.lesson);
        Block loop = below(walk, "ctl.while");
        assertEquals(6, e.settings.lesson);
        into(loop, "c", "sen.free");
        assertEquals(7, e.settings.lesson);
        inside(loop, 0, "move.walk");
        assertEquals(8, e.settings.lesson);
        render(0, 0);
        clickButton("Fertig");
        assertEquals(-1, e.settings.lesson);
    }

    @Test
    public void searchFindsBlocksInBothLanguages() {
        assertEquals("ctl.while", e.labels.search("solange", false).get(0).op);
        assertTrue(e.labels.search("truhe", false).stream().anyMatch(d -> d.op.equals("inv.open")));
        e.setLanguage(Lang.EN);
        assertEquals("ctl.while", e.labels.search("while", false).get(0).op);
        assertTrue(e.labels.search("xyzzy", false).isEmpty());
    }

    @Test
    public void everyWindowRendersInBothLanguagesAndAtSmallSize() {
        for (Lang lang : Lang.values()) {
            e.setLanguage(lang);
            for (int[] size : new int[][] {{960, 540}, {427, 240}}) {
                e.resize(size[0], size[1]);
                for (Runnable open : List.<Runnable>of(e.dialogs::projects, e.dialogs::help, e.dialogs::settings,
                        () -> e.dialogs.ownBlock(null), () -> e.dialogs.key(v -> { }),
                        () -> e.dialogs.pick(Library.get("inv.put").input("item"), "*", v -> { }))) {
                    open.run();
                    render(200, 120);
                    e.dialogs.close();
                }
                for (Category c : Category.values()) {
                    e.palette.show(c);
                    render(200, 120);
                }
            }
        }
    }

    @Test
    public void zoomKeepsTheSpotUnderTheMouse() {
        hat();
        double wx = e.work.toWorldX(500);
        double wy = e.work.toWorldY(200);
        e.wheel(500, 200, 1, true, false);
        assertEquals(wx, e.work.toWorldX(500), 0.01);
        assertEquals(wy, e.work.toWorldY(200), 0.01);
        assertTrue(e.work.project.zoom > 1);
    }

    /** Tippt einen Suchtext in die Blockauswahl, drückt Enter und meldet, was gewählt wurde. */
    private String search(String text) {
        String[] chosen = {null};
        e.dialogs.pick(Library.get("sen.is").input("block"), "stone", v -> chosen[0] = v);
        render(0, 0);
        type(text);
        render(0, 0);
        press(Keys.ENTER, false);
        assertFalse("Auswahl ist noch offen", e.dialogs.isOpen());
        return chosen[0];
    }

    @Test
    public void searchPutsTheBestMatchFirst() {
        assertEquals("nicht Blasseichenstamm", "oak_log", search("eichenst"));
        assertEquals("nicht Bruchstein", "stone", search("Stein"));
        assertEquals("pale_oak_log", search("blass"));
        assertEquals("#logs", search("stamm"));
        assertEquals("geht auch mit der Id", "crafting_table", search("crafting table"));
        assertNull("ohne Text bleibt alles, wie es war", search(""));
        assertEquals("nur bei Blöcken in der Welt", "#ripe", search("reife"));
        e.dialogs.pick(Library.get("inv.put").input("item"), "*", v -> { });
        type("reife");
        press(Keys.ENTER, false);
        assertTrue("reife Pflanzen gibt es nicht als Item", e.dialogs.isOpen());
    }

    @Test
    public void everyExampleCanBeReachedInTheHelp() {
        for (int[] size : new int[][] {{960, 540}, {427, 240}}) {
            e.resize(size[0], size[1]);
            e.dialogs.help();
            render(size[0] / 2.0 - 100, size[1] / 2.0);
            e.wheel(size[0] / 2.0 - 100, size[1] / 2.0, -50, false, false);
            render(size[0] / 2.0 - 100, size[1] / 2.0);
            // Der unterste Eintrag liegt direkt über dem Knopf für das Tutorial.
            int bottom = (size[1] + Math.min(300, size[1] - 10)) / 2 - 10 - 34;
            click(size[0] / 2.0 - 100, bottom);
            assertTrue(e.work.project.name, e.work.project.name.startsWith(Examples.ALL.getLast().title().de()));
        }
    }
}
