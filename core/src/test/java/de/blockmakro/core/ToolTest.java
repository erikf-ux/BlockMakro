package de.blockmakro.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import de.blockmakro.core.run.Engine;
import org.junit.Test;

/** Haltbarkeit prüfen und Dauerabbau. */
public class ToolTest {
    private final Kit k = new Kit();
    private final SimGame g = k.game;

    // ---------------------------------------------------------------- Haltbarkeit

    private String durability(String what, String unit) {
        k.project.scripts.clear();
        g.said.clear();
        k.start(k.b("act.say", "text", k.b("sen.tool", "what", what, "unit", unit))).run(5);
        assertNull(k.error());
        return g.said.get(0);
    }

    @Test
    public void durabilityOfEveryPartCanBeRead() {
        g.worn(0, "iron_pickaxe", 24, 250);
        g.worn(40, "shield", 252, 336);
        g.worn(39, "iron_helmet", 65, 165);
        g.worn(38, "elytra", 1, 432);
        g.worn(36, "iron_boots", 195, 195);
        assertEquals("abgerundet", "9", durability("hand", "percent"));
        assertEquals("24", durability("hand", "points"));
        assertEquals("75", durability("offhand", "percent"));
        assertEquals("39", durability("head", "percent"));
        assertEquals("0", durability("chest", "percent"));
        assertEquals("1", durability("chest", "points"));
        assertEquals("100", durability("feet", "percent"));
        assertEquals("nichts an gilt als neu", "100", durability("legs", "percent"));
        assertEquals("∞", durability("legs", "points"));
        assertEquals("die Elytren sind am schwächsten", "1", durability("armor", "points"));
        g.selected = 5;
        assertEquals("leere Hand", "100", durability("hand", "percent"));
    }

    @Test
    public void conditionIsTrueJustBelowTheLimit() {
        g.worn(0, "iron_pickaxe", 25, 250);
        k.start(k.in(k.b("ctl.if", "c", k.b("sen.worn", "what", "hand", "n", 10)), k.b("act.say", "text", "zu früh")),
                k.b("act.say", "text", "Ende")).run(5);
        assertEquals("genau 10 % sind noch nicht darunter", 1, g.said.size());
        g.worn(0, "iron_pickaxe", 24, 250);
        k.run(5);
        assertEquals(3, g.said.size());
        g.inv[0] = Item.EMPTY;
        k.run(5);
        assertEquals("eine leere Hand geht nicht kaputt", 4, g.said.size());
    }

    @Test
    public void eventFiresOncePerWornTool() {
        g.worn(0, "iron_pickaxe", 30, 250);
        k.script(k.b("event.worn", "what", "hand", "n", 10), k.b("var.change", "v", "mal", "x", 1));
        k.run(10);
        assertEquals(0.0, k.engine.var("mal"));
        g.worn(0, "iron_pickaxe", 20, 250);
        k.more(10);
        g.worn(0, "iron_pickaxe", 10, 250);
        k.more(10);
        assertEquals(1.0, k.engine.var("mal"));
        g.worn(0, "iron_pickaxe", 250, 250);
        k.more(10);
        g.worn(0, "iron_pickaxe", 3, 250);
        k.more(10);
        assertEquals("nach dem Wechsel wieder", 2.0, k.engine.var("mal"));
    }

