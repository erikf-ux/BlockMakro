package de.blockmakro.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import de.blockmakro.core.act.Hands;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Head;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.Test;

/** Größere Aufgaben: angeln, ernten, bauen, ausgraben, handeln, anziehen. Dazu Orte, Chat und die übrigen neuen Blöcke. */
public class JobTest {
    private Kit k = new Kit();
    private SimGame g = k.game;

    private void fresh(long seed) {
        k = new Kit();
        g = k.game;
        k.engine.random.setSeed((seed + 1) * 0x9E3779B97F4A7C15L);
    }

    /** Führt eine Aufgabe genau und mit vielen natürlichen Verläufen aus. */
    private void everyWay(int ticks, Consumer<Boolean> setup, Runnable check, Block... none) {
        for (int seed = -1; seed < 25; seed++) {
            fresh(seed);
            boolean natural = seed >= 0;
            setup.accept(natural);
            Block first = k.project.scripts.get(0);
            if (natural) {
                Block on = k.b("nat.on", "on", "on");
                Block rest = first.next;
                rest.detach();
                first.setNext(on);
                on.setNext(rest);
            }
            k.run(ticks);
            assertNull("Nr. " + seed + ": " + k.error(), k.error());
            assertEquals("Nr. " + seed, "Fertig.", k.engine.notice() == null ? "läuft noch" : k.engine.notice().text().de());
            check.run();
        }
    }

    // ---------------------------------------------------------------- Angeln

    @Test
    public void fishesUntilThreeAreCaught() {
        everyWay(2000, n -> {
            g.give(12, "fishing_rod", 1);
            k.start(k.in(k.b("ctl.repeat", "n", 3), k.b("act.fish")));
        }, () -> {
            assertEquals(3, Hands.count(g, "cod"));
            assertEquals("genau dreimal ausgeworfen", 3, g.casts);
            assertEquals("und jedes Mal eingeholt", -1, g.bobber());
        });
    }

    @Test
    public void fishingComplainsWhenItCannotWork() {
        k.start(k.b("act.fish")).run(50);
        assertEquals("Nicht im Inventar: fishing_rod", k.error());
        g.give(0, "fishing_rod", 1);
        g.biteAfter = -1;
        k.run(3000);
        assertEquals("Hier beißt nichts an. Schau so, dass der Schwimmer im Wasser landet.", k.error());
    }

    // ---------------------------------------------------------------- Ernten und säen

