package de.blockmakro.core.lib;

import static de.blockmakro.core.model.Category.ACTION;
import static de.blockmakro.core.model.Category.CONTROL;
import static de.blockmakro.core.model.Category.EVENTS;
import static de.blockmakro.core.model.Category.INVENTORY;
import static de.blockmakro.core.model.Category.LISTS;
import static de.blockmakro.core.model.Category.MATH;
import static de.blockmakro.core.model.Category.MOVE;
import static de.blockmakro.core.model.Category.NATURAL;
import static de.blockmakro.core.model.Category.OWN;
import static de.blockmakro.core.model.Category.SENSE;
import static de.blockmakro.core.model.Category.VARS;
import static de.blockmakro.core.model.Shape.BOOLEAN;
import static de.blockmakro.core.model.Shape.CAP;
import static de.blockmakro.core.model.Shape.HAT;
import static de.blockmakro.core.model.Shape.REPORTER;
import static de.blockmakro.core.model.Shape.STACK;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Range;
import de.blockmakro.core.Txt;
import de.blockmakro.core.Values;
import de.blockmakro.core.act.Build;
import de.blockmakro.core.act.Dig;
import de.blockmakro.core.act.Farm;
import de.blockmakro.core.act.Fill;
import de.blockmakro.core.act.Fish;
import de.blockmakro.core.act.Gear;
import de.blockmakro.core.act.GoTo;
import de.blockmakro.core.act.Hands;
import de.blockmakro.core.act.Herd;
import de.blockmakro.core.act.Quarry;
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
import de.blockmakro.core.model.Body;
import de.blockmakro.core.model.Category;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.InputDef.Kind;
import de.blockmakro.core.model.InputDef.Opt;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.Shape;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Flow;
import de.blockmakro.core.run.Head;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Natural;
import de.blockmakro.core.run.Script;
import de.blockmakro.core.run.Task;
import de.blockmakro.core.run.Toggles;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Alle Blöcke der Mod an einem Ort. Ein neuer Block besteht nur aus einem Eintrag hier:
 * Beschriftung, Eingaben, Hilfe und Verhalten.
 */
public final class Library {
    private static final Map<String, BlockDef> ALL = new LinkedHashMap<>();
    private static final int MAX_LIST = 10000;

    private static final List<Opt> WAYS = opts("forward", "vorwärts", "forward", "back", "rückwärts", "backward",
            "left", "nach links", "left", "right", "nach rechts", "right");
    /** Auch schräg, für alles, was nur Tasten hält. */
    private static final List<Opt> ALL_WAYS = ways();
    private static final List<Opt> KEEP_WAYS = plus(ALL_WAYS, opts("reverse", "in die Gegenrichtung", "the other way"));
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
    private static final List<Opt> STATES = opts("water", "im Wasser", "in water", "diving", "unter Wasser", "under water",
            "ground", "am Boden", "on the ground", "sneak", "am Schleichen", "sneaking", "sprint", "am Sprinten", "sprinting",
            "fire", "am Brennen", "burning", "ride", "auf einem Reittier oder Boot", "riding", "sleep", "am Schlafen", "sleeping",
            "glide", "im Gleitflug", "gliding");
    private static final List<Opt> GEAR = opts("hand", "in der Hand", "in hand",
            "offhand", "in der zweiten Hand", "in off hand", "head", "des Helms", "of helmet",
            "chest", "des Harnischs", "of chestplate", "legs", "des Beinschutzes", "of leggings",
            "feet", "der Stiefel", "of boots", "armor", "der schwächsten Rüstung", "of weakest armor");

