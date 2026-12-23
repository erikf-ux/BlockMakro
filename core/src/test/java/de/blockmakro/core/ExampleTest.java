package de.blockmakro.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Toggles;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

/** Jedes Beispiel muss sein Ziel erreichen, genau und mit natürlichen Bewegungen in vielen zufälligen Verläufen. */
@RunWith(Parameterized.class)
public class ExampleTest {
    @Parameters(name = "Verlauf {0}")
    public static List<Integer> seeds() {
        return IntStream.range(-1, Integer.getInteger("verlaeufe", 12)).boxed().toList();
    }

    private final int seed;

    public ExampleTest(int seed) {
        this.seed = seed;
    }

    /** Startet ein Beispiel genau oder, mit einem Startwert ab 0, mit natürlichen Bewegungen. */
    private Kit play(String title, Consumer<SimGame> world, int ticks) {
        Kit k = new Kit();
        world.accept(k.game);
        Examples.Example example = Examples.ALL.stream().filter(e -> e.title().de().equals(title)).findFirst().orElseThrow();
        k.engine.start(example.create(Lang.DE));
        if (seed >= 0) {
            k.engine.natural.on = true;
            k.engine.random.setSeed((seed + 1) * 0x9E3779B97F4A7C15L);
        }
        k.more(ticks);
        return k;
    }

    @Test
    public void stripMineExampleDigsAndLightsTheTunnel() {
        Kit k = play("Stripmine", g -> {
            g.groundY = 100;
            g.set(0, 64, 0, "air");
            g.set(0, 65, 0, "air");
            g.give(0, "iron_pickaxe", 1);
            g.give(1, "torch", 32);
        }, 60000);
        assertNull(k.error());
        assertEquals("air", k.game.id(0, 64, 50));
        assertEquals("stone", k.game.id(0, 64, 51));
        assertEquals("sechs Fackeln", 26, k.game.inv[1].count());
        assertEquals("Fertig nach Blöcken: 50", k.game.said.get(0));
    }

    @Test
    public void stripMineExampleStopsAtLava() {
        Kit k = play("Stripmine", g -> {
            g.groundY = 100;
            g.set(0, 64, 0, "air");
            g.set(0, 65, 0, "air");
            g.give(0, "iron_pickaxe", 1);
            g.set(0, 64, 12, "lava");
        }, 60000);
        assertNull(k.error());
        assertEquals("Fertig nach Blöcken: 11", k.game.said.get(0));
        assertTrue(k.game.pz < 12);
    }

    @Test
    public void wheatFarmExampleCoversTheWholeField() {
        // Feld 4 Reihen x 7, Start vor der linken Ecke mit Blick nach Süden. Rechts ist dann Westen.
        Kit k = play("Weizenfarm", g -> {
            for (int x = 0; x >= -3; x--) {
                for (int z = 1; z <= 7; z++) {
                    g.set(x, 63, z, "farmland");
                    g.set(x, 64, z, "wheat");
                    g.age.put(SimGame.key(x, 64, z), 7);
                }
            }
            g.give(4, "wheat_seeds", 64);
        }, 60000);
        assertNull(k.error());
        assertEquals("alle Pflanzen geerntet", 28, k.game.mined);
        assertEquals("alle neu gesät", 64 - 28, k.game.inv[4].count());
        assertEquals("Das Feld ist fertig.", k.game.said.get(0));
    }

    @Test
    public void lumberjackExampleFellsAllTreesNearby() {
        Kit k = play("Baumfäller", g -> {
            for (int[] t : new int[][] {{5, 5}, {-6, 3}, {2, -8}}) {
                g.fill(t[0] - 2, 67, t[1] - 2, t[0] + 2, 68, t[1] + 2, "oak_leaves");
                for (int y = 64; y <= 68; y++) {
                    g.set(t[0], y, t[1], "oak_log");
                }
            }
            g.give(0, "iron_axe", 1);
        }, 60000);
        assertNull(k.error());
        assertEquals("Stämme: 15", k.game.said.get(0));
    }

    @Test
    public void stairsExampleGoesDown() {
        Kit k = play("Treppe nach unten", g -> {
            g.groundY = 63;
            g.give(0, "iron_pickaxe", 1);
        }, 60000);
        assertNull(k.error());
        assertEquals(44, k.game.py, 0.01);
        Kit cave = play("Treppe nach unten", g -> {
            g.give(0, "iron_pickaxe", 1);
            g.fill(-3, 40, 5, 3, 58, 9, "air");
        }, 60000);
        assertNull(cave.error());
        assertTrue("hält vor der Höhle: " + cave.game.py, cave.game.py > 58);
        assertEquals("Vorsicht, hier geht es nicht weiter!", cave.game.said.get(0));
    }

    @Test
    public void guardExampleEatsAndFights() {
        Kit k = play("Aufpasser", g -> {
            g.food = 6;
            g.give(3, "bread", 5);
            g.give(20, "iron_sword", 1);
            g.mobs.add(new Mob("zombie", Mob.Type.HOSTILE,
                    2.0, 64, 0.5, 1.95, 0, "z"));
        }, 400);
        assertNull(k.error());
        assertTrue(k.game.mobs.isEmpty());
        assertTrue(k.game.food >= 14);
        k.game.mobs.add(new Mob("zombie", Mob.Type.HOSTILE,
                2.0, 64, 0.5, 1.95, 0, "y"));
        k.more(60);
        assertTrue(k.game.mobs.isEmpty());
        assertEquals("iron_sword", k.game.item(k.game.slot()).id());
        k.game.health = 3;
        k.more(5);
        assertEquals("Vom Skript gestoppt.", k.engine.notice().text().de());
    }

