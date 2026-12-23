package de.blockmakro.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.lib.Library;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.BlockDef;
import de.blockmakro.core.model.Body;
import de.blockmakro.core.model.Category;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Head;
import de.blockmakro.core.run.Toggles.Kind;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/** Werte von/bis, Dauerlauf und die anderen Dauerfunktionen, natürliche Bewegungen. */
public class MotionTest {
    private Kit k = new Kit();
    private SimGame g = k.game;

    private void fresh(long seed) {
        k = new Kit();
        g = k.game;
        // Aufeinanderfolgende kleine Startwerte ergeben fast dieselbe erste Zufallszahl.
        k.engine.random.setSeed((seed + 1) * 0x9E3779B97F4A7C15L);
    }

    // ---------------------------------------------------------------- Werte von/bis

    @Test
    public void rangesAreReadInEverySpelling() {
        for (String s : List.of("2 bis 5", "2-5", "2 to 5", "2..5", "5 bis 2", " 2 - 5 ", "2BIS5", "2–5", "2…5")) {
            assertEquals(s, new Range(2, 5), Range.parse(s));
        }
        assertEquals(new Range(0.5, 1.5), Range.parse("0,5 bis 1,5"));
        assertEquals(new Range(-5, 5), Range.parse("-5 bis 5"));
        assertEquals(new Range(-5, -3), Range.parse("-5--3"));
        assertEquals(new Range(-5, 5), Range.parse("-5-5"));
        assertEquals(new Range(0.5, 2), Range.parse(".5-2"));
        for (String s : List.of("", "5", "-5", "10", "-10", "3.5", "-0,5", "2 bis", "bis 5", "a bis b", "2 5", "1-2-3", "minecraft:stone")) {
            assertNull(s, Range.parse(s));
        }
        assertEquals("2 bis 5", Range.tidy("2-5", Lang.DE));
        assertEquals("0,5 to 1", Range.tidy("0,5 bis 1", Lang.EN));
        assertEquals("7", Range.tidy("7", Lang.DE));
    }

