package de.blockmakro.gametest;

import de.blockmakro.core.Lang;
import de.blockmakro.core.Values;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import de.blockmakro.core.run.Engine;
import de.blockmakro.mc.BlockMakroClient;
import de.blockmakro.mc.EditorScreen;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import org.lwjgl.glfw.GLFW;

/** Spielt die Makros im echten Minecraft durch und macht dabei Bilder. */
@SuppressWarnings("UnstableApiUsage")
public final class InGameTest implements FabricClientGameTest {
    /** Höhe der Füße in der flachen Testwelt. */
    private static final int Y = -60;
    /** Mit -Pnur=baum,maus laufen nur diese Tests, mehrfach genannte auch mehrfach. */
    private static final List<String> ONLY = java.util.Arrays.stream(System.getProperty("blockmakro.nur", "").split(","))
            .map(String::trim).filter(s -> !s.isEmpty()).toList();

    private ClientGameTestContext context;
    private TestSingleplayerContext world;
    private Project project;
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext testContext) {
        context = testContext;
        german();
        try (TestSingleplayerContext w = context.worldBuilder().create()) {
            world = w;
            w.getClientWorld().waitForChunksRender();
            test("laufen", this::walking);
            test("drehen", this::turning);
            test("gang", this::tunnel);
            test("bauen", this::placing);
            test("turm", this::tower);
            test("essen", this::eating);
            test("truhe", this::chest);
            test("herstellen", this::crafting);
            test("weg", this::pathfinding);
            test("baum", this::tree);
            test("weizen", this::wheat);
            test("monster", this::fighting);
            test("ereignisse", this::events);
            test("notaus", this::emergencyStop);
            test("notaus_truhe", this::emergencyStopWithChest);
            test("umschalten", this::toggledSneaking);
            test("tod", this::death);
            test("haltbarkeit", this::durability);
            test("dauerabbau", this::toggledMining);
            test("dauerabbau_nebenbei", this::miningBesideOtherWork);
            test("einsammeln", this::collecting);
            test("seitwaerts", this::miningSideways);
            test("natuerlich", this::naturalMovement);
            test("dauerschlagen", this::toggledHitting);
            test("rechtsklick", this::toggledRightClick);
            test("umschalten_maus", this::toggledMouseOption);
            test("angeln", this::fishing);
            test("ernten", this::harvesting);
            test("turm_block", this::pillar);
            test("bruecke", this::bridge);
            test("grube", this::area);
            test("ruestung", this::armor);
            test("handel", this::trading);
            test("benutzen", this::usingItems);
            test("chat", this::chatMessages);
            test("zustand", this::states);
            test("tasten", this::pressingKeys);
            test("fenster", this::windows);
            test("steinsaege", this::stonecutter);
            test("zaubertisch", this::enchanting);
            test("fuettern", this::feeding);
            test("fuellen", this::filling);
            test("zuckerrohr", this::sugarCane);
            test("ins_gras", this::buildingIntoGrass);
            test("beispiel_baumfaeller", this::exampleLumberjack);
            test("beispiel_aufpasser", this::exampleGuard);
            test("beispiel_stripmine", this::exampleStripMine);
            test("beispiel_treppe", this::exampleStairs);
            test("beispiel_generator", this::exampleGenerator);
            test("beispiel_seitwaerts", this::exampleSideways);
            test("beispiel_angler", this::exampleAngler);
            test("beispiel_monsterfarm", this::exampleMonsterFarm);
            test("beispiel_grube", this::examplePit);
            test("beispiel_umschalten", this::exampleToggleKeys);
            // Erst jetzt groß stellen: Ohne Grafikkarte wäre das Spiel sonst zu langsam.
            context.getInput().resizeWindow(1920, 1080);
            context.waitTicks(5);
            test("editor", this::editor);
            test("maus", this::buildWithMouse);
            test("offener_editor", this::runWithOpenEditor);
            test("beispiel_oeffnen", this::openExampleFromHelp);
            test("editor_bereich", this::typeRange);
        }
        // Ganz am Ende und in einer eigenen Welt, denn danach ist die Figur draußen.
        test("verlassen", this::leaving);
        if (!failures.isEmpty()) {
            throw new AssertionError(String.join("\n", failures));
        }
    }

    /** Stellt das Spiel auf Deutsch, bevor die Mod das erste Mal benutzt wird. */
    private void german() {
        context.runOnClient(mc -> {
            mc.options.languageCode = "de_de";
            mc.getLanguageManager().setSelected("de_de");
            mc.reloadResourcePacks();
        });
        context.waitTicks(5);
        context.waitFor(mc -> mc.getOverlay() == null, 2400);
    }

    private void test(String name, Runnable body) {
        long times = ONLY.isEmpty() ? 1 : ONLY.stream().filter(name::equals).count();
        for (int i = 0; i < times; i++) {
            once(name, body);
        }
    }

    private void once(String name, Runnable body) {
        try {
            if (!name.equals("verlassen")) {
                reset();
            }
            body.run();
            System.out.println("[BlockMakro-Test] ok: " + name);
        } catch (RuntimeException | AssertionError e) {
            failures.add(name + ": " + e);
            System.out.println("[BlockMakro-Test] FEHLER: " + name + ": " + e);
            context.takeScreenshot("fehler_" + name);
            context.runOnClient(mc -> BlockMakroClient.engine().stop(null));
        }
    }

    // ---------------------------------------------------------------- Helfer

    private void command(String c) {
        world.getServer().runCommand(c);
    }

    /** Bringt die Figur an einen Ort und wartet, bis dort alles geladen ist. */
    private void travel(double x, double y, double z) {
        command("tp @a " + x + " " + y + " " + z + " 0 0");
        context.waitTicks(10);
        world.getClientWorld().waitForChunksDownload();
    }

    private void reset() {
        context.runOnClient(mc -> {
            BlockMakroClient.engine().stop(null);
            if (!mc.player.isAlive()) {
                mc.player.respawn();
            }
            mc.setScreen(null);
        });
        context.waitFor(mc -> mc.player != null && mc.player.isAlive(), 200);
        command("gamemode survival @a");
        if (context.computeOnClient(mc -> mc.player.distanceToSqr(0.5, Y, 0.5) > 1600)) {
            travel(0.5, Y, 0.5);
        }
        command("difficulty easy");
        command("effect clear @a");
        command("clear @a");
        command("fill -15 " + Y + " -15 20 " + (Y + 9) + " 30 air");
        command("fill -15 " + (Y - 1) + " -15 20 " + (Y - 1) + " 30 grass_block");
        command("kill @e[type=!player]");
        command("tp @a 0.5 " + Y + " 0.5 0 0");
        command("effect give @a instant_health 1 10");
        command("effect give @a saturation 1 10");
        project = new Project("Test");
        context.waitTicks(10);
    }

    private Block b(String op, Object... args) {
        Block b = project.create(op);
        for (int i = 0; i < args.length; i += 2) {
            if (args[i + 1] instanceof Block v) {
                b.with((String) args[i], v);
            } else {
                b.with((String) args[i], Values.str(args[i + 1]));
            }
        }
        return b;
    }

    private static Block in(Block outer, Block... inner) {
        outer.setBranch(0, chain(inner));
        return outer;
    }

    private static Block chain(Block... blocks) {
        for (int i = 0; i + 1 < blocks.length; i++) {
            blocks[i].setNext(blocks[i + 1]);
        }
        return blocks[0];
    }

    private void run(int maxTicks, Block... blocks) {
        project.scripts.clear();
        Block hat = b("event.start");
        hat.setNext(chain(blocks));
        project.scripts.add(hat);
        ProjectIO.addMissingNames(project);
        play(project, maxTicks);
    }

    private void play(Project p, int maxTicks) {
        context.runOnClient(mc -> BlockMakroClient.engine().start(p));
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, maxTicks);
        String error = context.computeOnClient(mc -> {
            Engine.Notice n = BlockMakroClient.engine().notice();
            return n != null && n.error() ? n.text().de() : null;
        });
        if (error != null) {
            throw new AssertionError("Makro meldet: " + error);
        }
    }

    private String block(int x, int y, int z) {
        return context.computeOnClient(mc -> BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(new BlockPos(x, y, z)).getBlock())
                .getPath());
    }

    private int count(String item) {
        return context.computeOnClient(mc -> de.blockmakro.core.act.Hands.count(BlockMakroClient.game(), item));
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private void at(double x, double y, double z) {
        double[] p = context.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        check(Math.abs(p[0] - x) < 0.2 && Math.abs(p[1] - y) < 0.2 && Math.abs(p[2] - z) < 0.2,
                "steht bei " + p[0] + " " + p[1] + " " + p[2] + " statt " + x + " " + y + " " + z);
    }

    // ---------------------------------------------------------------- Prüfungen

    private void walking() {
        run(400, b("move.walk", "dir", "forward", "n", 6), b("move.walk", "dir", "left", "n", 3),
                b("move.walk", "dir", "back", "n", 2), b("move.walk", "dir", "right", "n", 1));
        at(2.5, Y, 4.5);
        run(600, in(b("ctl.repeat", "n", 12), b("move.walk", "n", 1)));
        at(2.5, Y, 16.5);
        run(200, b("move.sprint", "on", "on"), b("move.walk", "dir", "forward", "n", 8));
        at(2.5, Y, 24.5);
    }

    private void turning() {
        run(100, b("move.turn", "dir", "right", "n", 90), b("move.turn", "dir", "down", "n", 30));
        float[] v = context.computeOnClient(mc -> new float[] {mc.player.getYRot(), mc.player.getXRot()});
        check(Math.abs(v[0] - 90) < 0.1 && Math.abs(v[1] - 30) < 0.1, "Blick " + v[0] + " / " + v[1]);
        run(400, in(b("ctl.repeat", "n", 4), b("move.walk", "n", 3), b("move.turn", "dir", "right", "n", 90)));
        at(0.5, Y, 0.5);
    }

    private void tunnel() {
        command("fill -3 " + Y + " 1 3 " + (Y + 4) + " 14 stone");
        command("give @a iron_pickaxe");
        command("give @a torch 16");
        context.waitTicks(5);
        run(3000, in(b("ctl.repeat", "n", 8), b("inv.tool", "where", "front_up"), b("act.mine", "where", "front_up"),
                b("act.mine", "where", "front"), b("move.walk", "n", 1)),
                b("act.place", "item", "torch", "where", "back"));
        at(0.5, Y, 8.5);
        for (int z = 1; z <= 8; z++) {
            check(block(0, Y + 1, z).equals("air"), "oben steht noch " + block(0, Y + 1, z) + " bei " + z);
        }
        check(block(0, Y, 7).equals("torch"), "keine Fackel, sondern " + block(0, Y, 7));
        check(count("cobblestone") >= 12, "nur " + count("cobblestone") + " Bruchstein eingesammelt");
        context.takeScreenshot("spiel_gang");
    }

    private void placing() {
        command("give @a stone 10");
        command("setblock 0 " + Y + " 1 chest");
        context.waitTicks(5);
        run(200, b("act.place", "item", "stone", "where", "front_up"));
        check(block(0, Y + 1, 1).equals("stone"), "auf der Truhe ist " + block(0, Y + 1, 1));
        check(context.computeOnClient(mc -> mc.screen == null), "die Truhe ist aufgegangen");
        run(200, b("act.place", "item", "stone", "where", "left"), b("act.mine", "where", "left"));
        check(block(1, Y, 0).equals("air"), "links steht " + block(1, Y, 0));
    }

    private void tower() {
        command("give @a cobblestone 10");
        context.waitTicks(5);
        run(600, b("move.face", "dir", "down"), in(b("ctl.repeat", "n", 4), b("move.jump"),
                b("act.place", "item", "cobblestone", "where", "down"), b("ctl.wait", "n", 0.5)));
        at(0.5, Y + 4, 0.5);
    }

    private void eating() {
        command("give @a bread 5");
        command("effect give @a hunger 20 200");
        context.waitFor(mc -> mc.player.getFoodData().getFoodLevel() < 10, 600);
        command("effect clear @a");
        run(300, b("act.eat"));
        check(count("bread") == 4, "Brot übrig: " + count("bread"));
        check(context.computeOnClient(mc -> !mc.options.keyUse.isDown()), "rechte Maustaste hängt");
    }

    private void chest() {
        command("setblock 0 " + Y + " 2 chest");
        command("give @a cobblestone 256");
        command("give @a diamond 3");
        context.waitTicks(5);
        run(400, b("move.lookat", "x", 0, "y", Y, "z", 2), b("inv.open", "where", "target"),
                b("inv.put", "item", "cobblestone", "from", "all"),
                b("var.set", "v", "drin", "x", b("sen.stored", "item", "cobblestone")), b("inv.close"));
        context.waitTicks(5);
        check(count("cobblestone") == 0 && count("diamond") == 3, "Inventar: " + count("cobblestone") + " / " + count("diamond"));
        double in = context.computeOnClient(mc -> Values.num(BlockMakroClient.engine().var("drin")));
        check(in == 256, "in der Truhe gezählt: " + in);
        run(400, b("inv.open", "where", "target"), b("inv.take", "item", "*"), b("inv.close"));
        context.waitTicks(5);
        check(count("cobblestone") == 256, "zurück: " + count("cobblestone"));
        check(context.computeOnClient(mc -> mc.screen == null), "Fenster noch offen");
    }

    private void crafting() {
        command("recipe give @a *");
        command("give @a oak_planks 20");
        command("setblock 0 " + Y + " 2 crafting_table");
        context.waitTicks(20);
        run(400, b("inv.craft", "n", 8, "item", "stick"));
        context.waitTicks(5);
        check(count("stick") == 8 && count("oak_planks") == 16, "Stöcke " + count("stick") + ", Bretter " + count("oak_planks"));
        run(400, b("move.lookat", "x", 0, "y", Y, "z", 2), b("inv.open", "where", "target"),
                b("inv.craft", "n", 1, "item", "chest"), b("inv.close"));
        context.waitTicks(5);
        check(count("chest") == 1, "Truhen: " + count("chest"));
    }

    private void pathfinding() {
        command("fill -5 " + Y + " 4 5 " + (Y + 3) + " 4 stone");
        command("fill -3 " + (Y - 1) + " 8 3 " + (Y - 1) + " 9 lava");
        command("fill 7 " + Y + " 14 9 " + Y + " 20 stone");
        command("fill 7 " + (Y + 1) + " 16 9 " + (Y + 1) + " 20 stone");
        context.waitTicks(5);
        run(2000, b("move.goto", "x", 0, "y", Y, "z", 12));
        at(0.5, Y, 12.5);
        run(2000, b("move.goto", "x", 8, "y", Y + 2, "z", 18));
        at(8.5, Y + 2, 18.5);
    }

    private void tree() {
        command("fill 4 " + (Y + 3) + " 4 8 " + (Y + 4) + " 8 oak_leaves[persistent=true]");
        command("fill 6 " + Y + " 6 6 " + (Y + 4) + " 6 oak_log");
        command("give @a iron_axe");
        context.waitTicks(5);
        run(4000, in(b("ctl.while", "c", b("sen.near", "block", "#logs", "n", 10)),
                b("act.minenear", "block", "#logs", "n", 10)),
                in(b("ctl.repeat", "n", 4), b("move.tomob", "mob", "#item", "n", 8)));
        for (int y = 0; y <= 4; y++) {
            check(block(6, Y + y, 6).equals("air"), "Stamm steht noch in Höhe " + y);
        }
        check(count("oak_log") >= 3, "eingesammelt: " + count("oak_log"));
    }

    private void wheat() {
        command("fill -3 " + (Y - 1) + " 1 0 " + (Y - 1) + " 6 farmland[moisture=7]");
        command("fill -3 " + Y + " 1 0 " + Y + " 6 wheat[age=7]");
        command("give @a wheat_seeds 32");
        context.waitTicks(5);
        Project farm = Examples.ALL.get(1).create(Lang.DE);
        play(farm, 6000);
        int young = 0;
        for (int x = -3; x <= 0; x++) {
            for (int z = 1; z <= 6; z++) {
                BlockPos p = new BlockPos(x, Y, z);
                young += context.computeOnClient(mc -> BlockMakroClient.game().block(p.getX(), p.getY(), p.getZ()))
                        .id().equals("wheat") ? 1 : 0;
            }
        }
        check(young == 24, "neu gesät: " + young + " von 24");
        check(count("wheat") > 10, "Weizen: " + count("wheat"));
        context.takeScreenshot("spiel_feld");
    }

    private void fighting() {
        command("give @a diamond_sword");
        command("summon husk 0.5 " + Y + " 2.8 {NoAI:1b,Silent:1b,PersistenceRequired:1b}");
        context.waitTicks(10);
        run(600, b("inv.hold", "item", "diamond_sword"),
                in(b("ctl.while", "c", b("sen.mob", "mob", "husk", "n", 5)), b("act.hitmob", "mob", "#hostile")));
        check(context.computeOnClient(mc -> BlockMakroClient.game().mobs(6).stream().noneMatch(m -> m.id().equals("husk"))),
                "Wüstenzombie lebt noch");
    }

    private void events() {
        project.scripts.clear();
        Block key = b("event.key", "key", "key.keyboard.g");
        key.setNext(b("var.change", "v", "taste", "x", 1));
        Block chat = b("event.chat", "text", ".los");
        chat.setNext(b("var.change", "v", "chat", "x", 1));
        project.scripts.add(key);
        project.scripts.add(chat);
        ProjectIO.addMissingNames(project);
        context.runOnClient(mc -> BlockMakroClient.engine().start(project));
        context.waitTicks(3);
        context.getInput().holdKeyFor(GLFW.GLFW_KEY_G, 4);
        context.waitTicks(3);
        context.runOnClient(mc -> mc.player.connection.sendChat(".los"));
        context.waitTicks(3);
        double pressed = context.computeOnClient(mc -> Values.num(BlockMakroClient.engine().var("taste")));
        double said = context.computeOnClient(mc -> Values.num(BlockMakroClient.engine().var("chat")));
        check(pressed == 1 && said == 1, "Taste " + pressed + ", Chat " + said);
    }

    private void emergencyStop() {
        project.scripts.clear();
        Block hat = b("event.start");
        hat.setNext(chain(b("move.sneak", "on", "on"), b("move.keep", "dir", "forward"), b("ctl.wait", "n", 60)));
        project.scripts.add(hat);
        context.runOnClient(mc -> BlockMakroClient.engine().start(project));
        context.waitTicks(20);
        context.takeScreenshot("spiel_anzeige");
        context.getInput().holdKeyFor(GLFW.GLFW_KEY_H, 3);
        context.waitTicks(3);
        check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE), "läuft weiter");
        check(context.computeOnClient(mc -> !mc.options.keyUp.isDown() && !mc.options.keyShift.isDown()), "Taste hängt");
        double z = context.computeOnClient(mc -> mc.player.getZ());
        context.waitTicks(20);
        check(context.computeOnClient(mc -> mc.player.getZ()) - z < 0.4, "Figur läuft weiter");
    }

    private void emergencyStopWithChest() {
        command("setblock 0 " + Y + " 2 chest");
        context.waitTicks(5);
        project.scripts.clear();
        Block hat = b("event.start");
        hat.setNext(chain(b("move.lookat", "x", 0, "y", Y, "z", 2), b("inv.open", "where", "target"), b("ctl.wait", "n", 60)));
        project.scripts.add(hat);
        context.runOnClient(mc -> BlockMakroClient.engine().start(project));
        context.waitFor(mc -> mc.screen != null, 100);
        context.getInput().holdKeyFor(GLFW.GLFW_KEY_H, 3);
        context.waitTicks(3);
        check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE), "läuft trotz Not-Aus weiter");
    }

    /** Viele spielen mit "Schleichen: umschalten". Dann darf die Taste nicht hängen bleiben. */
    private void toggledSneaking() {
        context.runOnClient(mc -> mc.options.toggleCrouch().set(true));
        try {
            run(300, b("move.sneak", "on", "on"), b("ctl.wait", "n", 0.5), b("move.walk", "n", 3), b("move.sneak", "on", "off"),
                    b("ctl.wait", "n", 0.5));
            context.waitTicks(3);
            check(context.computeOnClient(mc -> !mc.options.keyShift.isDown() && !mc.player.isShiftKeyDown()), "schleicht weiter");
            at(0.5, Y, 3.5);
        } finally {
            context.runOnClient(mc -> mc.options.toggleCrouch().set(false));
        }
    }

    private void death() {
        project.scripts.clear();
        Block hat = b("event.start");
        hat.setNext(chain(b("move.keep", "dir", "forward"), b("ctl.wait", "n", 60)));
        project.scripts.add(hat);
        context.runOnClient(mc -> BlockMakroClient.engine().start(project));
        context.waitTicks(10);
        command("kill @a");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 60);
        check(context.computeOnClient(mc -> !mc.options.keyUp.isDown()), "Lauftaste hängt nach dem Tod");
        context.waitTicks(25);
        context.runOnClient(mc -> mc.player.respawn());
        context.waitFor(mc -> mc.player.isAlive(), 100);
        context.waitTicks(5);
    }

    private double value(String variable) {
        return context.computeOnClient(mc -> Values.num(BlockMakroClient.engine().var(variable)));
    }

    /** Wie viele Benutzungen allen Items dieser Sorte zusammen noch bleiben. */
    private int left(String item) {
        return context.computeOnClient(mc -> {
            int sum = 0;
            for (int i = 0; i < 36; i++) {
                GameApi.Item it = BlockMakroClient.game().item(i);
                sum += it.id().equals(item) ? it.maxDamage() - it.damage() : 0;
            }
            return sum;
        });
    }

    private String held() {
        return context.computeOnClient(mc -> BlockMakroClient.game().item(BlockMakroClient.game().slot()).id());
    }

    private Block durabilityOf(String what, String unit) {
        return b("var.set", "v", what + unit, "x", b("sen.tool", "what", what, "unit", unit));
    }

    /** Echte abgenutzte Items: Werte ablesen, und vor dem Zerbrechen wechselt das Makro die Spitzhacke. */
    private void durability() {
        command("item replace entity @a hotbar.0 with iron_pickaxe[damage=226]");
        command("item replace entity @a inventory.5 with diamond_pickaxe[damage=561]");
        command("item replace entity @a weapon.offhand with shield[damage=84]");
        command("item replace entity @a armor.head with iron_helmet[damage=100]");
        command("item replace entity @a armor.chest with elytra[damage=431]");
        command("item replace entity @a armor.legs with iron_leggings");
        command("item replace entity @a armor.feet with iron_boots[damage=39]");
        command("give @a iron_chestplate");
        context.waitTicks(5);
        run(100, b("inv.slot", "n", 1), b("ctl.wait", "n", 0.2), durabilityOf("hand", "percent"), durabilityOf("hand", "points"),
                durabilityOf("offhand", "percent"), durabilityOf("head", "percent"), durabilityOf("chest", "points"),
                durabilityOf("legs", "percent"), durabilityOf("feet", "percent"), durabilityOf("armor", "points"));
        String got = value("handpercent") + " " + value("handpoints") + " " + value("offhandpercent") + " " + value("headpercent") + " "
                + value("chestpoints") + " " + value("legspercent") + " " + value("feetpercent") + " " + value("armorpoints");
        check(got.equals("9.0 24.0 75.0 39.0 1.0 100.0 80.0 1.0"), "Haltbarkeit gelesen: " + got);

        command("fill 0 " + (Y + 1) + " 1 0 " + (Y + 1) + " 4 stone");
        context.waitTicks(5);
        project.scripts.clear();
        Block start = b("event.start");
        start.setNext(b("act.keepmine", "on", "on"));
        Block worn = b("event.worn", "what", "hand", "n", 9);
        worn.setNext(b("inv.good", "item", "#pickaxes", "n", 9));
        project.scripts.add(start);
        project.scripts.add(worn);
        context.runOnClient(mc -> BlockMakroClient.engine().start(project));
        waitForBlock(0, Y + 1, 4, "air", 300);
        context.waitTicks(5);
        check(held().equals("diamond_pickaxe"), "in der Hand: " + held());
        check(left("iron_pickaxe") == 22 && left("diamond_pickaxe") == 998,
                "übrig: Eisen " + left("iron_pickaxe") + ", Diamant " + left("diamond_pickaxe"));
    }

    private void waitForBlock(int x, int y, int z, String id, int ticks) {
        for (int i = 0; i < ticks; i += 2) {
            if (block(x, y, z).equals(id)) {
                return;
            }
            context.waitTicks(2);
        }
        throw new AssertionError("bei " + x + " " + y + " " + z + " ist " + block(x, y, z) + " statt " + id + ", Meldung: "
                + context.computeOnClient(mc -> String.valueOf(BlockMakroClient.engine().notice())));
    }

    private void toggledMining() {
        command("give @a iron_pickaxe");
        command("fill 0 " + (Y + 1) + " 1 0 " + (Y + 1) + " 6 stone");
        context.waitTicks(5);
        project.scripts.clear();
        Block start = b("event.start");
        start.setNext(chain(b("inv.good", "item", "#pickaxes", "n", 50), b("act.keepmine", "on", "on")));
        Block key = b("event.key", "key", "key.keyboard.g");
        key.setNext(b("act.keepmine", "on", "toggle"));
        project.scripts.add(start);
        project.scripts.add(key);
        context.runOnClient(mc -> BlockMakroClient.engine().start(project));
        context.waitTicks(12);
        context.takeScreenshot("spiel_dauerabbau");
        waitForBlock(0, Y + 1, 4, "air", 300);
        context.waitTicks(20);
        check(block(0, Y + 1, 5).equals("stone"), "weiter als die normale Reichweite");
        check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.RUNNING), "läuft nicht mehr");

        context.getInput().holdKeyFor(GLFW.GLFW_KEY_G, 3);
        context.waitTicks(3);
        command("setblock 0 " + (Y + 1) + " 1 stone");
        context.waitTicks(40);
        check(block(0, Y + 1, 1).equals("stone"), "Taste schaltet nicht aus");
        context.getInput().holdKeyFor(GLFW.GLFW_KEY_G, 3);
        waitForBlock(0, Y + 1, 1, "air", 100);

        context.getInput().holdKeyFor(GLFW.GLFW_KEY_H, 3);
        context.waitTicks(3);
        command("setblock 0 " + (Y + 1) + " 1 stone");
        context.waitTicks(40);
        check(block(0, Y + 1, 1).equals("stone"), "baut nach dem Not-Aus weiter ab");
        check(context.computeOnClient(mc -> !BlockMakroClient.game().isMining()), "Maustaste hängt");
    }

    /** Fackel setzen, Truhe füllen und essen, danach geht es am selben Stein mit der Spitzhacke weiter. */
    private void miningBesideOtherWork() {
        command("item replace entity @a hotbar.0 with iron_pickaxe");
        command("give @a torch 4");
        command("give @a bread 4");
        command("item replace entity @a inventory.10 with cobblestone 20");
        command("setblock -1 " + Y + " 0 chest");
        command("effect give @a hunger 20 200");
        context.waitFor(mc -> mc.player.getFoodData().getFoodLevel() < 12, 600);
        command("effect clear @a");
        run(600, b("inv.slot", "n", 1), b("ctl.wait", "n", 0.2), b("act.keepmine", "on", "on"),
                b("act.place", "item", "torch", "where", "back"), b("act.eat"),
                b("inv.open", "where", "right"), b("inv.put", "item", "cobblestone"), b("inv.close"), b("ctl.wait", "n", 1),
                b("act.keepmine", "on", "off"));
        check(block(0, Y, -1).equals("torch"), "hinter mir ist " + block(0, Y, -1));
        check(block(0, Y - 1, -1).equals("grass_block") && block(0, Y - 1, 1).equals("grass_block"), "Boden angebaut");
        check(block(-1, Y, 0).equals("chest"), "Truhe abgebaut");
        check(count("bread") == 3 && count("cobblestone") == 0, "Brot " + count("bread") + ", Bruchstein " + count("cobblestone"));
        check(held().equals("iron_pickaxe"), "in der Hand: " + held());
        float[] v = context.computeOnClient(mc -> new float[] {mc.player.getYRot(), mc.player.getXRot()});
        check(Math.abs(v[0]) < 0.5 && Math.abs(v[1]) < 0.5, "Blick " + v[0] + " / " + v[1]);
    }

    /** Ein echter Bruchstein-Generator: Lava fließt auf Wasser zu und wird davor zu Bruchstein. */
    private void exampleGenerator() {
        int h = Y + 1;
        command("fill -4 " + Y + " 1 3 " + h + " 2 stone");
        command("fill -4 " + Y + " 0 -1 " + h + " 0 stone");
        command("fill 1 " + Y + " 0 3 " + h + " 0 stone");
        command("setblock -1 " + Y + " 1 air");
        command("fill -1 " + h + " 1 -1 " + h + " 1 air");
        command("setblock 0 " + h + " 1 cobblestone");
        command("setblock -2 " + h + " 1 water");
        command("setblock 1 " + h + " 1 lava");
        command("item replace entity @a hotbar.0 with iron_pickaxe[damage=235]");
        command("item replace entity @a inventory.12 with stone_pickaxe[damage=122]");
        context.waitTicks(40);
        check(block(-1, h, 1).equals("water") && block(0, h, 1).equals("cobblestone"), "Generator läuft nicht: " + block(-1, h, 1));
        context.runOnClient(mc -> BlockMakroClient.engine().start(Examples.ALL.get(5).create(Lang.DE)));
        context.waitTicks(45);
        context.takeScreenshot("beispiel_generator");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 2000);
        String notice = context.computeOnClient(mc -> BlockMakroClient.engine().notice().text().de());
        System.out.println("[BlockMakro-Test] Generator: " + count("cobblestone") + " Bruchstein, übrig Eisen " + left("iron_pickaxe")
                + ", Stein " + left("stone_pickaxe") + ", Meldung: " + notice);
        check(notice.equals("Vom Skript gestoppt."), notice);
        check(left("iron_pickaxe") == 12 && left("stone_pickaxe") == 6, "Spitzhacken falsch geschont");
        // Manches fällt in die Lava daneben, auch beim Abbauen von Hand.
        check(count("cobblestone") >= 2, "Bruchstein: " + count("cobblestone"));
        check(block(0, h, 2).equals("stone"), "Rückwand abgebaut");
    }

    private void exampleStripMine() {
        travel(100.5, Y, 0.5);
        command("fill 97 " + Y + " 1 103 " + (Y + 4) + " 56 stone");
        command("give @a iron_pickaxe");
        command("give @a torch 32");
        context.waitTicks(10);
        check(block(100, Y, 40).equals("stone"), "Testgang fehlt");
        play(Examples.ALL.get(0).create(Lang.DE), 12000);
        at(100.5, Y, 50.5);
        check(block(100, Y + 1, 50).equals("air") && block(100, Y, 51).equals("stone"), "Gang endet falsch");
        check(count("torch") == 26, "Fackeln übrig: " + count("torch"));
        context.runOnClient(mc -> mc.player.setYRot(180));
        context.waitTicks(3);
        context.takeScreenshot("beispiel_stripmine");
    }

    private void exampleStairs() {
        travel(140.5, Y, 0.5);
        command("fill 147 " + Y + " -3 153 " + (Y + 25) + " 30 stone");
        command("tp @a 150.5 " + (Y + 26) + " 0.5 0 0");
        command("give @a iron_pickaxe");
        context.waitTicks(10);
        check(block(150, Y + 25, 0).equals("stone"), "Testberg fehlt");
        play(Examples.ALL.get(3).create(Lang.DE), 12000);
        at(150.5, Y + 6, 20.5);
        context.runOnClient(mc -> mc.player.setYRot(180));
        context.waitTicks(3);
        context.takeScreenshot("beispiel_treppe");
    }

    private void collecting() {
        command("fill 3 " + Y + " 3 3 " + (Y + 4) + " 3 stone");
        command("fill 2 " + Y + " 6 6 " + (Y + 1) + " 6 stone");
        int[][] spots = {{4, Y, 1}, {-6, Y, 3}, {4, Y, 8}, {0, Y, 11}, {-3, Y, 9}, {3, Y + 5, 3}};
        for (int[] s : spots) {
            command("summon item " + (s[0] + 0.5) + " " + s[1] + " " + (s[2] + 0.5)
                    + " {Item:{id:\"minecraft:emerald\",count:1},Motion:[0.0,0.0,0.0]}");
        }
        context.waitTicks(10);
        run(2400, b("act.collect", "n", 14));
        check(count("emerald") == 5, "eingesammelt: " + count("emerald") + " von 5, eins liegt unerreichbar oben");
    }

    /** Zwölf echte Eichen, so wie sie in der Welt wachsen, alle im Suchbereich des Makros. */
    private void exampleLumberjack() {
        for (int x = -9; x <= 9; x += 6) {
            for (int z = 6; z <= 18; z += 6) {
                command("place feature oak " + x + " " + Y + " " + z);
            }
        }
        command("give @a iron_axe");
        context.waitTicks(10);
        context.takeScreenshot("beispiel_wald");
        int before = logs();
        play(Examples.ALL.get(2).create(Lang.DE), 12000);
        int felled = before - logs();
        int got = count("oak_log");
        System.out.println("[BlockMakro-Test] Baumfäller: " + before + " Stämme im Wald, " + felled + " gefällt, " + got + " eingesammelt");
        check(got >= 32, "nur " + got + " Stämme");
        check(got >= felled - 4, felled + " gefällt, aber nur " + got + " eingesammelt");
    }

    /** Zählt alle Stämme auf dem Testplatz. */
    private int logs() {
        return context.computeOnClient(mc -> (int) BlockPos.betweenClosedStream(-15, Y, -15, 20, Y + 9, 30)
                .filter(p -> mc.level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.OAK_LOG)).count());
    }

    private void exampleGuard() {
        command("give @a bread 8");
        command("give @a diamond_sword");
        command("effect give @a hunger 20 200");
        context.waitFor(mc -> mc.player.getFoodData().getFoodLevel() < 10, 600);
        command("effect clear @a");
        context.runOnClient(mc -> BlockMakroClient.engine().start(Examples.ALL.get(4).create(Lang.DE)));
        context.waitFor(mc -> mc.player.getFoodData().getFoodLevel() >= 14, 400);
        for (int i = 0; i < 2; i++) {
            command("summon husk 0.5 " + Y + " 8.5 {Silent:1b,PersistenceRequired:1b}");
            context.waitFor(mc -> !clear(), 100);
            context.waitFor(mc -> clear(), 600);
        }
        check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.RUNNING), "Aufpasser läuft nicht mehr");
        String hand = context.computeOnClient(mc -> BlockMakroClient.game().item(BlockMakroClient.game().slot()).id());
        check(hand.equals("diamond_sword"), "kämpft mit " + hand);
    }

    /** Wahr, wenn kein Wüstenzombie mehr in der Nähe ist. */
    private static boolean clear() {
        return BlockMakroClient.game().mobs(20).stream().noneMatch(m -> m.id().equals("husk"));
    }

    // ---------------------------------------------------------------- Editor mit echter Maus

    /** Ein Editorpixel sind bei Full HD zwei Bildschirmpixel. */
    private void cursor(double x, double y) {
        context.getInput().setCursorPos(x * 2, y * 2);
        context.waitTick();
    }

    private void click(double x, double y) {
        cursor(x, y);
        context.getInput().pressMouse(0);
        context.waitTicks(2);
    }

    private void drag(double x0, double y0, double x1, double y1) {
        cursor(x0, y0);
        context.getInput().holdMouse(0);
        context.waitTick();
        for (int i = 1; i <= 4; i++) {
            cursor(x0 + (x1 - x0) * i / 4, y0 + (y1 - y0) * i / 4);
        }
        context.getInput().releaseMouse(0);
        context.waitTicks(2);
    }

    /** Öffnet eine Kategorie der Palette, gezählt ab 0. */
    private void category(int index) {
        click(40, 39 + index * 22);
    }

    private void openEditor() {
        context.getInput().pressKey(GLFW.GLFW_KEY_K);
        context.waitFor(mc -> mc.screen instanceof EditorScreen, 40);
        context.waitTicks(3);
    }

    private String projectText() {
        return context.computeOnClient(mc -> {
            StringBuilder out = new StringBuilder();
            BlockMakroClient.editor().project().forEach(x -> out.append(x.def.op).append(x.lit).append(' '));
            return out.toString();
        });
    }

    /** Taste mit Strg, so wie sie von einer echten Tastatur kommt. Die Testhilfe lässt die Strg-Markierung weg. */
    private void control(int key) {
        context.runOnClient(mc -> mc.screen.keyPressed(
                new KeyEvent(key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_MOD_CONTROL)));
        context.waitTicks(2);
    }

    private static final String TWO = "move.walk{dir=forward, n=2} ctl.while";

    private void editor() {
        openEditor();
        check(context.computeOnClient(mc -> BlockMakroClient.editor().settings.lang == Lang.DE), "nicht auf Deutsch");
        context.takeScreenshot("editor_erster_start");
        context.runOnClient(mc -> BlockMakroClient.editor().settings.lesson = -1);
        context.waitTicks(2);
        context.takeScreenshot("editor_leer");
        context.getInput().pressKey(GLFW.GLFW_KEY_F1);
        context.waitTicks(3);
        context.takeScreenshot("editor_hilfe");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(2);
        context.getInput().pressKey(GLFW.GLFW_KEY_K);
        context.waitTicks(5);
        check(context.computeOnClient(mc -> mc.screen == null), "K schließt den Editor nicht");
    }

    private void buildWithMouse() {
        command("setblock 0 " + Y + " 8 dirt");
        openEditor();
        category(0);
        drag(109, 72, 409, 112);     // wenn Makro startet
        category(1);
        drag(109, 66, 413, 135);     // gehe vorwärts darunter
        category(5);
        drag(112, 229, 416, 151);    // solange darunter
        category(6);
        drag(115, 89, 467, 154);     // ist Block vorne frei in die Bedingung
        category(1);
        drag(109, 66, 421, 179);     // gehe vorwärts in die Schleife
        category(3);
        drag(109, 66, 413, 210);     // baue ab unter die Schleife
        String built = projectText();
        check(built.startsWith("event.start{} move.walk{dir=forward, n=1} ctl.while{c=} sen.free{where=front} move.walk{dir=forward, n=1} act.mine"),
                "zusammengebaut: " + built);

        // Zahl im ersten Laufblock ändern
        click(518, 132);
        control(GLFW.GLFW_KEY_A);
        context.getInput().typeChars("2");
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        context.waitTicks(2);
        check(projectText().contains(TWO), "Zahl nicht geändert: " + projectText());
        cursor(700, 400);
        context.takeScreenshot("editor_gebaut");

        // Rückgängig und Wiederholen, erst mit den Tasten, dann mit den Knöpfen
        control(GLFW.GLFW_KEY_Z);
        check(!projectText().contains(TWO), "Strg+Z wirkt nicht: " + projectText());
        control(GLFW.GLFW_KEY_Y);
        check(projectText().contains(TWO), "Strg+Y wirkt nicht: " + projectText());
        click(238, 12);
        check(!projectText().contains(TWO), "Knopf Rückgängig wirkt nicht: " + projectText());
        click(262, 12);
        check(projectText().contains(TWO), "Knopf Wiederholen wirkt nicht: " + projectText());

        // Menü mit der rechten Maustaste, Esc schließt nur das Menü
        cursor(420, 210);
        context.getInput().pressMouse(1);
        context.waitTicks(3);
        context.takeScreenshot("editor_menue");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitTicks(2);
        check(context.computeOnClient(mc -> mc.screen instanceof EditorScreen), "Esc im Menü schließt den Editor");

        // Item-Auswahl ansehen
        category(6);
        drag(115, 64, 415, 300);     // ist Block vorne Stein frei ablegen
        click(520, 300);
        context.waitTicks(3);
        context.takeScreenshot("editor_auswahl");
        check(context.computeOnClient(mc -> BlockMakroClient.editor().typing()), "Auswahl ist nicht offen");
        context.getInput().typeChars("eichenst");
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        context.waitTicks(2);
        check(projectText().contains("block=oak_log"), "Eichenstamm nicht gewählt: " + projectText());

        click(208, 12);              // Einzelschritt: nur "gehe 2 Blöcke"
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.PAUSED, 200);
        context.waitTicks(10);
        at(0.5, Y, 2.5);
        context.takeScreenshot("editor_einzelschritt");

        click(117, 12);              // Start
        check(context.computeOnClient(mc -> mc.screen == null), "Editor bleibt beim Start offen");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 600);
        at(0.5, Y, 7.5);
        check(block(0, Y, 8).equals("air"), "Erdblock steht noch");
    }

    /** Laufen und Abbauen müssen auch gehen, während man dem Makro im Editor zusieht. */
    private void runWithOpenEditor() {
        command("fill -1 " + Y + " 15 1 " + (Y + 2) + " 19 stone");
        command("give @a iron_pickaxe");
        context.waitTicks(5);
        context.runOnClient(mc -> BlockMakroClient.editor().settings.closeOnStart = false);
        try {
            openEditor();
            click(117, 12);
            context.waitTicks(20);
            check(context.computeOnClient(mc -> mc.screen instanceof EditorScreen), "Editor ist zu");
            check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.RUNNING), "läuft nicht");
            cursor(700, 400);
            context.takeScreenshot("editor_laeuft");

            click(160, 12);          // Pause
            check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.PAUSED), "Pause wirkt nicht");
            context.waitTicks(10);
            double z = context.computeOnClient(mc -> mc.player.getZ());
            context.waitTicks(20);
            check(Math.abs(context.computeOnClient(mc -> mc.player.getZ()) - z) < 0.01, "läuft in der Pause weiter");
            click(160, 12);          // Weiter
            context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 1000);
            at(0.5, Y, 14.5);
            check(block(0, Y, 15).equals("air"), "bei offenem Editor nicht abgebaut");

            click(117, 12);
            context.waitTicks(2);
            check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.RUNNING), "zweiter Start wirkt nicht");
            context.getInput().holdKeyFor(GLFW.GLFW_KEY_H, 3);
            context.waitTicks(2);
            check(context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE), "Not-Aus im Editor wirkt nicht");
        } finally {
            context.runOnClient(mc -> {
                BlockMakroClient.editor().settings.closeOnStart = true;
                mc.setScreen(null);
            });
        }
        String file = context.computeOnClient(mc -> BlockMakroClient.editor().project().name);
        check(java.nio.file.Files.exists(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve("blockmakro/projekte/" + file + ".json")), "Projekt wurde nicht gespeichert: " + file);
    }

    /** Hilfe öffnen und dort das Beispiel anklicken, so wie man es als Spieler macht. */
    private void openExampleFromHelp() {
        openEditor();
        context.getInput().pressKey(GLFW.GLFW_KEY_F1);
        context.waitTicks(3);
        cursor(385, 300);
        context.getInput().scroll(-20); // die Liste ist länger als das Fenster
        context.waitTicks(3);
        context.takeScreenshot("editor_hilfe_unten");
        click(385, 195);
        context.waitTicks(3);
        String name = context.computeOnClient(mc -> BlockMakroClient.editor().project().name);
        check(name.startsWith("Seitwärts ernten"), "geöffnet ist " + name);
        context.runOnClient(mc -> BlockMakroClient.editor().settings.easy = false);
        try {
            category(2);
            cursor(200, 72);
            context.waitTicks(20);
            context.takeScreenshot("editor_natuerlich");
            category(3);
            cursor(700, 480);
            context.waitTicks(3);
            context.takeScreenshot("editor_aktionen");
        } finally {
            context.runOnClient(mc -> BlockMakroClient.editor().settings.easy = true);
        }
    }

    /** Einen Bereich wie "2 bis 5" in ein Zahlenfeld tippen, einmal kurz mit Strich und einmal ausgeschrieben. */
    private void typeRange() {
        context.runOnClient(mc -> {
            Project p = BlockMakroClient.editor().project();
            p.scripts.clear();
            p.zoom = 1;
            p.viewX = 0;
            p.viewY = 0;
        });
        openEditor();
        category(1);
        drag(109, 66, 413, 135);
        String[][] cases = {{"2-5", "n=2 bis 5}"}, {"0,5 bis 1,5", "n=0,5 bis 1,5}"}, {"3 bi", "n=3}"}, {"x7y", "n=7}"}};
        for (String[] c : cases) {
            click(518, 132);
            control(GLFW.GLFW_KEY_A);
            context.getInput().typeChars(c[0]);
            context.waitTicks(3);
            context.takeScreenshot("editor_bereich_" + c[1].replaceAll("[^0-9]", ""));
            context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
            context.waitTicks(2);
            check(projectText().contains(c[1]), c[0] + " ergibt " + projectText());
        }
    }

    // ---------------------------------------------------------------- Dauerfunktionen und natürliche Bewegungen

    private void start(Block... blocks) {
        project.scripts.clear();
        addScript(b("event.start"), blocks);
        begin();
    }

    private void addScript(Block hat, Block... blocks) {
        hat.setNext(chain(blocks));
        project.scripts.add(hat);
    }

    private void begin() {
        ProjectIO.addMissingNames(project);
        context.runOnClient(mc -> BlockMakroClient.engine().start(project));
    }

    private boolean running() {
        return context.computeOnClient(mc -> BlockMakroClient.engine().state() == Engine.State.RUNNING);
    }

    private double[] view() {
        return context.computeOnClient(mc -> new double[] {mc.player.getYRot(), mc.player.getXRot()});
    }

    private String slot(int i) {
        return context.computeOnClient(mc -> BlockMakroClient.game().item(i).id());
    }

    /** Der Blick bleibt vorne, die Figur läuft nach links und lässt dabei keinen Stein stehen. */
    private void miningSideways() {
        for (String natural : List.of("off", "on")) {
            command("clear @a");
            command("tp @a 0.5 " + Y + " 0.5 0 0");
            command("give @a iron_pickaxe");
            command("fill -1 " + (Y + 1) + " 1 8 " + (Y + 1) + " 1 stone");
            context.waitTicks(10);
            start(b("nat.on", "on", natural), b("inv.tool", "where", "front_up"), b("act.keepmine", "on", "on"),
                    b("move.keep", "dir", "left", "on", "on"),
                    b("ctl.waituntil", "c", b("op.gt", "a", b("sen.pos", "axis", "x"), "b", 10)), b("ctl.stop"));
            context.waitTicks(60);
            if (natural.equals("on")) {
                context.takeScreenshot("spiel_seitwaerts");
            }
            context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 900);
            for (int x = 0; x <= 8; x++) {
                check(block(x, Y + 1, 1).equals("air"), "natürlich " + natural + ": Stein " + x + " steht noch");
            }
            check(block(-1, Y + 1, 1).equals("stone"), "rechts vom Start abgebaut");
            double[] v = view();
            check(Math.abs(v[0]) < 2.1 && Math.abs(v[1]) < 2.1, "schaut nicht mehr nach vorne: " + v[0] + " / " + v[1]);
            double z = context.computeOnClient(mc -> mc.player.getZ());
            check(Math.abs(z - 0.5) < 0.3, "von der Linie abgekommen: z = " + z);
        }
    }

    private void naturalMovement() {
        start(b("nat.on", "on", "on"), in(b("ctl.repeat", "n", 8), b("move.turn", "dir", "right", "n", 90)));
        List<Double> steps = new ArrayList<>();
        double before = view()[0];
        for (int i = 0; i < 1200 && running(); i++) {
            context.waitTick();
            double now = view()[0];
            steps.add(Math.round(Math.abs(now - before) * 100) / 100.0);
            before = now;
        }
        double fastest = steps.stream().mapToDouble(d -> d).max().orElse(0);
        System.out.println("[BlockMakro-Test] Drehungen in " + steps.size() + " Ticks, höchstens " + fastest + " Grad je Tick, Ende bei " + before);
        check(fastest <= 21.1 && fastest > 8, "Tempo " + fastest);
        check(steps.stream().distinct().count() > 25, "zu gleichmäßig: " + steps);
        check(Math.abs(before - 720) < 2.1, "Abweichungen summieren sich: " + before);
        run(1500, b("nat.on", "on", "on"), in(b("ctl.repeat", "n", 4), b("move.walk", "n", 4), b("move.turn", "dir", "right", "n", 90)),
                b("nat.look"));
        double[] p = context.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getZ()});
        check(Math.floor(p[0]) == 0 && Math.floor(p[1]) == 0, "falscher Block: " + p[0] + " " + p[1]);
        check(Math.abs(view()[0] - before - 360) < 2.1, "Blick nach dem Umsehen: " + view()[0] + ", vorher " + before);
    }

    private void toggledHitting() {
        command("give @a diamond_sword");
        for (String x : List.of("-1.6", "2.6")) {
            command("summon husk " + x + " " + Y + " 1.8 {NoAI:1b,Silent:1b,PersistenceRequired:1b}");
        }
        command("summon villager 0.5 " + Y + " 2.6 {NoAI:1b,Silent:1b}");
        context.waitTicks(10);
        run(1200, b("nat.on", "on", "on"), b("inv.weapon"), b("act.keephit", "on", "on", "mob", "#hostile", "a", 0, "b", 0.2),
                in(b("ctl.while", "c", b("sen.mob", "mob", "#hostile", "n", 5)), b("move.lookmob", "mob", "#hostile", "n", 5)),
                b("act.keephit", "on", "off"));
        check(context.computeOnClient(mc -> clear()), "Wüstenzombies leben noch");
        check(context.computeOnClient(mc -> BlockMakroClient.game().mobs(6).stream().anyMatch(m -> m.id().equals("villager")
                && m.handle() instanceof net.minecraft.world.entity.LivingEntity v && v.getHealth() == v.getMaxHealth())),
                "der Dorfbewohner wurde getroffen");
    }

    /** Beim Laufen säen: rechte Maustaste halten und auf den Acker schauen. */
    private void toggledRightClick() {
        command("fill -1 " + (Y - 1) + " 1 9 " + (Y - 1) + " 1 farmland[moisture=7]");
        command("give @a wheat_seeds 32");
        command("tp @a 0.5 " + Y + " 0.5 0 59");
        context.waitTicks(10);
        run(300, b("inv.hold", "item", "wheat_seeds"), b("act.keepuse", "on", "on"), b("move.keep", "dir", "left", "on", "on"),
                b("ctl.waituntil", "c", b("op.gt", "a", b("sen.pos", "axis", "x"), "b", 8)), b("ctl.stop"));
        int sown = 0;
        for (int x = 0; x <= 8; x++) {
            sown += block(x, Y, 1).equals("wheat") ? 1 : 0;
        }
        check(sown >= 8, "nur " + sown + " von 9 gesät");
        check(context.computeOnClient(mc -> !mc.options.keyUse.isDown()), "rechte Maustaste hängt");
    }

    /** Auch mit "Benutzen: umschalten" in den Optionen darf nichts hängen bleiben. */
    private void toggledMouseOption() {
        context.runOnClient(mc -> mc.options.toggleUse().set(true));
        try {
            command("give @a bread 3");
            command("setblock 0 " + Y + " 2 chest");
            hungry(12);
            run(300, b("move.lookat", "x", 0, "y", Y, "z", 2), b("act.eat"));
            check(count("bread") == 2, "Brot übrig: " + count("bread"));
            check(context.computeOnClient(mc -> mc.screen == null), "beim Essen ist die Truhe aufgegangen");
            check(context.computeOnClient(mc -> !mc.options.keyUse.isDown()), "Taste hängt nach dem Essen");
            command("clear @a");
            run(300, b("move.face", "dir", "south"), b("act.keepuse", "on", "on"), b("ctl.wait", "n", 1), b("act.keepuse", "on", "off"),
                    b("ctl.wait", "n", 0.3));
            check(context.computeOnClient(mc -> !mc.options.keyUse.isDown()), "Taste hängt nach dem Dauer-Rechtsklick");
        } finally {
            context.runOnClient(mc -> mc.options.toggleUse().set(false));
        }
    }

    private void hungry(int below) {
        command("effect give @a hunger 20 200");
        context.waitFor(mc -> mc.player.getFoodData().getFoodLevel() < below, 600);
        command("effect clear @a");
        context.waitTicks(3);
    }

    // ---------------------------------------------------------------- größere Aufgaben

    private void pond() {
        command("fill -6 " + (Y - 2) + " 3 6 " + (Y - 1) + " 18 water");
        command("tp @a 0.5 " + Y + " 0.5 0 15");
        context.waitTicks(10);
    }

    private void refill() {
        command("fill -15 " + (Y - 3) + " -15 20 " + (Y - 2) + " 30 dirt");
    }

    private void fishing() {
        command("give @a fishing_rod[enchantments={lure:3}]");
        pond();
        try {
            start(b("nat.on", "on", "on"), in(b("ctl.repeat", "n", 2), b("act.fish")));
            context.waitFor(mc -> BlockMakroClient.game().bobber() == 0, 100);
            context.waitTicks(20);
            context.takeScreenshot("spiel_angeln");
            context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 3000);
            String notice = context.computeOnClient(mc -> BlockMakroClient.engine().notice().text().de());
            check(notice.equals("Fertig."), notice);
            check(left("fishing_rod") == 62, "Fänge laut Abnutzung: " + (64 - left("fishing_rod")));
            check(count("*") >= 3, "im Inventar sind nur " + count("*") + " Items");
            check(context.computeOnClient(mc -> mc.player.fishing == null), "die Schnur ist noch draußen");
        } finally {
            refill();
        }
    }

    private void harvesting() {
        command("fill -2 " + (Y - 1) + " 2 2 " + (Y - 1) + " 6 farmland[moisture=7]");
        command("fill -2 " + Y + " 2 2 " + Y + " 6 wheat[age=7]");
        command("setblock 0 " + Y + " 4 wheat[age=3]");
        command("setblock -1 " + Y + " 3 wheat[age=2]");
        command("give @a wheat_seeds 2");
        context.waitTicks(10);
        run(5000, b("nat.on", "on", "on"), b("act.harvest", "n", 10));
        int sown = 0;
        for (int x = -2; x <= 2; x++) {
            for (int z = 2; z <= 6; z++) {
                sown += block(x, Y, z).equals("wheat") ? 1 : 0;
            }
        }
        check(sown == 25, "auf dem Feld stehen " + sown + " von 25 Pflanzen");
        check(count("wheat") >= 22, "Weizen: " + count("wheat") + " von 23");
        context.takeScreenshot("spiel_ernte");
    }

    private void pillar() {
        command("give @a cobblestone 10");
        context.waitTicks(5);
        run(800, b("act.pillar", "n", 3, "item", "cobblestone"), b("nat.on", "on", "on"), b("act.pillar", "n", 3, "item", "cobblestone"));
        at(0.5, Y + 6, 0.5);
        check(count("cobblestone") == 4, "Bruchstein übrig: " + count("cobblestone"));
    }

    private void bridge() {
        command("setblock 0 " + (Y + 5) + " 0 stone");
        command("tp @a 0.5 " + (Y + 6) + " 0.5 0 0");
        command("give @a cobblestone 20");
        context.waitTicks(10);
        run(1500, b("act.bridge", "n", 4, "item", "cobblestone"));
        at(0.5, Y + 6, 4.5);
        start(b("nat.on", "on", "on"), b("act.bridge", "n", 5, "item", "cobblestone"));
        context.waitTicks(60);
        context.takeScreenshot("spiel_bruecke");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 1500);
        check(count("cobblestone") == 11, "Bruchstein übrig: " + count("cobblestone"));
        for (int z = 1; z <= 9; z++) {
            check(block(0, Y + 5, z).equals("cobblestone") && block(1, Y + 5, z).equals("air"), "Brücke fehlt bei " + z);
        }
        double[] p = context.computeOnClient(mc -> new double[] {mc.player.getY(), mc.player.getZ()});
        check(Math.abs(p[0] - Y - 6) < 0.1 && Math.floor(p[1]) == 9, "steht nicht am Ende der Brücke: " + p[0] + " " + p[1]);
        check(Math.abs(net.minecraft.util.Mth.wrapDegrees(view()[0])) < 2.1, "Blick " + view()[0]);
        check(context.computeOnClient(mc -> !mc.options.keyShift.isDown()), "schleicht weiter");
    }

    private void area() {
        command("fill 3 " + Y + " 2 6 " + (Y + 1) + " 5 stone");
        command("fill 3 " + Y + " 2 3 " + (Y + 1) + " 5 dirt");
        command("give @a iron_pickaxe");
        command("give @a iron_shovel");
        context.waitTicks(5);
        run(6000, b("var.set", "v", "A", "x", "3 " + Y + " 2"), b("var.set", "v", "B", "x", "6 " + (Y + 1) + " 5"),
                b("act.area", "a", "A", "b", "B", "n", 0));
        for (int x = 3; x <= 6; x++) {
            for (int z = 2; z <= 5; z++) {
                check(block(x, Y, z).equals("air") && block(x, Y + 1, z).equals("air"), "Rest bei " + x + " " + z);
                check(!block(x, Y - 1, z).equals("air"), "zu tief gegraben bei " + x + " " + z);
            }
        }
        check(left("iron_pickaxe") == 250 - 24 && left("iron_shovel") == 250 - 8,
                "falsches Werkzeug, übrig: Hacke " + left("iron_pickaxe") + ", Schaufel " + left("iron_shovel"));
    }

    private void armor() {
        command("item replace entity @a armor.feet with leather_boots");
        for (String item : List.of("iron_helmet", "diamond_helmet", "leather_chestplate", "iron_boots", "carved_pumpkin", "stone", "shield")) {
            command("give @a " + item);
        }
        command("item replace entity @a inventory.20 with iron_leggings");
        context.waitTicks(5);
        run(400, b("inv.armor"), b("inv.offhand", "item", "shield"));
        context.waitTicks(5);
        String worn = slot(39) + " " + slot(38) + " " + slot(37) + " " + slot(36) + " " + slot(40);
        check(worn.equals("diamond_helmet leather_chestplate iron_leggings iron_boots shield"), "angezogen: " + worn);
        run(200, b("inv.wear", "item", "iron_helmet"));
        context.waitTicks(5);
        check(slot(39).equals("iron_helmet") && count("diamond_helmet") == 1, "Helm: " + slot(39));
        check(count("leather_boots") == 1 && count("carved_pumpkin") == 1, "etwas ist verschwunden");
    }

    private void trading() {
        command("summon villager 0.5 " + Y + " 2.8 {NoAI:1b,Silent:1b,VillagerData:{type:\"minecraft:plains\","
                + "profession:\"minecraft:farmer\",level:2},Offers:{Recipes:["
                + "{buy:{id:\"minecraft:wheat\",count:20},sell:{id:\"minecraft:emerald\",count:1},maxUses:16},"
                + "{buy:{id:\"minecraft:emerald\",count:1},sell:{id:\"minecraft:bread\",count:6},maxUses:3}]}}");
        command("give @a wheat 105");
        context.waitTicks(10);
        start(b("act.usemob", "mob", "villager"), b("ctl.waitmax", "c", b("sen.open"), "n", 3), b("ctl.wait", "n", 0.5),
                b("inv.trade", "n", 1), b("inv.trade", "n", 2), b("inv.close"));
        context.waitFor(mc -> mc.screen != null, 100);
        context.waitTicks(8);
        context.takeScreenshot("spiel_handel");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 600);
        context.waitTicks(5);
        String notice = context.computeOnClient(mc -> BlockMakroClient.engine().notice().text().de());
        check(notice.equals("Fertig."), notice);
        check(count("wheat") == 5 && count("emerald") == 2 && count("bread") == 18,
                "Weizen " + count("wheat") + ", Smaragde " + count("emerald") + ", Brot " + count("bread"));
        check(context.computeOnClient(mc -> mc.screen == null), "Fenster noch offen");
    }

    private void usingItems() {
        command("setblock 0 " + Y + " 2 chest");
        command("give @a potion[potion_contents={potion:\"minecraft:swiftness\"}]");
        command("give @a bow");
        command("give @a arrow 5");
        command("give @a snowball 9");
        context.waitTicks(5);
        String potion = context.computeOnClient(mc -> BlockMakroClient.game().name("potion").de());
        check(potion.equals("Trank"), "Name des Tranks: " + potion);
        run(300, b("move.lookat", "x", 0, "y", Y, "z", 2), b("act.useitem", "item", "potion"));
        check(count("glass_bottle") == 1 && context.computeOnClient(mc -> mc.screen == null), "Trank nicht getrunken");
        run(300, b("move.angle", "yaw", 90, "pitch", 0), b("act.useitem", "item", "bow"), b("act.useitem", "item", "snowball"));
        context.waitTicks(5);
        check(count("arrow") == 4 && count("snowball") == 8, "Pfeile " + count("arrow") + ", Schneebälle " + count("snowball"));
        check(context.computeOnClient(mc -> !mc.options.keyUse.isDown() && !mc.player.isUsingItem()), "Maustaste hängt");
    }

    // ---------------------------------------------------------------- Chat, Zustand, Welt verlassen

    private void chatMessages() {
        project.scripts.clear();
        addScript(b("event.start"), b("act.chat", "text", "Kommando von mir"));
        addScript(b("event.heard", "text", "kommando"), b("var.change", "v", "n", "x", 1));
        addScript(b("event.heard", "text", "echo"), b("var.change", "v", "m", "x", 1), b("act.say", "text", "echo"));
        begin();
        context.waitTicks(30);
        context.runOnClient(mc -> mc.player.connection.sendChat("Kommando selbst getippt"));
        context.waitTicks(30);
        check(value("n") == 0, "reagiert auf eigene Nachrichten: " + value("n"));
        command("say Kommando eins");
        context.waitTicks(30);
        check(value("n") == 1, "nach /say: " + value("n"));
        command("tellraw @a \"Das KOMMANDO zwei\"");
        context.waitTicks(30);
        check(value("n") == 2, "nach einer Systemnachricht: " + value("n"));
        command("tellraw @a \"echo\"");
        context.waitTicks(80);
        check(value("m") == 1, "antwortet auf die eigene Anzeige: " + value("m"));
    }

    private void states() {
        command("fill -2 " + Y + " -2 2 " + (Y + 3) + " 2 stone");
        command("fill -1 " + Y + " -1 1 " + (Y + 2) + " 1 water");
        context.waitTicks(15);
        run(100, b("var.set", "v", "wasser", "x", b("sen.state", "what", "water")), b("var.set", "v", "unter", "x", b("sen.state", "what", "diving")),
                b("var.set", "v", "brennt", "x", b("sen.state", "what", "fire")), b("var.set", "v", "oben", "x", b("sen.dim", "where", "overworld")),
                b("var.set", "v", "nether", "x", b("sen.dim", "where", "the_nether")));
        String got = value("wasser") + " " + value("unter") + " " + value("brennt") + " " + value("oben") + " " + value("nether");
        check(got.equals("1.0 1.0 0.0 1.0 0.0"), "im Wasser: " + got);
        command("fill -2 " + Y + " -2 2 " + (Y + 3) + " 2 air");
        command("effect give @a instant_health 1 10");
        context.waitTicks(10);
        project.scripts.clear();
        addScript(b("event.hurt"), b("var.change", "v", "aua", "x", 1));
        begin();
        context.waitTicks(5);
        command("damage @e[type=player,limit=1] 3");
        context.waitTicks(20);
        check(value("aua") == 1, "Schaden gemeldet: " + value("aua"));
    }

    private void pressingKeys() {
        command("item replace entity @a weapon.mainhand with stick 3");
        context.waitTicks(5);
        run(100, b("act.key", "key", "key.keyboard.f", "n", 0.1), b("act.key", "key", "key.keyboard.5", "n", 0.1), b("ctl.wait", "n", 0.2));
        check(slot(40).equals("stick"), "F tauscht nicht in die zweite Hand: " + slot(40));
        check(selected() == 4, "5 wählt Platz " + selected());
        run(100, b("act.key", "key", "key.keyboard.w", "n", 1));
        double z = context.computeOnClient(mc -> mc.player.getZ());
        check(z > 3.5 && z < 7, "W läuft bis " + z);
        check(context.computeOnClient(mc -> !mc.options.keyUp.isDown()), "W hängt");

        // Fenster auf und mit derselben Taste wieder zu
        start(b("act.key", "key", "key.keyboard.e"), b("ctl.wait", "n", 1), b("act.key", "key", "key.keyboard.e"), b("ctl.wait", "n", 0.5));
        context.waitFor(mc -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen, 40);
        context.waitFor(mc -> mc.screen == null, 60);
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 60);

        // F1 und F5 gehen im Spiel verschiedene Wege
        run(100, b("act.key", "key", "key.keyboard.f1"), b("act.key", "key", "key.keyboard.f5"), b("ctl.wait", "n", 0.2));
        boolean[] seen = context.computeOnClient(mc -> new boolean[] {mc.options.hideGui, mc.options.getCameraType().isFirstPerson()});
        context.runOnClient(mc -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        });
        check(seen[0] && !seen[1], "F1: " + seen[0] + ", F5: " + !seen[1]);

        // Solange jemand im Chat schreibt, wartet die Taste.
        context.getInput().pressKey(o -> o.keyChat);
        context.waitFor(mc -> mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen, 40);
        start(b("act.key", "key", "key.keyboard.3"), b("ctl.wait", "n", 0.2));
        context.waitTicks(30);
        check(running() && selected() == 4, "Taste wirkt schon beim Schreiben");
        context.runOnClient(mc -> mc.setScreen(null));
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 60);
        check(selected() == 2, "3 wählt Platz " + selected());
    }

    private int selected() {
        return context.computeOnClient(mc -> BlockMakroClient.game().slot());
    }

    private String text(String variable) {
        return context.computeOnClient(mc -> Values.str(BlockMakroClient.engine().var(variable)));
    }

    private void windows() {
        command("setblock 0 " + Y + " 1 chest{CustomName:\"Testmenü\"}");
        command("item replace block 0 " + Y + " 1 container.0 with diamond 5");
        command("item replace block 0 " + Y + " 1 container.13 with lime_wool[custom_name=\"Bestätigen\"]");
        command("item replace entity @a inventory.5 with torch 7");
        context.waitTicks(10);
        run(400, b("inv.arrange", "item", "torch", "n", 4), b("inv.open", "where", "front"), b("ctl.wait", "n", 0.3),
                b("var.set", "v", "titel", "x", b("sen.title")),
                b("var.set", "v", "name", "x", b("sen.shown", "what", "name", "n", 14)),
                b("var.set", "v", "anzahl", "x", b("sen.shown", "what", "count", "n", 1)),
                b("inv.click", "how", "shift", "n", 1), b("inv.click", "how", "left", "n", 14), b("inv.click", "how", "left", "n", 1),
                b("var.set", "v", "vorne", "x", b("sen.shown", "what", "id", "n", 1)), b("inv.close"));
        context.waitTicks(5);
        check(slot(3).equals("torch"), "Fackeln nicht auf Platz 4: " + slot(3));
        check(text("titel").equals("Testmenü") && text("name").equals("Bestätigen") && text("anzahl").equals("5"),
                text("titel") + ", " + text("name") + ", " + text("anzahl"));
        check(count("diamond") == 5, "Diamanten: " + count("diamond"));
        check(text("vorne").equals("lime_wool"), "auf Platz 1 liegt " + text("vorne"));
    }

    private void stonecutter() {
        command("setblock 0 " + Y + " 1 stonecutter");
        command("give @a stone 10");
        context.waitTicks(10);
        run(400, b("inv.open", "where", "front"), b("inv.put", "item", "stone", "from", "all"), b("inv.choose", "n", 2),
                b("var.set", "v", "ergebnis", "x", b("sen.shown", "what", "id", "n", 2)), b("inv.click", "how", "shift", "n", 2),
                b("ctl.wait", "n", 0.3), b("inv.close"));
        context.waitTicks(5);
        String made = text("ergebnis");
        check(!made.isEmpty() && !made.equals("stone") && count(made) >= 10 && count("stone") == 0,
                "Ergebnis " + made + ": " + count(made) + ", Stein übrig: " + count("stone"));
    }

    private void enchanting() {
        command("setblock 0 " + Y + " 1 enchanting_table");
        command("xp set @a 30 levels");
        command("give @a diamond_sword");
        command("give @a lapis_lazuli 5");
        context.waitTicks(10);
        run(400, b("inv.open", "where", "front"), b("inv.put", "item", "diamond_sword", "from", "all"),
                b("inv.put", "item", "lapis_lazuli", "from", "all"), b("inv.choose", "n", 1), b("inv.take", "item", "diamond_sword"),
                b("ctl.wait", "n", 0.3), b("inv.close"));
        context.waitTicks(5);
        boolean enchanted = context.computeOnClient(mc -> {
            for (int i = 0; i < 36; i++) {
                if (mc.player.getInventory().getItem(i).isEnchanted()) {
                    return true;
                }
            }
            return false;
        });
        int level = context.computeOnClient(mc -> mc.player.experienceLevel);
        command("xp set @a 0 levels");
        check(enchanted && level == 29 && count("lapis_lazuli") == 4,
                "verzaubert: " + enchanted + ", Level " + level + ", Lapis " + count("lapis_lazuli"));
    }

    private void feeding() {
        for (String at : List.of("3.5 " + Y + " 4.5", "-4.5 " + Y + " 2.5", "-1.5 " + Y + " 6.5")) {
            command("summon cow " + at + " {NoAI:1b,Silent:1b}");
        }
        command("summon sheep 1.5 " + Y + " 2.5 {NoAI:1b,Silent:1b}");
        command("give @a wheat 10");
        context.waitTicks(10);
        start(b("nat.on", "on", "on"), b("act.useall", "item", "wheat", "mob", "cow", "n", 8));
        context.waitFor(mc -> count(mc, "wheat") <= 8, 600);
        context.waitTicks(3);
        context.takeScreenshot("spiel_fuettern");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 1200);
        check(count("wheat") == 7, "Jede Kuh frisst einmal, übrig sind aber " + count("wheat"));
        String notice = context.computeOnClient(mc -> BlockMakroClient.engine().notice().text().de());
        check(notice.equals("Fertig."), notice);
    }

    private static int count(net.minecraft.client.Minecraft mc, String item) {
        return de.blockmakro.core.act.Hands.count(BlockMakroClient.game(), item);
    }

    private Block[] fill(String a, String b, int n, boolean natural) {
        List<Block> out = new ArrayList<>();
        if (natural) {
            out.add(b("nat.on", "on", "on"));
        }
        out.add(b("var.set", "v", "A", "x", a));
        out.add(b("var.set", "v", "B", "x", b));
        out.add(b("act.fill", "a", "A", "b", "B", "item", "cobblestone", "n", n));
        return out.toArray(new Block[0]);
    }

    private void filled(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    check(block(x, y, z).equals("cobblestone"), "Lücke bei " + x + " " + y + " " + z + ": " + block(x, y, z));
                }
            }
        }
    }

    private void filling() {
        command("give @a cobblestone 128");
        command("setblock 3 " + Y + " 3 short_grass");
        command("setblock 4 " + Y + " 3 snow");
        context.waitTicks(5);
        run(3000, fill("2 " + Y + " 2", "5 " + Y + " 5", 1, false));
        filled(2, Y, 2, 5, Y, 5);
        start(fill("-6 " + Y + " 3", "-2 " + Y + " 3", 4, true));
        context.waitFor(mc -> count(mc, "cobblestone") <= 128 - 16 - 13, 3000);
        context.takeScreenshot("spiel_mauer");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 3000);
        filled(-6, Y, 3, -2, Y + 3, 3);
        check(count("cobblestone") == 128 - 16 - 20, "Bruchstein übrig: " + count("cobblestone"));

        // Eine Plattform hoch in der Luft, vom Rand aus
        command("fill 8 " + (Y + 5) + " 10 10 " + (Y + 5) + " 12 stone");
        command("tp @a 9.5 " + (Y + 6) + " 11.5 0 0");
        context.waitTicks(10);
        run(3000, fill("8 " + (Y + 6) + " 13", "10 " + (Y + 6) + " 15", 0, true));
        filled(8, Y + 5, 13, 10, Y + 5, 15);
        check(context.computeOnClient(mc -> mc.player.getY() > Y + 5.9), "hinuntergefallen");
        check(count("cobblestone") == 128 - 16 - 20 - 9, "Bruchstein übrig: " + count("cobblestone"));
    }

    private void sugarCane() {
        command("setblock 2 " + (Y - 1) + " 3 sand");
        command("setblock 3 " + (Y - 1) + " 3 water");
        for (int y = 0; y < 3; y++) {
            command("setblock 2 " + (Y + y) + " 3 sugar_cane");
        }
        command("setblock -3 " + Y + " 2 melon");
        command("setblock -3 " + Y + " 4 pumpkin");
        context.waitTicks(10);
        run(3000, b("act.harvest", "n", 6));
        check(block(2, Y, 3).equals("sugar_cane") && block(2, Y + 1, 3).equals("air") && block(2, Y + 2, 3).equals("air"),
                "Zuckerrohr: " + block(2, Y, 3) + ", " + block(2, Y + 1, 3) + ", " + block(2, Y + 2, 3));
        check(block(-3, Y, 2).equals("air") && block(-3, Y, 4).equals("air"), "Melone oder Kürbis steht noch");
        check(count("melon_slice") >= 3 && count("pumpkin") == 1 && count("sugar_cane") >= 1,
                "Melone " + count("melon_slice") + ", Kürbis " + count("pumpkin") + ", Zuckerrohr " + count("sugar_cane"));
    }

    private void buildingIntoGrass() {
        command("fill -3 " + Y + " -3 3 " + Y + " 3 short_grass");
        command("setblock 1 " + Y + " 0 snow");
        command("setblock -1 " + Y + " 0 fern");
        command("give @a cobblestone 10");
        command("give @a torch 3");
        context.waitTicks(10);
        run(300, b("act.place", "item", "cobblestone", "where", "front"), b("act.place", "item", "cobblestone", "where", "left"),
                b("act.place", "item", "cobblestone", "where", "right"), b("act.place", "item", "torch", "where", "back"));
        check(block(0, Y, 1).equals("cobblestone") && block(1, Y, 0).equals("cobblestone") && block(-1, Y, 0).equals("cobblestone"),
                "vorne " + block(0, Y, 1) + ", links " + block(1, Y, 0) + ", rechts " + block(-1, Y, 0));
        check(block(0, Y, -1).equals("torch"), "hinten " + block(0, Y, -1));
    }

    private void leaving() {
        world = context.worldBuilder().create();
        world.getClientWorld().waitForChunksDownload();
        project = new Project("Test");
        start(b("move.keep", "dir", "forward", "on", "on"), b("ctl.wait", "n", 0.5), b("ctl.leave"));
        context.waitFor(mc -> mc.level == null && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen, 1200);
        String notice = context.computeOnClient(mc -> BlockMakroClient.engine().state() + " " + BlockMakroClient.engine().notice().text().de());
        check(notice.equals("IDLE Das Makro hat die Welt verlassen."), notice);
        check(context.computeOnClient(mc -> !mc.options.keyUp.isDown()), "Lauftaste hängt");
    }

    // ---------------------------------------------------------------- neue Beispiele

    private void example(String title) {
        Examples.Example e = Examples.ALL.stream().filter(x -> x.title().de().equals(title)).findFirst().orElseThrow();
        context.runOnClient(mc -> BlockMakroClient.engine().start(e.create(Lang.DE)));
    }

    private void exampleSideways() {
        for (int x : new int[] {-1, 9}) {
            command("fill " + x + " " + Y + " 0 " + x + " " + (Y + 1) + " 0 stone");
        }
        command("fill -1 " + (Y - 1) + " 1 9 " + (Y - 1) + " 1 farmland[moisture=7]");
        command("fill 0 " + Y + " 1 8 " + Y + " 1 wheat[age=7]");
        command("setblock 4 " + Y + " 1 wheat[age=2]");
        command("tp @a 0.5 " + Y + " 0.5 0 45");
        context.waitTicks(10);
        example("Seitwärts ernten");
        context.waitTicks(25);
        context.takeScreenshot("beispiel_seitwaerts");
        waitForBlock(8, Y, 1, "air", 200);
        for (int x = 0; x <= 8; x++) {
            check(block(x, Y, 1).equals(x == 4 ? "wheat" : "air"), "Pflanze " + x + ": " + block(x, Y, 1));
        }
        command("setblock 1 " + Y + " 1 wheat[age=7]");
        waitForBlock(1, Y, 1, "air", 300);
        command("setblock 7 " + Y + " 1 wheat[age=7]");
        waitForBlock(7, Y, 1, "air", 300);
        check(running(), "läuft nicht mehr");
        // Vieles fällt hinter die Reihe, so wie bei einem Spieler auch.
        check(count("wheat") + count("wheat_seeds") >= 1, "gar nichts aufgehoben");
    }

    private void exampleAngler() {
        command("item replace entity @a hotbar.0 with fishing_rod[damage=59,enchantments={lure:3}]");
        pond();
        try {
            context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            example("Angler");
            context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 4000);
            String notice = context.computeOnClient(mc -> BlockMakroClient.engine().notice().text().de());
            check(notice.equals("Fertig."), notice);
            check(left("fishing_rod") == 3, "Angel hat noch " + left("fishing_rod"));
        } finally {
            refill();
        }
    }

    private void exampleMonsterFarm() {
        command("give @a bread 8");
        command("item replace entity @a inventory.3 with diamond_sword");
        hungry(12);
        for (int i = -1; i <= 1; i++) {
            command("summon husk " + (0.5 + i * 0.9) + " " + Y + " 2.6 {NoAI:1b,Silent:1b,PersistenceRequired:1b}");
        }
        context.waitTicks(5);
        example("Monsterfarm");
        context.waitTicks(15);
        context.takeScreenshot("beispiel_monsterfarm");
        context.waitFor(mc -> clear() && mc.player.getFoodData().getFoodLevel() >= 14, 900);
        context.waitTicks(20);
        check(running(), "läuft nicht mehr");
        check(held().equals("diamond_sword"), "in der Hand: " + held());
        command("damage @e[type=player,limit=1] 14");
        context.waitFor(mc -> BlockMakroClient.engine().state() == Engine.State.IDLE, 60);
        String notice = context.computeOnClient(mc -> BlockMakroClient.engine().notice().text().de());
        check(notice.equals("Vom Skript gestoppt."), notice);
    }

    private void exampleToggleKeys() {
        command("fill -1 " + Y + " 8 1 " + (Y + 2) + " 8 dirt");
        example("Umschalten per Taste");
        context.waitTicks(5);
        context.getInput().holdKeyFor(GLFW.GLFW_KEY_V, 3);
        context.getInput().holdKeyFor(GLFW.GLFW_KEY_R, 3);
        context.waitFor(mc -> mc.player.getZ() > 5, 100);
        check(running(), "läuft nicht mehr");
        // Der Block vor den Augen verschwindet, der vor den Füßen hält die Figur auf.
        waitForBlock(0, Y + 1, 8, "air", 200);
        context.getInput().holdKeyFor(GLFW.GLFW_KEY_R, 3);
        context.waitTicks(10);
        check(context.computeOnClient(mc -> !mc.options.keyUp.isDown()), "läuft trotz zweitem Druck weiter");
        check(running(), "wartet nicht auf die nächste Taste");
    }

    private void examplePit() {
        command("give @a iron_shovel");
        context.waitTicks(5);
        try {
            example("Grube ausheben");
            context.waitTicks(3);
            context.getInput().holdKeyFor(GLFW.GLFW_KEY_B, 3);
            context.waitTicks(3);
            command("tp @a 3.5 " + Y + " 2.5 0 0");
            context.waitTicks(10);
            context.getInput().holdKeyFor(GLFW.GLFW_KEY_N, 3);
            context.waitTicks(3);
            context.getInput().holdKeyFor(GLFW.GLFW_KEY_M, 3);
            context.waitTicks(3);
            check(context.computeOnClient(mc -> BlockMakroClient.engine().running()) == 1, "Taste M gräbt nicht");
            context.waitFor(mc -> BlockMakroClient.engine().running() == 0, 6000);
            check(running(), "Meldung: " + context.computeOnClient(mc -> String.valueOf(BlockMakroClient.engine().notice())));
            for (int x = 0; x <= 3; x++) {
                for (int z = 0; z <= 2; z++) {
                    for (int y = Y - 3; y < Y; y++) {
                        check(block(x, y, z).equals("air"), "Rest bei " + x + " " + y + " " + z);
                    }
                }
            }
            check(block(4, Y - 1, 0).equals("grass_block") && block(0, Y - 4, 0).equals("bedrock"), "zu viel gegraben");
            context.takeScreenshot("beispiel_grube");
        } finally {
            refill();
        }
    }
}