    @Test
    public void sidewaysExampleHarvestsTheRowBackAndForth() {
        Kit k = play("Seitwärts ernten", g -> {
            g.fill(-1, 64, 0, -1, 65, 0, "stone");
            g.fill(12, 64, 0, 12, 65, 0, "stone");
            g.fill(-1, 63, 1, 12, 63, 1, "farmland");
            g.fill(0, 64, 1, 11, 64, 1, "wheat");
            for (int x = 0; x <= 11; x++) {
                g.age.put(SimGame.key(x, 64, 1), x == 4 ? 5 : 7);
            }
            g.pitch = 45;
        }, 150);
        assertNull(k.error());
        for (int x = 0; x <= 11; x++) {
            assertEquals("Pflanze " + x, x == 4 ? "wheat" : "air", k.game.id(x, 64, 1));
        }
        // Auf dem Rückweg ist eine Pflanze nachgewachsen.
        k.game.set(6, 64, 1, "wheat");
        k.game.age.put(SimGame.key(6, 64, 1), 7);
        k.more(200);
        assertEquals("air", k.game.id(6, 64, 1));
        k.game.set(3, 64, 1, "wheat");
        k.game.age.put(SimGame.key(3, 64, 1), 7);
        for (int i = 0; i < 36; i++) {
            k.game.give(i, "stone", 64);
        }
        k.more(200);
        assertEquals("Vom Skript gestoppt.", k.engine.notice().text().de());
        assertEquals("Dein Inventar ist voll!", k.game.said.get(0));
    }

    @Test
    public void anglerExampleStopsWithAWornRod() {
        Kit k = play("Angler", g -> g.worn(0, "fishing_rod", 5, 64), 3000);
        assertNull(k.error());
        assertTrue("fängt mehrere: " + k.game.casts, k.game.casts >= 10);
        assertTrue(de.blockmakro.core.act.Hands.count(k.game, "cod") >= k.game.casts - 1);
        k.game.worn(0, "fishing_rod", 3, 64);
        k.more(400);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals("Fertig geangelt.", k.game.said.get(0));
    }

    @Test
    public void monsterFarmExampleHitsEatsAndStops() {
        Kit k = play("Monsterfarm", g -> {
            g.swing = 12;
            g.food = 10;
            g.give(3, "bread", 5);
            g.give(20, "iron_sword", 1);
            for (int i = 0; i < 6; i++) {
                g.mobs.add(new Mob("zombie", Mob.Type.HOSTILE, -0.5 + i * 0.4, 64, 2, 1.95, 0, "z" + i));
            }
            g.mobs.add(new Mob("villager", Mob.Type.OTHER, 0.5, 64, -1.5, 1.95, 0, "v"));
        }, 900);
        assertNull(k.error());
        assertEquals("nur der Dorfbewohner bleibt", 1, k.game.mobs.size());
        assertEquals("villager", k.game.mobs.get(0).id());
        assertTrue(k.game.food >= 14);
        assertEquals("iron_sword", k.game.item(k.game.slot()).id());
        k.game.health = 5;
        k.more(5);
        assertEquals("Vom Skript gestoppt.", k.engine.notice().text().de());
    }

    @Test
    public void pitExampleDigsBetweenTheCorners() {
        Kit k = play("Grube ausheben", g -> g.give(0, "iron_pickaxe", 1), 3);
        press(k, "b");
        k.game.px = 4.5;
        k.game.pz = 3.5;
        press(k, "n");
        assertEquals(List.of("Erste Ecke gemerkt.", "Zweite Ecke gemerkt."), k.game.said);
        press(k, "m");
        k.more(12000);
        assertNull(k.error());
        assertEquals("Die Grube ist fertig.", k.game.said.get(2));
        assertEquals("5 x 4 Blöcke, 3 tief", 60, k.game.mined);
        assertEquals(61, k.game.py, 0.01);
    }

    @Test
    public void toggleKeysExampleSwitchesOnAndOff() {
        Kit k = play("Umschalten per Taste", g -> { }, 5);
        boolean natural = k.engine.natural.on;
        for (boolean on : new boolean[] {true, false}) {
            press(k, "r");
            press(k, "v");
            press(k, "b");
            press(k, "n");
            for (Toggles.Kind kind : List.of(Toggles.Kind.WALK, Toggles.Kind.MINE, Toggles.Kind.HIT)) {
                assertEquals(kind + "", on, k.engine.toggles.on(kind));
            }
            assertEquals(on != natural, k.engine.natural.on);
        }
        assertNull(k.error());
        assertEquals("wartet auf die nächste Taste", Engine.State.RUNNING, k.engine.state());
        assertTrue("ist losgelaufen", k.game.pz > 1);
    }

    private static void press(Kit k, String key) {
        k.game.keys.add("key.keyboard." + key);
        k.more(3);
        k.game.keys.clear();
        k.more(3);
    }
}
