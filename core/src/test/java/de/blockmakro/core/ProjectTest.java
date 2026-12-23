package de.blockmakro.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.lib.Library;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.BlockDef;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.Proc;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import de.blockmakro.core.model.Shape;
import java.util.Map;
import org.junit.Test;

/** Speichern, Laden, Blockbibliothek und Beispiele. */
public class ProjectTest {

    // ---------------------------------------------------------------- Speichern und Laden

    @Test
    public void everyExampleSurvivesSavingAndLoading() {
        for (Examples.Example e : Examples.ALL) {
            for (Lang lang : Lang.values()) {
                String json = ProjectIO.write(e.create(lang));
                Project back = ProjectIO.read(json);
                assertEquals(json, ProjectIO.write(back));
                assertTrue(back.blockCount() > 5);
                back.forEach(b -> assertNull("unbekannter Block " + b.def.op, b.raw));
            }
        }
    }

    @Test
    public void unknownBlocksStayInTheFile() {
        String json = """
                {"format": 9, "name": "Zukunft", "scripts": [{"x": 5, "y": 6, "blocks": [
                 {"id": 1, "op": "event.start"},
                 {"id": 2, "op": "magic.fly", "args": {"height": "12"}},
                 {"id": 3, "op": "var.set", "args": {"v": "a", "x": "1"}, "plugs": {"x": {"id": 4, "op": "magic.mana", "args": {"q": "z"}}}}
                ]}]}""";
        Project p = ProjectIO.read(json);
        String out = ProjectIO.write(p);
        assertTrue(out.contains("magic.fly") && out.contains("\"height\": \"12\"") && out.contains("magic.mana"));
        assertEquals("nichts danach verloren", 3, chain(p.scripts.get(0)));
        assertNotNull("benutzte Variable wird angelegt", Project.find(p.vars, "a"));
        Kit k = new Kit();
        k.engine.start(p);
        k.more(5);
        assertEquals("Diesen Block kennt deine Fassung der Mod nicht.", k.error());
    }

    private static int chain(Block b) {
        int n = 0;
        for (Block c = b; c != null; c = c.next) {
            n++;
        }
        return n;
    }

    @Test
    public void brokenFilesAreRejectedNotCrashed() {
        for (String bad : new String[] {"", "{", "[]", "{\"a\": 1}", "hallo", "{\"scripts\": [", "\"x", "[".repeat(5000)}) {
            try {
                ProjectIO.read(bad);
                fail("angenommen: " + bad);
            } catch (IllegalArgumentException expected) {
                // richtig
            }
        }
    }

    @Test
    public void nonsenseConnectionsAreCutOff() {
        // Nach "dauerhaft" darf nichts folgen, ein Werteblock ist kein Befehl, Bedingung nimmt keine Zahl.
        Project p = ProjectIO.read("""
                {"scripts": [{"blocks": [{"op": "ctl.forever"}, {"op": "move.jump"}]},
                 {"blocks": [{"op": "ctl.while", "plugs": {"c": {"op": "op.add"}}, "branches": [[{"op": "event.start"}]]}]}]}""");
        assertNull(p.scripts.get(0).next);
        assertTrue(p.scripts.get(1).plug.isEmpty());
        assertNull(p.scripts.get(1).branch[0]);
    }

    @Test
    public void copiedBlocksBringTheirOwnBlockAlong() {
        Project a = new Project("A");
        Proc one = a.addProc("Eins");
        Block call = a.createCall(one);
        a.scripts.add(call);
        String text = ProjectIO.writeChain(call, true);
        Project b = new Project("B");
        b.addProc("Anderer"); // hat dieselbe Nummer p1
        Block pasted = ProjectIO.readChain(text, b);
        assertEquals("Eins", pasted.proc.name);
        assertEquals(2, b.procs.size());
        assertNotSame(b.procs.get(0), pasted.proc);
        assertNull(ProjectIO.readChain("kein json", b));
        assertNull(ProjectIO.readChain("{\"scripts\": []}", b));
    }

    @Test
    public void jsonHandlesSpecialCharacters() {
        String s = "Ä\"\\\n\t€\u0001 😀";
        assertEquals(s, Json.parse(Json.write(s)));
        assertEquals("ü", Json.parse("\"\\u00fc\""));
        assertEquals(Map.of("a", 1.5), Json.parse(" { \"a\" : 1.5 } "));
        assertEquals(-3.0, Json.parse("-3"));
        assertNull(Json.parse("null"));
    }

    // ---------------------------------------------------------------- Bibliothek

    @Test
    public void everyBlockIsCompleteInBothLanguages() {
        for (BlockDef d : Library.all()) {
            assertFalse(d.op + ": Hilfe fehlt", d.help.de().isBlank() || d.help.en().isBlank());
            if (d.op.startsWith("own.")) {
                continue;
            }
            for (Lang lang : Lang.values()) {
                int slots = 0;
                for (int row = 0; row < d.rows.size(); row++) {
                    for (Object t : d.tokens(row, lang)) {
                        slots += t instanceof InputDef ? 1 : 0;
                    }
                }
                assertEquals(d.op + " " + lang + ": Felder in der Beschriftung", d.inputs.size(), slots);
            }
            assertEquals(d.op + ": Zeilen", Math.max(1, d.branches), d.rows.size());
            assertTrue(d.op, d.shape == Shape.HAT || d.isReporter() == (d.eval != null) && d.isReporter() == (d.cmd == null));
            for (InputDef in : d.inputs) {
                if (in.kind() == InputDef.Kind.MENU) {
                    assertTrue(d.op + "." + in.name() + ": Vorgabe fehlt in der Liste",
                            in.options().stream().anyMatch(o -> o.id().equals(in.def())));
                }
            }
        }
    }

    @Test
    public void groupsMatchByName() {
        assertTrue(Ids.matches("#logs", "cherry_log"));
        assertTrue(Ids.matches("#ores", "deepslate_gold_ore"));
        assertFalse(Ids.matches("#logs", "melon_stem"));
        assertTrue(Ids.matches("*", "irgendwas"));
        assertEquals("oak_log", Ids.norm("minecraft:Oak Log"));
    }
}