    private void field(int x0, int z0, int x1, int z1) {
        g.fill(x0, 63, z0, x1, 63, z1, "farmland");
        g.fill(x0, 64, z0, x1, 64, z1, "wheat");
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                g.age.put(SimGame.key(x, 64, z), (x + z) % 4 == 0 ? 2 : 7);
            }
        }
    }

    private int young(int x0, int z0, int x1, int z1) {
        int n = 0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                assertEquals("Lücke bei " + x + " " + z, "wheat", g.id(x, 64, z));
                n += g.age.getOrDefault(SimGame.key(x, 64, z), 0) < 7 ? 1 : 0;
            }
        }
        return n;
    }

    @Test
    public void harvestsAWholeFieldAndReplantsIt() {
        everyWay(9000, n -> {
            field(-4, 2, 4, 8);
            g.give(5, "wheat_seeds", 60);
            k.start(k.b("act.harvest", "n", 12));
        }, () -> {
            assertEquals("alles neu gesät", 63, young(-4, 2, 4, 8));
            assertEquals("Unreifes nicht angerührt", 2, (int) g.age.get(SimGame.key(0, 64, 4)));
            assertEquals("schaut wieder wie vorher", 0, Head.wrap(g.yaw), 2.05);
        });
    }

    @Test
    public void harvestWithoutSeedsPicksThemUpFirst() {
        field(-1, 2, 1, 4);
        // Im Nachbau fallen keine Samen heraus, also liegen welche daneben.
        for (int i = 0; i < 9; i++) {
            g.mobs.add(new Mob("wheat_seeds", Mob.Type.ITEM, -3.5, 64, 3.5, 0.25, 0, "samen" + i));
        }
        k.start(k.b("act.harvest", "n", 8)).run(3000);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals(9, young(-1, 2, 1, 4));
    }

    @Test
    public void harvestDoesNothingWithoutRipePlantsAndSkipsWhatIsOutOfReach() {
        g.fill(-2, 64, 2, 2, 64, 6, "wheat");
        int ticks = k.start(k.b("act.harvest", "n", 8)).run(200);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertTrue(ticks < 20);
        assertEquals(0, g.mined);
        fresh(1);
        field(6, 6, 8, 8);
        g.fill(4, 64, 4, 10, 67, 4, "bedrock");
        g.fill(4, 64, 10, 10, 67, 10, "bedrock");
        g.fill(4, 64, 4, 4, 67, 10, "bedrock");
        g.fill(10, 64, 4, 10, 67, 10, "bedrock");
        k.start(k.b("act.harvest", "n", 16), k.b("act.say", "text", "weiter")).run(3000);
        assertNull(k.error());
        assertEquals("eingemauert: das Makro läuft trotzdem weiter", List.of("weiter"), g.said);
    }

    // ---------------------------------------------------------------- Bauen

    @Test
    public void buildsATowerAndStandsOnTop() {
        everyWay(1200, n -> {
            g.give(3, "cobblestone", 20);
            k.start(k.b("act.pillar", "n", 8, "item", "cobblestone"));
        }, () -> {
            assertEquals(72, g.py, 0.001);
            assertEquals(12, Hands.count(g, "cobblestone"));
            for (int y = 64; y < 72; y++) {
                assertEquals("cobblestone", g.id(0, y, 0));
            }
            assertEquals("schaut wieder geradeaus", 0, g.pitch, 2.05);
        });
        fresh(1);
        g.give(3, "cobblestone", 20);
        g.set(0, 68, 0, "stone");
        k.start(k.b("act.pillar", "n", 8, "item", "cobblestone")).run(500);
        assertEquals("Über dir ist kein Platz mehr.", k.error());
    }

    /** Ein Abgrund ab z = 2, zwölf Blöcke breit. */
    private void gap() {
        g.fill(-6, 40, 2, 6, 63, 13, "air");
        g.fill(-6, 30, 2, 6, 39, 13, "stone");
    }

    @Test
    public void buildsABridgeWithoutFalling() {
        everyWay(3000, n -> {
            gap();
            g.give(0, "oak_planks", 40);
            k.start(k.b("act.bridge", "n", 16, "item", "oak_planks"));
        }, () -> {
            assertEquals("steht 16 Blöcke weiter", 16, (int) Math.floor(g.pz));
            assertEquals(0, (int) Math.floor(g.px));
            assertEquals("nicht heruntergefallen", 64, g.py, 0.001);
            assertEquals("nur dort gebaut, wo etwas fehlte", 28, Hands.count(g, "oak_planks"));
            for (int z = 2; z <= 13; z++) {
                assertEquals("oak_planks", g.id(0, 63, z));
                assertEquals("genau eine Reihe", "air", g.id(1, 63, z));
            }
            assertEquals("schaut wieder nach vorne", 0, Head.wrap(g.yaw), 2.05);
        });
    }

    @Test
    public void bridgeWorksInEveryDirectionAndStopsAtAWall() {
        for (int way = 0; way < 4; way++) {
            fresh(way);
            g.fill(-9, 40, -9, 9, 63, 9, "air");
            g.set(0, 63, 0, "stone");
            g.give(0, "stone", 64);
            g.yaw = way * 90;
            k.start(k.b("act.bridge", "n", 6, "item", "stone")).run(1500);
            assertNull(k.error());
            int[] dx = {0, -6, 0, 6};
            int[] dz = {6, 0, -6, 0};
            assertEquals(dx[way], (int) Math.floor(g.px));
            assertEquals(dz[way], (int) Math.floor(g.pz));
        }
        fresh(9);
        gap();
        g.fill(-1, 64, 6, 1, 65, 6, "stone");
        g.give(0, "stone", 64);
        k.start(k.b("act.bridge", "n", 16, "item", "stone")).run(1500);
        assertEquals("Hier ist etwas im Weg: stone", k.error());
        assertEquals("steht sicher davor", 5, (int) Math.floor(g.pz));
        assertEquals(64, g.py, 0.001);
    }

    @Test
    public void bridgeStopsSafelyWhenTheBlocksRunOut() {
        gap();
        g.give(0, "stone", 4);
        k.start(k.b("act.bridge", "n", 16, "item", "stone")).run(1500);
        assertEquals("Nicht im Inventar: stone", k.error());
        for (int i = 0; i < 60; i++) {
            g.physics();
        }
        assertEquals("fällt auch ohne Schleichen nicht", 64, g.py, 0.001);
    }

    @Test
    public void placesAtGivenCoordinates() {
        g.give(0, "stone", 5);
        k.start(k.b("act.placexyz", "item", "stone", "x", 2, "y", 64, "z", 2)).run(60);
        assertNull(k.error());
        assertEquals("stone", g.id(2, 64, 2));
        assertEquals(0, g.yaw, 0.01);
    }

    // ---------------------------------------------------------------- Ausgraben

    private void corners(String a, String b) {
        k.start(k.b("var.set", "v", "A", "x", a), k.b("var.set", "v", "B", "x", b), k.b("act.area", "a", "A", "b", "B", "n", 0));
    }

    @Test
    public void depthCountsFromTheLowerCorner() {
        g.give(0, "iron_pickaxe", 1);
        k.start(k.b("var.set", "v", "A", "x", "0 64 2"), k.b("var.set", "v", "B", "x", "1 65 3"), k.b("act.area", "a", "A", "b", "B", "n", 2))
                .run(5000);
        assertNull(k.error());
        for (int y = 62; y <= 63; y++) {
            assertEquals("air", g.id(0, y, 2));
            assertEquals("air", g.id(1, y, 3));
        }
        assertEquals("stone", g.id(0, 61, 2));
        assertEquals(8, g.mined);
    }

    @Test
    public void digsOutAnAreaCompletely() {
        for (int seed = -1; seed < 4; seed++) {
            fresh(seed);
            g.give(20, "iron_pickaxe", 1);
            if (seed >= 0) {
                k.engine.start(k.project);
            }
            corners("-3 60 2", "2 63 6");
            if (seed >= 0) {
                Block on = k.b("nat.on", "on", "on");
                Block hat = k.project.scripts.get(0);
                Block rest = hat.next;
                rest.detach();
                hat.setNext(on);
                on.setNext(rest);
            }
            k.run(30000);
            assertNull(k.error());
            assertEquals("Fertig.", k.engine.notice().text().de());
            for (int x = -3; x <= 2; x++) {
                for (int y = 60; y <= 63; y++) {
                    for (int z = 2; z <= 6; z++) {
                        assertEquals(x + " " + y + " " + z, "air", g.id(x, y, z));
                    }
                }
            }
            assertEquals("nichts außerhalb", 120, g.mined);
        }
    }

    @Test
    public void digsNothingNextToLavaAndNotIntoTheVoid() {
        g.give(0, "iron_pickaxe", 1);
        g.set(1, 62, 4, "lava");
        g.fill(-3, 40, 1, 3, 60, 7, "air"); // große Höhle unter dem Bereich
        corners("-1 61 2", "1 63 5");
        k.run(20000);
        assertNull(k.error());
        assertEquals("Fertig.", k.engine.notice().text().de());
        for (int[] p : new int[][] {{0, 62, 4}, {1, 62, 3}, {1, 62, 5}, {1, 61, 4}, {1, 63, 4}}) {
            assertEquals("der Damm um die Lava bleibt", g.id(p[0], p[1], p[2]).equals("air") ? "Loch" : "", "");
        }
        assertTrue("steht noch oben: " + g.py, g.py >= 61);
        assertTrue(g.mined > 20);
    }

    @Test
    public void areaChecksItsCorners() {
        corners("0 60 0", "80 60 0");
        k.run(20);
        assertEquals("Der Bereich ist zu groß. Höchstens 64 x 64 Blöcke gehen auf einmal.", k.error());
        k.project.scripts.clear();
        k.start(k.b("act.area", "a", "A", "b", "B")).run(20);
        assertEquals("In „A“ ist kein Ort gespeichert. Benutze zuerst „merke diesen Ort“.", k.error());
    }

    // ---------------------------------------------------------------- Orte

    @Test
    public void remembersPlacesAndFindsBack() {
        k.start(k.b("move.save", "v", "zuhause"), k.b("list.add", "x", k.b("sen.here"), "l", "runde"),
                k.b("move.walk", "dir", "left", "n", 6), k.b("list.add", "x", k.b("sen.here"), "l", "runde"),
                k.b("var.set", "v", "weit", "x", k.b("sen.placedist", "v", "zuhause")),
                k.b("move.walk", "dir", "forward", "n", 4),
                k.b("move.toplace", "v", "zuhause"),
                k.in(k.b("ctl.foreach", "v", "ort", "l", "runde"), k.b("move.toplace", "v", "ort"),
                        k.b("act.say", "text", k.b("sen.here")))).run(3000);
        assertNull(k.error());
        assertEquals("0 64 0", k.engine.var("zuhause"));
        assertEquals(6, Values.num(k.engine.var("weit")), 0.2);
        assertEquals("Rundweg über beide Orte", List.of("0 64 0", "6 64 0"), g.said);
    }

    @Test
    public void typedPlacesWorkToo() {
        k.start(k.b("var.set", "v", "o", "x", "3, 64, -2"), k.b("move.toplace", "v", "o")).run(500);
        assertNull(k.error());
        assertEquals(3, (int) Math.floor(g.px));
        assertEquals(-2, (int) Math.floor(g.pz));
        k.project.scripts.clear();
        k.start(k.b("var.set", "v", "o", "x", "3 64"), k.b("move.toplace", "v", "o")).run(500);
        assertEquals("In „o“ ist kein Ort gespeichert. Benutze zuerst „merke diesen Ort“.", k.error());
    }

    // ---------------------------------------------------------------- Inventar

    @Test
    public void armorIsComparedAndPutOn() {
        g.give(2, "iron_helmet", 1);
        g.give(15, "diamond_helmet", 1);
        g.give(16, "leather_chestplate", 1);
        g.give(37 - 1, "leather_boots", 1);
        g.worn(17, "diamond_boots", 1, 429);
        g.give(18, "iron_boots", 1);
        k.start(k.b("inv.armor")).run(200);
        assertNull(k.error());
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals("diamond_helmet", g.inv[39].id());
        assertEquals("leather_chestplate", g.inv[38].id());
        assertEquals("die Diamantstiefel sind fast kaputt", "iron_boots", g.inv[36].id());
        assertEquals("die alten Stiefel sind noch da", 1, Hands.count(g, "leather_boots"));
        assertTrue(g.inv[37].empty());
    }

    @Test
    public void onePieceCanBeSwapped() {
        g.give(38, "iron_chestplate", 1);
        g.give(30, "leather_chestplate", 1);
        k.start(k.b("inv.wear", "item", "leather_chestplate"), k.b("inv.wear", "item", "leather_chestplate")).run(100);
        assertNull(k.error());
        assertEquals("leather_chestplate", g.inv[38].id());
        assertEquals(1, Hands.count(g, "iron_chestplate"));
        g.give(5, "stone", 3);
        k.project.scripts.clear();
        k.start(k.b("inv.wear", "item", "stone")).run(100);
        assertEquals("Das kann man nicht anziehen: stone", k.error());
        k.project.scripts.clear();
        k.start(k.b("inv.wear", "item", "elytra")).run(100);
        assertEquals("Nicht im Inventar: elytra", k.error());
    }

    @Test
    public void offhandIsSwappedOnce() {
        g.give(25, "shield", 1);
        g.give(40, "torch", 12);
        k.start(k.in(k.b("ctl.repeat", "n", 3), k.b("inv.offhand", "item", "shield"))).run(100);
        assertNull(k.error());
        assertEquals("shield", g.inv[40].id());
        assertEquals("torch", g.inv[25].id());
    }

    @Test
    public void hotbarIsArrangedWithoutChangingTheHand() {
        g.give(0, "iron_pickaxe", 1);
        g.give(3, "bread", 5);
        g.give(20, "torch", 12);
        k.start(k.b("inv.arrange", "item", "torch", "n", 4), k.b("inv.arrange", "item", "iron_pickaxe", "n", 2),
                k.b("inv.arrange", "item", "bread", "n", 99)).run(100);
        assertNull(k.error());
        assertEquals("torch", g.inv[3].id());
        assertEquals("iron_pickaxe", g.inv[1].id());
        assertEquals("größer als 9 heißt 9", "bread", g.inv[8].id());
        assertEquals(0, g.selected);
        k.project.scripts.clear();
        k.start(k.b("inv.arrange", "item", "diamond", "n", 1)).run(100);
        assertEquals("Nicht im Inventar: diamond", k.error());
    }

    @Test
    public void restocksAndStowsWithinLimits() {
        g.chestOpen = true;
        for (int i = 0; i < 5; i++) {
            g.chest.set(i, new Item("torch", 16, 0, 0, false));
        }
        g.give(0, "torch", 5);
        g.give(3, "cobblestone", 64);
        g.give(12, "cobblestone", 64);
        g.give(13, "cobblestone", 30);
        k.start(k.b("inv.fetch", "item", "torch", "n", 30), k.b("inv.stow", "item", "cobblestone", "n", 64)).run(100);
        assertNull(k.error());
        assertEquals("5 + 16 + 16", 37, Hands.count(g, "torch"));
        assertEquals("158 - 64 - 30", 64, Hands.count(g, "cobblestone"));
    }

    @Test
    public void tradesUntilTheGoodsRunOut() {
        g.mobs.add(new Mob("villager", Mob.Type.OTHER, 0.5, 64, 2.5, 1.95, 0, "v"));
        g.offers.add(new Object[] {"bread", 6, "emerald", 1, 0});
        g.offers.add(new Object[] {"emerald", 1, "wheat", 20, 12});
        g.give(4, "wheat", 64);
        g.give(9, "wheat", 50);
        k.start(k.b("act.usemob", "mob", "villager"), k.b("inv.trade", "n", 2), k.b("inv.trade", "n", 1), k.b("inv.close")).run(400);
        assertNull(k.error());
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals("3 + 2 Mal je 20 Weizen", 5, Hands.count(g, "emerald"));
        assertEquals(14, Hands.count(g, "wheat"));
        assertFalse(g.traderOpen);
        k.project.scripts.clear();
        k.start(k.b("act.usemob", "mob", "villager"), k.b("inv.trade", "n", 3)).run(400);
        assertEquals("Dieser Händler hat kein Angebot Nummer 3.", k.error());
        g.traderOpen = false;
        k.project.scripts.clear();
        k.start(k.b("inv.trade", "n", 1)).run(400);
        assertTrue(k.error().startsWith("Öffne zuerst einen Händler"));
    }

    @Test
    public void usesItemsOnceOrUntilTheyAreGone() {
        g.food = 5;
        g.give(14, "bread", 3);
        k.start(k.b("act.useitem", "item", "bread"), k.b("act.say", "text", "satt")).run(100);
        assertNull(k.error());
        assertEquals(List.of("satt"), g.said);
        assertEquals("ganz aufgegessen", 10, g.food, 0);
        assertEquals(2, Hands.count(g, "bread"));
        g.give(1, "stone", 2);
        g.set(0, 64, 2, "stone");
        k.project.scripts.clear();
        k.start(k.b("move.angle", "yaw", 0, "pitch", 30), k.b("act.useitem", "item", "stone")).run(100);
        assertEquals("nur ein Klick", 1, Hands.count(g, "stone"));
    }

    @Test
    public void bowIsDrawnAndReleased() {
        g.give(6, "bow", 1);
        int ticks = k.start(k.b("act.useitem", "item", "bow")).run(100);
        g.physics();
        assertNull(k.error());
        assertEquals("ein voll gespannter Schuss", 1, g.shots);
        assertTrue("" + ticks, ticks > 20 && ticks < 40);
        k.project.scripts.clear();
        k.start(k.b("inv.hold", "item", "bow"), k.b("act.hold", "n", 1.5)).run(100);
        g.physics();
        assertEquals("auch von Hand gehalten", 2, g.shots);
    }

    /** Neben dem Dauerlauf muss der Blick nach dem Einsammeln wieder stimmen, sonst liefe die Figur woandershin. */
    @Test
    public void collectingBesideAToggleRestoresTheView() {
        for (String mob : List.of("a", "b")) {
            g.mobs.add(new Mob("wheat", Mob.Type.ITEM, mob.equals("a") ? 3.5 : -2.5, 64, -3.5, 0.25, 0, mob));
        }
        k.start(k.b("move.angle", "yaw", 0, "pitch", 40), k.b("move.keep", "dir", "left", "on", "on"), k.b("act.collect", "n", 8),
                k.b("ctl.wait", "n", 1)).run(400);
        assertNull(k.error());
        assertEquals(2, Hands.count(g, "wheat"));
        assertEquals(0, Head.wrap(g.yaw), 0.01);
        assertEquals(40, g.pitch, 0.01);
        assertTrue("läuft wieder nach links", g.pressed.contains(de.blockmakro.core.game.GameApi.Key.LEFT));
    }

    @Test
    public void rightClicksOnlyTheChosenMob() {
        g.mobs.add(new Mob("cow", Mob.Type.ANIMAL, 2.5, 64, 0.5, 1.4, 0, "k"));
        g.mobs.add(new Mob("sheep", Mob.Type.ANIMAL, 0.5, 64, 2, 1.3, 0, "s"));
        k.start(k.b("act.usemob", "mob", "cow")).run(60);
        assertEquals(List.of("cow"), g.clicked);
        k.project.scripts.clear();
        k.start(k.b("act.usemob", "mob", "pig")).run(60);
        assertNull("kein passender Mob ist kein Fehler", k.error());
        assertEquals(1, g.clicked.size());
    }

    // ---------------------------------------------------------------- Herde

    private void cow(String handle, double x, double z) {
        g.mobs.add(new Mob("cow", Mob.Type.ANIMAL, x, 64, z, 1.4, 0, handle));
    }

    @Test
    public void feedsEveryAnimalOnce() {
        everyWay(2500, n -> {
            cow("a", 3.5, 4.5);
            cow("b", -5.5, 2.5);
            cow("c", -5.2, 3.6); // dicht neben b
            cow("d", 1.5, -6.5);
            cow("weit weg", 0.5, 12.5);
            g.mobs.add(new Mob("sheep", Mob.Type.ANIMAL, 2.5, 64, 2.5, 1.3, 0, "schaf"));
            g.give(20, "wheat", 10);
            k.start(k.b("act.useall", "item", "wheat", "mob", "cow", "n", 8));
        }, () -> {
            assertEquals(java.util.Set.of("a", "b", "c", "d"), g.fed);
            assertEquals("jede Kuh nur einmal", 6, Hands.count(g, "wheat"));
            assertEquals("jedes genau einmal geklickt und nur die gewählten", List.of("cow", "cow", "cow", "cow"), g.clicked);
            assertEquals("schaut wieder wie vorher", 0, Head.wrap(g.yaw), 2.05);
        });
    }

    @Test
    public void herdSkipsWhatIsFencedInAndEndsWithoutFood() {
        cow("frei", 0.5, 5.5);
        cow("eingesperrt", 6.5, 0.5);
        g.fill(5, 64, -1, 7, 65, 1, "bedrock");
        g.fill(6, 64, 0, 6, 65, 0, "air");
        g.give(3, "wheat", 5);
        int ticks = k.start(k.b("act.useall", "item", "wheat", "mob", "cow", "n", 10)).run(2500);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals(java.util.Set.of("frei"), g.fed);
        assertTrue("sucht nur einmal nach einem Weg: " + ticks, ticks < 200);

        fresh(1);
        cow("a", 0.5, 4.5);
        cow("b", 3.5, 4.5);
        g.give(3, "wheat", 1);
        k.start(k.b("act.useall", "item", "wheat", "mob", "cow", "n", 10)).run(2500);
        assertEquals("aufgebraucht ist kein Fehler", "Fertig.", k.engine.notice().text().de());
        assertEquals(1, g.fed.size());

        fresh(1);
        cow("a", 0.5, 4.5);
        k.start(k.b("act.useall", "item", "wheat", "mob", "cow", "n", 10)).run(500);
        assertEquals("Nicht im Inventar: wheat", k.error());
    }

    /** Eine Herde, die immer weiterzieht, darf die Figur nicht endlos mitnehmen. */
    @Test
    public void herdStaysAroundTheStart() {
        cow("wanderer", 0.5, 4.5);
        g.give(3, "wheat", 5);
        k.start(k.b("act.useall", "item", "wheat", "mob", "cow", "n", 8)).run(0);
        for (int i = 0; i < 2000 && k.engine.state() == Engine.State.RUNNING; i++) {
            Mob m = g.mobs.remove(0);
            g.mobs.add(new Mob(m.id(), m.type(), m.x(), m.y(), m.z() + 0.2, m.height(), 0, m.handle()));
            k.more(1);
        }
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertTrue("" + g.pz, g.pz < 12);
    }

    // ---------------------------------------------------------------- Füllen

    private void fill(String a, String b, int n) {
        g.give(9, "cobblestone", 64);
        g.give(10, "cobblestone", 64);
        k.start(k.b("var.set", "v", "A", "x", a), k.b("var.set", "v", "B", "x", b),
                k.b("act.fill", "a", "A", "b", "B", "item", "cobblestone", "n", n));
    }

    private void filled(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    assertEquals("Lücke bei " + x + " " + y + " " + z, "cobblestone", g.id(x, y, z));
                }
            }
        }
    }

    @Test
    public void laysAFloor() {
        everyWay(4000, n -> fill("-2 64 -2", "2 64 2", 1), () -> {
            filled(-2, 64, -2, 2, 64, 2);
            assertEquals("kein Block zu viel", 128 - 25, Hands.count(g, "cobblestone"));
            assertEquals("schaut wieder wie vorher", 0, Head.wrap(g.yaw), 2.05);
        });
    }

    @Test
    public void buildsAWallWithoutScaffolding() {
        everyWay(6000, n -> fill("-3 64 3", "3 64 3", 5), () -> {
            filled(-3, 64, 3, 3, 68, 3);
            assertEquals("kein Block zu viel", 128 - 35, Hands.count(g, "cobblestone"));
        });
    }

    @Test
    public void fillsAHoleWhileStandingInIt() {
        everyWay(6000, n -> {
            g.fill(-1, 61, -1, 1, 63, 1, "air");
            g.py = 61;
            fill("-1 61 -1", "1 63 1", 1);
        }, () -> {
            filled(-1, 61, -1, 1, 63, 1);
            assertTrue("steht oben", g.py >= 63.9);
        });
    }

    @Test
    public void closesAHoleInTheGroundFromTheEdge() {
        everyWay(6000, n -> {
            g.fill(2, 40, -1, 5, 63, 2, "air");
            fill("2 64 -1", "5 64 2", 0);
        }, () -> {
            filled(2, 63, -1, 5, 63, 2);
            assertEquals("nur die oberste Schicht", 128 - 16, Hands.count(g, "cobblestone"));
            assertTrue("nicht hineingefallen", g.py >= 63.9);
        });
    }

    @Test
    public void buildsAPlatformOverTheVoid() {
        everyWay(12000, n -> {
            g.fill(-6, 40, 2, 6, 63, 12, "air");
            fill("-2 64 2", "2 64 6", 0);
        }, () -> {
            filled(-2, 63, 2, 2, 63, 6);
            assertEquals("kein Block zu viel", 128 - 25, Hands.count(g, "cobblestone"));
            assertTrue("nicht hinuntergefallen", g.py >= 63.9);
        });
    }

    /** Böden, Mauern, Klötze, Gruben, Plattformen und unebenes Gelände in zufälligen Größen. */
    @Test
    public void fillsAnyArea() {
        // Diese Nummern sind früher schiefgegangen: von der Mauer gerutscht oder an einer verdeckten Stelle aufgegeben.
        for (int seed : new int[] {785, 898, 985, 992, 1003, 1069, 1159}) {
            fillRandom(seed);
        }
        for (int seed = 0; seed < 90; seed++) {
            fillRandom(seed);
        }
    }

    private void fillRandom(int seed) {
        fresh(seed);
        java.util.Random r = new java.util.Random(seed * 7919L + 3);
        int kind = seed % 6;
        int x0 = -r.nextInt(7);
        int x1 = x0 + 1 + r.nextInt(8);
        int z0 = -r.nextInt(7);
        int z1 = z0 + 1 + r.nextInt(8);
        int low = 64;
        int n = 1;
        switch (kind) {
            case 0 -> { }
            case 1 -> {
                z1 = z0;
                n = 1 + r.nextInt(7);
            }
            case 2 -> n = 1 + r.nextInt(4);
            case 3 -> {
                low = 64 - 1 - r.nextInt(3);
                g.fill(x0, low, z0, x1, 63, z1, "air");
                g.py = g.px > x0 && g.px < x1 + 1 && g.pz > z0 && g.pz < z1 + 1 ? low : 64;
            }
            case 4 -> {
                x0 = 1;
                x1 = 2 + r.nextInt(6);
                g.fill(x0, 30, -20, x0 + 25, 63, 20, "air");
                n = 0;
            }
            default -> {
                for (int i = 0; i < 12; i++) {
                    int x = x0 + r.nextInt(x1 - x0 + 1);
                    int z = z0 + r.nextInt(z1 - z0 + 1);
                    if (x != 0 || z != 0) {
                        g.set(x, 64, z, r.nextInt(3) == 0 ? "short_grass" : "stone");
                    }
                }
                n = 1 + r.nextInt(3);
            }
        }
        for (int i = 9; i < 36; i++) {
            g.give(i, "cobblestone", 64);
        }
        k.start(k.b("nat.on", "on", r.nextInt(4) > 0 ? "on" : "off"), k.b("var.set", "v", "A", "x", x1 + " " + low + " " + z0),
                k.b("var.set", "v", "B", "x", x0 + " " + (kind == 3 ? 63 : low) + " " + z1),
                k.b("act.fill", "a", "A", "b", "B", "item", "cobblestone", "n", n)).run(0);
        double lowest = g.py;
        for (int i = 0; i < 20000 && k.engine.state() == Engine.State.RUNNING; i++) {
            k.more(1);
            lowest = Math.min(lowest, g.py);
        }
        String what = "Nr. " + seed + " Art " + kind;
        assertEquals(what, "Fertig.", k.engine.notice() == null ? "läuft noch" : k.engine.notice().text().de());
        assertTrue(what + ": hinuntergefallen", kind != 4 || lowest > 63.9);
        int bottom = kind == 4 ? 63 : low;
        for (int y = bottom; y < bottom + (kind == 3 ? 64 - low : Math.max(1, n)); y++) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    String id = g.id(x, y, z);
                    assertTrue(what + ": Lücke bei " + x + " " + y + " " + z, id.equals("cobblestone") || id.equals("stone"));
                }
            }
        }
    }

    @Test
    public void fillKeepsWhatIsThereAndSkipsWhatItCannotReach() {
        g.set(1, 64, 0, "oak_log");
        g.set(2, 64, 0, "short_grass");
        fill("-1 64 0", "3 64 0", 1);
        k.run(2000);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals("oak_log", g.id(1, 64, 0));
        assertEquals("Gras wird ersetzt", "cobblestone", g.id(2, 64, 0));

        // Unter einer niedrigen Decke geht die Figur aus der Lücke heraus, statt zu springen.
        fresh(-1);
        g.fill(-1, 66, -4, 1, 66, 1, "bedrock");
        g.fill(-1, 64, -4, -1, 65, 1, "bedrock");
        g.fill(1, 64, -4, 1, 65, 1, "bedrock");
        g.fill(0, 64, -4, 0, 65, -4, "bedrock");
        fill("0 64 -3", "0 64 0", 1);
        k.run(3000);
        assertEquals("Fertig.", k.engine.notice().text().de());
        filled(0, 64, -3, 0, 64, 0);
    }

    @Test
    public void fillSaysWhenTheBlocksRunOut() {
        g.give(0, "cobblestone", 3);
        k.start(k.b("var.set", "v", "A", "x", "0 64 2"), k.b("var.set", "v", "B", "x", "3 64 4"),
                k.b("act.fill", "a", "A", "b", "B", "item", "cobblestone", "n", 1)).run(1000);
        assertEquals("Nicht im Inventar: cobblestone", k.error());
        fresh(-1);
        g.give(0, "cobblestone", 3);
        k.start(k.b("var.set", "v", "A", "x", "0 64 2"), k.b("var.set", "v", "B", "x", "70 64 4"),
                k.b("act.fill", "a", "A", "b", "B", "item", "cobblestone", "n", 1)).run(100);
        assertEquals("Der Bereich ist zu groß. Höchstens 64 Blöcke je Richtung gehen auf einmal.", k.error());
    }

    /** "Fertig" wäre falsch, wenn gar nichts passiert ist. */
    @Test
    public void bigJobsComplainWhenNothingWorks() {
        fill("30 90 30", "31 90 31", 1);
        k.run(3000);
        assertEquals("Ich finde keinen Weg dorthin.", k.error());

        fresh(-1);
        g.fill(30, 90, 30, 31, 90, 31, "stone");
        corners("30 90 30", "31 90 31");
        k.run(3000);
        assertEquals("Ich finde keinen Weg dorthin.", k.error());

        fresh(-1);
        g.give(9, "diamond", 5);
        k.start(k.b("var.set", "v", "A", "x", "0 64 2"), k.b("var.set", "v", "B", "x", "4 64 6"),
                k.b("act.fill", "a", "A", "b", "B", "item", "diamond", "n", 1)).run(3000);
        assertEquals("Hier lässt sich nichts platzieren. Stehst du im Weg?", k.error());
    }

    @Test
    public void buildsIntoGrass() {
        for (String where : List.of("front", "left", "back")) {
            fresh(-1);
            g.fill(-3, 64, -3, 3, 64, 3, "short_grass");
            g.give(2, "cobblestone", 5);
            k.start(k.b("act.place", "item", "cobblestone", "where", where)).run(100);
            assertNull(where + ": " + k.error(), k.error());
            int[] p = where.equals("front") ? new int[] {0, 1} : where.equals("left") ? new int[] {1, 0} : new int[] {0, -1};
            assertEquals(where, "cobblestone", g.id(p[0], 64, p[1]));
        }
    }

    // ---------------------------------------------------------------- Zuckerrohr, Melonen und Kürbisse

    @Test
    public void harvestLeavesTheLowestPieceOfSugarCane() {
        everyWay(4000, n -> {
            g.fill(2, 64, 2, 2, 66, 4, "sugar_cane");
            g.set(-3, 64, 3, "sugar_cane");
            g.set(-3, 64, 1, "melon");
            g.set(-3, 64, 0, "pumpkin");
            g.set(-3, 64, -1, "carved_pumpkin");
            k.start(k.b("act.harvest", "n", 6));
        }, () -> {
            for (int z = 2; z <= 4; z++) {
                assertEquals("sugar_cane", g.id(2, 64, z));
                assertEquals("air", g.id(2, 65, z));
            }
            assertEquals("ein einzelnes Rohr wächst noch", "sugar_cane", g.id(-3, 64, 3));
            assertEquals("air", g.id(-3, 64, 1));
            assertEquals("air", g.id(-3, 64, 0));
            assertEquals("Schnitzereien sind keine Ernte", "carved_pumpkin", g.id(-3, 64, -1));
            assertEquals("was über einem Rohr steht, fällt von selbst", 5, g.mined);
        });
    }

    @Test
    public void keepMiningRipePlantsTakesUpperSugarCaneOnly() {
        g.fill(0, 64, 2, 0, 65, 2, "sugar_cane");
        k.start(k.b("move.angle", "yaw", 0, "pitch", 5), k.b("act.keepmine", "on", "on", "block", Ids.RIPE), k.b("ctl.wait", "n", 1),
                k.b("move.angle", "yaw", 0, "pitch", 38), k.b("ctl.wait", "n", 1), k.b("ctl.stop")).run(200);
        assertEquals("air", g.id(0, 65, 2));
        assertEquals("sugar_cane", g.id(0, 64, 2));
    }

    // ---------------------------------------------------------------- Tasten und Fenster

    @Test
    public void pressesAKeyAndWaitsWhileThePlayerTypes() {
        k.start(k.b("act.key", "key", "key.keyboard.g", "n", 0.5), k.b("act.say", "text", "weiter")).run(100);
        assertEquals(2, g.keyLog.size());
        assertTrue(g.keyLog.get(0).startsWith("+key.keyboard.g@") && g.keyLog.get(1).startsWith("-key.keyboard.g@"));
        assertEquals("halbe Sekunde", 10, at(1) - at(0));
        g.keyLog.clear();
        g.typing = true;
        k.run(60);
        assertTrue("kommt nicht im Chat an", g.keyLog.isEmpty());
        assertEquals(Engine.State.RUNNING, k.engine.state());
        g.typing = false;
        k.more(60);
        assertEquals(2, g.keyLog.size());
    }

    private int at(int i) {
        String s = g.keyLog.get(i);
        return Integer.parseInt(s.substring(s.indexOf('@') + 1));
    }

    @Test
    public void stoppingReleasesThePressedKey() {
        k.start(k.b("act.key", "key", "key.keyboard.w", "n", 100)).run(20);
        assertEquals(1, g.keyLog.size());
        k.engine.stop(Txt.same("aus"));
        assertEquals(2, g.keyLog.size());
        assertTrue(g.keyLog.get(1).startsWith("-key.keyboard.w"));
    }

    @Test
    public void clicksInMenusAndReadsThem() {
        everyWay(200, n -> {
            g.chestOpen = true;
            g.title = "Servermenü";
            g.names.put(13, "Bestätigen");
            g.chest.set(13, new Item("lime_wool", 1, 0, 0, false));
            g.chest.set(2, new Item("diamond", 5, 0, 0, false));
            k.start(k.b("inv.click", "how", "left", "n", 14), k.b("inv.click", "how", "right", "n", 1),
                    k.b("inv.click", "how", "shift", "n", 3), k.b("act.say", "text", k.b("sen.title")),
                    k.b("act.say", "text", k.b("sen.shown", "what", "name", "n", 14)),
                    k.b("act.say", "text", k.b("sen.shown", "what", "id", "n", 14)),
                    k.b("act.say", "text", k.b("sen.shown", "what", "count", "n", 14)),
                    k.b("act.say", "text", k.b("sen.shown", "what", "id", "n", 99)));
        }, () -> {
            assertEquals(List.of("LEFT 13", "RIGHT 0", "SHIFT 2"), g.windowClicks);
            assertEquals(5, Hands.count(g, "diamond"));
            assertEquals(List.of("Servermenü", "Bestätigen", "lime_wool", "1", ""), g.said);
        });
    }

    @Test
    public void windowBlocksWaitForTheWindowAndComplainWithoutOne() {
        k.start(k.b("inv.click", "n", 1), k.b("act.say", "text", "da")).run(20);
        assertEquals("ein Menü öffnet sich oft erst nach einem Moment", Engine.State.RUNNING, k.engine.state());
        g.chestOpen = true;
        k.more(30);
        assertEquals(List.of("da"), g.said);
        g.chestOpen = false;
        k.run(100);
        assertEquals("Öffne zuerst einen Behälter.", k.error());
        g.chestOpen = true;
        k.project.scripts.clear();
        k.start(k.b("inv.click", "n", 28)).run(100);
        assertEquals("Dieses Fenster hat keinen Platz 28, nur 1 bis 27.", k.error());
    }

    /** Wie an der Steinsäge: Das Ergebnis legt der Server erst einen Moment nach der Wahl hinein. */
    @Test
    public void choosesAnOptionAndWaitsForTheResult() {
        everyWay(200, n -> {
            g.chestOpen = true;
            g.options = 4;
            g.answer = new Item("stone_bricks", 4, 0, 0, false);
            k.start(k.b("inv.choose", "n", 3), k.b("inv.take", "item", "stone_bricks"));
        }, () -> {
            assertEquals(List.of(2), g.chosen);
            assertEquals(4, Hands.count(g, "stone_bricks"));
        });
        k.project.scripts.clear();
        k.start(k.b("inv.choose", "n", 9)).run(100);
        assertEquals("Angebot 9 geht gerade nicht. Liegt alles Nötige im Fenster?", k.error());
    }

    // ---------------------------------------------------------------- Ereignisse, Chat, Sensoren

    @Test
    public void eventsForDamageAndGettingStuck() {
        k.script(k.b("event.hurt"), k.b("var.change", "v", "aua", "x", 1));
        k.script(k.b("event.stuck", "n", 1), k.b("var.change", "v", "fest", "x", 1));
        k.run(10);
        g.health = 15;
        k.more(5);
        g.health = 18;
        k.more(5);
        assertEquals("heilen zählt nicht", 1.0, k.engine.var("aua"));
        g.health = 17;
        k.more(5);
        assertEquals(2.0, k.engine.var("aua"));
        assertEquals("steht nur herum, das ist nicht feststecken", 0.0, k.engine.var("fest"));
        g.fill(-1, 64, 3, 1, 66, 3, "stone");
        k.start(k.b("move.keep", "dir", "forward", "on", "on"));
        k.run(25);
        assertEquals(0.0, k.engine.var("fest"));
        k.more(60);
        assertEquals("einmal, nicht dauernd", 1.0, k.engine.var("fest"));
    }

    @Test
    public void chatMessagesStartScriptsButNotTheOwnOnes() {
        k.script(k.b("event.heard", "text", "Start"), k.b("act.say", "text", k.b("sen.heard")), k.b("act.chat", "text", "Ich starte"));
        k.run(5);
        k.engine.onHear("<Anna> bitte START machen");
        k.more(3);
        assertEquals(List.of("<Anna> bitte START machen"), g.said);
        assertEquals(List.of("Ich starte"), g.chatted);
        for (int i = 0; i < 40; i++) {
            k.engine.onHear("[Server] <ich> Ich starte"); // der Server schickt die eigene Nachricht zurück
            k.more(2);
        }
        assertEquals("antwortet sich nicht selbst", 1, g.said.size());
        k.engine.onHear("nichts Besonderes");
        k.more(30);
        assertEquals(1, g.said.size());
        k.engine.onHear("start");
        k.more(3);
        assertEquals(2, g.said.size());
        k.engine.stop(null);
        k.engine.onHear("start");
        k.more(3);
        assertEquals("nur, solange das Makro läuft", 2, g.said.size());
    }

    @Test
    public void chatFloodStartsAtMostOncePerSecond() {
        k.script(k.b("event.heard", "text", "x"), k.b("var.change", "v", "n", "x", 1));
        k.run(2);
        for (int i = 0; i < 100; i++) {
            k.engine.onHear("x" + i);
            k.more(1);
        }
        assertEquals(5.0, k.engine.var("n"));
    }

    @Test
    public void waitingCanTimeOut() {
        int ticks = k.start(k.b("ctl.waitmax", "c", k.b("op.false"), "n", 2), k.b("act.say", "text", "genug")).run(100);
        assertEquals(List.of("genug"), g.said);
        assertTrue("" + ticks, ticks >= 40 && ticks <= 42);
        k.project.scripts.clear();
        assertTrue(k.start(k.b("ctl.waitmax", "c", k.b("op.true"), "n", 2)).run(100) < 3);
    }

    @Test
    public void leavingTheWorldEndsTheMacro() {
        k.start(k.b("move.keep", "dir", "forward", "on", "on"), k.b("ctl.wait", "n", 1), k.b("ctl.leave"));
        k.script(k.b("event.timer", "n", "0.1"), k.b("var.change", "v", "n", "x", 1));
        k.run(100);
        assertTrue(g.left);
        assertEquals(Engine.State.IDLE, k.engine.state());
        assertEquals("Das Makro hat die Welt verlassen.", k.engine.notice().text().de());
        assertNull(k.error());
        assertTrue(g.pressed.isEmpty());
    }

    @Test
    public void timerTakesRangesAndDoesNotDrift() {
        k.script(k.b("event.timer", "n", 2), k.b("var.change", "v", "n", "x", 1));
        k.run(405);
        assertEquals(10.0, k.engine.var("n"));
        fresh(2);
        List<Integer> gaps = new ArrayList<>();
        k.script(k.b("event.timer", "n", "0,5 bis 1,5"), k.b("var.change", "v", "n", "x", 1));
        k.engine.start(k.project);
        double seen = 0;
        int last = 0;
        for (int t = 1; t < 1000; t++) {
            k.more(1);
            if (Values.num(k.engine.var("n")) > seen) {
                seen++;
                gaps.add(t - last);
                last = t;
            }
        }
        assertTrue("" + gaps, gaps.stream().allMatch(d -> d >= 10 && d <= 30));
        assertTrue(gaps.stream().distinct().count() > 8);
    }

    /** Sonst würde jeden Tick neu gewürfelt, und das Ereignis käme fast immer schon beim größten Wert. */
    @Test
    public void eventLimitIsRolledOnceNotEveryTick() {
        double sum = 0;
        for (int seed = 0; seed < 60; seed++) {
            fresh(seed);
            k.script(k.b("event.health", "n", "4 bis 16"), k.b("var.change", "v", "n", "x", 1));
            k.engine.start(k.project);
            while (Values.num(k.engine.var("n")) == 0) {
                k.more(20);
                g.health -= 0.5;
                assertTrue(g.health > 1);
            }
            sum += g.health;
        }
        assertEquals("im Mittel in der Mitte", 9.5, sum / 60, 1.2);
    }

    @Test
    public void newSensorsAnswerCorrectly() {
        g.give(9, "torch", 3);
        g.give(40, "shield", 1);
        g.states.add("fire");
        g.dimension = "the_nether";
        g.time = 13000;
        g.mobs.add(new Mob("creeper", Mob.Type.HOSTILE, 0.5, 64, 2.5, 1.7, 0, "c"));
        String[][] cases = {{"torch", "sen.slotitem", "n", "10"}, {"shield", "sen.slotitem", "n", "41"}, {"", "sen.slotitem", "n", "1"},
            {"", "sen.slotitem", "n", "99"}, {"true", "sen.state", "what", "fire"}, {"false", "sen.state", "what", "sleep"},
            {"true", "sen.state", "what", "ground"}, {"true", "sen.dim", "where", "the_nether"}, {"false", "sen.dim", "where", "overworld"},
            {"19", "sen.clock", "what", "game"}, {"true", "sen.sees", "mob", "#hostile"}, {"true", "sen.sees", "mob", "creeper"},
            {"false", "sen.sees", "mob", "#animal"}, {"false", "sen.stuck", "", ""}, {"0 64 0", "sen.here", "", ""}};
        for (String[] c : cases) {
            k.project.scripts.clear();
            Block sensor = c[2].isEmpty() ? k.b(c[1]) : k.b(c[1], c[2], c[3]);
            k.start(k.b("var.set", "v", "x", "x", sensor)).run(3);
            assertNull(c[1], k.error());
            assertEquals(c[1] + " " + c[3], c[0], Values.str(k.engine.var("x")));
        }
        for (String what : List.of("hour", "minute", "second")) {
            k.project.scripts.clear();
            k.start(k.b("var.set", "v", "x", "x", k.b("sen.clock", "what", what))).run(3);
            double v = Values.num(k.engine.var("x"));
            assertTrue(v >= 0 && v < 60);
        }
    }
}