    static {
        events();
        movement();
        natural();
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
        def("event.heard", EVENTS, HAT, "wenn im Chat {text} steht", "when chat contains {text}")
                .in("text", Kind.TEXT, "Hallo")
                .help("Startet, wenn jemand anderes oder das Spiel etwas mit diesem Text schreibt. Groß oder klein ist egal.",
                        "Runs when someone else or the game writes something with this text. Upper or lower case does not matter.")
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
        def("event.hurt", EVENTS, HAT, "wenn ich Schaden bekomme", "when I take damage")
                .help("Startet jedes Mal, wenn du Leben verlierst, zum Beispiel durch ein Monster.",
                        "Runs every time you lose health, for example because of a monster.")
                .hat();
        def("event.stuck", EVENTS, HAT, "wenn ich {n} Sekunden feststecke", "when I am stuck for {n} seconds")
                .in("n", Kind.NUM, "1")
                .help("Startet, wenn du laufen willst, aber so lange nicht vorankommst. Gut, um am Ende einer Reihe umzudrehen.",
                        "Runs when you try to walk but get nowhere for this long. Useful for turning around at the end of a row.")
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
        def("move.walk", MOVE, STACK, "gehe {dir} {n} Blöcke", "walk {dir} {n} blocks").easy().body(Body.STROLL)
                .menu("dir", WAYS).in("n", Kind.NUM, "1")
                .help("Läuft so viele Blöcke weit und bleibt in der Blockmitte stehen. Vor einer Wand hört die Figur auf.",
                        "Walks this many blocks and stops in the middle of a block. Stops early at a wall.")
                .run(c -> c.task(Walk.blocks(c.menu("dir"), c.num("n"))));
        def("move.keep", MOVE, STACK, "Dauerlauf {dir} {on}", "keep walking {dir} {on}").easy()
                .menu("dir", KEEP_WAYS).menu("on", ON)
                .help("Läuft immer weiter, während andere Blöcke arbeiten. Dein Blick bleibt dabei, wo er ist: Du kannst nach vorne schauen, "
                        + "nach links laufen und mit Dauerabbau ernten. Eine neue Richtung ersetzt die alte.",
                        "Keeps walking while other blocks work. Your view stays where it is: you can look ahead, walk left and "
                        + "harvest with keep mining. A new direction replaces the old one.")
                .run(c -> {
                    Toggles t = c.engine.toggles;
                    boolean reverse = c.menu("dir").equals("reverse");
                    String dir = reverse ? Toggles.opposite(t.way()) : c.menu("dir");
                    // „umschalten“ mit einer anderen Richtung wechselt die Richtung, statt anzuhalten.
                    t.walk(switched(c, t.on(Toggles.Kind.WALK) && t.way().equals(dir)), dir, c.block);
                    return Flow.NEXT;
                });
        def("move.turn", MOVE, STACK, "drehe dich nach {dir} um {n} Grad", "turn {dir} by {n} degrees").easy().body(Body.HEAD)
                .menu("dir", TURNS).in("n", Kind.NUM, "90")
                .help("90 Grad sind eine Vierteldrehung, 180 Grad einmal umdrehen.",
                        "90 degrees is a quarter turn, 180 degrees turns you around.")
                .run(c -> turn(c, c.real("n")));
        def("move.face", MOVE, STACK, "schaue nach {dir}", "look {dir}").easy().body(Body.HEAD)
                .menu("dir", VIEWS)
                .help("Dreht dich genau in diese Richtung. Danach läufst du schön gerade.",
                        "Turns you exactly in this direction, so you walk straight afterwards.")
                .run(c -> {
                    double yaw = c.engine.head.yaw();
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
        def("move.range", MOVE, STACK, "gehe {dir} {a} bis {b} Blöcke", "walk {dir} {a} to {b} blocks").body(Body.STROLL)
                .menu("dir", WAYS).in("a", Kind.NUM, "1").in("b", Kind.NUM, "3")
                .help("Läuft jedes Mal eine zufällige Strecke. Auch jedes andere Zahlenfeld nimmt solche Werte, tippe einfach „2 bis 5“.",
                        "Walks a random distance every time. Every other number field takes such values too, just type “2 to 5”.")
                .run(c -> c.task(Walk.blocks(c.menu("dir"), c.range("a", "b").pick(c.engine.random))));
        def("move.turnrange", MOVE, STACK, "drehe dich nach {dir} um {a} bis {b} Grad", "turn {dir} by {a} to {b} degrees")
                .body(Body.HEAD)
                .menu("dir", TURNS).in("a", Kind.NUM, "85").in("b", Kind.NUM, "95")
                .help("Dreht sich jedes Mal um einen anderen Winkel zwischen diesen Werten.",
                        "Turns by a different angle between these values every time.")
                .run(c -> turn(c, c.range("a", "b").any(c.engine.random)));
        def("move.goto", MOVE, STACK, "laufe zu x {x} y {y} z {z}", "go to x {x} y {y} z {z}").body(Body.TRAVEL)
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Sucht selbst einen Weg um Hindernisse herum. Deine Position zeigt F3 oder „meine Position“.",
                        "Finds its own way around obstacles. F3 or “my position” shows where you are.")
                .run(c -> c.task(GoTo.position(c.integer("x"), c.integer("y"), c.integer("z"))));
        def("move.tonear", MOVE, STACK, "laufe zum nächsten Block {block} im Umkreis {n}",
                "go to the nearest block {block} within {n}").body(Body.TRAVEL)
                .in("block", Kind.BLOCK, "#logs").in("n", Kind.NUM, "16")
                .help("Läuft so nah heran, dass du den Block erreichst, und schaut ihn an. Höchstens 32 Blöcke weit.",
                        "Walks close enough to reach the block and looks at it. At most 32 blocks away.")
                .run(c -> c.task(GoTo.block(c.id("block"), c.num("n"), false)));
        def("move.tomob", MOVE, STACK, "laufe zu {mob} im Umkreis {n}", "go to {mob} within {n}").body(Body.TRAVEL)
                .in("mob", Kind.MOB, "#item").in("n", Kind.NUM, "8")
                .help("Läuft zum nächsten Mob oder sammelt das nächste Item vom Boden ein. Unerreichbare werden übersprungen.",
                        "Walks to the nearest mob or picks up the nearest item. Skips those that are out of reach.")
                .run(c -> c.task(GoTo.mob(c.menu("mob"), c.num("n"))));
        def("move.center", MOVE, STACK, "stelle dich in die Blockmitte", "stand in the middle of the block").body(Body.STROLL)
                .help("Rückt die Figur genau in die Mitte des Blocks.", "Moves you exactly to the middle of the block.")
                .run(c -> c.task(Walk.center()));
        def("move.seconds", MOVE, STACK, "gehe {dir} für {n} Sekunden", "walk {dir} for {n} seconds").body(Body.STROLL)
                .menu("dir", ALL_WAYS).in("n", Kind.NUM, "2")
                .help("Hält die Lauftaste so lange gedrückt.", "Holds the walking key for this long.")
                .run(c -> c.task(Walk.seconds(c.menu("dir"), c.real("n"))));
        def("move.until", MOVE, STACK, "gehe {dir}, bis {c}", "walk {dir} until {c}").body(Body.STROLL)
                .menu("dir", ALL_WAYS).in("c", Kind.BOOL, "")
                .help("Läuft, bis die Bedingung wahr ist. Geht es drei Sekunden lang nicht voran, hört die Figur auch auf.",
                        "Walks until the condition is true. Also stops after three seconds without getting anywhere.")
                .run(c -> c.task(Walk.until(c.menu("dir"), x -> x.bool("c"))));
        def("move.keepjump", MOVE, STACK, "Dauerspringen {on}", "keep jumping {on}")
                .menu("on", ON)
                .help("Hält die Sprungtaste. Damit kommst du beim Dauerlauf Stufen hinauf und schwimmst nach oben.",
                        "Holds the jump key. This gets you up steps while you keep walking, and makes you swim upwards.")
                .run(c -> {
                    c.engine.toggles.jump(switched(c, c.engine.toggles.on(Toggles.Kind.JUMP)), c.block);
                    return Flow.NEXT;
                });
        def("move.halt", MOVE, STACK, "bleib stehen", "stop walking")
                .help("Beendet Dauerlauf und Dauerspringen.", "Ends keep walking and keep jumping.")
                .run(c -> {
                    c.engine.toggles.walk(false, "", c.block);
                    c.engine.toggles.jump(false, c.block);
                    return Flow.NEXT;
                });
        def("move.sneak", MOVE, STACK, "schleichen {on}", "sneak {on}")
                .menu("on", ON)
                .help("Schleichend fällst du nicht von Kanten.", "While sneaking you do not fall off edges.")
                .run(c -> hold(c, GameApi.Key.SNEAK));
        def("move.sprint", MOVE, STACK, "sprinten {on}", "sprint {on}")
                .menu("on", ON)
                .help("Läuft schneller, braucht aber mehr Hunger.", "Runs faster but makes you hungry sooner.")
                .run(c -> hold(c, GameApi.Key.SPRINT));
        def("move.save", MOVE, STACK, "merke diesen Ort in {v}", "remember this place in {v}")
                .in("v", Kind.VAR, "Ort 1")
                .help("Speichert, wo du gerade stehst. Mit „laufe zum Ort“ kommst du zurück.",
                        "Stores where you are standing. “go to the place” brings you back.")
                .run(c -> {
                    c.engine.setVar(c.menu("v"), here(c.game));
                    c.script.touchData();
                    return Flow.NEXT;
                });
        def("move.toplace", MOVE, STACK, "laufe zum Ort {v}", "go to the place {v}").body(Body.TRAVEL)
                .in("v", Kind.VAR, "Ort 1")
                .help("Sucht selbst einen Weg zu einem Ort, den du dir vorher gemerkt hast.",
                        "Finds its own way to a place you remembered before.")
                .run(c -> {
                    int[] p = place(c, "v");
                    return c.task(GoTo.position(p[0], p[1], p[2]));
                });
        def("move.lookat", MOVE, STACK, "schaue auf x {x} y {y} z {z}", "look at x {x} y {y} z {z}").body(Body.HEAD)
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Schaut genau auf die Mitte dieses Blocks.", "Looks exactly at the middle of this block.")
                .run(c -> c.task(Walk.lookAt(c.integer("x"), c.integer("y"), c.integer("z"))));
        def("move.lookmob", MOVE, STACK, "schaue zu {mob} im Umkreis {n}", "look at {mob} within {n}").body(Body.HEAD)
                .in("mob", Kind.MOB, "#mob").in("n", Kind.NUM, "8")
                .help("Dreht dich zum nächsten passenden Mob.", "Turns you to the nearest matching mob.")
                .run(c -> c.task(Use.mob(c.menu("mob"), c.num("n"), Use.With.LOOK)));
        def("move.angle", MOVE, STACK, "setze Blick auf Drehung {yaw} Neigung {pitch}", "set view to yaw {yaw} pitch {pitch}").body(Body.HEAD)
                .in("yaw", Kind.NUM, "0").in("pitch", Kind.NUM, "0")
                .help("Drehung: 0 Süden, 90 Westen, 180 Norden, -90 Osten. Neigung: -90 oben, 90 unten.",
                        "Yaw: 0 south, 90 west, 180 north, -90 east. Pitch: -90 up, 90 down.")
                .run(c -> c.task(Walk.turn(c.real("yaw"), c.real("pitch"))));
    }

    private static List<Opt> ways() {
        List<Opt> out = new ArrayList<>();
        for (String way : List.of("forward", "back", "left", "right", "forward_left", "forward_right", "back_left", "back_right")) {
            out.add(new Opt(way, Toggles.name(way)));
        }
        return out;
    }

    private static List<Opt> plus(List<Opt> a, List<Opt> b) {
        List<Opt> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    private static Flow turn(Ctx c, double n) {
        return c.task(switch (c.menu("dir")) {
            case "left" -> Walk.turnBy(-n, 0);
            case "up" -> Walk.turnBy(0, -n);
            case "down" -> Walk.turnBy(0, n);
            default -> Walk.turnBy(n, 0);
        });
    }

    private static Flow hold(Ctx c, GameApi.Key key) {
        c.engine.toggles.key(key, switched(c, c.engine.toggles.key(key)));
        return Flow.NEXT;
    }

    /** Der eigene Standort als Text, so wie ihn {@link #place} wieder liest. */
    private static String here(GameApi g) {
        int[] p = View.feet(g);
        return p[0] + " " + p[1] + " " + p[2];
    }

    /** Liest einen gemerkten Ort aus einer Variablen. */
    private static int[] place(Ctx c, String name) {
        String[] parts = Values.str(c.engine.var(c.menu(name))).trim().split("[\\s,;]+");
        if (parts.length != 3 || !Values.isNum(parts[0]) || !Values.isNum(parts[1]) || !Values.isNum(parts[2])) {
            throw new MacroError(Txt.of("In „{0}“ ist kein Ort gespeichert. Benutze zuerst „merke diesen Ort“.",
                    "There is no place stored in “{0}”. Use “remember this place” first.").with(c.menu(name)));
        }
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            out[i] = (int) Math.max(-3e7, Math.min(3e7, Math.floor(Values.num(parts[i]))));
        }
        return out;
    }

    // ---------------------------------------------------------------- Natürliche Bewegungen

    private static void natural() {
        def("nat.on", NATURAL, STACK, "natürlich bewegen {on}", "move naturally {on}").easy()
                .menu("on", ON)
                .help("Dreht sich weich und mal schneller, mal langsamer, schaut nicht immer auf denselben Punkt und zögert kurz vor jedem "
                        + "Schritt. Kleine Abweichungen gleicht die Figur aus, der Weg bleibt also genau.",
                        "Turns smoothly, sometimes faster and sometimes slower, does not always look at the same point and hesitates briefly "
                        + "before each step. Small deviations are corrected, so the path stays exact.")
                .run(c -> {
                    c.engine.natural.on = switched(c, c.engine.natural.on);
                    return Flow.NEXT;
                });
        def("nat.speed", NATURAL, STACK, "Drehtempo {a} bis {b} Grad je Sekunde", "turning speed {a} to {b} degrees per second")
                .in("a", Kind.NUM, "180").in("b", Kind.NUM, "420")
                .help("Jede Drehung bekommt ein zufälliges Tempo dazwischen. Schaltet natürliche Bewegungen ein.",
                        "Every turn gets a random speed in between. Switches natural movement on.")
                .run(c -> natural(c, n -> n.speed = c.range("a", "b").within(20, 1200)));
        def("nat.offset", NATURAL, STACK, "Blick weicht {a} bis {b} Grad ab", "view is off by {a} to {b} degrees")
                .in("a", Kind.NUM, "0.5").in("b", Kind.NUM, "2")
                .help("So weit liegt die Figur beim Drehen neben dem genauen Winkel. Die Abweichungen summieren sich nicht. Höchstens 15 Grad.",
                        "How far the character misses the exact angle when turning. The deviations do not add up. At most 15 degrees.")
                .run(c -> natural(c, n -> n.offset = c.range("a", "b").within(0, 15)));
        def("nat.delay", NATURAL, STACK, "zögere {a} bis {b} Sekunden vor jedem Schritt", "hesitate {a} to {b} seconds before each step")
                .in("a", Kind.NUM, "0.05").in("b", Kind.NUM, "0.25")
                .help("Macht vor jeder Handlung eine kleine zufällige Pause. Schaltet natürliche Bewegungen ein.",
                        "Makes a small random pause before every action. Switches natural movement on.")
                .run(c -> natural(c, n -> n.delay = c.range("a", "b").within(0, 60)));
        def("nat.stops", NATURAL, STACK, "halte beim Laufen alle {a} bis {b} Sekunden für {c} bis {d} Sekunden an",
                "pause walking every {a} to {b} seconds for {c} to {d} seconds")
                .in("a", Kind.NUM, "8").in("b", Kind.NUM, "20").in("c", Kind.NUM, "0.2").in("d", Kind.NUM, "0.8")
                .help("Die Figur bleibt beim Laufen ab und zu kurz stehen und geht dann von selbst weiter. Der Dauerabbau arbeitet dabei weiter.",
                        "The character stops for a moment now and then while walking and then goes on by itself. Keep mining continues meanwhile.")
                .run(c -> natural(c, n -> {
                    n.every = c.range("a", "b").within(0.5, 3600);
                    n.rest = c.range("c", "d").within(0, 600);
                }));
        def("nat.look", NATURAL, STACK, "schau dich kurz um", "look around briefly").body(Body.HEAD)
                .help("Schaut ein- oder zweimal zur Seite und dann genau wieder in die alte Richtung.",
                        "Looks to the side once or twice and then exactly back in the old direction.")
                .run(c -> c.task(Walk.glance()));
    }

    private interface Setting {
        void apply(Natural n);
    }

    private static Flow natural(Ctx c, Setting setting) {
        setting.apply(c.engine.natural);
        c.engine.natural.on = true;
        return Flow.NEXT;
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

    /** Handgriff, nach dem der Blick wieder stimmt, neben Dauerfunktionen auch Neigung und Werkzeug. */
    private static Flow hands(Ctx c, String where, Task task) {
        boolean beside = c.engine.toggles.any();
        return c.task(beside || !where.equals("target") ? new Steady(c.engine, beside, c.engine.toggles.needsTool(), task) : task);
    }

    /** Größere Aufgabe, nach der die Figur wieder schaut wie vorher. */
    private static Flow job(Ctx c, Task task) {
        return c.task(new Steady(c.engine, true, c.engine.toggles.needsTool(), task));
    }

    private static void actions() {
        def("act.mine", ACTION, STACK, "baue den Block {where} ab", "mine the block {where}").easy().body(Body.ALL)
                .menu("where", SPOTS, "front")
                .help("Schaut den Block an, baut ihn ganz ab und schaut wieder geradeaus. Ist dort nichts, geht es gleich weiter.",
                        "Looks at the block, mines it completely and looks ahead again. If there is nothing, it continues at once.")
                .run(c -> hands(c, c.menu("where"), new Dig(c.menu("where"))));
        def("act.keepmine", ACTION, STACK, "Dauerabbau {on} für {block}", "keep mining {on} for {block}").easy()
                .menu("on", ON).any("block", Kind.BLOCK)
                .help("Toggle Mine: Hält die linke Maustaste. Was im Fadenkreuz ist, wird abgebaut, während andere Blöcke weiterlaufen. "
                        + "Beim Laufen wartet die Figur, bis ein Block fertig ist. Beim Drehen macht der Abbau kurz Pause.",
                        "Toggle mine: holds the left mouse button. Whatever is at the crosshair gets mined while other blocks keep running. "
                        + "While walking, the character waits until a block is done. Mining pauses briefly while turning.")
                .run(c -> {
                    c.engine.toggles.mine(switched(c, c.engine.toggles.on(Toggles.Kind.MINE)), c.id("block"), c.block);
                    return Flow.NEXT;
                });
        def("act.keephit", ACTION, STACK, "Dauerschlagen {on} auf {mob}, Pause {a} bis {b} Sekunden",
                "keep attacking {on} {mob}, pause {a} to {b} seconds").easy()
                .menu("on", ON).in("mob", Kind.MOB, "#hostile").in("a", Kind.NUM, "0").in("b", Kind.NUM, "0.2")
                .help("Schlägt zu, sobald so ein Mob im Fadenkreuz und die Waffe wieder ausgeholt ist. Die zufällige Pause kommt dazu. "
                        + "Spieler werden nie angegriffen.",
                        "Hits as soon as such a mob is at the crosshair and your weapon is ready again. The random pause is added. "
                        + "Players are never attacked.")
                .run(c -> {
                    c.engine.toggles.hit(switched(c, c.engine.toggles.on(Toggles.Kind.HIT)), c.menu("mob"),
                            c.range("a", "b").within(0, 60), c.block);
                    return Flow.NEXT;
                });
        def("act.keepuse", ACTION, STACK, "Dauer-Rechtsklick {on}", "keep right-clicking {on}")
                .menu("on", ON)
                .help("Hält die rechte Maustaste, wie du es selbst tun würdest. Gut zum Säen beim Laufen, für Knochenmehl oder einen Schild.",
                        "Holds the right mouse button just like you would. Useful for planting while walking, for bone meal or a shield.")
                .run(c -> {
                    c.engine.toggles.use(switched(c, c.engine.toggles.on(Toggles.Kind.USE)), c.block);
                    return Flow.NEXT;
                });
        def("act.minenear", ACTION, STACK, "baue nächsten Block {block} im Umkreis {n} ab",
                "mine the nearest block {block} within {n}").easy().body(Body.ALL)
                .in("block", Kind.BLOCK, "#logs").in("n", Kind.NUM, "16")
                .help("Läuft zum nächsten passenden Block und baut ihn ab. Gibt es keinen, hält das Makro an.",
                        "Walks to the nearest matching block and mines it. If there is none, the macro stops.")
                .run(c -> hands(c, "target", GoTo.block(c.id("block"), c.num("n"), true)));
        def("act.collect", ACTION, STACK, "sammle Items im Umkreis {n} ein", "pick up items within {n}").easy().body(Body.ALL)
                .in("n", Kind.NUM, "8")
                .help("Läuft zu allen Items am Boden, das nächste zuerst. Was du nicht erreichen kannst, bleibt liegen.",
                        "Walks to every item on the ground, nearest first. Items out of reach are left alone.")
                .run(c -> hands(c, "target", GoTo.collect(c.num("n"), Integer.MAX_VALUE)));
        def("act.minexyz", ACTION, STACK, "baue den Block bei x {x} y {y} z {z} ab", "mine the block at x {x} y {y} z {z}").body(Body.ALL)
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Baut genau diesen Block ab. Er muss in Reichweite sein.", "Mines exactly this block. It must be within reach.")
                .run(c -> hands(c, "target", new Dig(c.integer("x"), c.integer("y"), c.integer("z"))));
        def("act.place", ACTION, STACK, "platziere {item} {where}", "place {item} {where}").easy().body(Body.ALL)
                .in("item", Kind.ITEM, "cobblestone").menu("where", SPOTS, "front")
                .help("Nimmt das Item in die Hand und setzt es dorthin. Pflanzt auch Samen.",
                        "Takes the item and places it there. Also plants seeds.")
                .run(c -> hands(c, c.menu("where"), Use.place(c.id("item"), c.menu("where"))));
        def("act.placexyz", ACTION, STACK, "platziere {item} bei x {x} y {y} z {z}", "place {item} at x {x} y {y} z {z}").body(Body.ALL)
                .in("item", Kind.ITEM, "cobblestone").in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Setzt das Item genau an diese Stelle. Sie muss in Reichweite sein und einen Nachbarblock haben.",
                        "Places the item exactly at this position. It must be within reach and next to another block.")
                .run(c -> hands(c, "", Use.placeAt(c.id("item"), c.integer("x"), c.integer("y"), c.integer("z"))));
        def("act.use", ACTION, STACK, "klicke rechts auf Block {where}", "right-click the block {where}").body(Body.ALL)
                .menu("where", SPOTS)
                .help("Ein Rechtsklick, zum Beispiel für Türen, Hebel oder Knochenmehl.",
                        "One right-click, for example for doors, levers or bone meal.")
                .run(c -> hands(c, c.menu("where"), Use.click(c.menu("where"))));
        def("act.hold", ACTION, STACK, "halte Rechtsklick {n} Sekunden", "hold right-click for {n} seconds").body(Body.HANDS)
                .in("n", Kind.NUM, "1")
                .help("Hält die rechte Maustaste, zum Beispiel um einen Bogen zu spannen.",
                        "Holds the right mouse button, for example to draw a bow.")
                .run(c -> c.task(Use.holdFor(c.real("n"))));
        def("act.useitem", ACTION, STACK, "benutze {item} einmal", "use {item} once").body(Body.HANDS)
                .in("item", Kind.ITEM, "ender_pearl")
                .help("Nimmt das Item und klickt einmal rechts. Tränke und Essen werden ganz verbraucht, ein Bogen schießt.",
                        "Takes the item and right-clicks once. Potions and food are used up completely, a bow shoots.")
                .run(c -> hands(c, "target", Use.item(c.id("item"))));
        def("act.usemob", ACTION, STACK, "klicke rechts auf {mob} in Reichweite", "right-click {mob} within reach").body(Body.ALL)
                .in("mob", Kind.MOB, "villager")
                .help("Dreht dich zum nächsten passenden Mob und klickt einmal rechts, zum Beispiel zum Handeln, Füttern, Scheren oder Melken.",
                        "Turns to the nearest matching mob and right-clicks once, for example to trade, feed, shear or milk.")
                .run(c -> hands(c, "target", Use.mob(c.menu("mob"), 4, Use.With.USE)));
        def("act.useall", ACTION, STACK, "klicke reihum auf {mob} im Umkreis {n} mit {item}", "right-click all {mob} within {n} with {item}")
                .body(Body.ALL)
                .in("item", Kind.ITEM, "wheat").in("mob", Kind.MOB, "cow").in("n", Kind.NUM, "8")
                .help("Geht reihum zu jedem dieser Mobs und klickt ihn einmal rechts. Damit fütterst du eine Herde, scherst Schafe oder melkst Kühe.",
                        "Walks to each of these mobs in turn and right-clicks it once. Use it to feed a herd, shear sheep or milk cows.")
                .run(c -> job(c, new Herd(c.menu("mob"), c.num("n"), c.id("item"))));
        def("act.key", ACTION, STACK, "drücke Taste {key} für {n} Sekunden", "press the key {key} for {n} seconds")
                .in("key", Kind.KEY, "key.keyboard.f").in("n", Kind.NUM, "0.1")
                .help("Löst alles aus, was im Spiel auf dieser Taste liegt, auch von anderen Mods. Wartet, solange der Chat oder der Editor offen ist.",
                        "Triggers whatever the game has on this key, including other mods. Waits while the chat or the editor is open.")
                .run(c -> c.task(Use.key(c.menu("key"), c.real("n"))));
        def("act.hit", ACTION, STACK, "schlage zu", "attack").body(Body.HANDS)
                .help("Ein Linksklick, sobald deine Waffe wieder ausgeholt ist.", "One left-click as soon as your weapon is ready.")
                .run(c -> c.task(Use.hit()));
        def("act.hitmob", ACTION, STACK, "greife {mob} in Reichweite an", "attack {mob} within reach").body(Body.ALL)
                .in("mob", Kind.MOB, "#hostile")
                .help("Dreht dich zum nächsten passenden Mob und schlägt einmal zu. Spieler werden nie angegriffen.",
                        "Turns to the nearest matching mob and hits once. Players are never attacked.")
                .run(c -> hands(c, "target", Use.mob(c.menu("mob"), 4, Use.With.HIT)));
        def("act.eat", ACTION, STACK, "iss etwas", "eat something").easy().body(Body.HANDS)
                .help("Sucht Essen im Inventar und isst es. Bei vollem Hungerbalken passiert nichts.",
                        "Finds food in your inventory and eats it. Does nothing when you are full.")
                .run(c -> hands(c, "target", Use.eat()));
        def("act.harvest", ACTION, STACK, "ernte und säe im Umkreis {n}", "harvest and replant within {n}").easy().body(Body.ALL)
                .in("n", Kind.NUM, "8")
                .help("Erntet Feldfrüchte, Melonen, Kürbisse und Zuckerrohr, sät neu und sammelt alles ein. Unreifes bleibt stehen. Höchstens 32 Blöcke weit.",
                        "Harvests crops, melons, pumpkins and sugar cane, replants and picks everything up. Unripe plants are left alone. At most 32 blocks away.")
                .run(c -> job(c, new Farm(c.num("n"))));
        def("act.fish", ACTION, STACK, "angle einmal", "fish once").easy().body(Body.ALL)
                .help("Wirft die Angel aus, wartet auf einen Biss und holt sie ein. Schau dafür aufs Wasser.",
                        "Casts the fishing rod, waits for a bite and reels it in. Look at the water for this.")
                .run(c -> hands(c, "target", new Fish()));
        def("act.pillar", ACTION, STACK, "baue {n} Blöcke nach oben mit {item}", "build {n} blocks up with {item}").body(Body.ALL)
                .in("n", Kind.NUM, "5").in("item", Kind.ITEM, "cobblestone")
                .help("Springt und setzt dabei Blöcke unter dich. Am Ende stehst du oben auf dem Turm.",
                        "Jumps and places blocks below you. You end up on top of the tower.")
                .run(c -> job(c, Build.pillar(c.integer("n"), c.id("item"))));
        def("act.bridge", ACTION, STACK, "baue {n} Blöcke Brücke mit {item}", "build {n} blocks of bridge with {item}").body(Body.ALL)
                .in("n", Kind.NUM, "10").in("item", Kind.ITEM, "cobblestone")
                .help("Baut in Blickrichtung einen Weg über einen Abgrund. Die Figur schleicht dabei rückwärts und fällt nicht herunter.",
                        "Builds a path across a gap in the direction you face. The character sneaks backwards and does not fall off.")
                .run(c -> job(c, Build.bridge(c.integer("n"), c.id("item"))));
        def("act.area", ACTION, STACK, "baue alles zwischen Ort {a} und Ort {b} ab, {n} Blöcke tief",
                "mine everything between place {a} and place {b}, {n} blocks deep").body(Body.ALL)
                .in("a", Kind.VAR, "Ort 1").in("b", Kind.VAR, "Ort 2").in("n", Kind.NUM, "3")
                .help("Gräbt den ganzen Bereich von oben nach unten aus, immer mit dem besten Werkzeug. Merke dir vorher zwei gegenüberliegende "
                        + "Ecken als Orte. Die Tiefe zählt ab dem unteren Ort. Blöcke neben Lava bleiben stehen.",
                        "Digs out the whole area from top to bottom, always with the best tool. Remember two opposite corners as places "
                        + "first. The depth counts from the lower place. Blocks next to lava are left alone.")
                .run(c -> {
                    int[] a = place(c, "a");
                    int[] b = place(c, "b");
                    int[] low = a[1] <= b[1] ? a : b;
                    low[1] -= Math.max(0, c.integer("n"));
                    return job(c, new Quarry(a, b));
                });
        def("act.fill", ACTION, STACK, "fülle alles zwischen Ort {a} und Ort {b} mit {item}, {n} Blöcke hoch",
                "fill everything between place {a} and place {b} with {item}, {n} blocks high").body(Body.ALL)
                .in("a", Kind.VAR, "Ort 1").in("b", Kind.VAR, "Ort 2").in("item", Kind.ITEM, "cobblestone").in("n", Kind.NUM, "1")
                .help("Baut Böden, Mauern und füllt Löcher. Merke dir vorher zwei Ecken als Orte. 1 ist die Schicht auf dem Boden, "
                        + "0 der Boden selbst, zum Beispiel über einem Loch. Was schon steht, bleibt.",
                        "Builds floors and walls and fills holes. Remember two corners as places first. 1 is the layer on top of the ground, "
                        + "0 the ground itself, for example across a hole. Existing blocks stay.")
                .run(c -> {
                    int[] a = place(c, "a");
                    int[] b = place(c, "b");
                    int n = c.integer("n");
                    int low = Math.min(a[1], b[1]);
                    if (n <= 0) {
                        a[1]--;
                        b[1]--;
                    } else {
                        (a[1] >= b[1] ? a : b)[1] = Math.max(Math.max(a[1], b[1]), low + n - 1);
                    }
                    return job(c, new Fill(a, b, c.id("item")));
                });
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
                        c.engine.chat(text.length() > 250 ? text.substring(0, 250) : text);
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
        def("inv.hold", INVENTORY, STACK, "nimm {item} in die Hand", "hold {item}").easy().body(Body.HANDS)
                .in("item", Kind.ITEM, "torch")
                .help("Sucht das Item im ganzen Inventar und nimmt es in die Hand.",
                        "Finds the item anywhere in your inventory and holds it.")
                .run(c -> {
                    String id = c.id("item");
                    return c.task(x -> Hands.holdItem(x.game, id));
                });
        def("inv.tool", INVENTORY, STACK, "nimm bestes Werkzeug für Block {where}", "hold the best tool for the block {where}").easy().body(Body.HANDS)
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
        def("inv.weapon", INVENTORY, STACK, "nimm die beste Waffe", "hold the best weapon").body(Body.HANDS)
                .help("Nimmt Schwert, Axt oder was sonst am meisten Schaden macht. Fast kaputte Waffen werden geschont.",
                        "Takes the sword, axe or whatever deals the most damage. Weapons about to break are spared.")
                .run(c -> c.task(x -> Hands.hold(x.game, Hands.bestWeapon(x.game))));
        def("inv.good", INVENTORY, STACK, "nimm {item} mit mindestens {n} % Haltbarkeit",
                "hold {item} with at least {n} % durability").body(Body.HANDS)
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
        def("inv.offhand", INVENTORY, STACK, "nimm {item} in die zweite Hand", "hold {item} in the off hand").body(Body.HANDS)
                .in("item", Kind.ITEM, "shield")
                .help("Tauscht das Item in die zweite Hand, zum Beispiel einen Schild, Fackeln oder ein Totem.",
                        "Swaps the item into your off hand, for example a shield, torches or a totem.")
                .run(c -> c.task(Gear.moveTo(c.id("item"), Gear.OFFHAND)));
        def("inv.arrange", INVENTORY, STACK, "lege {item} auf Platz {n} der Schnellleiste", "move {item} to hotbar slot {n}").body(Body.HANDS)
                .in("item", Kind.ITEM, "torch").in("n", Kind.NUM, "2")
                .help("Tauscht das Item an diesen Platz, ohne es in die Hand zu nehmen. Gut zum Einrichten am Anfang.",
                        "Swaps the item to this slot without holding it. Useful for setting up at the start.")
                .run(c -> c.task(Gear.moveTo(c.id("item"), Math.max(1, Math.min(9, c.integer("n"))) - 1)));
        def("inv.wear", INVENTORY, STACK, "ziehe {item} an", "put on {item}").body(Body.HANDS)
                .in("item", Kind.ITEM, "elytra")
                .help("Zieht dieses Rüstungsteil an. Was du vorher anhattest, kommt ins Inventar.",
                        "Puts on this piece of armor. What you wore before goes to your inventory.")
                .run(c -> c.task(Gear.wear(c.id("item"))));
        def("inv.armor", INVENTORY, STACK, "ziehe die beste Rüstung an", "put on the best armor").body(Body.HANDS)
                .help("Vergleicht alle Rüstungsteile im Inventar und zieht die stärksten an. Fast kaputte bleiben liegen.",
                        "Compares all armor in your inventory and puts on the strongest. Pieces about to break are left alone.")
                .run(c -> c.task(Gear.best()));
        def("inv.slot", INVENTORY, STACK, "wähle Platz {n} der Schnellleiste", "select hotbar slot {n}")
                .in("n", Kind.NUM, "1")
                .help("Plätze 1 bis 9, wie die Zifferntasten.", "Slots 1 to 9, like the number keys.")
                .run(c -> {
                    c.game.slot(Math.max(1, Math.min(9, c.integer("n"))) - 1);
                    return Flow.NEXT;
                });
        def("inv.open", INVENTORY, STACK, "öffne Behälter {where}", "open the container {where}").body(Body.ALL)
                .menu("where", SPOTS)
                .help("Öffnet eine Truhe, ein Fass, einen Ofen oder eine Werkbank und wartet, bis das Fenster da ist.",
                        "Opens a chest, barrel, furnace or crafting table and waits for its window.")
                .run(c -> hands(c, "target", Store.open(c.menu("where"))));
        def("inv.put", INVENTORY, STACK, "lege {item} aus {from} in den Behälter", "put {item} from {from} into the container").body(Body.HANDS)
                .any("item").menu("from", opts("pack", "dem Rucksack", "backpack", "all", "Rucksack und Schnellleiste",
                        "backpack and hotbar"))
                .help("Räumt Items in den offenen Behälter. Die Schnellleiste bleibt dabei normalerweise unberührt.",
                        "Moves items into the open container. The hotbar is normally left alone.")
                .run(c -> c.task(Store.move(c.id("item"), false, c.menu("from").equals("all"), 0)));
        def("inv.stow", INVENTORY, STACK, "lege {item} in den Behälter, behalte {n}", "put {item} into the container, keep {n}")
                .body(Body.HANDS)
                .in("item", Kind.ITEM, "cobblestone").in("n", Kind.NUM, "64")
                .help("Räumt ganze Stapel ein und achtet darauf, dass du mindestens so viele behältst.",
                        "Puts whole stacks away and makes sure that you keep at least this many.")
                .run(c -> c.task(Store.move(c.id("item"), false, true, c.integer("n"))));
        def("inv.take", INVENTORY, STACK, "nimm {item} aus dem Behälter", "take {item} out of the container").body(Body.HANDS)
                .any("item")
                .help("Holt Items aus dem offenen Behälter in dein Inventar.", "Moves items from the open container to your inventory.")
                .run(c -> c.task(Store.move(c.id("item"), true, false, Integer.MAX_VALUE)));
        def("inv.fetch", INVENTORY, STACK, "nimm {item} aus dem Behälter, bis ich {n} habe", "take {item} from the container until I have {n}")
                .body(Body.HANDS)
                .in("item", Kind.ITEM, "torch").in("n", Kind.NUM, "64")
                .help("Holt ganze Stapel, bis du mindestens so viele im Inventar hast. Gut zum Nachfüllen.",
                        "Takes whole stacks until you have at least this many. Useful for restocking.")
                .run(c -> c.task(Store.move(c.id("item"), true, false, c.integer("n"))));
        def("inv.trade", INVENTORY, STACK, "tausche beim Händler Angebot {n}, so oft es geht", "trade offer {n} with the trader as often as possible")
                .body(Body.HANDS)
                .in("n", Kind.NUM, "1")
                .help("Öffne vorher den Händler mit „klicke rechts auf Dorfbewohner“. Das oberste Angebot hat die Nummer 1.",
                        "Open the trader first with “right-click villager”. The top offer has number 1.")
                .run(c -> c.task(Store.trade(c.integer("n") - 1)));
        def("inv.choose", INVENTORY, STACK, "wähle Angebot {n} im Fenster", "choose option {n} in the window").body(Body.HANDS)
                .in("n", Kind.NUM, "1")
                .help("Für Steinsäge, Zaubertisch und Webstuhl. Lege vorher alles Nötige hinein. Oben links ist Nummer 1.",
                        "For the stonecutter, enchanting table and loom. Put everything you need in first. Number 1 is at the top left.")
                .run(c -> c.task(Store.choose(c.integer("n") - 1)));
        def("inv.click", INVENTORY, STACK, "klicke im Fenster {how} auf Platz {n}", "{how} slot {n} in the window").body(Body.HANDS)
                .menu("how", opts("left", "links", "left-click", "right", "rechts", "right-click",
                        "shift", "mit Umschalt", "shift-click")).in("n", Kind.NUM, "1")
                .help("Für Menüs und besondere Behälter. Platz 1 ist oben links. Ohne Umschalt nimmst du ein Item mit der Maus auf, "
                        + "der nächste Klick legt es ab.",
                        "For menus and special containers. Slot 1 is at the top left. Without shift you pick the item up with the mouse, "
                        + "the next click puts it down.")
                .run(c -> c.task(Store.click(c.integer("n") - 1, GameApi.Click.valueOf(c.menu("how").toUpperCase(Locale.ROOT)))));
        def("inv.close", INVENTORY, STACK, "schließe den Behälter", "close the container").body(Body.HANDS)
                .help("Schließt Truhe oder Werkbank wieder.", "Closes the chest or crafting table again.")
                .run(c -> c.task(Store.close()));
        def("inv.craft", INVENTORY, STACK, "stelle {n} {item} her", "craft {n} {item}").body(Body.HANDS)
                .in("n", Kind.NUM, "4").in("item", Kind.ITEM, "stick")
                .help("Nutzt das Rezeptbuch. Rezepte größer als 2 x 2 brauchen eine offene Werkbank.",
                        "Uses the recipe book. Recipes larger than 2 x 2 need an open crafting table.")
                .run(c -> c.task(Store.craft(c.integer("n"), c.id("item"))));
        def("inv.drop", INVENTORY, STACK, "wirf {n} {item} weg", "drop {n} {item}").body(Body.HANDS)
                .in("n", Kind.NUM, "64").in("item", Kind.ITEM, "dirt")
                .help("Wirft höchstens so viele Items weg.", "Drops at most this many items.")
                .run(c -> c.task(Store.drop(c.integer("n"), c.id("item"))));
    }

    // ---------------------------------------------------------------- Steuerung

    private static void control() {
        def("ctl.wait", CONTROL, STACK, "warte {n} Sekunden", "wait {n} seconds").easy()
                .in("n", Kind.NUM, "1")
                .help("Macht eine Pause. Auch 0,5 geht.", "Pauses. 0.5 works too.")
                .run(c -> c.task(Walk.pause(c.real("n"))));
        def("ctl.waitrange", CONTROL, STACK, "warte {a} bis {b} Sekunden", "wait {a} to {b} seconds").easy()
                .in("a", Kind.NUM, "0.5").in("b", Kind.NUM, "2")
                .help("Macht jedes Mal eine andere, zufällig lange Pause.", "Pauses for a different random time every time.")
                .run(c -> c.task(Walk.pause(c.range("a", "b").any(c.engine.random))));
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
        def("ctl.foreach", CONTROL, STACK, "für jeden Eintrag {v} aus {l}", "for each entry {v} of {l}")
                .in("v", Kind.VAR, "Eintrag").in("l", Kind.LIST, "Liste 1").loop()
                .help("Geht die Liste der Reihe nach durch. Gut für eine Runde über mehrere gemerkte Orte.",
                        "Goes through the list one by one. Useful for a round trip over several remembered places.")
                .run(c -> {
                    List<Object> list = c.engine.list(c.menu("l"));
                    int i = (int) c.memo.count++;
                    if (i >= list.size()) {
                        return Flow.NEXT;
                    }
                    c.engine.setVar(c.menu("v"), list.get(i));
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
        def("ctl.waitmax", CONTROL, STACK, "warte, bis {c}, höchstens {n} Sekunden", "wait until {c}, at most {n} seconds")
                .in("c", Kind.BOOL, "").in("n", Kind.NUM, "10")
                .help("Wartet auf die Bedingung, gibt aber nach dieser Zeit auf. So bleibt das Makro nie hängen.",
                        "Waits for the condition but gives up after this time. That way the macro never gets stuck.")
                .run(c -> {
                    if (!c.memo.visited) {
                        c.memo.limit = c.engine.now() + c.real("n") * 20;
                    }
                    return c.bool("c") || c.engine.now() >= c.memo.limit ? Flow.NEXT : Flow.WAIT;
                });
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
        def("ctl.leave", CONTROL, CAP, "verlasse die Welt", "leave the world")
                .help("Beendet das Makro und trennt die Verbindung, wie im Pausenmenü. Gut für Notfälle, zum Beispiel bei wenig Leben.",
                        "Ends the macro and disconnects, like in the pause menu. Useful in emergencies, for example at low health.")
                .run(c -> {
                    c.engine.leave();
                    return Flow.STOP_SCRIPT;
                });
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
                .get(c -> info(c).matches(c.id("block")));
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
                .get(c -> {
                    String mob = c.menu("mob");
                    return c.game.mobs(c.num("n")).stream().anyMatch(m -> m.matches(mob));
                });
        def("sen.mobs", SENSE, REPORTER, "Anzahl {mob} im Umkreis {n}", "number of {mob} within {n}")
                .in("mob", Kind.MOB, "#hostile").in("n", Kind.NUM, "8")
                .help("Zählt die passenden Mobs in der Nähe.", "Counts the matching mobs nearby.")
                .get(c -> {
                    String mob = c.menu("mob");
                    return (double) c.game.mobs(c.num("n")).stream().filter(m -> m.matches(mob)).count();
                });
        def("sen.sees", SENSE, BOOLEAN, "ist {mob} im Fadenkreuz?", "is {mob} at the crosshair?")
                .in("mob", Kind.MOB, "#hostile")
                .help("Wahr, wenn du genau auf so einen Mob schaust und er in Reichweite ist.",
                        "True if you look exactly at such a mob and it is within reach.")
                .get(c -> {
                    GameApi.Hit hit = c.game.target();
                    return hit != null && hit.mob() != null && hit.mob().matches(c.menu("mob"));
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
        def("sen.here", SENSE, REPORTER, "mein Ort", "my place")
                .help("Dein Standort als x y z in einem Wert. So kannst du dir Orte in Variablen und Listen merken.",
                        "Your position as x y z in one value. Use it to remember places in variables and lists.")
                .get(c -> here(c.game));
        def("sen.placedist", SENSE, REPORTER, "Entfernung zum Ort {v}", "distance to the place {v}")
                .in("v", Kind.VAR, "Ort 1")
                .help("Abstand zu einem gemerkten Ort in Blöcken, Luftlinie.", "Distance to a remembered place in blocks, as the crow flies.")
                .get(c -> {
                    int[] p = place(c, "v");
                    return distance(c.game, p[0], p[1], p[2]);
                });
        def("sen.distance", SENSE, REPORTER, "Entfernung zu x {x} y {y} z {z}", "distance to x {x} y {y} z {z}")
                .in("x", Kind.NUM, "0").in("y", Kind.NUM, "64").in("z", Kind.NUM, "0")
                .help("Abstand in Blöcken, Luftlinie.", "Distance in blocks, as the crow flies.")
                .get(c -> distance(c.game, c.integer("x"), c.integer("y"), c.integer("z")));
        def("sen.faces", SENSE, BOOLEAN, "schaue ich nach {dir}?", "am I facing {dir}?")
                .menu("dir", COMPASS)
                .help("Wahr, wenn du ungefähr in diese Himmelsrichtung schaust.", "True if you are roughly facing this direction.")
                .get(c -> View.facing(c.game) == View.facingIndex(c.menu("dir")));
        def("sen.angle", SENSE, REPORTER, "mein Blick {what}", "my view {what}")
                .menu("what", opts("yaw", "Drehung", "yaw", "pitch", "Neigung", "pitch"))
                .help("Drehung von -180 bis 180, Neigung von -90 (oben) bis 90 (unten).",
                        "Yaw from -180 to 180, pitch from -90 (up) to 90 (down).")
                .get(c -> c.menu("what").equals("pitch") ? c.game.pitch() : Head.wrap(c.game.yaw()));
        def("sen.state", SENSE, BOOLEAN, "bin ich {what}?", "am I {what}?")
                .menu("what", STATES)
                .help("Prüft, was deine Figur gerade macht oder wo sie ist.", "Checks what your character is doing or where it is.")
                .get(c -> c.game.is(c.menu("what")));
        def("sen.stuck", SENSE, BOOLEAN, "stecke ich fest?", "am I stuck?")
                .help("Wahr, wenn du laufen willst, aber seit einer halben Sekunde nicht vorankommst.",
                        "True if you try to walk but have been getting nowhere for half a second.")
                .get(c -> c.engine.stuck() >= 10);
        def("sen.toggle", SENSE, BOOLEAN, "ist {what} an?", "is {what} on?")
                .menu("what", opts("walk", "Dauerlauf", "keep walking", "jump", "Dauerspringen", "keep jumping",
                        "mine", "Dauerabbau", "keep mining", "hit", "Dauerschlagen", "keep attacking",
                        "use", "Dauer-Rechtsklick", "keep right-clicking", "natural", "natürlich bewegen", "natural movement"))
                .help("Wahr, solange diese Dauerfunktion eingeschaltet ist.", "True while this function is switched on.")
                .get(c -> c.menu("what").equals("natural") ? c.engine.natural.on
                        : c.engine.toggles.on(Toggles.Kind.valueOf(c.menu("what").toUpperCase(Locale.ROOT))));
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
        def("sen.slotitem", SENSE, REPORTER, "Item auf Platz {n}", "item in slot {n}")
                .in("n", Kind.NUM, "1")
                .help("Kennung des Items. 1 bis 9 ist die Schnellleiste, 10 bis 36 der Rucksack, 37 bis 40 die Rüstung und 41 die zweite Hand.",
                        "Id of the item. 1 to 9 is the hotbar, 10 to 36 the backpack, 37 to 40 the armor and 41 the off hand.")
                .get(c -> {
                    int n = c.integer("n");
                    Item it = n >= 1 && n <= 41 ? c.game.item(n - 1) : Item.EMPTY;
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
        def("sen.shown", SENSE, REPORTER, "{what} auf Platz {n} im Fenster", "{what} in slot {n} of the window")
                .menu("what", opts("id", "Item", "item", "name", "Name", "name", "count", "Anzahl", "number")).in("n", Kind.NUM, "1")
                .help("Was im offenen Fenster auf diesem Platz liegt. Platz 1 ist oben links. Der Name ist bei Menüs auf Servern die Beschriftung.",
                        "What lies in this slot of the open window. Slot 1 is at the top left. In server menus the name is the label.")
                .get(c -> {
                    int n = c.integer("n") - 1;
                    Item it = n >= 0 && n < c.game.containerSize() ? c.game.containerItem(n) : Item.EMPTY;
                    return switch (c.menu("what")) {
                        case "count" -> (double) Math.max(0, it.count());
                        case "name" -> it.empty() ? "" : c.game.containerName(n);
                        default -> it.empty() ? "" : it.id();
                    };
                });
        def("sen.title", SENSE, REPORTER, "Titel des Fensters", "title of the window")
                .help("Überschrift des offenen Behälters oder Menüs, sonst leer.", "Title of the open container or menu, otherwise empty.")
                .get(c -> c.game.containerTitle());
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
        def("sen.dim", SENSE, BOOLEAN, "bin ich {where}?", "am I in {where}?")
                .menu("where", opts("overworld", "in der Oberwelt", "the Overworld", "the_nether", "im Nether", "the Nether",
                        "the_end", "im Ende", "the End"))
                .help("Prüft, in welcher Dimension du bist.", "Checks which dimension you are in.")
                .get(c -> c.game.dimension().equals(c.menu("where")));
        def("sen.clock", SENSE, REPORTER, "Uhrzeit {what}", "clock {what}")
                .menu("what", opts("hour", "Stunde", "hour", "minute", "Minute", "minute", "second", "Sekunde", "second",
                        "game", "Stunde im Spiel", "hour in the game"))
                .help("Die echte Uhrzeit deines Computers oder die Stunde im Spiel, jeweils von 0 bis 23.",
                        "The real time of your computer or the hour in the game, each from 0 to 23.")
                .get(c -> {
                    LocalTime now = LocalTime.now();
                    return (double) switch (c.menu("what")) {
                        case "minute" -> now.getMinute();
                        case "second" -> now.getSecond();
                        case "game" -> (c.game.dayTime() / 1000 + 6) % 24;
                        default -> now.getHour();
                    };
                });
        def("sen.heard", SENSE, REPORTER, "letzte Chatnachricht", "last chat message")
                .help("Was zuletzt jemand anderes oder das Spiel in den Chat geschrieben hat, seit das Makro läuft.",
                        "What someone else or the game last wrote in chat since the macro started.")
                .get(c -> c.engine.heard());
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

    private static double distance(GameApi g, int x, int y, int z) {
        return Math.sqrt(Math.pow(x + 0.5 - g.x(), 2) + Math.pow(y - g.y(), 2) + Math.pow(z + 0.5 - g.z(), 2));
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
                .help("Eine zufällige Zahl, beide Grenzen eingeschlossen. Mit Komma in einer Grenze kommen auch Kommazahlen heraus.",
                        "A random number, both limits included. With a decimal point in a limit you also get decimal numbers.")
                .get(c -> Math.round(c.range("a", "b").pick(c.engine.random) * 1000) / 1000.0);
        def("op.chance", MATH, BOOLEAN, "mit {n} % Wahrscheinlichkeit", "with {n} % probability")
                .in("n", Kind.NUM, "50")
                .help("Wird bei jeder Frage neu ausgewürfelt. Bei 25 % ist es etwa jedes vierte Mal wahr.",
                        "Rolled anew every time it is asked. With 25 % it is true about every fourth time.")
                .get(c -> c.engine.random.nextDouble() * 100 < c.num("n"));
        compare("op.lt", "<", "Wahr, wenn links weniger ist als rechts.", "True if left is less than right.");
        compare("op.eq", "=", "Wahr, wenn beide gleich sind.", "True if both are equal.");
        compare("op.gt", ">", "Wahr, wenn links mehr ist als rechts.", "True if left is more than right.");
        def("op.between", MATH, BOOLEAN, "ist {x} zwischen {a} und {b} ?", "is {x} between {a} and {b} ?")
                .in("x", Kind.NUM, "5").in("a", Kind.NUM, "1").in("b", Kind.NUM, "10")
                .help("Wahr, wenn die Zahl von a bis b liegt, beide Grenzen eingeschlossen.",
                        "True if the number lies from a to b, both limits included.")
                .get(c -> {
                    double x = c.num("x");
                    Range r = c.range("a", "b");
                    return x >= r.from() - 1e-9 && x <= r.to() + 1e-9;
                });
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
                    Object a = c.value("a");
                    Object b = c.value("b");
                    Range range = b instanceof String s && Values.isNum(a) ? Range.parse(s) : null;
                    if (range != null && sign.equals("=")) {
                        return Values.num(a) >= range.from() && Values.num(a) <= range.to(); // "Höhe = 10 bis 20"
                    }
                    int r = Values.cmp(a, range == null ? b : (Object) range.pick(c.engine.random));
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
        private Body body = Body.NONE;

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

        Builder body(Body b) {
            body = b;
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
            ALL.put(op, new BlockDef(op, cat, shape, rows, help, inputs, branches, loop, easy, body, cmd, eval));
        }
    }
}
