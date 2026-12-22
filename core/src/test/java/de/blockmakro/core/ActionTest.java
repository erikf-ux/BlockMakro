package de.blockmakro.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.game.GameApi.Mob;
import org.junit.Test;

/** Laufen, Abbauen, Bauen, Wegsuche und Inventar in der nachgebauten Welt. */
public class ActionTest {
    private final Kit k = new Kit();
    private final SimGame g = k.game;

    private void assertAt(double x, double z, double tolerance) {
        assertEquals("x", x, g.px, tolerance);
        assertEquals("z", z, g.pz, tolerance);
    }

    // ---------------------------------------------------------------- Laufen

    @Test
    public void walkEndsInTheMiddleOfTheRightBlock() {
        for (int yaw = 0; yaw < 360; yaw += 90) {
            for (int n = 1; n <= 6; n++) {
                Kit t = new Kit();
                t.game.yaw = yaw;
                t.game.px = 0.8;
                t.game.pz = 0.3;
                t.start(t.b("move.walk", "dir", "forward", "n", n)).run(400);
                double a = Math.toRadians(yaw);
                assertEquals("x bei " + yaw + "/" + n, 0.5 - Math.sin(a) * n, t.game.px, 0.13);
                assertEquals("z bei " + yaw + "/" + n, 0.5 + Math.cos(a) * n, t.game.pz, 0.13);
            }
        }
    }

    @Test
    public void walkingDoesNotDriftOverManyBlocks() {
        k.start(k.in(k.b("ctl.repeat", "n", 30), k.b("move.walk", "dir", "forward", "n", 1))).run(4000);
        assertAt(0.5, 30.5, 0.13);
    }

    @Test
    public void walkBackLeftRight() {
        k.start(k.b("move.walk", "dir", "back", "n", 2), k.b("move.walk", "dir", "left", "n", 3),
                k.b("move.walk", "dir", "right", "n", 1)).run(400);
        // Blick nach Süden: links ist Osten
        assertAt(2.5, -1.5, 0.13);
    }

    @Test
    public void walkAtAnAngleGoesStraight() {
        g.yaw = -30;
        k.start(k.b("move.walk", "dir", "forward", "n", 10)).run(400);
        assertAt(0.5 + Math.sin(Math.toRadians(30)) * 10, 0.5 + Math.cos(Math.toRadians(30)) * 10, 0.2);
    }

    @Test
    public void walkGivesUpAtAWall() {
        g.fill(-2, 64, 3, 2, 65, 3, "stone");
        int ticks = k.start(k.b("move.walk", "dir", "forward", "n", 10), k.b("act.say", "text", "weiter")).run(400);
        assertTrue("zu langsam: " + ticks, ticks < 60);
        assertEquals(1, g.said.size());
    }

    @Test
    public void squareWalkReturnsToTheStart() {
        k.start(k.in(k.b("ctl.repeat", "n", 4), k.b("move.walk", "n", 5), k.b("move.turn", "dir", "right", "n", 90))).run(1000);
        assertAt(0.5, 0.5, 0.13);
        assertEquals(0, Math.abs(de.blockmakro.core.act.View.wrap(g.yaw)), 0.1);
    }

    @Test
    public void turningIsSmoothAndExact() {
        k.start(k.b("move.turn", "dir", "left", "n", 90), k.b("move.turn", "dir", "down", "n", 45)).run(100);
        assertEquals(-90, g.yaw, 0.1);
        assertEquals(45, g.pitch, 0.1);
        assertTrue("zu ruckartig: " + g.maxTurn, g.maxTurn <= 32.01);
    }

    @Test
    public void bigTurnsGoTheRightWay() {
        k.start(k.b("move.turn", "dir", "right", "n", 270)).run(100);
        assertEquals(270, g.yaw, 0.1);
        Kit t = new Kit();
        t.start(t.b("move.turn", "dir", "left", "n", 360)).run(100);
        assertEquals(-360, t.game.yaw, 0.1);
    }