    @Test
    public void goodToolIsKeptFoundOrReported() {
        g.worn(0, "iron_pickaxe", 12, 250);
        g.worn(3, "iron_axe", 250, 250);
        g.worn(7, "wooden_pickaxe", 6, 59);
        g.worn(20, "diamond_pickaxe", 1000, 1561);
        k.start(k.b("inv.good", "item", "#pickaxes", "n", 10)).run(20);
        assertEquals("Axt und Holz mit 10,2 % liegen näher, die Axt passt aber nicht", "wooden_pickaxe", held());
        k.project.scripts.clear();
        k.start(k.b("inv.good", "item", "#pickaxes", "n", 11)).run(20);
        assertEquals("diamond_pickaxe", held());
        k.run(20);
        assertEquals("bleibt in der Hand", "diamond_pickaxe", held());
        k.project.scripts.clear();
        k.start(k.b("inv.good", "item", "#pickaxes", "n", 80)).run(20);
        assertEquals("Nicht im Inventar: Spitzhacke (egal welche) mit mindestens 80 % Haltbarkeit", k.error());
        assertTrue(ask(k.b("sen.good", "item", "#pickaxes", "n", 60)));
        assertFalse(ask(k.b("sen.good", "item", "#pickaxes", "n", 80)));
        assertFalse(ask(k.b("sen.good", "item", "#swords", "n", 0)));
    }

    private String held() {
        assertNull(k.error());
        return g.item(g.slot()).id();
    }

    private boolean ask(de.blockmakro.core.model.Block condition) {
        k.project.scripts.clear();
        k.start(k.b("var.set", "v", "ja", "x", condition)).run(5);
        return Values.bool(k.engine.var("ja"));
    }

    @Test
    public void oldProjectsKeepTheirDurabilityBlock() {
        Project old = ProjectIO.read("""
                {"scripts": [{"blocks": [{"op": "event.start"},
                 {"op": "act.say", "plugs": {"text": {"op": "sen.tool"}}},
                 {"op": "move.sneak", "args": {"on": "on"}}, {"op": "ctl.wait", "args": {"n": "1"}}]}]}""");
        g.worn(0, "iron_pickaxe", 100, 250);
        k.engine.start(old);
        k.more(5);
        assertEquals("40", g.said.get(0));
        assertTrue(k.engine.toggles.key(de.blockmakro.core.game.GameApi.Key.SNEAK));
    }

    // ---------------------------------------------------------------- Dauerabbau

    private void wall(String id, int from, int to) {
        g.fill(0, 65, from, 0, 65, to, id);
    }

    @Test
    public void keepsMiningUntilSwitchedOff() {
        g.give(0, "iron_pickaxe", 1);
        wall("stone", 1, 5);
        k.start(k.b("act.keepmine", "on", "on")).run(120);
        assertEquals("läuft weiter, obwohl das Skript zu Ende ist", Engine.State.RUNNING, k.engine.state());
        assertEquals("air", g.id(0, 65, 4));
        assertEquals("außer Reichweite", "stone", g.id(0, 65, 5));
        assertEquals(246, g.inv[0].maxDamage() - g.inv[0].damage());
        k.engine.stop(null);
        wall("stone", 1, 1);
        k.more(40);
        assertFalse(k.engine.toggles.on(de.blockmakro.core.run.Toggles.Kind.MINE));
        assertEquals("nach dem Stopp ist Schluss", "stone", g.id(0, 65, 1));
    }

    @Test
    public void keyTogglesMining() {
        g.give(0, "iron_pickaxe", 1);
        k.script(k.b("event.key", "key", "key.keyboard.r"), k.b("act.keepmine", "on", "toggle"));
        wall("stone", 1, 1);
        k.run(40);
        assertEquals("noch aus", "stone", g.id(0, 65, 1));
        press();
        k.more(40);
        assertEquals("air", g.id(0, 65, 1));
        press();
        wall("stone", 1, 1);
        k.more(40);
        assertEquals("wieder aus", "stone", g.id(0, 65, 1));
        press();
        k.more(40);
        assertEquals("air", g.id(0, 65, 1));
        assertEquals("die Taste gehört weiter dem Makro", Engine.State.RUNNING, k.engine.state());
    }

    private void press() {
        g.keys.add("key.keyboard.r");
        k.more(3);
        g.keys.clear();
        k.more(1);
    }