    @Test
    public void everyNumberFieldTakesARange() {
        Set<Object> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            k.project.scripts.clear();
            k.start(k.b("var.change", "v", "n", "x", "2 bis 5")).run(3);
            seen.add(k.engine.var("n"));
        }
        assertEquals("nur ganze Zahlen, beide Grenzen dabei", Set.of(2.0, 3.0, 4.0, 5.0), seen);
        Set<Integer> waits = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            k.project.scripts.clear();
            waits.add(k.start(k.b("ctl.wait", "n", "1 bis 2")).run(100));
        }
        assertTrue("Sekunden auch dazwischen: " + waits, waits.size() > 8);
        assertTrue(waits.stream().allMatch(t -> t >= 20 && t <= 42));
        Set<Object> rounds = new HashSet<>();
        for (int i = 0; i < 60; i++) {
            k.project.scripts.clear();
            k.start(k.in(k.b("ctl.repeat", "n", "2 bis 4"), k.b("var.change", "v", "runden", "x", 1))).run(20);
            rounds.add(k.engine.var("runden"));
        }
        assertEquals("die Zahl der Runden steht am Anfang fest", Set.of(2.0, 3.0, 4.0), rounds);
        // Auch aus einer Variablen und mit Zahlen, die ganz normal bleiben.
        k.project.scripts.clear();
        k.start(k.b("var.set", "v", "b", "x", "7 bis 7"), k.b("var.change", "v", "c", "x", k.var("b"))).run(5);
        assertEquals(7.0, k.engine.var("c"));
    }

    @Test
    public void rangeBlocksStayWithinTheirLimits() {
        Set<Integer> far = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            fresh(i);
            k.start(k.b("move.range", "dir", "forward", "a", 5, "b", 2)).run(200);
            far.add((int) Math.floor(g.pz));
        }
        assertEquals("vertauschte Grenzen sind egal", Set.of(2, 3, 4, 5), far);
        double min = 999;
        double max = -999;
        for (int i = 0; i < 80; i++) {
            fresh(i);
            k.start(k.b("move.turnrange", "dir", "left", "a", 80, "b", 100)).run(200);
            min = Math.min(min, -g.yaw);
            max = Math.max(max, -g.yaw);
        }
        assertTrue(min + " bis " + max, min >= 80 && min < 82 && max <= 100 && max > 98);
        for (int i = 0; i < 40; i++) {
            fresh(i);
            int t = k.start(k.b("ctl.waitrange", "a", 0.5, "b", 2)).run(100);
            assertTrue("" + t, t >= 10 && t <= 42);
        }
    }

    @Test
    public void randomNumbersChanceAndBetween() {
        Set<Object> whole = new HashSet<>();
        boolean fraction = false;
        int hits = 0;
        for (int i = 0; i < 400; i++) {
            k.project.scripts.clear();
            k.start(k.b("var.set", "v", "a", "x", k.b("op.random", "a", 3, "b", 1)),
                    k.b("var.set", "v", "b", "x", k.b("op.random", "a", "0.5", "b", 2)),
                    k.b("var.set", "v", "c", "x", k.b("op.chance", "n", 25)),
                    k.b("var.set", "v", "d", "x", k.b("op.between", "x", 5, "a", 10, "b", 5)),
                    k.b("var.set", "v", "e", "x", k.b("op.between", "x", 4.9, "a", 5, "b", 10))).run(5);
            whole.add(k.engine.var("a"));
            double b = (double) k.engine.var("b");
            assertTrue(b >= 0.5 && b <= 2);
            fraction |= b != Math.rint(b);
            hits += k.engine.var("c").equals(true) ? 1 : 0;
            assertEquals(true, k.engine.var("d"));
            assertEquals(false, k.engine.var("e"));
        }
        assertEquals(Set.of(1.0, 2.0, 3.0), whole);
        assertTrue("mit Komma auch Kommazahlen", fraction);
        assertTrue("etwa ein Viertel: " + hits, hits > 60 && hits < 145);
    }

    // ---------------------------------------------------------------- Dauerlauf

    @Test
    public void walksOnAfterTheScriptEndsUntilSwitchedOff() {
        k.start(k.b("move.keep", "dir", "left", "on", "on")).run(100);
        assertNull(k.error());
        assertEquals(Engine.State.RUNNING, k.engine.state());
        assertEquals("schaut weiter nach vorne", 0, g.yaw, 0.001);
        assertTrue("und läuft nach links: " + g.px, g.px > 15);
        assertEquals(0.5, g.pz, 0.001);
        k.engine.stop(null);
        assertTrue(g.pressed.isEmpty());
    }

    @Test
    public void everyDirectionPressesTheRightKeys() {
        Object[][] ways = {{"forward", Key.FORWARD}, {"back", Key.BACK}, {"left", Key.LEFT}, {"right", Key.RIGHT},
            {"forward_left", Key.FORWARD, Key.LEFT}, {"forward_right", Key.FORWARD, Key.RIGHT},
            {"back_left", Key.BACK, Key.LEFT}, {"back_right", Key.BACK, Key.RIGHT}};
        for (Object[] way : ways) {
            fresh(1);
            k.start(k.b("move.keep", "dir", way[0], "on", "on")).run(2);
            Set<Key> keys = EnumSet.noneOf(Key.class);
            for (int i = 1; i < way.length; i++) {
                keys.add((Key) way[i]);
            }
            assertEquals(keys, g.pressed);
            fresh(1);
            k.start(k.b("move.keep", "dir", way[0], "on", "on"), k.b("move.keep", "dir", "reverse", "on", "on"),
                    k.b("move.keep", "dir", "reverse", "on", "toggle")).run(2);
            assertEquals("zweimal umgekehrt ist wieder dieselbe", keys, g.pressed);
        }
    }

    @Test
    public void toggleSwitchesDirectionAndTurnsOff() {
        Block hat = k.b("event.key", "key", "key.keyboard.r");
        k.script(hat, k.b("move.keep", "dir", "left", "on", "toggle"));
        k.script(k.b("event.key", "key", "key.keyboard.t"), k.b("move.keep", "dir", "right", "on", "toggle"));
        k.run(3);
        press("r");
        assertEquals(Set.of(Key.LEFT), g.pressed);
        press("t");
        assertEquals("andere Richtung: wechseln statt anhalten", Set.of(Key.RIGHT), g.pressed);
        press("t");
        assertEquals("dieselbe Richtung: aus", Set.of(), g.pressed);
        press("r");
        assertEquals(Set.of(Key.LEFT), g.pressed);
    }

    private void press(String key) {
        g.keys.add("key.keyboard." + key);
        k.more(3);
        g.keys.clear();
        k.more(2);
    }

    @Test
    public void haltAndOffStopWalkingAndJumping() {
        k.start(k.b("move.keep", "dir", "forward", "on", "on"), k.b("move.keepjump", "on", "on"), k.b("ctl.wait", "n", 1),
                k.b("move.halt"), k.b("ctl.wait", "n", 1)).run(15);
        assertEquals(Set.of(Key.FORWARD, Key.JUMP), g.pressed);
        k.more(200);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertTrue(g.pressed.isEmpty());
    }

    @Test
    public void oldProjectsStillWalkContinuously() {
        Project old = ProjectIO.read("""
                {"scripts": [{"blocks": [{"op": "event.start"}, {"op": "move.keep", "args": {"dir": "right"}},
                 {"op": "ctl.wait", "args": {"n": "2"}}, {"op": "move.halt"}]}]}""");
        k.engine.start(old);
        k.more(400);
        assertNull(k.error());
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertTrue("ging nach rechts: " + g.px, g.px < -7);
    }

    /** Der Wunsch: nach vorne schauen, nach links laufen und dabei weiter abbauen. */
    @Test
    public void walksSidewaysAndMinesEveryBlockOnTheWay() {
        for (boolean natural : new boolean[] {false, true}) {
            for (int seed = 0; seed < 25; seed++) {
                fresh(seed);
                g.give(0, "iron_pickaxe", 1);
                g.fill(-1, 65, 1, 12, 65, 1, "stone");
                k.start(k.b("nat.on", "on", natural ? "on" : "off"), k.b("act.keepmine", "on", "on"),
                        k.b("move.keep", "dir", "left", "on", "on")).run(700);
                String at = "natürlich " + natural + " Nr. " + seed;
                assertNull(at, k.error());
                for (int x = 0; x <= 12; x++) {
                    assertEquals(at + " Block " + x, "air", g.id(x, 65, 1));
                }
                assertEquals(at + " rechts vom Start bleibt alles stehen", "stone", g.id(-1, 65, 1));
                assertTrue(at + " läuft danach weiter: " + g.px, g.px > 14);
                assertEquals(at + " schaut noch nach vorne", 0, g.yaw, natural ? 2.1 : 0.001);
                assertEquals(at + " bleibt auf seiner Linie", 0.5, g.pz, natural ? 0.6 : 0.001);
            }
        }
    }

    @Test
    public void harvestsARowOfCropsWithoutStopping() {
        g.fill(0, 63, 1, 30, 63, 1, "farmland");
        g.fill(0, 64, 1, 30, 64, 1, "wheat");
        for (int x = 0; x <= 30; x++) {
            g.age.put(SimGame.key(x, 64, 1), x % 3 == 0 ? 3 : 7);
        }
        k.start(k.b("move.angle", "yaw", 0, "pitch", 50), k.b("act.keepmine", "on", "on", "block", Ids.RIPE),
                k.b("move.keep", "dir", "left", "on", "on")).run(170);
        assertNull(k.error());
        for (int x = 0; x <= 30; x++) {
            assertEquals("Pflanze " + x, x % 3 == 0 ? "wheat" : "air", g.id(x, 64, 1));
        }
        assertTrue("wird vom Ernten nicht langsamer: " + g.px, g.px > 33);
    }

    @Test
    public void turnsAroundAtTheEndOfTheRow() {
        g.fill(8, 64, 0, 8, 65, 0, "stone");
        g.fill(-6, 64, 0, -6, 65, 0, "stone");
        k.start(k.b("move.keep", "dir", "left", "on", "on"));
        k.script(k.b("event.stuck", "n", "0,5 bis 1"), k.b("move.keep", "dir", "reverse", "on", "on"), k.b("var.change", "v", "enden", "x", 1));
        k.run(900);
        assertNull(k.error());
        double ends = Values.num(k.engine.var("enden"));
        assertTrue("läuft hin und her: " + ends, ends >= 7 && ends <= 13);
    }

    @Test
    public void waitsOnlySoLongForABlockThatIsTooHard() {
        g.fill(0, 65, 1, 3, 65, 1, "obsidian");
        k.start(k.b("act.keepmine", "on", "on"), k.b("move.keep", "dir", "left", "on", "on")).run(200);
        assertTrue("wartet erst: " + g.px, g.px < 1);
        k.more(1200);
        assertTrue("und geht dann weiter: " + g.px, g.px > 5);
        assertEquals("obsidian", g.id(0, 65, 1));
    }

    @Test
    public void walkingBlocksAlsoWaitForTheMining() {
        g.give(0, "iron_pickaxe", 1);
        g.fill(0, 65, 1, 6, 65, 1, "stone");
        k.start(k.b("act.keepmine", "on", "on"), k.b("move.walk", "dir", "left", "n", 6), k.b("act.keepmine", "on", "off")).run(600);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals(6.5, g.px, 0.15);
        for (int x = 0; x <= 6; x++) {
            assertEquals("air", g.id(x, 65, 1));
        }
    }

    @Test
    public void walkingPausesWhileHandsAreBusy() {
        g.give(0, "iron_pickaxe", 1);
        g.give(1, "torch", 8);
        g.fill(-2, 65, 1, 30, 65, 1, "stone");
        k.start(k.b("act.keepmine", "on", "on"), k.b("move.keep", "dir", "left", "on", "on"),
                k.in(k.b("ctl.repeat", "n", 6), k.b("ctl.wait", "n", 1), k.b("act.place", "item", "torch", "where", "back"))).run(500);
        assertNull(k.error());
        int end = (int) Math.floor(g.px);
        assertTrue("" + end, end > 15);
        for (int x = 0; x < end; x++) {
            assertEquals("kein Block fehlt, auch nicht neben einer Fackel: " + x, "air", g.id(x, 65, 1));
        }
        assertEquals(2, g.inv[1].count());
    }

    @Test
    public void mousePausesWhileTheViewSwings() {
        // Fackeln zerfallen sofort. Beim Umdrehen streift der Blick links und rechts eine.
        for (int seed = 0; seed < 10; seed++) {
            fresh(seed);
            g.give(0, "iron_pickaxe", 1);
            g.set(1, 64, 0, "torch");
            g.set(-1, 64, 0, "torch");
            k.start(k.b("nat.speed", "a", 100, "b", 200), k.b("nat.offset", "a", 0, "b", 0), k.b("move.angle", "yaw", 0, "pitch", 50),
                    k.b("act.keepmine", "on", "on"), k.in(k.b("ctl.repeat", "n", 10), k.b("move.turn", "dir", "right", "n", 180)),
                    k.b("act.keepmine", "on", "off")).run(1500);
            assertEquals("Fertig.", k.engine.notice().text().de());
            assertEquals("torch", g.id(1, 64, 0));
            assertEquals("torch", g.id(-1, 64, 0));
        }
    }

    @Test
    public void eatingStopsTheWalkOnlyWhileMining() {
        for (boolean mining : new boolean[] {true, false}) {
            fresh(1);
            g.food = 10;
            g.give(0, "iron_pickaxe", 1);
            g.give(1, "bread", 3);
            g.fill(-2, 65, 1, 30, 65, 1, "stone");
            k.start(k.b("act.keepmine", "on", mining ? "on" : "off"), k.b("move.keep", "dir", "left", "on", "on"), k.b("ctl.wait", "n", 3),
                    k.b("act.eat")).run(65);
            double x = g.px;
            k.more(25);
            assertTrue("isst gerade", g.using());
            assertEquals("mit Dauerabbau bleibt sie dabei stehen, sonst fehlte dort ein Block", mining, g.px - x < 0.4);
            k.more(200);
            assertNull(k.error());
            for (int i = 0; mining && i < (int) Math.floor(g.px); i++) {
                assertEquals("air", g.id(i, 65, 1));
            }
        }
    }

    /** Das Fadenkreuz liegt knapp neben der Kante zum nächsten Block. Trotzdem bleibt der Blick auf dem harten Stein. */
    @Test
    public void naturalDriftStaysOnTheBlockBeingMined() {
        for (int seed = 0; seed < 25; seed++) {
            fresh(seed);
            g.give(0, "iron_pickaxe", 1);
            g.set(0, 65, 1, "obsidian");
            g.set(1, 65, 1, "stone");
            g.yaw = -43.8f;
            k.start(k.b("nat.on", "on", "on"), k.b("act.keepmine", "on", "on"));
            k.engine.start(k.project);
            Set<Float> views = new HashSet<>();
            while (g.id(0, 65, 1).equals("obsidian")) {
                k.more(1);
                views.add(g.yaw);
                assertTrue("der Abbau begann von vorn", g.ticks < 270);
            }
            assertEquals("stone", g.id(1, 65, 1));
            assertTrue("aber ganz still hält er nicht: " + views.size(), views.size() > 8);
        }
    }

    @Test
    public void naturalAimEndsInsideTheBlockNotAtItsEdge() {
        double sum = 0;
        for (int seed = 0; seed < 60; seed++) {
            fresh(seed);
            g.set(1, 65, 0, "obsidian");
            k.start(k.b("nat.on", "on", "on"), k.b("act.minexyz", "x", 1, "y", 65, "z", 0)).run(60);
            assertNull(k.error());
            sum += Math.abs(g.yaw + 90);
        }
        assertTrue("im Mittel " + sum / 60 + " Grad neben der Mitte, der Rand liegt bei 45", sum / 60 < 24);
    }

    @Test
    public void walksUntilTheConditionOrAWall() {
        k.start(k.b("move.until", "dir", "forward_right", "c", k.b("op.lt", "a", k.b("sen.pos", "axis", "x"), "b", -4))).run(300);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals(-5, (int) Math.floor(g.px));
        assertTrue(g.pz > 4);
        fresh(1);
        g.fill(-1, 64, 5, 1, 66, 5, "stone");
        int ticks = k.start(k.b("move.until", "dir", "forward", "c", k.b("op.false"))).run(500);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertTrue("gibt nach drei Sekunden an der Wand auf: " + ticks, ticks > 70 && ticks < 110);
    }

    @Test
    public void jumpingOnTheRunKeepsGoingForward() {
        g.fill(-1, 64, 6, 1, 64, 40, "stone");
        k.start(k.b("move.keep", "dir", "forward", "on", "on"), k.b("ctl.waituntil", "c", k.b("sen.stuck")), k.b("move.jump"),
                k.b("ctl.wait", "n", 1)).run(120);
        assertNull(k.error());
        assertEquals("oben auf der Stufe", 65, g.py, 0.01);
        assertTrue(g.pz > 8);
    }

    // ---------------------------------------------------------------- Dauerschlagen und Rechtsklick

    private void zombie(double x, double z, String name) {
        g.mobs.add(new Mob("zombie", Mob.Type.HOSTILE, x, 64, z, 1.95, 0, name));
    }

    @Test
    public void hitsWhateverComesIntoTheCrosshair() {
        g.swing = 12;
        k.start(k.b("act.keephit", "on", "on", "mob", "#hostile", "a", 0, "b", 0)).run(10);
        assertEquals("schlägt nicht in die Luft", List.of(), g.struck);
        for (int i = 0; i < 5; i++) {
            zombie(0.5, 2, "z" + i);
        }
        g.mobs.add(new Mob("camel", Mob.Type.ANIMAL, 0.5, 64, 1.8, 2.4, 0, "kamel"));
        k.more(40);
        assertEquals("das Kamel steht davor und ist kein Monster", List.of(), g.struck);
        g.mobs.removeIf(m -> m.id().equals("camel"));
        k.more(30);
        assertEquals("wartet jedes Mal, bis die Waffe ausgeholt ist", 3, g.struck.size());
        k.more(40);
        assertEquals(5, g.struck.size());
    }

    @Test
    public void playersAreNeverHit() {
        g.mobs.add(new Mob("player", Mob.Type.PLAYER, 0.5, 64, 2, 1.8, 0, "p"));
        for (String who : List.of("#player", "#mob", "#hostile", "player")) {
            k.project.scripts.clear();
            k.start(k.b("act.keephit", "on", "on", "mob", who)).run(60);
            assertEquals(who, List.of(), g.struck);
        }
    }

    @Test
    public void pauseBetweenHitsIsRandomWithinItsLimits() {
        Set<Integer> gaps = new HashSet<>();
        for (int seed = 0; seed < 10; seed++) {
            fresh(seed);
            for (int i = 0; i < 8; i++) {
                zombie(0.5, 2, "z" + i);
            }
            k.start(k.b("act.keephit", "on", "on", "mob", "zombie", "a", 0.2, "b", 0.6));
            k.engine.start(k.project);
            int last = 0;
            int seen = 0;
            for (int t = 1; t < 200; t++) {
                k.more(1);
                if (g.struck.size() > seen) {
                    if (seen > 0) {
                        gaps.add(t - last);
                    }
                    seen = g.struck.size();
                    last = t;
                }
            }
            assertEquals(8, seen);
        }
        assertTrue("" + gaps, gaps.size() >= 5 && gaps.stream().allMatch(t -> t >= 5 && t <= 14));
    }

    /** Früher traf „greife Monster an“ auch, wer gerade davor stand. */
    @Test
    public void attackDoesNotHitSomeoneElseInFront() {
        g.mobs.add(new Mob("villager", Mob.Type.OTHER, 0.5, 64, 1.7, 1.95, 0, "v"));
        zombie(0.5, 2.6, "z");
        k.start(k.b("act.hitmob", "mob", "#hostile")).run(60);
        assertNull(k.error());
        assertEquals(List.of(), g.struck);
    }

    @Test
    public void looksAtMobsInALoopAndHitsThem() {
        for (boolean natural : new boolean[] {false, true}) {
            fresh(3);
            g.swing = 10;
            zombie(2.5, 0.5, "a");
            zombie(-1.5, 0.5, "b");
            zombie(0.5, -1.5, "c");
            k.start(k.b("nat.on", "on", natural ? "on" : "off"), k.b("act.keephit", "on", "on", "mob", "#hostile", "a", 0, "b", 0.1),
                    k.in(k.b("ctl.forever"), k.b("move.lookmob", "mob", "#hostile", "n", 3))).run(300);
            assertNull(k.error());
            assertEquals("natürlich " + natural, 3, g.struck.size());
        }
    }

    @Test
    public void rightClickIsHeldAndReleased() {
        g.give(0, "stone", 64);
        k.start(k.b("act.keepuse", "on", "on"), k.b("ctl.wait", "n", 1), k.b("act.eat"), k.b("ctl.wait", "n", 1), k.b("act.keepuse", "on", "off"),
                k.b("ctl.wait", "n", 1)).run(15);
        assertTrue(g.pressing());
        assertTrue("klickt mehrmals: " + g.clicks, g.clicks >= 3 && g.clicks <= 5);
        k.more(200);
        assertFalse(g.pressing());
        assertEquals("Fertig.", k.engine.notice().text().de());
        k.project.scripts.clear();
        k.start(k.b("act.keepuse", "on", "on")).run(10);
        k.engine.pause();
        assertFalse("Pause lässt los", g.pressing());
        k.engine.resume();
        k.more(3);
        assertTrue(g.pressing());
        k.engine.stop(null);
        assertFalse(g.pressing());
    }

    @Test
    public void sensorKnowsWhatIsOn() {
        String[] ops = {"walk", "move.keep", "jump", "move.keepjump", "mine", "act.keepmine", "hit", "act.keephit", "use", "act.keepuse",
            "natural", "nat.on"};
        for (int i = 0; i < ops.length; i += 2) {
            fresh(1);
            k.start(k.b("var.set", "v", "vor", "x", k.b("sen.toggle", "what", ops[i])), k.b(ops[i + 1], "on", "on"),
                    k.b("var.set", "v", "an", "x", k.b("sen.toggle", "what", ops[i])), k.b(ops[i + 1], "on", "toggle"),
                    k.b("var.set", "v", "aus", "x", k.b("sen.toggle", "what", ops[i]))).run(5);
            assertNull(k.error());
            assertEquals(ops[i], List.of(false, true, false), List.of(k.engine.var("vor"), k.engine.var("an"), k.engine.var("aus")));
            assertEquals("Fertig.", k.engine.notice().text().de());
        }
    }

    // ---------------------------------------------------------------- natürliche Bewegungen

    @Test
    public void naturalTurnsVaryButNeverAddUp() {
        Set<Integer> times = new HashSet<>();
        Set<Integer> ends = new HashSet<>();
        for (int seed = 0; seed < 20; seed++) {
            fresh(seed);
            k.start(k.b("nat.on", "on", "on"), k.in(k.b("ctl.repeat", "n", 100), k.b("move.turn", "dir", "right", "n", 90),
                    k.b("var.change", "v", "n", "x", 1)));
            k.engine.start(k.project);
            double before = 0;
            int since = 0;
            double turns = 0;
            for (int t = 0; t < 5000 && k.engine.state() == Engine.State.RUNNING; t++) {
                k.more(1);
                since++;
                double step = Math.abs(g.yaw - before);
                before = g.yaw;
                assertTrue("höchstens 420 Grad je Sekunde: " + step * 20, step <= 21.01);
                if (Values.num(k.engine.var("n")) > turns) {
                    turns++;
                    assertEquals("Drehung " + turns, turns * 90, g.yaw, 2.05);
                    times.add(since);
                    ends.add((int) Math.round((g.yaw - turns * 90) * 10));
                    since = 0;
                }
            }
            assertEquals(100, turns, 0);
        }
        assertTrue("nicht immer gleich schnell: " + times, times.size() >= 8);
        assertTrue("nicht immer derselbe Winkel: " + ends.size(), ends.size() > 25);
    }

    @Test
    public void naturalTurnsStartAndEndSoftly() {
        for (int seed = 0; seed < 20; seed++) {
            fresh(seed);
            k.start(k.b("nat.on", "on", "on"), k.b("nat.speed", "a", 300, "b", 300), k.b("nat.offset", "a", 0, "b", 0),
                    k.b("move.turn", "dir", "right", "n", 90));
            k.engine.start(k.project);
            List<Double> steps = new ArrayList<>();
            double before = 0;
            while (k.engine.state() == Engine.State.RUNNING) {
                k.more(1);
                if (g.yaw != before) {
                    steps.add(g.yaw - before);
                }
                before = g.yaw;
            }
            assertEquals("ohne Abweichung genau", 90, g.yaw, 0.01);
            double top = steps.stream().mapToDouble(d -> d).max().orElse(0);
            assertEquals("Tempo wie eingestellt", 15, top, 0.6);
            assertTrue("beschleunigt: " + steps, steps.get(0) < top * 0.6);
            assertTrue("bremst: " + steps, Math.abs(steps.get(steps.size() - 1)) < top * 0.2);
        }
    }

    @Test
    public void naturalWalkStillEndsOnTheRightBlock() {
        for (int seed = 0; seed < 30; seed++) {
            fresh(seed);
            k.start(k.b("nat.on", "on", "on"), k.in(k.b("ctl.repeat", "n", 12), k.b("move.walk", "dir", "forward", "n", "5"),
                    k.b("move.turn", "dir", "right", "n", 90), k.b("move.walk", "dir", "left", "n", "2"), k.b("move.walk", "dir", "right", "n", 2)))
                    .run(9000);
            assertEquals("Fertig.", k.engine.notice().text().de());
            assertEquals("Nr. " + seed, 0, (int) Math.floor(g.px));
            assertEquals("Nr. " + seed, 0, (int) Math.floor(g.pz));
            assertEquals(0, Head.wrap(g.yaw), 2.05);
        }
    }

    @Test
    public void naturalWalkStaysOnItsLineOverAHundredBlocks() {
        double worst = 0;
        for (int seed = 0; seed < 40; seed++) {
            fresh(seed);
            k.start(k.b("nat.on", "on", "on"), k.b("move.keep", "dir", "forward", "on", "on")).run(700);
            assertTrue(g.pz > 130);
            worst = Math.max(worst, Math.abs(g.px - 0.5));
        }
        assertTrue("höchstens ein halber Block daneben: " + worst, worst < 0.5);
    }

    /** Ein Steg, nur einen Block breit: 40 Blöcke geradeaus, dann 40 nach links, darunter geht es tief hinunter. */
    private void narrowPath() {
        g.fill(-3, 30, -3, 46, 63, 46, "air");
        g.fill(0, 63, 0, 0, 63, 40, "stone");
        g.fill(0, 63, 40, 40, 63, 40, "stone");
    }

    @Test
    public void naturalWalkingNeverFallsOffANarrowPath() {
        for (int seed = 0; seed < 60; seed++) {
            for (String way : List.of("gehen", "seitwärts", "Dauerlauf", "bis", "Weg")) {
                fresh(seed);
                narrowPath();
                Block walk = switch (way) {
                    case "Dauerlauf" -> k.b("move.keep", "dir", "forward", "on", "on");
                    case "bis" -> k.b("move.until", "dir", "forward", "c", k.b("op.gt", "a", k.b("sen.pos", "axis", "z"), "b", 38));
                    case "Weg" -> k.b("move.goto", "x", 40, "y", 64, "z", 40);
                    default -> k.b("move.walk", "dir", "forward", "n", 40);
                };
                if (way.equals("seitwärts")) {
                    k.start(k.b("nat.on", "on", "on"), walk, k.b("move.walk", "dir", "left", "n", 40), k.b("move.walk", "dir", "right", "n", 40));
                } else {
                    k.start(k.b("nat.on", "on", "on"), walk);
                }
                k.engine.start(k.project);
                for (int t = 0; t < 900 && k.engine.state() == Engine.State.RUNNING && g.pz < 40; t++) {
                    k.more(1);
                    assertEquals(way + " Nr. " + seed + " fällt bei " + g.px + " " + g.pz, 64, g.py, 0.001);
                }
                assertNull(k.error());
                if (!way.equals("Dauerlauf")) {
                    k.more(1500);
                    assertEquals(way + " Nr. " + seed, 64, g.py, 0.001);
                    assertEquals("Fertig.", k.engine.notice().text().de());
                    assertEquals(way.equals("Weg") ? 40 : 0, (int) Math.floor(g.px));
                }
            }
        }
    }

    /** Mit sehr langsamem Drehtempo dauert jede Ecke Sekunden. Das darf die Wegsuche nicht für Feststecken halten. */
    @Test
    public void findsItsWayEvenWhenTurningVerySlowly() {
        for (int i = 0; i < 16; i++) {
            g.fill(-4, 64, 3 + 2 * i, 4, 66, 3 + 2 * i, "stone");
            g.fill(i % 2 == 0 ? 4 : -4, 64, 3 + 2 * i, i % 2 == 0 ? 4 : -4, 66, 3 + 2 * i, "air");
        }
        g.fill(-5, 64, -3, -5, 66, 40, "stone");
        g.fill(5, 64, -3, 5, 66, 40, "stone");
        g.fill(-5, 64, -3, 5, 66, -3, "stone"); // sonst ginge es außen herum
        k.start(k.b("nat.speed", "a", 20, "b", 25), k.b("move.goto", "x", 0, "y", 64, "z", 36)).run(20000);
        assertNull(k.error());
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals(36, (int) Math.floor(g.pz));
        assertEquals(0, (int) Math.floor(g.px));
    }

    @Test
    public void viewDriftsWhileWalkingButNotWhileIdle() {
        Set<Float> views = new HashSet<>();
        k.start(k.b("nat.on", "on", "on"), k.b("move.keep", "dir", "forward", "on", "on"));
        k.engine.start(k.project);
        for (int i = 0; i < 400; i++) {
            k.more(1);
            views.add(g.yaw);
            assertEquals(0, g.yaw, 2.05);
            assertEquals(0, g.pitch, 2.05);
        }
        assertTrue("der Blick wandert: " + views.size(), views.size() > 30);
        // Wartet das Makro nur, gehört der Blick dem Spieler.
        fresh(1);
        k.start(k.b("nat.on", "on", "on"), k.b("move.turn", "n", 90), k.in(k.b("ctl.forever"), k.b("ctl.wait", "n", 1))).run(100);
        g.yaw = 33.5f;
        g.pitch = -7;
        k.more(400);
        assertEquals(33.5, g.yaw, 0);
        assertEquals(-7, g.pitch, 0);
    }

    @Test
    public void playerCanTurnTheViewDuringTheDrift() {
        k.start(k.b("nat.on", "on", "on"), k.b("move.keep", "dir", "forward", "on", "on")).run(200);
        g.yaw = 120;
        g.pitch = 20;
        k.more(300);
        assertEquals("bleibt, wo der Spieler hinschaut", 120, g.yaw, 2.05);
        assertEquals(20, g.pitch, 2.05);
    }

    @Test
    public void stopsNowAndThenWhileWalking() {
        for (boolean toggle : new boolean[] {true, false}) {
            for (int seed = 0; seed < 10; seed++) {
                fresh(seed);
                k.start(k.b("nat.stops", "a", 2, "b", 4, "c", 0.5, "d", 1), k.b("nat.delay", "a", 0, "b", 0),
                        toggle ? k.b("move.keep", "dir", "left", "on", "on") : k.b("move.walk", "dir", "left", "n", 200));
                k.engine.start(k.project);
                List<Integer> walks = new ArrayList<>();
                List<Integer> rests = new ArrayList<>();
                int since = 0;
                boolean walking = true;
                for (int t = 0; t < 900; t++) {
                    k.more(1);
                    boolean now = !g.pressed.isEmpty();
                    if (now != walking) {
                        (walking ? walks : rests).add(since);
                        since = 0;
                        walking = now;
                    }
                    since++;
                }
                assertNull(k.error());
                assertTrue("hält mehrmals an: " + rests, rests.size() >= 6);
                assertTrue("" + walks, walks.stream().allMatch(w -> w >= 40 && w <= 82));
                assertTrue("" + rests, rests.stream().allMatch(r -> r >= 10 && r <= 22));
                assertTrue("und läuft immer weiter: " + g.px, g.px > 120);
                assertEquals(0.5, g.pz, 0.5);
            }
        }
        // Eine lange Pause mitten auf dem Weg bricht das Laufen nicht ab.
        fresh(1);
        k.start(k.b("nat.stops", "a", 1, "b", 1, "c", 3, "d", 3), k.b("move.walk", "n", 9), k.b("move.goto", "x", 5, "y", 64, "z", 14)).run(900);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals(5, (int) Math.floor(g.px));
        assertEquals(14, (int) Math.floor(g.pz));
    }

    @Test
    public void comparisonsTakeRangesToo() {
        Object[][] cases = {{"5", "=", "2 bis 5", true}, {"6", "=", "2 bis 5", false}, {"1", "<", "2 bis 5", true}, {"6", "<", "2 bis 5", false},
            {"6", ">", "2-5", true}, {"2", ">", "2 bis 5", false}, {"2 bis 5", "=", "2 bis 5", true}, {"a", "=", "b", false}};
        for (Object[] c : cases) {
            k.project.scripts.clear();
            String op = c[1].equals("=") ? "op.eq" : c[1].equals("<") ? "op.lt" : "op.gt";
            k.start(k.b("var.set", "v", "r", "x", k.b(op, "a", c[0], "b", c[2]))).run(3);
            assertEquals(c[0] + " " + c[1] + " " + c[2], c[3], k.engine.var("r"));
        }
    }

    @Test
    public void lookingAroundReturnsToTheOldView() {
        for (int seed = 0; seed < 30; seed++) {
            for (boolean natural : new boolean[] {false, true}) {
                fresh(seed);
                double[] far = new double[1];
                k.start(k.b("nat.on", "on", natural ? "on" : "off"), k.b("move.angle", "yaw", 50, "pitch", 10), k.b("nat.look"));
                k.engine.start(k.project);
                while (k.engine.state() == Engine.State.RUNNING) {
                    k.more(1);
                    far[0] = Math.max(far[0], Math.abs(g.yaw - 50));
                    assertTrue(g.ticks < 500);
                }
                assertTrue("schaut zur Seite: " + far[0], far[0] >= 18);
                assertEquals(50, g.yaw, natural ? 2.05 : 0.01);
                assertEquals(10, g.pitch, natural ? 2.05 : 0.01);
            }
        }
    }

    @Test
    public void naturalSettingsAreAppliedAndLimited() {
        k.start(k.b("nat.speed", "a", 5000, "b", 40), k.b("nat.offset", "a", 90, "b", 3), k.b("nat.delay", "a", 0.5, "b", 0.5),
                k.b("move.turn", "n", 90)).run(3);
        assertTrue("Einstellen schaltet ein", k.engine.natural.on);
        assertEquals(new Range(40, 1200), k.engine.natural.speed);
        assertEquals(new Range(3, 15), k.engine.natural.offset);
        assertEquals("zögert noch", 0, g.yaw, 0);
        k.more(6);
        assertEquals("zögert noch", 0, g.yaw, 0);
        k.more(200);
        assertEquals(90, g.yaw, 15.1);
        assertNotEquals(90, g.yaw, 0.01);
        k.project.scripts.clear();
        k.start(k.b("ctl.wait", "n", 1)).run(2);
        assertFalse("jeder Start beginnt mit den normalen Werten", k.engine.natural.on);
        assertEquals(new Range(180, 420), k.engine.natural.speed);
    }

    @Test
    public void bigTurnsGoTheLongWay() {
        for (boolean natural : new boolean[] {false, true}) {
            for (double n : new double[] {180, 270, 360, 720, -540}) {
                fresh(4);
                k.start(k.b("nat.on", "on", natural ? "on" : "off"), k.b("move.turn", "dir", "right", "n", n)).run(600);
                assertEquals("Fertig.", k.engine.notice().text().de());
                assertEquals(n + " " + natural, n, g.yaw, natural ? 2.05 : 0.01);
            }
        }
    }

    @Test
    public void naturalOffIsAsExactAsBefore() {
        k.start(k.in(k.b("ctl.repeat", "n", 40), k.b("move.turn", "n", 90)), k.b("move.walk", "n", 3)).run(1000);
        assertEquals(3600, g.yaw, 0.01);
        assertEquals(3.5, g.pz, 0.13);
        assertEquals(0.5, g.px, 0.02);
    }

    // ---------------------------------------------------------------- Ordnung im Baukasten

    /** Wer bei einer neuen Handlung das Feld vergisst, stört sonst unbemerkt Dauerlauf und Dauerabbau. */
    @Test
    public void everyActionSaysWhatItNeeds() {
        Set<String> free = Set.of("move.jump", "move.keep", "move.halt", "move.sneak", "move.sprint", "move.keepjump", "move.save", "nat.on",
                "nat.speed", "nat.offset", "nat.delay", "nat.stops", "act.keepmine", "act.keephit", "act.keepuse", "act.key", "act.say", "act.chat", "act.sound", "inv.slot");
        for (BlockDef d : Library.all()) {
            boolean acts = d.cat == Category.MOVE || d.cat == Category.NATURAL || d.cat == Category.ACTION || d.cat == Category.INVENTORY;
            assertEquals(d.op, acts && !free.contains(d.op), d.body != Body.NONE);
        }
    }

    @Test
    public void toggleListForTheDisplay() {
        g.worn(0, "iron_pickaxe", 100, 250);
        k.start(k.b("move.keep", "dir", "back_left", "on", "on"), k.b("act.keepmine", "on", "on"), k.b("act.keephit", "on", "on"),
                k.b("act.keepuse", "on", "on"), k.b("move.keepjump", "on", "on")).run(3);
        assertEquals(List.of("Dauerlauf rückwärts links", "Dauerabbau an, Werkzeug 40 %", "Dauerschlagen an", "Dauer-Rechtsklick an",
                "Dauerspringen an"), k.engine.toggles.describe().stream().map(Txt::de).toList());
        assertTrue(k.engine.toggles.on(Kind.WALK));
    }
}