    @Test
    public void faceLooksExactlyInTheDirection() {
        g.yaw = 37;
        g.pitch = 20;
        k.start(k.b("move.face", "dir", "west")).run(50);
        assertEquals(90, g.yaw, 0.01);
        assertEquals(0, g.pitch, 0.01);
    }

    @Test
    public void jumpAndPlaceBelowBuildsATower() {
        g.give(0, "cobblestone", 64);
        k.start(k.b("move.face", "dir", "down"), k.in(k.b("ctl.repeat", "n", 5), k.b("move.jump"),
                k.b("act.place", "item", "cobblestone", "where", "down"), k.b("ctl.wait", "n", 0.5))).run(600);
        assertNull(k.error());
        assertEquals(69, g.py, 0.01);
        assertEquals(59, g.inv[0].count());
    }

    // ---------------------------------------------------------------- Abbauen und bauen

    @Test
    public void minesTheBlockInFront() {
        g.set(0, 64, 1, "dirt");
        k.start(k.b("act.mine", "where", "front")).run(100);
        assertEquals("air", g.id(0, 64, 1));
        assertEquals(1, g.mined);
    }

    @Test
    public void miningAirIsInstant() {
        assertTrue(k.start(k.b("act.mine", "where", "front")).run(100) <= 2);
        assertNull(k.error());
    }

    @Test
    public void strangeSpotsWork() {
        g.fill(-1, 64, -1, 1, 66, 1, "dirt");
        g.set(0, 64, 0, "air");
        g.set(0, 65, 0, "air");
        for (String where : new String[] {"up", "front_up", "front", "left", "right", "back", "front_down", "down"}) {
            k.project.scripts.clear();
            int before = g.mined;
            k.start(k.b("act.mine", "where", where)).run(200);
            assertNull(where + ": " + k.error(), k.error());
            assertEquals(where, before + 1, g.mined);
        }
    }

    @Test
    public void bedrockIsRefused() {
        g.set(0, 64, 1, "bedrock");
        k.start(k.b("act.mine", "where", "front")).run(100);
        assertEquals("Lässt sich nicht abbauen: bedrock", k.error());
    }

    @Test
    public void hiddenAndFarBlocksAreReported() {
        g.fill(-3, 64, 2, 3, 67, 2, "stone");
        g.set(0, 64, 3, "dirt");
        k.start(k.b("act.minexyz", "x", 0, "y", 64, "z", 3)).run(100);
        assertEquals("Der Block ist verdeckt, du kannst ihn von hier nicht sehen.", k.error());
        k.project.scripts.clear();
        g.set(0, 64, 30, "dirt");
        k.start(k.b("act.minexyz", "x", 0, "y", 64, "z", 30)).run(100);
        assertEquals("Der Block ist zu weit weg.", k.error());
    }

    @Test
    public void grassInTheWayIsCleared() {
        g.set(0, 64, 1, "short_grass");
        g.set(0, 65, 1, "short_grass");
        g.set(0, 64, 2, "dirt");
        k.start(k.b("act.minexyz", "x", 0, "y", 64, "z", 2)).run(200);
        assertNull(k.error());
        assertEquals("air", g.id(0, 64, 2));
    }

    @Test
    public void stripMineDigsATunnel() {
        g.groundY = 100; // mitten im Gestein
        g.set(0, 64, 0, "air");
        g.set(0, 65, 0, "air");
        g.give(3, "iron_pickaxe", 1);
        k.start(k.b("move.face", "dir", "south"), k.in(k.b("ctl.repeat", "n", 10),
                k.b("inv.tool", "where", "front_up"), k.b("act.mine", "where", "front_up"),
                k.b("act.mine", "where", "front"), k.b("move.walk", "n", 1))).run(4000);
        assertNull(k.error());
        for (int z = 1; z <= 10; z++) {
            assertEquals("air", g.id(0, 64, z));
            assertEquals("air", g.id(0, 65, z));
        }
        assertEquals("nur der Gang ist weg", 20, g.mined);
        assertAt(0.5, 10.5, 0.13);
        assertEquals("beste Hacke gewählt", 3, g.selected);
    }