    @Test
    public void onlyTheChosenBlockIsMined() {
        g.give(0, "iron_pickaxe", 1);
        wall("cobblestone", 1, 1);
        g.set(0, 65, 2, "stone");
        k.start(k.b("act.keepmine", "on", "on", "block", "cobblestone"), k.b("ctl.wait", "n", 5), k.b("act.keepmine", "on", "off")).run(200);
        assertEquals("Fertig.", k.engine.notice().text().de());
        assertEquals("air", g.id(0, 65, 1));
        assertEquals("die Rückwand bleibt", "stone", g.id(0, 65, 2));
    }

    @Test
    public void bedrockIsLeftAlone() {
        wall("bedrock", 1, 1);
        k.start(k.b("act.keepmine", "on", "on")).run(60);
        assertNull(k.error());
        assertEquals("bedrock", g.id(0, 65, 1));
    }

    /** Zwei Wege zugleich dürfen nicht doppelt so schnell sein, das wäre geschummelt. */
    @Test
    public void miningIsNeverFasterThanOneMouseButton() {
        assertEquals(ticksToMine(1, false), ticksToMine(2, false));
        assertEquals(ticksToMine(1, false), ticksToMine(1, true), 2);
        assertTrue(ticksToMine(1, false) > 5);
    }

    private static int ticksToMine(int scripts, boolean keep) {
        Kit t = new Kit();
        t.game.give(0, "iron_pickaxe", 1);
        t.game.set(0, 65, 1, "obsidian");
        if (keep) {
            t.start(t.b("act.keepmine", "on", "on"));
        }
        for (int i = 0; i < scripts; i++) {
            t.start(t.b("act.mine", "where", "front_up"));
        }
        t.engine.start(t.project);
        while (t.game.id(0, 65, 1).equals("obsidian")) {
            t.engine.tick();
            t.game.physics();
            assertTrue(t.game.ticks < 2000);
        }
        return t.game.ticks;
    }

    @Test
    public void handsAreFreeForOtherBlocks() {
        // Im Kreativmodus zerfällt alles sofort, was die Maus streift. Beim Platzieren hinter mir ist das der Boden.
        g.creative = true;
        g.give(0, "iron_pickaxe", 1);
        g.give(1, "torch", 5);
        k.start(k.b("act.keepmine", "on", "on"), k.b("act.place", "item", "torch", "where", "back"), k.b("ctl.wait", "n", 1)).run(100);
        assertNull(k.error());
        assertEquals("torch", g.id(0, 64, -1));
        assertEquals("der Boden ist noch ganz", 0, g.mined);
        assertEquals("Blick wieder gerade", 0, g.pitch, 0.1);
        assertEquals("Spitzhacke wieder in der Hand", "iron_pickaxe", held());
    }

    @Test
    public void eatingAndFightingInBetweenReturnToTheBlock() {
        g.food = 6;
        g.give(0, "iron_pickaxe", 1);
        g.give(20, "bread", 5);
        wall("cobblestone", 1, 1);
        k.start(k.b("act.keepmine", "on", "on", "block", "cobblestone"));
        k.script(k.b("event.when", "c", k.b("op.lt", "a", k.b("sen.stat", "what", "food"), "b", 10)), k.b("act.eat"));
        k.script(k.b("event.when", "c", k.b("sen.mob", "mob", "#hostile", "n", 4)), k.b("act.hitmob", "mob", "#hostile"));
        k.run(60);
        assertTrue("satt: " + g.food, g.food >= 10);
        assertEquals("iron_pickaxe", held());
        assertEquals("air", g.id(0, 65, 1));
        wall("cobblestone", 1, 1);
        g.mobs.add(new Mob("zombie", Mob.Type.HOSTILE, -1.6, 64, 0.5, 1.95, 0, "z"));
        k.more(40);
        assertTrue(g.mobs.isEmpty());
        assertEquals("schaut wieder zum Stein", 0, g.yaw, 0.1);
        assertEquals("air", g.id(0, 65, 1));
    }

