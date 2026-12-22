package de.blockmakro.core.lib;

import static de.blockmakro.core.model.Category.ACTION;
import static de.blockmakro.core.model.Category.CONTROL;
import static de.blockmakro.core.model.Category.EVENTS;
import static de.blockmakro.core.model.Category.INVENTORY;
import static de.blockmakro.core.model.Category.LISTS;
import static de.blockmakro.core.model.Category.MATH;
import static de.blockmakro.core.model.Category.MOVE;
import static de.blockmakro.core.model.Category.OWN;
import static de.blockmakro.core.model.Category.SENSE;
import static de.blockmakro.core.model.Category.VARS;
import static de.blockmakro.core.model.Shape.BOOLEAN;
import static de.blockmakro.core.model.Shape.CAP;
import static de.blockmakro.core.model.Shape.HAT;
import static de.blockmakro.core.model.Shape.REPORTER;
import static de.blockmakro.core.model.Shape.STACK;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.Values;
import de.blockmakro.core.act.Dig;
import de.blockmakro.core.act.GoTo;
import de.blockmakro.core.act.Hands;
import de.blockmakro.core.act.Steady;
import de.blockmakro.core.act.Store;
import de.blockmakro.core.act.Use;
import de.blockmakro.core.act.View;
import de.blockmakro.core.act.Walk;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.game.Wear;
import de.blockmakro.core.model.BlockDef;
import de.blockmakro.core.model.Category;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.InputDef.Kind;
import de.blockmakro.core.model.InputDef.Opt;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.Shape;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Flow;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Script;
import de.blockmakro.core.run.Task;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Alle Blöcke der Mod an einem Ort. Ein neuer Block besteht nur aus einem Eintrag hier:
 * Beschriftung, Eingaben, Hilfe und Verhalten.
 */
public final class Library {
    private static final Map<String, BlockDef> ALL = new LinkedHashMap<>();
    private static final int MAX_LIST = 10000;

    private static final List<Opt> WAYS = opts("forward", "vorwärts", "forward", "back", "rückwärts", "backward",
            "left", "nach links", "left", "right", "nach rechts", "right");
    private static final List<Opt> TURNS = opts("right", "rechts", "right", "left", "links", "left",
            "up", "oben", "up", "down", "unten", "down");
    private static final List<Opt> VIEWS = opts("north", "Norden", "north", "east", "Osten", "east",
            "south", "Süden", "south", "west", "Westen", "west", "up", "oben", "up", "down", "unten", "down",
            "ahead", "geradeaus", "straight ahead");
    private static final List<Opt> COMPASS = VIEWS.subList(0, 4);
    private static final List<Opt> SPOTS = opts("target", "im Fadenkreuz", "at crosshair",
            "front_up", "vorne oben", "front top", "front", "vorne", "in front", "front_down", "vorne unten", "front below",
            "up", "über mir", "above me", "down", "unter mir", "below me", "left", "links", "left",
            "right", "rechts", "right", "back", "hinter mir", "behind me", "feet", "an den Füßen", "at my feet");
    private static final List<Opt> ON = opts("on", "an", "on", "off", "aus", "off", "toggle", "umschalten", "toggle");
    private static final List<Opt> GEAR = opts("hand", "in der Hand", "in hand",
            "offhand", "in der zweiten Hand", "in off hand", "head", "des Helms", "of helmet",
            "chest", "des Harnischs", "of chestplate", "legs", "des Beinschutzes", "of leggings",
            "feet", "der Stiefel", "of boots", "armor", "der schwächsten Rüstung", "of weakest armor");

    static {
        events();
        movement();
        actions();
        inventory();
        control();
        sensors();
        math();
        variables();
        lists();
        own();
    }

    private Library() {
    }

    public static BlockDef find(String op) {
        return ALL.get(op);
    }

    public static BlockDef get(String op) {
        BlockDef d = ALL.get(op);
        if (d == null) {
            throw new IllegalArgumentException("Unbekannter Block: " + op);
        }
        return d;
    }

    public static Collection<BlockDef> all() {
        return ALL.values();
    }

    // ---------------------------------------------------------------- Ereignisse

    private static void events() {
        def("event.start", EVENTS, HAT, "wenn Makro startet", "when macro starts").easy()
                .help("Hier beginnt dein Makro, wenn du auf Start klickst.", "Your macro begins here when you click Start.")
                .hat();
        def("event.key", EVENTS, HAT, "wenn Taste {key} gedrückt wird", "when key {key} is pressed").easy()
                .in("key", Kind.KEY, "key.keyboard.r")
                .help("Startet das Skript bei einem Tastendruck. Das Makro muss dafür laufen.",
                        "Runs the script when you press a key. The macro must be running.")
                .hat();
        def("event.chat", EVENTS, HAT, "wenn ich {text} in den Chat schreibe", "when I type {text} in chat")
                .in("text", Kind.TEXT, ".los")
                .help("Startet bei deiner eigenen Chatnachricht. Sie wird nicht an andere gesendet.",
                        "Runs when you type this yourself. The message is not sent to others.")
                .hat();
        def("event.health", EVENTS, HAT, "wenn Leben unter {n} fällt", "when health drops below {n}")
                .in("n", Kind.NUM, "10")
                .help("20 sind volle zehn Herzen. Gut, um rechtzeitig zu essen oder zu stoppen.",
                        "20 means ten full hearts. Useful for eating or stopping in time.")
                .hat();
        def("event.worn", EVENTS, HAT, "wenn Haltbarkeit {what} unter {n} % fällt", "when durability {what} drops below {n} %")
                .menu("what", GEAR).in("n", Kind.NUM, "10")
                .help("Startet, kurz bevor Werkzeug oder Rüstung kaputtgeht. Gut, um rechtzeitig zu wechseln oder zu stoppen.",
                        "Runs shortly before a tool or armor breaks. Useful for swapping or stopping in time.")
                .hat();
        def("event.full", EVENTS, HAT, "wenn Inventar voll wird", "when inventory gets full")
                .help("Startet, sobald kein Platz im Inventar mehr frei ist.", "Runs as soon as no inventory slot is free.")
                .hat();
        def("event.timer", EVENTS, HAT, "alle {n} Sekunden", "every {n} seconds")
                .in("n", Kind.NUM, "60")
                .help("Startet immer wieder nach dieser Zeit.", "Runs again and again after this time.")
                .hat();
        def("event.when", EVENTS, HAT, "wenn {c} wahr wird", "when {c} becomes true")
                .in("c", Kind.BOOL, "")
                .help("Startet in dem Moment, in dem die Bedingung wahr wird.", "Runs at the moment the condition becomes true.")
                .hat();
        def("event.message", EVENTS, HAT, "wenn ich {msg} empfange", "when I receive {msg}")
                .in("msg", Kind.MSG, "Nachricht1")
                .help("Startet, wenn ein anderes Skript diese Nachricht sendet.", "Runs when another script sends this message.")
                .hat();
        def("event.send", EVENTS, STACK, "sende {msg} an alle Skripte", "send {msg} to all scripts")
                .in("msg", Kind.MSG, "Nachricht1")
                .help("Weckt alle Skripte, die auf diese Nachricht warten.", "Wakes every script that waits for this message.")
                .run(c -> {
                    c.engine.send(c.menu("msg"));
                    return Flow.NEXT;
                });
        def("event.sendwait", EVENTS, STACK, "sende {msg} und warte", "send {msg} and wait")
                .in("msg", Kind.MSG, "Nachricht1")
                .help("Sendet die Nachricht und wartet, bis die geweckten Skripte fertig sind.",
                        "Sends the message and waits until the scripts it woke are done.")
                .run(c -> {
                    List<Script> started = c.engine.send(c.menu("msg"));
                    return c.task(x -> started.stream().allMatch(Engine::finished));
                });
    }