    @Test
    public void placesAgainstTheFloorAndAgainstAChest() {
        g.give(20, "torch", 5);
        g.give(0, "stone", 5);
        g.set(1, 64, 1, "chest");
        k.start(k.b("act.place", "item", "torch", "where", "front")).run(100);
        assertNull(k.error());
        assertEquals("torch", g.id(0, 64, 1));
        assertEquals(4, g.inv[g.selected].count());
        Kit t = new Kit();
        t.game.set(0, 64, 1, "chest");
        t.game.give(0, "stone", 5);
        t.start(t.b("act.place", "item", "stone", "where", "front_up")).run(100);
        assertNull(t.error());
        assertEquals("stone", t.game.id(0, 65, 1));
        assertTrue("die Truhe bleibt zu", !t.game.chestOpen);
    }

    @Test
    public void placingWithoutTheItemOrOnABlockExplainsItself() {
        k.start(k.b("act.place", "item", "stone", "where", "front")).run(100);
        assertEquals("Nicht im Inventar: stone", k.error());
        k.project.scripts.clear();
        g.give(0, "stone", 1);
        g.set(0, 64, 1, "dirt");
        k.start(k.b("act.place", "item", "stone", "where", "front")).run(100);
        assertEquals("Hier ist schon ein Block: dirt", k.error());
    }

    @Test
    public void wheatIsHarvestedAndReplantedOnlyWhenRipe() {
        for (int z = 1; z <= 6; z++) {
            g.set(0, 63, z, "farmland");
            g.set(0, 64, z, "wheat");
            g.age.put(SimGame.key(0, 64, z), z % 2 == 0 ? 7 : 3);
        }
        g.give(0, "wheat_seeds", 10);
        k.start(k.in(k.b("ctl.repeat", "n", 6), k.in(k.b("ctl.if", "c", k.b("sen.ripe", "where", "front")),
                k.b("act.mine", "where", "front"), k.b("act.place", "item", "wheat_seeds", "where", "front")),
                k.b("move.walk", "n", 1))).run(3000);
        assertNull(k.error());
        assertEquals(3, g.mined);
        assertEquals(7, g.inv[0].count());
        for (int z = 1; z <= 6; z++) {
            assertEquals("wheat", g.id(0, 64, z));
        }
    }

    @Test
    public void eatsOnlyWhenHungry() {
        g.give(30, "bread", 3);
        k.start(k.b("act.eat")).run(100);
        assertEquals(3, g.inv[30].count());
        g.food = 8;
        k.run(200);
        assertNull(k.error());
        assertEquals(13, g.food, 0);
        assertEquals(2, g.inv[g.selected].count());
    }

    // ---------------------------------------------------------------- Wegsuche

    @Test
    public void walksAroundAWall() {
        g.fill(-4, 64, 5, 4, 67, 5, "stone");
        k.start(k.b("move.goto", "x", 0, "y", 64, "z", 10)).run(1000);
        assertNull(k.error());
        assertAt(0.5, 10.5, 0.2);
    }

    @Test
    public void climbsStairsAndDropsDown() {
        g.fill(-1, 64, 3, 1, 64, 12, "stone");
        g.fill(-1, 65, 4, 1, 65, 12, "stone");
        g.fill(-1, 66, 5, 1, 66, 12, "stone");
        g.fill(-9, 64, 13, 9, 80, 13, "stone");
        k.start(k.b("move.goto", "x", 0, "y", 67, "z", 11)).run(1500);
        assertNull(k.error());
        assertAt(0.5, 11.5, 0.2);
        assertEquals(67, g.py, 0.01);
        k.project.scripts.clear();
        k.start(k.b("move.goto", "x", 5, "y", 64, "z", 10)).run(1500);
        assertNull(k.error());
        assertAt(5.5, 10.5, 0.2);
        assertEquals(64, g.py, 0.01);
    }

