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

    // ---------------------------------------------------------------- Beispiele in der Testwelt

    private static Kit play(int example, java.util.function.Consumer<SimGame> world, int ticks) {
        Kit k = new Kit();
        world.accept(k.game);
        k.engine.start(Examples.ALL.get(example).create(Lang.DE));
        k.more(ticks);
        return k;
    }

    @Test
    public void stripMineExampleDigsAndLightsTheTunnel() {
        Kit k = play(0, g -> {
            g.groundY = 100;
            g.set(0, 64, 0, "air");
            g.set(0, 65, 0, "air");
            g.give(0, "iron_pickaxe", 1);
            g.give(1, "torch", 32);
        }, 30000);
        assertNull(k.error());
        assertEquals("air", k.game.id(0, 64, 50));
        assertEquals("stone", k.game.id(0, 64, 51));
        assertEquals("sechs Fackeln", 26, k.game.inv[1].count());
        assertEquals("Fertig nach Blöcken: 50", k.game.said.get(0));
    }

    @Test
    public void stripMineExampleStopsAtLava() {
        Kit k = play(0, g -> {
            g.groundY = 100;
            g.set(0, 64, 0, "air");
            g.set(0, 65, 0, "air");
            g.give(0, "iron_pickaxe", 1);
            g.set(0, 64, 12, "lava");
        }, 30000);
        assertNull(k.error());
        assertEquals("Fertig nach Blöcken: 11", k.game.said.get(0));
        assertTrue(k.game.pz < 12);
    }

    @Test
    public void wheatFarmExampleCoversTheWholeField() {
        // Feld 4 Reihen x 7, Start vor der linken Ecke mit Blick nach Süden. Rechts ist dann Westen.
        Kit k = play(1, g -> {
            for (int x = 0; x >= -3; x--) {
                for (int z = 1; z <= 7; z++) {
                    g.set(x, 63, z, "farmland");
                    g.set(x, 64, z, "wheat");
                    g.age.put(SimGame.key(x, 64, z), 7);
                }
            }
            g.give(4, "wheat_seeds", 64);
        }, 30000);
        assertNull(k.error());
        assertEquals("alle Pflanzen geerntet", 28, k.game.mined);
        assertEquals("alle neu gesät", 64 - 28, k.game.inv[4].count());
        assertEquals("Das Feld ist fertig.", k.game.said.get(0));
    }

    @Test
    public void lumberjackExampleFellsAllTreesNearby() {
        Kit k = play(2, g -> {
            for (int[] t : new int[][] {{5, 5}, {-6, 3}, {2, -8}}) {
                g.fill(t[0] - 2, 67, t[1] - 2, t[0] + 2, 68, t[1] + 2, "oak_leaves");
                for (int y = 64; y <= 68; y++) {
                    g.set(t[0], y, t[1], "oak_log");
                }
            }
            g.give(0, "iron_axe", 1);
        }, 30000);
        assertNull(k.error());
        assertEquals("Stämme: 15", k.game.said.get(0));
    }

    @Test
    public void stairsExampleGoesDown() {
        Kit k = play(3, g -> {
            g.groundY = 63;
            g.give(0, "iron_pickaxe", 1);
        }, 30000);
        assertNull(k.error());
        assertEquals(44, k.game.py, 0.01);
        Kit cave = play(3, g -> {
            g.give(0, "iron_pickaxe", 1);
            g.fill(-3, 40, 5, 3, 58, 9, "air");
        }, 30000);
        assertNull(cave.error());
        assertTrue("hält vor der Höhle: " + cave.game.py, cave.game.py > 58);
        assertEquals("Vorsicht, hier geht es nicht weiter!", cave.game.said.get(0));
    }

    @Test
    public void guardExampleEatsAndFights() {
        Kit k = play(4, g -> {
            g.food = 6;
            g.give(3, "bread", 5);
            g.give(20, "iron_sword", 1);
            g.mobs.add(new de.blockmakro.core.game.GameApi.Mob("zombie", de.blockmakro.core.game.GameApi.Mob.Type.HOSTILE,
                    2.0, 64, 0.5, 1.95, 0, "z"));
        }, 400);
        assertNull(k.error());
        assertTrue(k.game.mobs.isEmpty());
        assertTrue(k.game.food >= 14);
        k.game.mobs.add(new de.blockmakro.core.game.GameApi.Mob("zombie", de.blockmakro.core.game.GameApi.Mob.Type.HOSTILE,
                2.0, 64, 0.5, 1.95, 0, "y"));
        k.more(60);
        assertTrue(k.game.mobs.isEmpty());
        assertEquals("iron_sword", k.game.item(k.game.slot()).id());
        k.game.health = 3;
        k.more(5);
        assertEquals("Vom Skript gestoppt.", k.engine.notice().text().de());
    }
}