    // ---------------------------------------------------------------- Bewegung

    private static void movement() {
        def("move.walk", MOVE, STACK, "gehe {dir} {n} Blöcke", "walk {dir} {n} blocks").easy()
                .menu("dir", WAYS).in("n", Kind.NUM, "1")
                .help("Läuft so viele Blöcke weit und bleibt in der Blockmitte stehen. Vor einer Wand hört die Figur auf.",
                        "Walks this many blocks and stops in the middle of a block. Stops early at a wall.")
                .run(c -> c.task(Walk.blocks(c.menu("dir"), c.num("n"))));
        def("move.turn", MOVE, STACK, "drehe dich nach {dir} um {n} Grad", "turn {dir} by {n} degrees").easy()
                .menu("dir", TURNS).in("n", Kind.NUM, "90")
                .help("90 Grad sind eine Vierteldrehung, 180 Grad einmal umdrehen.",
                        "90 degrees is a quarter turn, 180 degrees turns you around.")
                .run(c -> {
                    double n = c.num("n");
                    return c.task(switch (c.menu("dir")) {
                        case "left" -> Walk.turnBy(-n, 0);
                        case "up" -> Walk.turnBy(0, -n);
                        case "down" -> Walk.turnBy(0, n);
                        default -> Walk.turnBy(n, 0);
                    });
                });
        def("move.face", MOVE, STACK, "schaue nach {dir}", "look {dir}").easy()
                .menu("dir", VIEWS)
                .help("Dreht dich genau in diese Richtung. Danach läufst du schön gerade.",
                        "Turns you exactly in this direction, so you walk straight afterwards.")
                .run(c -> {
                    float yaw = c.game.yaw();
                    return c.task(switch (c.menu("dir")) {
                        case "up" -> Walk.turn(yaw, -90);
                        case "down" -> Walk.turn(yaw, 90);
                        case "ahead" -> Walk.turn(yaw, 0);
                        default -> Walk.turn(View.facingIndex(c.menu("dir")) * 90, 0);
                    });
                });
        def("move.jump", MOVE, STACK, "springe", "jump").easy()
                .help("Springt einmal hoch. Der nächste Block startet am höchsten Punkt.",
                        "Jumps once. The next block starts at the highest point.")
                .run(c -> c.task(Walk.jump()));
        def("move.goto", MOVE, STACK, "laufe zu x {x} y {y} z {z}", "go to x {x} y {y} z {z}")
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Sucht selbst einen Weg um Hindernisse herum. Deine Position zeigt F3 oder „meine Position“.",
                        "Finds its own way around obstacles. F3 or “my position” shows where you are.")
                .run(c -> c.task(GoTo.position(c.integer("x"), c.integer("y"), c.integer("z"))));
        def("move.tonear", MOVE, STACK, "laufe zum nächsten Block {block} im Umkreis {n}",
                "go to the nearest block {block} within {n}")
                .in("block", Kind.BLOCK, "#logs").in("n", Kind.NUM, "16")
                .help("Läuft so nah heran, dass du den Block erreichst, und schaut ihn an. Höchstens 32 Blöcke weit.",
                        "Walks close enough to reach the block and looks at it. At most 32 blocks away.")
                .run(c -> c.task(GoTo.block(c.id("block"), c.num("n"), false)));
        def("move.tomob", MOVE, STACK, "laufe zu {mob} im Umkreis {n}", "go to {mob} within {n}")
                .in("mob", Kind.MOB, "#item").in("n", Kind.NUM, "8")
                .help("Läuft zum nächsten Mob oder sammelt das nächste Item vom Boden ein. Unerreichbare werden übersprungen.",
                        "Walks to the nearest mob or picks up the nearest item. Skips those that are out of reach.")
                .run(c -> c.task(GoTo.mob(c.menu("mob"), c.num("n"))));
        def("move.center", MOVE, STACK, "stelle dich in die Blockmitte", "stand in the middle of the block")
                .help("Rückt die Figur genau in die Mitte des Blocks.", "Moves you exactly to the middle of the block.")
                .run(c -> c.task(Walk.center()));
        def("move.seconds", MOVE, STACK, "gehe {dir} für {n} Sekunden", "walk {dir} for {n} seconds")
                .menu("dir", WAYS).in("n", Kind.NUM, "2")
                .help("Hält die Lauftaste so lange gedrückt.", "Holds the walking key for this long.")
                .run(c -> c.task(Walk.seconds(c.menu("dir"), c.num("n"))));
        def("move.keep", MOVE, STACK, "gehe dauerhaft {dir}", "keep walking {dir}")
                .menu("dir", WAYS)
                .help("Läuft los, während die nächsten Blöcke schon arbeiten. „bleib stehen“ beendet es.",
                        "Starts walking while the next blocks already work. “stop walking” ends it.")
                .run(c -> {
                    c.engine.latch(Walk.key(c.menu("dir")), true);
                    return Flow.NEXT;
                });
        def("move.halt", MOVE, STACK, "bleib stehen", "stop walking")
                .help("Lässt alle dauerhaft gehaltenen Lauftasten los.", "Releases all walking keys that are being held.")
                .run(c -> {
                    for (GameApi.Key k : List.of(GameApi.Key.FORWARD, GameApi.Key.BACK, GameApi.Key.LEFT, GameApi.Key.RIGHT)) {
                        c.engine.latch(k, false);
                    }
                    return Flow.NEXT;
                });
        def("move.sneak", MOVE, STACK, "schleichen {on}", "sneak {on}")
                .menu("on", ON)
                .help("Schleichend fällst du nicht von Kanten.", "While sneaking you do not fall off edges.")
                .run(c -> {
                    c.engine.latch(GameApi.Key.SNEAK, switched(c, c.engine.latched(GameApi.Key.SNEAK)));
                    return Flow.NEXT;
                });
        def("move.sprint", MOVE, STACK, "sprinten {on}", "sprint {on}")
                .menu("on", ON)
                .help("Läuft schneller, braucht aber mehr Hunger.", "Runs faster but makes you hungry sooner.")
                .run(c -> {
                    c.engine.latch(GameApi.Key.SPRINT, switched(c, c.engine.latched(GameApi.Key.SPRINT)));
                    return Flow.NEXT;
                });
        def("move.lookat", MOVE, STACK, "schaue auf x {x} y {y} z {z}", "look at x {x} y {y} z {z}")
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Schaut genau auf die Mitte dieses Blocks.", "Looks exactly at the middle of this block.")
                .run(c -> c.task(Walk.lookAt(c.integer("x") + 0.5, c.integer("y") + 0.5, c.integer("z") + 0.5)));
        def("move.lookmob", MOVE, STACK, "schaue zu {mob} im Umkreis {n}", "look at {mob} within {n}")
                .in("mob", Kind.MOB, "#mob").in("n", Kind.NUM, "8")
                .help("Dreht dich zum nächsten passenden Mob.", "Turns you to the nearest matching mob.")
                .run(c -> c.task(Use.mob(c.menu("mob"), c.num("n"), false)));
        def("move.angle", MOVE, STACK, "setze Blick auf Drehung {yaw} Neigung {pitch}", "set view to yaw {yaw} pitch {pitch}")
                .in("yaw", Kind.NUM, "0").in("pitch", Kind.NUM, "0")
                .help("Drehung: 0 Süden, 90 Westen, 180 Norden, -90 Osten. Neigung: -90 oben, 90 unten.",
                        "Yaw: 0 south, 90 west, 180 north, -90 east. Pitch: -90 up, 90 down.")
                .run(c -> c.task(Walk.turn(c.num("yaw"), c.num("pitch"))));
    }

    /** Neuer Zustand nach "an", "aus" oder "umschalten". */
    private static boolean switched(Ctx c, boolean now) {
        return switch (c.menu("on")) {
            case "off" -> false;
            case "toggle" -> !now;
            default -> true;
        };
    }

    // ---------------------------------------------------------------- Aktionen

    /** Handgriff, nach dem Blick und beim Dauerabbau auch das Werkzeug wieder stimmen. */
    private static Flow hands(Ctx c, String where, Task task) {
        boolean mining = c.engine.keepsMining();
        return c.task(mining || !where.equals("target") ? new Steady(c.game, mining, task) : task);
    }

    private static void actions() {
        def("act.mine", ACTION, STACK, "baue den Block {where} ab", "mine the block {where}").easy()
                .menu("where", SPOTS, "front")
                .help("Schaut den Block an, baut ihn ganz ab und schaut wieder geradeaus. Ist dort nichts, geht es gleich weiter.",
                        "Looks at the block, mines it completely and looks ahead again. If there is nothing, it continues at once.")
                .run(c -> hands(c, c.menu("where"), new Dig(c.menu("where"))));
        def("act.keepmine", ACTION, STACK, "Dauerabbau {on} für {block}", "keep mining {on} for {block}").easy()
                .menu("on", ON).any("block", Kind.BLOCK)
                .help("Toggle Mine: Hält die linke Maustaste. Was im Fadenkreuz ist, wird abgebaut, während andere Blöcke weiterlaufen. "
                        + "Bleibt an, bis du es ausschaltest oder das Makro stoppst.",
                        "Toggle mine: holds the left mouse button. Whatever is at the crosshair gets mined while other blocks keep running. "
                        + "Stays on until you turn it off or stop the macro.")
                .run(c -> {
                    c.engine.keepMining(switched(c, c.engine.keepsMining()) ? c.id("block") : null, c.block);
                    return Flow.NEXT;
                });
        def("act.minenear", ACTION, STACK, "baue nächsten Block {block} im Umkreis {n} ab",
                "mine the nearest block {block} within {n}").easy()
                .in("block", Kind.BLOCK, "#logs").in("n", Kind.NUM, "16")
                .help("Läuft zum nächsten passenden Block und baut ihn ab. Gibt es keinen, hält das Makro an.",
                        "Walks to the nearest matching block and mines it. If there is none, the macro stops.")
                .run(c -> c.task(GoTo.block(c.id("block"), c.num("n"), true)));
        def("act.collect", ACTION, STACK, "sammle Items im Umkreis {n} ein", "pick up items within {n}").easy()
                .in("n", Kind.NUM, "8")
                .help("Läuft zu allen Items am Boden, das nächste zuerst. Was du nicht erreichen kannst, bleibt liegen.",
                        "Walks to every item on the ground, nearest first. Items out of reach are left alone.")
                .run(c -> c.task(GoTo.collect(c.num("n"), Integer.MAX_VALUE)));
        def("act.minexyz", ACTION, STACK, "baue den Block bei x {x} y {y} z {z} ab", "mine the block at x {x} y {y} z {z}")
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Baut genau diesen Block ab. Er muss in Reichweite sein.", "Mines exactly this block. It must be within reach.")
                .run(c -> hands(c, "target", new Dig(c.integer("x"), c.integer("y"), c.integer("z"))));
        def("act.place", ACTION, STACK, "platziere {item} {where}", "place {item} {where}").easy()
                .in("item", Kind.ITEM, "cobblestone").menu("where", SPOTS, "front")
                .help("Nimmt das Item in die Hand und setzt es dorthin. Pflanzt auch Samen.",
                        "Takes the item and places it there. Also plants seeds.")
                .run(c -> hands(c, c.menu("where"), Use.place(c.id("item"), c.menu("where"))));
        def("act.use", ACTION, STACK, "klicke rechts auf Block {where}", "right-click the block {where}")
                .menu("where", SPOTS)
                .help("Ein Rechtsklick, zum Beispiel für Türen, Hebel oder Knochenmehl.",
                        "One right-click, for example for doors, levers or bone meal.")
                .run(c -> hands(c, c.menu("where"), Use.click(c.menu("where"))));
        def("act.hold", ACTION, STACK, "halte Rechtsklick {n} Sekunden", "hold right-click for {n} seconds")
                .in("n", Kind.NUM, "1")
                .help("Hält die rechte Maustaste, zum Beispiel um einen Bogen zu spannen.",
                        "Holds the right mouse button, for example to draw a bow.")
                .run(c -> c.task(Use.holdFor(c.num("n"))));
        def("act.hit", ACTION, STACK, "schlage zu", "attack")
                .help("Ein Linksklick, sobald deine Waffe wieder ausgeholt ist.", "One left-click as soon as your weapon is ready.")
                .run(c -> c.task(Use.hit()));
        def("act.hitmob", ACTION, STACK, "greife {mob} in Reichweite an", "attack {mob} within reach")
                .in("mob", Kind.MOB, "#hostile")
                .help("Dreht dich zum nächsten passenden Mob und schlägt einmal zu. Spieler werden nie angegriffen.",
                        "Turns to the nearest matching mob and hits once. Players are never attacked.")
                .run(c -> hands(c, "target", Use.mob(c.menu("mob"), 4, true)));
        def("act.eat", ACTION, STACK, "iss etwas", "eat something").easy()
                .help("Sucht Essen im Inventar und isst es. Bei vollem Hungerbalken passiert nichts.",
                        "Finds food in your inventory and eats it. Does nothing when you are full.")
                .run(c -> hands(c, "target", Use.eat()));
        def("act.say", ACTION, STACK, "zeige mir {text}", "show me {text}").easy()
                .in("text", Kind.TEXT, "Hallo!")
                .help("Zeigt den Text nur dir selbst im Chat. Gut, um Werte zu prüfen.",
                        "Shows the text in chat only to you. Useful for checking values.")
                .run(c -> {
                    c.game.say(c.str("text"));
                    return Flow.NEXT;
                });
        def("act.chat", ACTION, STACK, "sende {text} in den Chat", "send {text} to chat")
                .in("text", Kind.TEXT, "/time set day")
                .help("Schreibt für alle sichtbar in den Chat. Mit / am Anfang wird es ein Befehl.",
                        "Writes to the chat for everyone to see. A / at the start makes it a command.")
                .run(c -> {
                    String text = c.str("text").trim();
                    if (!text.isEmpty()) {
                        c.game.chat(text.length() > 250 ? text.substring(0, 250) : text);
                    }
                    return c.task(Walk.pause(0.5)); // schützt vor Spam in einer Schleife
                });
        def("act.sound", ACTION, STACK, "spiele einen Ton", "play a sound")
                .help("Ein kurzer Ton, zum Beispiel wenn das Makro fertig ist.", "A short sound, for example when the macro is done.")
                .run(c -> {
                    c.game.sound();
                    return Flow.NEXT;
                });
    }

    // ---------------------------------------------------------------- Inventar

    private static void inventory() {
        def("inv.hold", INVENTORY, STACK, "nimm {item} in die Hand", "hold {item}").easy()
                .in("item", Kind.ITEM, "torch")
                .help("Sucht das Item im ganzen Inventar und nimmt es in die Hand.",
                        "Finds the item anywhere in your inventory and holds it.")
                .run(c -> {
                    String id = c.id("item");
                    return c.task(x -> Hands.holdItem(x.game, id));
                });
        def("inv.tool", INVENTORY, STACK, "nimm bestes Werkzeug für Block {where}", "hold the best tool for the block {where}").easy()
                .menu("where", SPOTS, "front")
                .help("Vergleicht alle Werkzeuge im Inventar. Fast kaputte werden geschont.",
                        "Compares all tools in your inventory. Tools about to break are spared.")
                .run(c -> {
                    String where = c.menu("where");
                    return c.task(x -> {
                        int[] p = View.spot(x.game, where);
                        return p == null || x.game.block(p[0], p[1], p[2]).empty()
                                || Hands.hold(x.game, Hands.bestTool(x.game, p));
                    });
                });
        def("inv.weapon", INVENTORY, STACK, "nimm die beste Waffe", "hold the best weapon")
                .help("Nimmt Schwert, Axt oder was sonst am meisten Schaden macht. Fast kaputte Waffen werden geschont.",
                        "Takes the sword, axe or whatever deals the most damage. Weapons about to break are spared.")
                .run(c -> c.task(x -> Hands.hold(x.game, Hands.bestWeapon(x.game))));
        def("inv.good", INVENTORY, STACK, "nimm {item} mit mindestens {n} % Haltbarkeit",
                "hold {item} with at least {n} % durability")
                .in("item", Kind.ITEM, "#pickaxes").in("n", Kind.NUM, "10")
                .help("Behält, was du in der Hand hast, wenn es noch gut genug ist. Sonst sucht es das nächste im Inventar. "
                        + "Gibt es keines mehr, hält das Makro an.",
                        "Keeps what you hold if it is still good enough. Otherwise finds the next one in your inventory. "
                        + "If there is none left, the macro stops.")
                .run(c -> {
                    String id = c.id("item");
                    double n = c.num("n");
                    return c.task(x -> Hands.holdGood(x.game, id, n));
                });
        def("inv.slot", INVENTORY, STACK, "wähle Platz {n} der Schnellleiste", "select hotbar slot {n}")
                .in("n", Kind.NUM, "1")
                .help("Plätze 1 bis 9, wie die Zifferntasten.", "Slots 1 to 9, like the number keys.")
                .run(c -> {
                    c.game.slot(Math.max(1, Math.min(9, c.integer("n"))) - 1);
                    return Flow.NEXT;
                });
        def("inv.open", INVENTORY, STACK, "öffne Behälter {where}", "open the container {where}")
                .menu("where", SPOTS)
                .help("Öffnet eine Truhe, ein Fass, einen Ofen oder eine Werkbank und wartet, bis das Fenster da ist.",
                        "Opens a chest, barrel, furnace or crafting table and waits for its window.")
                .run(c -> hands(c, "target", Store.open(c.menu("where"))));
        def("inv.put", INVENTORY, STACK, "lege {item} aus {from} in den Behälter", "put {item} from {from} into the container")
                .any("item").menu("from", opts("pack", "dem Rucksack", "backpack", "all", "Rucksack und Schnellleiste",
                        "backpack and hotbar"))
                .help("Räumt Items in den offenen Behälter. Die Schnellleiste bleibt dabei normalerweise unberührt.",
                        "Moves items into the open container. The hotbar is normally left alone.")
                .run(c -> c.task(Store.move(c.id("item"), false, c.menu("from").equals("all"))));
        def("inv.take", INVENTORY, STACK, "nimm {item} aus dem Behälter", "take {item} out of the container")
                .any("item")
                .help("Holt Items aus dem offenen Behälter in dein Inventar.", "Moves items from the open container to your inventory.")
                .run(c -> c.task(Store.move(c.id("item"), true, false)));
        def("inv.close", INVENTORY, STACK, "schließe den Behälter", "close the container")
                .help("Schließt Truhe oder Werkbank wieder.", "Closes the chest or crafting table again.")
                .run(c -> c.task(Store.close()));
        def("inv.craft", INVENTORY, STACK, "stelle {n} {item} her", "craft {n} {item}")
                .in("n", Kind.NUM, "4").in("item", Kind.ITEM, "stick")
                .help("Nutzt das Rezeptbuch. Rezepte größer als 2 x 2 brauchen eine offene Werkbank.",
                        "Uses the recipe book. Recipes larger than 2 x 2 need an open crafting table.")
                .run(c -> c.task(Store.craft(c.integer("n"), c.id("item"))));
        def("inv.drop", INVENTORY, STACK, "wirf {n} {item} weg", "drop {n} {item}")
                .in("n", Kind.NUM, "64").in("item", Kind.ITEM, "dirt")
                .help("Wirft höchstens so viele Items weg.", "Drops at most this many items.")
                .run(c -> c.task(Store.drop(c.integer("n"), c.id("item"))));
    }

    // ---------------------------------------------------------------- Steuerung

    private static void control() {
        def("ctl.wait", CONTROL, STACK, "warte {n} Sekunden", "wait {n} seconds").easy()
                .in("n", Kind.NUM, "1")
                .help("Macht eine Pause. Auch 0,5 geht.", "Pauses. 0.5 works too.")
                .run(c -> c.task(Walk.pause(c.num("n"))));
        def("ctl.repeat", CONTROL, STACK, "wiederhole {n} mal", "repeat {n} times").easy()
                .in("n", Kind.NUM, "10").loop()
                .help("Führt die Blöcke darin so oft aus.", "Runs the blocks inside this many times.")
                .run(c -> {
                    if (!c.memo.visited) {
                        c.memo.limit = Math.round(c.num("n"));
                    }
                    return c.memo.count++ < c.memo.limit ? Flow.BRANCH_0 : Flow.NEXT;
                });
        def("ctl.forever", CONTROL, CAP, "wiederhole dauerhaft", "repeat forever").easy().loop()
                .help("Wiederholt ohne Ende, bis du stoppst oder die Schleife abbrichst.",
                        "Repeats without end until you stop it or break out of the loop.")
                .run(c -> Flow.BRANCH_0);
        def("ctl.while", CONTROL, STACK, "solange {c} wiederhole", "while {c} repeat").easy()
                .in("c", Kind.BOOL, "").loop()
                .help("Prüft vor jedem Durchlauf die Bedingung. Ist sie falsch, geht es darunter weiter.",
                        "Checks the condition before every round. If it is false, the macro continues below.")
                .run(c -> c.bool("c") ? Flow.BRANCH_0 : Flow.NEXT);
        def("ctl.until", CONTROL, STACK, "wiederhole, bis {c}", "repeat until {c}")
                .in("c", Kind.BOOL, "").loop()
                .help("Wiederholt, bis die Bedingung wahr ist. Das Gegenstück zu „solange“.",
                        "Repeats until the condition is true. The opposite of “while”.")
                .run(c -> c.bool("c") ? Flow.NEXT : Flow.BRANCH_0);
        def("ctl.count", CONTROL, STACK, "zähle {v} von {a} bis {b}", "count {v} from {a} to {b}")
                .in("v", Kind.VAR, "i").in("a", Kind.NUM, "1").in("b", Kind.NUM, "10").loop()
                .help("Wiederholt und zählt dabei eine Variable hoch.", "Repeats and counts a variable up while doing so.")
                .run(c -> {
                    if (!c.memo.visited) {
                        c.memo.count = c.num("a");
                        c.memo.limit = c.num("b");
                    }
                    if (c.memo.count > c.memo.limit) {
                        return Flow.NEXT;
                    }
                    c.engine.setVar(c.menu("v"), c.memo.count++);
                    return Flow.BRANCH_0;
                });
        def("ctl.if", CONTROL, STACK, "falls {c} dann", "if {c} then").easy()
                .in("c", Kind.BOOL, "").branches(1)
                .help("Führt die Blöcke darin nur aus, wenn die Bedingung wahr ist.",
                        "Runs the blocks inside only if the condition is true.")
                .run(c -> c.bool("c") ? Flow.BRANCH_0 : Flow.NEXT);
        def("ctl.ifelse", CONTROL, STACK, "falls {c} dann", "if {c} then").easy()
                .in("c", Kind.BOOL, "").branches(2).row("sonst", "else")
                .help("Entscheidet zwischen zwei Möglichkeiten.", "Chooses between two options.")
                .run(c -> c.bool("c") ? Flow.BRANCH_0 : Flow.BRANCH_1);
        def("ctl.waituntil", CONTROL, STACK, "warte, bis {c}", "wait until {c}")
                .in("c", Kind.BOOL, "")
                .help("Wartet, bis die Bedingung wahr ist.", "Waits until the condition is true.")
                .run(c -> c.bool("c") ? Flow.NEXT : Flow.WAIT);
        def("ctl.break", CONTROL, CAP, "Schleife abbrechen", "break out of loop")
                .help("Beendet die innerste Schleife sofort.", "Ends the innermost loop at once.")
                .run(c -> Flow.BREAK);
        def("ctl.continue", CONTROL, CAP, "weiter mit nächstem Durchlauf", "continue with next round")
                .help("Überspringt den Rest dieses Durchlaufs.", "Skips the rest of this round.")
                .run(c -> Flow.CONTINUE);
        def("ctl.stop", CONTROL, CAP, "stoppe das ganze Makro", "stop the whole macro").easy()
                .help("Beendet alle Skripte und lässt alle Tasten los.", "Ends all scripts and releases all keys.")
                .run(c -> Flow.STOP_ALL);
        def("ctl.stopthis", CONTROL, CAP, "stoppe dieses Skript", "stop this script")
                .help("Beendet nur dieses Skript, andere laufen weiter.", "Ends only this script, others keep running.")
                .run(c -> Flow.STOP_SCRIPT);
        def("ctl.stopothers", CONTROL, STACK, "stoppe andere Skripte", "stop other scripts")
                .help("Beendet alle anderen Skripte. Gut für Notfälle, zum Beispiel bei wenig Leben.",
                        "Ends all other scripts. Useful in emergencies, for example at low health.")
                .run(c -> Flow.STOP_OTHERS);
    }

    // ---------------------------------------------------------------- Sensoren

    private static void sensors() {
        def("sen.is", SENSE, BOOLEAN, "ist Block {where} {block} ?", "is block {where} {block} ?").easy()
                .menu("where", SPOTS, "front").in("block", Kind.BLOCK, "stone")
                .help("Wahr, wenn dort dieser Block ist.", "True if this block is there.")
                .get(c -> Ids.matches(c.id("block"), info(c).id()));
        def("sen.free", SENSE, BOOLEAN, "ist Block {where} frei?", "is block {where} free?").easy()
                .menu("where", SPOTS, "front")
                .help("Wahr, wenn dort nichts im Weg ist, auch kein Wasser und keine Lava.",
                        "True if nothing is in the way there, not even water or lava.")
                .get(c -> {
                    BlockInfo b = info(c);
                    return b.passable() && !b.water() && !b.lava();
                });
        def("sen.danger", SENSE, BOOLEAN, "{what} voraus?", "{what} ahead?").easy()
                .menu("what", opts("lava", "Lava", "lava", "drop", "Abgrund", "drop", "water", "Wasser", "water"))
                .help("Prüft den Bereich direkt vor dir. Abgrund heißt: Es geht mehr als drei Blöcke tief hinunter.",
                        "Checks right in front of you. Drop means it goes down more than three blocks.")
                .get(c -> danger(c.game, c.menu("what")));
        def("sen.near", SENSE, BOOLEAN, "gibt es {block} im Umkreis {n}?", "is there {block} within {n}?")
                .in("block", Kind.BLOCK, "#logs").in("n", Kind.NUM, "16")
                .help("Sucht den Block um dich herum, höchstens 16 Blöcke weit.", "Looks for the block around you, at most 16 blocks away.")
                .get(c -> GoTo.isNear(c.game, c.id("block"), c.num("n")));
        def("sen.ripe", SENSE, BOOLEAN, "ist Pflanze {where} reif?", "is the plant {where} ripe?")
                .menu("where", SPOTS, "front")
                .help("Wahr bei ausgewachsenem Weizen, Karotten, Kartoffeln und so weiter.",
                        "True for fully grown wheat, carrots, potatoes and so on.")
                .get(c -> info(c).ripe());
        def("sen.mob", SENSE, BOOLEAN, "ist {mob} im Umkreis {n}?", "is {mob} within {n}?").easy()
                .in("mob", Kind.MOB, "#hostile").in("n", Kind.NUM, "8")
                .help("Wahr, wenn so ein Mob in der Nähe ist.", "True if such a mob is nearby.")
                .get(c -> Use.nearest(c.game, c.menu("mob"), c.num("n")) != null);
        def("sen.mobs", SENSE, REPORTER, "Anzahl {mob} im Umkreis {n}", "number of {mob} within {n}")
                .in("mob", Kind.MOB, "#hostile").in("n", Kind.NUM, "8")
                .help("Zählt die passenden Mobs in der Nähe.", "Counts the matching mobs nearby.")
                .get(c -> {
                    String mob = c.menu("mob");
                    return (double) c.game.mobs(c.num("n")).stream().filter(m -> m.matches(mob)).count();
                });
        def("sen.block", SENSE, REPORTER, "Block {where}", "block {where}")
                .menu("where", SPOTS)
                .help("Kennung des Blocks, zum Beispiel stone.", "Id of the block, for example stone.")
                .get(c -> info(c).id());
        def("sen.blockxyz", SENSE, REPORTER, "Block bei x {x} y {y} z {z}", "block at x {x} y {y} z {z}")
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Kennung des Blocks an dieser Stelle.", "Id of the block at this position.")
                .get(c -> c.game.block(c.integer("x"), c.integer("y"), c.integer("z")).id());
        def("sen.pos", SENSE, REPORTER, "meine Position {axis}", "my position {axis}").easy()
                .menu("axis", opts("x", "x", "x", "y", "y", "y", "z", "z", "z"))
                .help("x wächst nach Osten, y nach oben, z nach Süden.", "x grows to the east, y upwards, z to the south.")
                .get(c -> {
                    int[] p = View.feet(c.game);
                    return (double) p["xyz".indexOf(c.menu("axis"))];
                });
        def("sen.distance", SENSE, REPORTER, "Entfernung zu x {x} y {y} z {z}", "distance to x {x} y {y} z {z}")
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Abstand in Blöcken, Luftlinie.", "Distance in blocks, as the crow flies.")
                .get(c -> Math.sqrt(Math.pow(c.integer("x") + 0.5 - c.game.x(), 2) + Math.pow(c.integer("y") - c.game.y(), 2)
                        + Math.pow(c.integer("z") + 0.5 - c.game.z(), 2)));
        def("sen.faces", SENSE, BOOLEAN, "schaue ich nach {dir}?", "am I facing {dir}?")
                .menu("dir", COMPASS)
                .help("Wahr, wenn du ungefähr in diese Himmelsrichtung schaust.", "True if you are roughly facing this direction.")
                .get(c -> View.facing(c.game) == View.facingIndex(c.menu("dir")));
        def("sen.angle", SENSE, REPORTER, "mein Blick {what}", "my view {what}")
                .menu("what", opts("yaw", "Drehung", "yaw", "pitch", "Neigung", "pitch"))
                .help("Drehung von -180 bis 180, Neigung von -90 (oben) bis 90 (unten).",
                        "Yaw from -180 to 180, pitch from -90 (up) to 90 (down).")
                .get(c -> c.menu("what").equals("pitch") ? c.game.pitch() : View.wrap(c.game.yaw()));
        def("sen.stat", SENSE, REPORTER, "Anzeige {what}", "my {what}").easy()
                .menu("what", opts("health", "Leben", "health", "food", "Hunger", "hunger", "level", "Level", "level",
                        "air", "Luft", "air", "armor", "Rüstung", "armor"))
                .help("Leben und Hunger gehen von 0 bis 20, also zwei Punkte je Symbol.",
                        "Health and hunger go from 0 to 20, two points per icon.")
                .get(c -> c.game.stat(c.menu("what")));
        def("sen.count", SENSE, REPORTER, "Anzahl {item} im Inventar", "number of {item} in inventory").easy()
                .in("item", Kind.ITEM, "cobblestone")
                .help("Zählt dieses Item im ganzen Inventar.", "Counts this item in your whole inventory.")
                .get(c -> (double) Hands.count(c.game, c.id("item")));
        def("sen.full", SENSE, BOOLEAN, "Inventar voll?", "inventory full?").easy()
                .help("Wahr, wenn kein Platz mehr frei ist.", "True if no slot is free.")
                .get(c -> c.engine.freeSlots() == 0);
        def("sen.slots", SENSE, REPORTER, "freie Plätze im Inventar", "free inventory slots")
                .help("Zahl der leeren Plätze, höchstens 36.", "Number of empty slots, at most 36.")
                .get(c -> (double) c.engine.freeSlots());
        def("sen.hand", SENSE, REPORTER, "Item in der Hand", "item in hand")
                .help("Kennung des Items, zum Beispiel iron_pickaxe.", "Id of the item, for example iron_pickaxe.")
                .get(c -> {
                    Item it = c.game.item(c.game.slot());
                    return it.empty() ? "" : it.id();
                });
        def("sen.worn", SENSE, BOOLEAN, "Haltbarkeit {what} unter {n} %?", "durability {what} below {n} %?").easy()
                .menu("what", GEAR).in("n", Kind.NUM, "10")
                .help("Wahr, wenn Werkzeug oder Rüstung bald kaputtgeht. Leere Plätze und Unzerstörbares gelten als neu.",
                        "True if a tool or armor is about to break. Empty slots and unbreakable items count as new.")
                .get(c -> Wear.percent(Wear.at(c.game, c.menu("what"))) < c.num("n"));
        def("sen.good", SENSE, BOOLEAN, "habe ich {item} mit mindestens {n} % Haltbarkeit?",
                "do I have {item} with at least {n} % durability?")
                .in("item", Kind.ITEM, "#pickaxes").in("n", Kind.NUM, "10")
                .help("Sucht im ganzen Inventar. Gut, um zu prüfen, ob noch ein Ersatzwerkzeug da ist.",
                        "Looks through your whole inventory. Useful to check whether a spare tool is left.")
                .get(c -> Hands.findGood(c.game, c.id("item"), c.num("n")) >= 0);
        def("sen.tool", SENSE, REPORTER, "Haltbarkeit {what} {unit}", "durability {what} {unit}")
                .menu("what", GEAR).menu("unit", opts("percent", "in %", "in %", "points", "in Punkten", "in points"))
                .help("100 % ist neu, 0 % kurz vor dem Zerbrechen. Punkte sagen, wie oft du es mindestens noch benutzen kannst. "
                        + "Elytren zählen als Harnisch.",
                        "100 % is new, 0 % is about to break. Points tell how many uses are left at least. "
                        + "Elytra count as chestplate.")
                .get(c -> {
                    Item it = Wear.at(c.game, c.menu("what"));
                    return c.menu("unit").equals("points") ? Wear.points(it) : Math.floor(Wear.percent(it));
                });
        def("sen.open", SENSE, BOOLEAN, "ist ein Behälter offen?", "is a container open?")
                .help("Wahr, solange ein Truhen- oder Werkbankfenster offen ist.", "True while a chest or crafting window is open.")
                .get(c -> c.game.containerSize() >= 0);
        def("sen.stored", SENSE, REPORTER, "Anzahl {item} im Behälter", "number of {item} in the container")
                .any("item")
                .help("Zählt Items im offenen Behälter.", "Counts items in the open container.")
                .get(c -> {
                    double n = 0;
                    for (int i = 0; i < c.game.containerSize(); i++) {
                        Item it = c.game.containerItem(i);
                        n += !it.empty() && Ids.matches(c.id("item"), it.id()) ? it.count() : 0;
                    }
                    return n;
                });
        def("sen.time", SENSE, BOOLEAN, "ist es {what}?", "is it {what}?")
                .menu("what", opts("day", "Tag", "day", "night", "Nacht", "night", "rain", "regnerisch", "raining"))
                .help("Nachts erscheinen Monster im Freien.", "Monsters appear outside at night.")
                .get(c -> {
                    int t = c.game.dayTime();
                    boolean night = t >= 12542 && t < 23460;
                    return switch (c.menu("what")) {
                        case "night" -> night;
                        case "rain" -> c.game.raining();
                        default -> !night;
                    };
                });
        def("sen.light", SENSE, REPORTER, "Helligkeit hier", "light level here")
                .help("Von 0 (dunkel) bis 15 (hell). Bei Blocklicht 0 können Monster erscheinen.",
                        "From 0 (dark) to 15 (bright). Monsters can appear at block light 0.")
                .get(c -> {
                    int[] p = View.feet(c.game);
                    return (double) c.game.light(p[0], p[1], p[2]);
                });
        def("sen.key", SENSE, BOOLEAN, "Taste {key} gedrückt?", "key {key} pressed?")
                .in("key", Kind.KEY, "key.keyboard.space")
                .help("Wahr, solange du die Taste selbst hältst.", "True while you hold the key yourself.")
                .get(c -> c.game.keyDown(c.menu("key")));
        def("sen.timer", SENSE, REPORTER, "Stoppuhr", "timer")
                .help("Sekunden seit dem Start oder seit dem Zurücksetzen.", "Seconds since the start or the last reset.")
                .get(c -> c.engine.timer());
        def("sen.reset", SENSE, STACK, "setze Stoppuhr zurück", "reset timer")
                .help("Die Stoppuhr beginnt wieder bei 0.", "The timer starts again at 0.")
                .run(c -> {
                    c.engine.resetTimer();
                    return Flow.NEXT;
                });
    }

    private static BlockInfo info(Ctx c) {
        int[] p = View.spot(c.game, c.menu("where"));
        return p == null ? BlockInfo.AIR : c.game.block(p[0], p[1], p[2]);
    }

    /** Schaut auf die zwei Blöcke vor der Figur und auf den Boden darunter. */
    private static boolean danger(GameApi g, String what) {
        int[] p = View.spot(g, "front");
        if (what.equals("drop")) {
            for (int down = 0; down <= 4; down++) {
                BlockInfo b = g.block(p[0], p[1] - down, p[2]);
                if (!b.passable() || b.water()) {
                    return false;
                }
            }
            return true;
        }
        for (int dy = -1; dy <= 1; dy++) {
            BlockInfo b = g.block(p[0], p[1] + dy, p[2]);
            if (what.equals("lava") ? b.lava() : b.water()) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- Rechnen

    private static void math() {
        calc("op.add", "+", (a, b) -> a + b, "Zählt zusammen.", "Adds.");
        calc("op.sub", "-", (a, b) -> a - b, "Zieht ab.", "Subtracts.");
        calc("op.mul", "×", (a, b) -> a * b, "Nimmt mal.", "Multiplies.");
        calc("op.div", "/", (a, b) -> {
            if (b == 0) {
                throw new MacroError("Durch 0 kann man nicht teilen.", "You cannot divide by 0.");
            }
            return a / b;
        }, "Teilt.", "Divides.");
        def("op.random", MATH, REPORTER, "Zufallszahl von {a} bis {b}", "random number from {a} to {b}").easy()
                .in("a", Kind.NUM, "1").in("b", Kind.NUM, "10")
                .help("Eine zufällige ganze Zahl, beide Grenzen eingeschlossen.", "A random whole number, both limits included.")
                .get(c -> {
                    long a = Math.round(c.num("a"));
                    long b = Math.round(c.num("b"));
                    return (double) ThreadLocalRandom.current().nextLong(Math.min(a, b), Math.max(a, b) + 1);
                });
        compare("op.lt", "<", "Wahr, wenn links weniger ist als rechts.", "True if left is less than right.");
        compare("op.eq", "=", "Wahr, wenn beide gleich sind.", "True if both are equal.");
        compare("op.gt", ">", "Wahr, wenn links mehr ist als rechts.", "True if left is more than right.");
        def("op.and", MATH, BOOLEAN, "{a} und {b}", "{a} and {b}").easy()
                .in("a", Kind.BOOL, "").in("b", Kind.BOOL, "")
                .help("Wahr, wenn beides stimmt.", "True if both are true.")
                .get(c -> c.bool("a") && c.bool("b"));
        def("op.or", MATH, BOOLEAN, "{a} oder {b}", "{a} or {b}").easy()
                .in("a", Kind.BOOL, "").in("b", Kind.BOOL, "")
                .help("Wahr, wenn mindestens eines stimmt.", "True if at least one is true.")
                .get(c -> c.bool("a") || c.bool("b"));
        def("op.not", MATH, BOOLEAN, "nicht {a}", "not {a}").easy()
                .in("a", Kind.BOOL, "")
                .help("Dreht die Bedingung um.", "Turns the condition around.")
                .get(c -> !c.bool("a"));
        def("op.true", MATH, BOOLEAN, "wahr", "true").easy()
                .help("Immer wahr. „solange wahr“ läuft ohne Ende.", "Always true. “while true” runs without end.")
                .get(c -> true);
        def("op.false", MATH, BOOLEAN, "falsch", "false")
                .help("Immer falsch.", "Always false.")
                .get(c -> false);
        def("op.mod", MATH, REPORTER, "Rest von {a} / {b}", "remainder of {a} / {b}")
                .in("a", Kind.NUM, "10").in("b", Kind.NUM, "3")
                .help("Was beim Teilen übrig bleibt. 10 / 3 lässt 1 übrig.", "What is left after dividing. 10 / 3 leaves 1.")
                .get(c -> {
                    double b = c.num("b");
                    if (b == 0) {
                        throw new MacroError("Durch 0 kann man nicht teilen.", "You cannot divide by 0.");
                    }
                    double a = c.num("a");
                    return a - b * Math.floor(a / b);
                });
        def("op.math", MATH, REPORTER, "{f} von {a}", "{f} of {a}")
                .menu("f", opts("round", "gerundet", "rounded", "floor", "abgerundet", "rounded down", "ceil", "aufgerundet",
                        "rounded up", "abs", "Betrag", "absolute value", "sqrt", "Wurzel", "square root", "sin", "Sinus", "sine",
                        "cos", "Kosinus", "cosine"))
                .in("a", Kind.NUM, "3.7")
                .help("Rechnet mit einer einzelnen Zahl. Winkel sind in Grad.", "Calculates with a single number. Angles are in degrees.")
                .get(c -> {
                    double a = c.num("a");
                    return switch (c.menu("f")) {
                        case "floor" -> Math.floor(a);
                        case "ceil" -> Math.ceil(a);
                        case "abs" -> Math.abs(a);
                        case "sqrt" -> {
                            if (a < 0) {
                                throw new MacroError("Aus negativen Zahlen gibt es keine Wurzel.",
                                        "Negative numbers have no square root.");
                            }
                            yield Math.sqrt(a);
                        }
                        case "sin" -> Math.sin(Math.toRadians(a));
                        case "cos" -> Math.cos(Math.toRadians(a));
                        default -> (double) Math.round(a);
                    };
                });
        def("op.join", MATH, REPORTER, "verbinde {a} und {b}", "join {a} and {b}")
                .in("a", Kind.TEXT, "Hallo ").in("b", Kind.TEXT, "Welt")
                .help("Hängt zwei Texte aneinander.", "Puts two texts together.")
                .get(c -> {
                    String s = c.str("a") + c.str("b");
                    return s.length() > 2000 ? s.substring(0, 2000) : s;
                });
        def("op.length", MATH, REPORTER, "Länge von {a}", "length of {a}")
                .in("a", Kind.TEXT, "Hallo")
                .help("Zahl der Zeichen.", "Number of characters.")
                .get(c -> (double) c.str("a").length());
        def("op.contains", MATH, BOOLEAN, "{a} enthält {b} ?", "{a} contains {b} ?")
                .in("a", Kind.TEXT, "oak_log").in("b", Kind.TEXT, "log")
                .help("Wahr, wenn der zweite Text im ersten vorkommt.", "True if the second text is part of the first.")
                .get(c -> c.str("a").toLowerCase(Locale.ROOT).contains(c.str("b").toLowerCase(Locale.ROOT)));
    }

    private interface Calc {
        double of(double a, double b);
    }

    private static void calc(String op, String sign, Calc calc, String de, String en) {
        def(op, MATH, REPORTER, "{a} " + sign + " {b}", "{a} " + sign + " {b}").easy()
                .in("a", Kind.NUM, "1").in("b", Kind.NUM, "1").help(de, en)
                .get(c -> calc.of(c.num("a"), c.num("b")));
    }

    private static void compare(String op, String sign, String de, String en) {
        def(op, MATH, BOOLEAN, "{a} " + sign + " {b}", "{a} " + sign + " {b}").easy()
                .in("a", Kind.TEXT, "").in("b", Kind.TEXT, "50").help(de, en)
                .get(c -> {
                    int r = Values.cmp(c.value("a"), c.value("b"));
                    return switch (sign) {
                        case "<" -> r < 0;
                        case ">" -> r > 0;
                        default -> r == 0;
                    };
                });
    }

    // ---------------------------------------------------------------- Variablen und Listen

    private static void variables() {
        def("var.get", VARS, REPORTER, "{v}", "{v}").easy()
                .in("v", Kind.VAR, "")
                .help("Der aktuelle Wert dieser Variablen.", "The current value of this variable.")
                .get(c -> c.engine.var(c.menu("v")));
        def("var.set", VARS, STACK, "setze {v} auf {x}", "set {v} to {x}").easy()
                .in("v", Kind.VAR, "").in("x", Kind.TEXT, "0")
                .help("Merkt sich einen Wert unter diesem Namen.", "Remembers a value under this name.")
                .run(c -> {
                    c.engine.setVar(c.menu("v"), c.value("x"));
                    c.script.touchData();
                    return Flow.NEXT;
                });
        def("var.change", VARS, STACK, "ändere {v} um {x}", "change {v} by {x}").easy()
                .in("v", Kind.VAR, "").in("x", Kind.NUM, "1")
                .help("Zählt die Zahl zum Wert dazu. Mit -1 zählst du herunter.", "Adds the number to the value. Use -1 to count down.")
                .run(c -> {
                    c.engine.setVar(c.menu("v"), Values.num(c.engine.var(c.menu("v"))) + c.num("x"));
                    c.script.touchData();
                    return Flow.NEXT;
                });
        def("var.show", VARS, STACK, "zeige {v} im Spiel", "show {v} in the game")
                .in("v", Kind.VAR, "")
                .help("Blendet den Wert oben links im Spiel ein.", "Shows the value at the top left of the game.")
                .run(c -> show(c, true));
        def("var.hide", VARS, STACK, "verstecke {v}", "hide {v}")
                .in("v", Kind.VAR, "")
                .help("Blendet den Wert wieder aus.", "Hides the value again.")
                .run(c -> show(c, false));
    }

    private static Flow show(Ctx c, boolean on) {
        Project.Var v = Project.find(c.engine.program().vars, c.menu("v"));
        if (v != null) {
            v.show = on;
        }
        return Flow.NEXT;
    }

    private static void lists() {
        def("list.get", LISTS, REPORTER, "{l}", "{l}")
                .in("l", Kind.LIST, "")
                .help("Alle Einträge der Liste als Text.", "All entries of the list as text.")
                .get(c -> {
                    StringBuilder out = new StringBuilder();
                    for (Object o : c.engine.list(c.menu("l"))) {
                        out.append(out.isEmpty() ? "" : " ").append(Values.str(o));
                        if (out.length() > 2000) {
                            break;
                        }
                    }
                    return out.toString();
                });
        def("list.add", LISTS, STACK, "füge {x} zu {l} hinzu", "add {x} to {l}")
                .in("x", Kind.TEXT, "Ding").in("l", Kind.LIST, "")
                .help("Hängt einen Eintrag ans Ende der Liste.", "Adds an entry at the end of the list.")
                .run(c -> edit(c, l -> {
                    if (l.size() >= MAX_LIST) {
                        throw new MacroError("Die Liste ist voll.", "The list is full.");
                    }
                    l.add(c.value("x"));
                }));
        def("list.item", LISTS, REPORTER, "Eintrag {i} von {l}", "item {i} of {l}")
                .in("i", Kind.NUM, "1").in("l", Kind.LIST, "")
                .help("Der erste Eintrag hat die Nummer 1.", "The first entry has number 1.")
                .get(c -> {
                    List<Object> l = c.engine.list(c.menu("l"));
                    int i = c.integer("i");
                    return i >= 1 && i <= l.size() ? l.get(i - 1) : "";
                });
        def("list.size", LISTS, REPORTER, "Länge von {l}", "length of {l}")
                .in("l", Kind.LIST, "")
                .help("Zahl der Einträge.", "Number of entries.")
                .get(c -> (double) c.engine.list(c.menu("l")).size());
        def("list.has", LISTS, BOOLEAN, "{l} enthält {x} ?", "{l} contains {x} ?")
                .in("l", Kind.LIST, "").in("x", Kind.TEXT, "Ding")
                .help("Wahr, wenn der Eintrag in der Liste steht.", "True if the entry is in the list.")
                .get(c -> index(c) > 0);
        def("list.index", LISTS, REPORTER, "Nummer von {x} in {l}", "number of {x} in {l}")
                .in("x", Kind.TEXT, "Ding").in("l", Kind.LIST, "")
                .help("Stelle des Eintrags, 0 wenn es ihn nicht gibt.", "Position of the entry, 0 if it is missing.")
                .get(c -> (double) index(c));
        def("list.put", LISTS, STACK, "ersetze Eintrag {i} von {l} durch {x}", "replace item {i} of {l} with {x}")
                .in("i", Kind.NUM, "1").in("l", Kind.LIST, "").in("x", Kind.TEXT, "Ding")
                .help("Überschreibt einen vorhandenen Eintrag.", "Overwrites an existing entry.")
                .run(c -> edit(c, l -> {
                    int i = c.integer("i");
                    if (i >= 1 && i <= l.size()) {
                        l.set(i - 1, c.value("x"));
                    }
                }));
        def("list.remove", LISTS, STACK, "lösche Eintrag {i} aus {l}", "delete item {i} of {l}")
                .in("i", Kind.NUM, "1").in("l", Kind.LIST, "")
                .help("Die folgenden Einträge rücken nach.", "The entries after it move up.")
                .run(c -> edit(c, l -> {
                    int i = c.integer("i");
                    if (i >= 1 && i <= l.size()) {
                        l.remove(i - 1);
                    }
                }));
        def("list.clear", LISTS, STACK, "leere {l}", "clear {l}")
                .in("l", Kind.LIST, "")
                .help("Löscht alle Einträge.", "Deletes all entries.")
                .run(c -> edit(c, List::clear));
    }

    private interface ListEdit {
        void on(List<Object> list);
    }

    private static Flow edit(Ctx c, ListEdit edit) {
        edit.on(c.engine.list(c.menu("l")));
        c.script.touchData();
        return Flow.NEXT;
    }

    private static int index(Ctx c) {
        Object x = c.value("x");
        List<Object> l = c.engine.list(c.menu("l"));
        for (int i = 0; i < l.size(); i++) {
            if (Values.eq(l.get(i), x)) {
                return i + 1;
            }
        }
        return 0;
    }

    // ---------------------------------------------------------------- Eigene Blöcke

    private static void own() {
        def("own.define", OWN, HAT, "definiere", "define")
                .help("Hier legst du fest, was dein eigener Block macht. Ziehe die Parameter in deine Blöcke.",
                        "Decide here what your own block does. Drag the parameters into your blocks.")
                .hat();
        def("own.call", OWN, STACK, "", "")
                .help("Führt deinen eigenen Block aus.", "Runs your own block.")
                .run(c -> Flow.CALL);
        def("own.arg", OWN, REPORTER, "", "")
                .help("Wert, mit dem dein Block aufgerufen wurde.", "Value your block was called with.")
                .get(c -> c.script.param(c.menu("name")));
        def("own.argbool", OWN, BOOLEAN, "", "")
                .help("Bedingung, mit der dein Block aufgerufen wurde.", "Condition your block was called with.")
                .get(c -> Values.bool(c.script.param(c.menu("name"))));
        def("own.return", OWN, CAP, "verlasse eigenen Block", "leave own block")
                .help("Beendet deinen eigenen Block vorzeitig.", "Ends your own block early.")
                .run(c -> Flow.RETURN);
    }

    // ---------------------------------------------------------------- Baukasten

    private static List<Opt> opts(String... idDeEn) {
        List<Opt> out = new ArrayList<>();
        for (int i = 0; i < idDeEn.length; i += 3) {
            out.add(new Opt(idDeEn[i], Txt.of(idDeEn[i + 1], idDeEn[i + 2])));
        }
        return out;
    }

    private static Builder def(String op, Category cat, Shape shape, String de, String en) {
        return new Builder(op, cat, shape, de, en);
    }

    private static final class Builder {
        private final String op;
        private final Category cat;
        private final Shape shape;
        private final List<Txt> rows = new ArrayList<>();
        private final List<InputDef> inputs = new ArrayList<>();
        private Txt help = Txt.same("");
        private int branches;
        private boolean loop;
        private boolean easy;

        Builder(String op, Category cat, Shape shape, String de, String en) {
            this.op = op;
            this.cat = cat;
            this.shape = shape;
            rows.add(Txt.of(de, en));
        }

        Builder in(String name, Kind kind, String def) {
            inputs.add(new InputDef(name, kind, def, List.of()));
            return this;
        }

        /** Item-Feld, das auch "alles" anbietet. */
        Builder any(String name) {
            return any(name, Kind.ITEM);
        }

        Builder any(String name, Kind kind) {
            inputs.add(new InputDef(name, kind, Ids.ANY, opts(Ids.ANY, "alles", "everything")));
            return this;
        }

        Builder menu(String name, List<Opt> options) {
            return menu(name, options, options.get(0).id());
        }

        Builder menu(String name, List<Opt> options, String def) {
            inputs.add(new InputDef(name, Kind.MENU, def, options));
            return this;
        }

        Builder help(String de, String en) {
            help = Txt.of(de, en);
            return this;
        }

        Builder row(String de, String en) {
            rows.add(Txt.of(de, en));
            return this;
        }

        Builder branches(int n) {
            branches = n;
            return this;
        }

        Builder loop() {
            loop = true;
            branches = 1;
            return this;
        }

        /** Auch im Einsteigermodus zeigen. */
        Builder easy() {
            easy = true;
            return this;
        }

        void run(BlockDef.Cmd cmd) {
            add(cmd, null);
        }

        void get(BlockDef.Eval eval) {
            add(null, eval);
        }

        void hat() {
            add(null, null);
        }

        private void add(BlockDef.Cmd cmd, BlockDef.Eval eval) {
            ALL.put(op, new BlockDef(op, cat, shape, rows, help, inputs, branches, loop, easy, cmd, eval));
        }
    }
}