    @Test
    public void crossesSlabsAndFarmland() {
        g.fill(-1, 63, 1, 1, 63, 4, "farmland");
        g.fill(-1, 64, 5, 1, 64, 6, "stone_slab");
        k.start(k.b("move.goto", "x", 0, "y", 64, "z", 9)).run(1000);
        assertNull(k.error());
        assertAt(0.5, 9.5, 0.2);
    }

    @Test
    public void neverStepsIntoLava() {
        g.fill(-6, 63, 4, 2, 63, 4, "lava");
        g.fill(-6, 64, 8, 6, 64, 8, "lava");
        g.set(-6, 64, 8, "air");
        k.engine.start(k.start(k.b("move.goto", "x", 0, "y", 64, "z", 12)).project);
        for (int i = 0; i < 1500 && k.engine.state() == de.blockmakro.core.run.Engine.State.RUNNING; i++) {
            k.engine.tick();
            g.physics();
            for (int dy = -1; dy <= 0; dy++) {
                assertTrue("steht in Lava bei " + g.px + "/" + g.pz,
                        !g.id((int) Math.floor(g.px), (int) Math.floor(g.py + 0.01) + dy, (int) Math.floor(g.pz)).equals("lava"));
            }
        }
        assertNull(k.error());
        assertAt(0.5, 12.5, 0.2);
    }

    @Test
    public void aClosedRoomHasNoWayOut() {
        g.fill(-3, 64, -3, 3, 67, 3, "stone");
        g.fill(-2, 64, -2, 2, 66, 2, "air");
        k.start(k.b("move.goto", "x", 20, "y", 64, "z", 20)).run(400);
        assertEquals("Ich finde keinen Weg dorthin.", k.error());
    }

    @Test
    public void farGoalsAreReachedInStages() {
        k.start(k.b("move.goto", "x", 90, "y", 64, "z", -70)).run(5000);
        assertNull(k.error());
        assertAt(90.5, -69.5, 0.2);
    }

    @Test
    public void swimsThroughAPond() {
        g.fill(-20, 62, 3, 20, 63, 7, "water");
        k.start(k.b("move.goto", "x", 0, "y", 64, "z", 11)).run(1500);
        assertNull(k.error());
        assertAt(0.5, 11.5, 0.2);
    }

    @Test
    public void choppingFindsWalksAndMinesTheWholeTree() {
        g.fill(5, 67, 5, 9, 68, 9, "oak_leaves");
        for (int y = 64; y <= 68; y++) {
            g.set(7, y, 7, "oak_log");
        }
        g.give(0, "iron_axe", 1);
        k.start(k.in(k.b("ctl.while", "c", k.b("sen.near", "block", "#logs", "n", 12)),
                k.b("act.minenear", "block", "#logs", "n", 12))).run(4000);
        assertNull(k.error());
        for (int y = 64; y <= 68; y++) {
            assertEquals("Höhe " + y, "air", g.id(7, y, 7));
        }
    }

    @Test
    public void missingBlockIsReported() {
        k.start(k.b("act.minenear", "block", "diamond_ore", "n", 8)).run(400);
        assertEquals("Nicht in der Nähe gefunden: diamond_ore", k.error());
    }

    // ---------------------------------------------------------------- Mobs und Behälter

    @Test
    public void attacksMonstersButNeverPlayers() {
        g.mobs.add(new Mob("zombie", Mob.Type.HOSTILE, 0.5, 64, 2.5, 1.95, 0, "z"));
        k.start(k.b("act.hitmob", "mob", "#hostile")).run(100);
        assertTrue(g.mobs.isEmpty());
        g.mobs.add(new Mob("player", Mob.Type.PLAYER, 0.5, 64, 2.5, 1.8, 0, "p"));
        k.project.scripts.clear();
        k.start(k.b("act.hitmob", "mob", "#player")).run(100);
        assertEquals("Makros greifen keine Spieler an.", k.error());
        assertEquals(1, g.mobs.size());
    }