    @Test
    public void openChestIsNotMinedAndMiningGoesOnAfterwards() {
        g.give(0, "iron_pickaxe", 1);
        g.give(10, "cobblestone", 30);
        g.set(-1, 64, 0, "chest");
        k.start(k.b("act.keepmine", "on", "on"), k.b("inv.open", "where", "right"), k.b("inv.put", "item", "cobblestone"),
                k.b("ctl.wait", "n", 1), k.b("inv.close"), k.b("ctl.wait", "n", 1)).run(200);
        assertNull(k.error());
        assertEquals("chest", g.id(-1, 64, 0));
        assertEquals("eingeräumt", Item.EMPTY, g.inv[10]);
        wall("stone", 1, 1);
        k.more(40);
        assertEquals("air", g.id(0, 65, 1));
    }

    @Test
    public void nothingIsMinedWhileAWindowIsOpen() {
        g.give(0, "iron_pickaxe", 1);
        g.chestOpen = true;
        wall("stone", 1, 1);
        k.start(k.b("act.keepmine", "on", "on")).run(40);
        assertEquals("stone", g.id(0, 65, 1));
        g.chestOpen = false;
        k.more(40);
        assertEquals("air", g.id(0, 65, 1));
    }

    @Test
    public void pauseLetsGoOfTheMouse() {
        g.give(0, "iron_pickaxe", 1);
        k.start(k.b("act.keepmine", "on", "on")).run(5);
        k.engine.pause();
        wall("stone", 1, 1);
        k.more(40);
        for (int i = 0; i < 40; i++) {
            k.engine.tick();
        }
        assertEquals("stone", g.id(0, 65, 1));
        k.engine.resume();
        k.more(40);
        assertEquals("air", g.id(0, 65, 1));
    }

    @Test
    public void sneakingCanBeToggled() {
        k.start(k.b("move.sneak", "on", "toggle"), k.b("ctl.wait", "n", 1), k.b("move.sneak", "on", "toggle"), k.b("ctl.wait", "n", 1)).run(10);
        assertTrue(g.pressed.contains(de.blockmakro.core.game.GameApi.Key.SNEAK));
        k.more(20);
        assertFalse(g.pressed.contains(de.blockmakro.core.game.GameApi.Key.SNEAK));
    }

    // ---------------------------------------------------------------- Beispiel

    @Test
    public void generatorExampleSwapsPickaxesAndNeverBreaksOne() {
        g.worn(0, "iron_pickaxe", 15, 250);
        g.worn(22, "stone_pickaxe", 9, 131);
        g.set(0, 65, 2, "stone");
        k.engine.start(Examples.ALL.get(5).create(Lang.DE));
        int empty = 0;
        for (int i = 0; i < 3000 && k.engine.state() == Engine.State.RUNNING; i++) {
            // Der nachgebaute Generator füllt die Lücke nach 30 Ticks wieder auf.
            empty = g.id(0, 65, 1).equals("air") ? empty + 1 : 0;
            if (empty >= 30) {
                wall("cobblestone", 1, 1);
            }
            k.more(1);
        }
        assertNull(k.error());
        assertEquals("Vom Skript gestoppt.", k.engine.notice().text().de());
        assertEquals("Keine gute Spitzhacke mehr, ich höre auf.", g.said.get(0));
        assertEquals("die Rückwand bleibt", "stone", g.id(0, 65, 2));
        double iron = 0;
        double stone = 0;
        for (Item it : g.inv) {
            iron += it.id().equals("iron_pickaxe") ? it.maxDamage() - it.damage() : 0;
            stone += it.id().equals("stone_pickaxe") ? it.maxDamage() - it.damage() : 0;
        }
        assertEquals("unter 5 % heißt höchstens 12 von 250", 12, iron, 0);
        assertEquals("und höchstens 6 von 131", 6, stone, 0);
        assertEquals(6, de.blockmakro.core.act.Hands.count(g, "cobblestone"));
    }
}