    @Test
    public void walksToAMob() {
        g.mobs.add(new Mob("cow", Mob.Type.ANIMAL, 6.5, 64, 6.5, 1.4, 0, "c"));
        k.start(k.b("move.tomob", "mob", "#animal", "n", 16)).run(600);
        assertNull(k.error());
        assertTrue(Math.hypot(g.px - 6.5, g.pz - 6.5) <= 2.1);
    }

    @Test
    public void chestIsFilledAndEmptied() {
        g.set(0, 64, 2, "chest");
        for (int i = 9; i < 14; i++) {
            g.give(i, "cobblestone", 64);
        }
        g.give(14, "diamond", 3);
        g.give(0, "cobblestone", 64);
        k.start(k.b("act.mine", "where", "front"), k.b("move.lookat", "x", 0, "y", 64, "z", 2),
                k.b("inv.open", "where", "target"), k.b("inv.put", "item", "cobblestone", "from", "pack"),
                k.b("var.set", "v", "drin", "x", k.b("sen.stored", "item", "cobblestone")), k.b("inv.close")).run(300);
        assertNull(k.error());
        assertEquals(320, Values.num(k.engine.var("drin")), 0);
        assertEquals("Schnellleiste bleibt", 64, g.inv[0].count());
        assertEquals("anderes bleibt", 3, g.inv[14].count());
        assertTrue(!g.chestOpen);
        k.project.scripts.clear();
        k.start(k.b("inv.open", "where", "target"), k.b("inv.take", "item", "*"), k.b("inv.close")).run(300);
        assertNull(k.error());
        assertTrue(g.chest.stream().allMatch(Item::empty));
    }

    @Test
    public void containerBlocksNeedAnOpenContainer() {
        k.start(k.b("inv.put", "item", "*")).run(20);
        assertEquals("Öffne zuerst einen Behälter.", k.error());
    }

    @Test
    public void craftsUntilThereIsEnough() {
        g.give(12, "oak_planks", 10);
        k.start(k.b("inv.craft", "n", 10, "item", "stick")).run(200);
        assertNull(k.error());
        assertEquals(12, de.blockmakro.core.act.Hands.count(g, "stick"));
        assertEquals(4, g.inv[12].count());
        k.project.scripts.clear();
        k.start(k.b("inv.craft", "n", 1, "item", "chest")).run(200);
        assertEquals("Für chest musst du zuerst eine Werkbank öffnen.", k.error());
    }

    @Test
    public void dropsOnlyWhatWasAsked() {
        g.give(5, "dirt", 40);
        g.give(6, "dirt", 10);
        k.start(k.b("inv.drop", "n", 12, "item", "dirt")).run(100);
        assertEquals(38, de.blockmakro.core.act.Hands.count(g, "dirt"));
    }

    @Test
    public void dangerSensorSeesLavaAndDrops() {
        g.set(0, 63, 1, "lava");
        k.start(k.b("var.set", "v", "lava", "x", k.b("sen.danger", "what", "lava")),
                k.b("var.set", "v", "tief", "x", k.b("sen.danger", "what", "drop"))).run(5);
        assertEquals(true, k.engine.var("lava"));
        assertEquals(false, k.engine.var("tief"));
        g.fill(0, 50, 1, 0, 64, 1, "air");
        k.run(5);
        assertEquals(false, k.engine.var("lava"));
        assertEquals(true, k.engine.var("tief"));
    }

    @Test
    public void bestWeaponSparesWornOnes() {
        Kit k = new Kit();
        SimGame g = k.game;
        g.give(0, "bread", 3);
        g.inv[4] = new Item("diamond_sword", 1, 1560, 1561, false);
        g.give(12, "iron_axe", 1);
        k.start(k.b("inv.weapon")).run(20);
        assertNull(k.error());
        assertEquals("iron_axe", g.item(g.slot()).id());
        g.inv[4] = new Item("diamond_sword", 1, 10, 1561, false);
        k.project.scripts.clear();
        k.start(k.b("inv.weapon")).run(20);
        assertEquals("diamond_sword", g.item(g.slot()).id());
    }

    @Test
    public void itemsUpInTheLeavesAreSkipped() {
        Kit k = new Kit();
        SimGame g = k.game;
        g.fill(-1, 67, 1, 1, 67, 3, "oak_leaves");
        g.mobs.add(new Mob("oak_log", Mob.Type.ITEM, 0.5, 68, 2.5, 0.25, 0, "oben"));
        g.mobs.add(new Mob("oak_log", Mob.Type.ITEM, 6.5, 64, 0.5, 0.25, 0, "unten"));
        k.start(k.b("move.tomob", "mob", "#item", "n", 9)).run(400);
        assertNull(k.error());
        assertEquals("nur das untere ist eingesammelt", 1, de.blockmakro.core.act.Hands.count(g, "oak_log"));
        assertEquals(1, g.mobs.size());
        k.project.scripts.clear();
        k.start(k.b("move.tomob", "mob", "#item", "n", 9)).run(400);
        assertNull(k.error());
    }

    @Test
    public void animalsBehindFencesAreSkipped() {
        Kit k = new Kit();
        SimGame g = k.game;
        g.fill(1, 64, -2, 5, 65, 2, "stone");
        g.set(3, 64, 0, "air");
        g.set(3, 65, 0, "air");
        g.mobs.add(new Mob("cow", Mob.Type.ANIMAL, 3.5, 64, 0.5, 1.4, 0, "drin"));
        g.mobs.add(new Mob("cow", Mob.Type.ANIMAL, -7.5, 64, 0.5, 1.4, 0, "frei"));
        k.start(k.b("move.tomob", "mob", "cow", "n", 12)).run(600);
        assertNull(k.error());
        assertTrue("steht bei " + g.x(), g.x() < -5);
        g.mobs.removeIf(m -> m.handle().equals("frei"));
        k.project.scripts.clear();
        k.start(k.b("move.tomob", "mob", "cow", "n", 12)).run(900);
        assertEquals("Ich finde keinen Weg dorthin.", k.error());
    }

    @Test
    public void tallBirchIsFelledToTheTop() {
        Kit k = new Kit();
        SimGame g = k.game;
        g.fill(3, 68, 3, 7, 69, 7, "oak_leaves");
        g.fill(4, 70, 4, 6, 71, 6, "oak_leaves");
        g.fill(5, 64, 5, 5, 70, 5, "birch_log");
        g.give(0, "iron_axe", 1);
        k.start(k.in(k.b("ctl.while", "c", k.b("sen.near", "block", "#logs", "n", 12)),
                k.b("act.minenear", "block", "#logs", "n", 12))).run(6000);
        assertNull(k.error());
        assertEquals(7, de.blockmakro.core.act.Hands.count(g, "birch_log"));
    }

    @Test
    public void logsHighInTheAirAreReportedAsOutOfReach() {
        Kit k = new Kit();
        k.game.fill(4, 74, 4, 4, 75, 4, "oak_log");
        k.start(k.b("act.minenear", "block", "#logs", "n", 12)).run(400);
        assertEquals("In der Nähe, aber nicht erreichbar: Stamm (egal welcher)", k.error());
    }

    @Test
    public void collectsEverythingWithinReach() {
        Kit k = new Kit();
        SimGame g = k.game;
        g.fill(-3, 67, -3, -1, 67, -1, "oak_leaves");
        double[][] items = {{4.5, 64, 1.5}, {6.2, 64, -3.8}, {-5.5, 64, 2.2}, {0.5, 64, 7.5}, {-1.5, 68, -1.5}, {14.5, 64, 0.5}};
        for (int i = 0; i < items.length; i++) {
            g.mobs.add(new Mob("oak_log", Mob.Type.ITEM, items[i][0], items[i][1], items[i][2], 0.25, 0, "i" + i));
        }
        k.start(k.b("act.collect", "n", 9)).run(1500);
        assertNull(k.error());
        assertEquals(4, de.blockmakro.core.act.Hands.count(g, "oak_log"));
        assertEquals("oben im Laub und zu weit weg", 2, g.mobs.size());
    }
}
