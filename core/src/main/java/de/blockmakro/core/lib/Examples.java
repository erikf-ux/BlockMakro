package de.blockmakro.core.lib;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Lang;
import de.blockmakro.core.Range;
import de.blockmakro.core.Txt;
import de.blockmakro.core.Values;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.Proc;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import java.util.List;

/** Fertige Beispielprojekte zum Ausprobieren und Umbauen. */
public final class Examples {
    private interface Maker {
        void fill(Kit k);
    }

    /** Ein Beispiel mit Titel und kurzer Anleitung. */
    public record Example(Txt title, Txt about, Maker maker) {
        public Project create(Lang lang) {
            Kit k = new Kit(new Project(title.get(lang)), lang);
            maker.fill(k);
            ProjectIO.addMissingNames(k.project);
            return k.project;
        }
    }

    public static final List<Example> ALL = List.of(
            new Example(Txt.of("Stripmine", "Strip mine"),
                    Txt.of("Gräbt einen Gang und setzt Fackeln. Stell dich mit Spitzhacke und Fackeln an den Anfang und schau in die Richtung.",
                            "Digs a tunnel and places torches. Stand at the start with a pickaxe and torches, facing the way."),
                    Examples::stripMine),
            new Example(Txt.of("Weizenfarm", "Wheat farm"),
                    Txt.of("Erntet reife Pflanzen und sät neu. Stell dich vor die linke Ecke des Felds und schau über das Feld.",
                            "Harvests ripe plants and replants. Stand in front of the left corner of the field, looking across it."),
                    Examples::wheatFarm),
            new Example(Txt.of("Baumfäller", "Lumberjack"),
                    Txt.of("Fällt Bäume in der Nähe, bis du 32 Stämme hast, und sammelt sie ein.",
                            "Chops trees nearby until you have 32 logs and picks them up."),
                    Examples::lumberjack),
            new Example(Txt.of("Treppe nach unten", "Stairs down"),
                    Txt.of("Gräbt eine Treppe in die Tiefe und hält vor Lava und Höhlen an.",
                            "Digs stairs downwards and stops at lava and caves."),
                    Examples::stairs),
            new Example(Txt.of("Aufpasser", "Guard"),
                    Txt.of("Isst bei Hunger, wehrt Monster ab und warnt bei vollem Inventar. Läuft, bis du stoppst.",
                            "Eats when hungry, fights off monsters and warns about a full inventory. Runs until you stop it."),
                    Examples::guard),
            new Example(Txt.of("Bruchstein-Generator", "Cobblestone generator"),
                    Txt.of("Baut dauerhaft den Bruchstein im Fadenkreuz ab und wechselt abgenutzte Spitzhacken. Taste R schaltet um.",
                            "Keeps mining the cobblestone at your crosshair and swaps worn pickaxes. Press R to toggle."),
                    Examples::generator),
            new Example(Txt.of("Seitwärts ernten", "Sideways harvest"),
                    Txt.of("Schaut nach vorne, läuft seitwärts hin und her und erntet dabei alles Reife. Stell dich vor eine Reihe zwischen zwei Wänden "
                            + "und schau die erste Pflanze an.",
                            "Looks ahead, walks sideways back and forth and harvests everything ripe. Stand in front of a row between two walls "
                            + "and look at the first plant."),
                    Examples::sideways),
            new Example(Txt.of("Angler", "Angler"),
                    Txt.of("Angelt, bis dein Inventar voll oder die Angel fast kaputt ist. Nimm eine Angel in die Hand und schau aufs Wasser.",
                            "Fishes until your inventory is full or the rod is nearly broken. Hold a fishing rod and look at the water."),
                    Examples::angler),
            new Example(Txt.of("Monsterfarm", "Monster farm"),
                    Txt.of("Schlägt jedes Monster vor dir, isst bei Hunger und hört bei wenig Leben auf. Stell dich vor den Auslass deiner Farm.",
                            "Hits every monster in front of you, eats when hungry and stops at low health. Stand in front of your farm's exit."),
                    Examples::monsterFarm),
            new Example(Txt.of("Grube ausheben", "Dig a pit"),
                    Txt.of("Merkt sich zwei Ecken und gräbt alles dazwischen aus. Taste B: erste Ecke, N: zweite Ecke, M: graben.",
                            "Remembers two corners and digs out everything in between. Press B for the first corner, N for the second, M to dig."),
                    Examples::pit),
            new Example(Txt.of("Umschalten per Taste", "Toggle keys"),
                    Txt.of("Schaltet mit einem Tastendruck an und wieder aus. R: laufen, V: abbauen, B: Monster schlagen, N: natürlich bewegen.",
                            "Switches on and off with one key press. R: walk, V: mine, B: hit monsters, N: natural movement."),
                    Examples::toggleKeys));

    private Examples() {
    }

    private static void stripMine(Kit k) {
        String steps = k.t("Schritte", "steps");
        Block stop = k.b("op.not", "a", k.b("op.or", "a", k.b("sen.danger", "what", "lava"), "b", k.b("sen.full")));
        k.script(30, 30, k.b("event.start"),
                k.b("var.set", "v", steps, "x", 0),
                k.in(k.b("ctl.while", "c", k.b("op.and", "a", k.b("op.lt", "a", k.var(steps), "b", 50), "b", stop)),
                        k.b("inv.tool", "where", "front_up"),
                        k.b("act.mine", "where", "front_up"),
                        k.b("act.mine", "where", "front"),
                        k.b("move.walk", "dir", "forward", "n", 1),
                        k.b("var.change", "v", steps, "x", 1),
                        k.in(k.b("ctl.if", "c", k.b("op.and", "a", k.b("op.eq", "a", k.b("op.mod", "a", k.var(steps), "b", 8), "b", 0),
                                "b", k.b("op.gt", "a", k.b("sen.count", "item", "torch"), "b", 0))),
                                k.b("act.place", "item", "torch", "where", "back"))),
                k.b("act.say", "text", k.b("op.join", "a", k.t("Fertig nach Blöcken: ", "Done after blocks: "), "b", k.var(steps))),
                k.b("act.sound"));
    }

    private static void wheatFarm(Kit k) {
        String row = k.t("Reihe", "row");
        Proc harvest = k.proc(k.t("ernte vorne", "harvest in front"), 430, 30,
                k.in(k.b("ctl.if", "c", k.b("sen.ripe", "where", "front")),
                        k.b("act.mine", "where", "front"),
                        k.in(k.b("ctl.if", "c", k.b("op.gt", "a", k.b("sen.count", "item", "wheat_seeds"), "b", 0)),
                                k.b("act.place", "item", "wheat_seeds", "where", "front"))));
        Proc side = k.project.addProc(k.t("Seitenwechsel", "change row"));
        side.params.add(new Proc.Param(k.t("rechts", "right"), true));
        String right = side.params.get(0).name();
        k.define(side, 430, 230,
                k.in(k.in(k.b("ctl.ifelse", "c", k.b("own.argbool", "name", right)), 0,
                        k.b("move.turn", "dir", "right", "n", 90), k.project.createCall(harvest), k.b("move.walk", "n", 1),
                        k.b("move.turn", "dir", "right", "n", 90)), 1,
                        k.b("move.turn", "dir", "left", "n", 90), k.project.createCall(harvest), k.b("move.walk", "n", 1),
                        k.b("move.turn", "dir", "left", "n", 90)));
        Block odd = k.b("op.eq", "a", k.b("op.mod", "a", k.var(row), "b", 2), "b", 1);
        k.script(30, 30, k.b("event.start"),
                k.in(k.b("ctl.count", "v", row, "a", 1, "b", 4),
                        k.in(k.b("ctl.while", "c", k.b("sen.is", "where", "front_down", "block", "farmland")),
                                k.project.createCall(harvest),
                                k.b("move.walk", "dir", "forward", "n", 1)),
                        k.in(k.b("ctl.if", "c", k.b("op.lt", "a", k.var(row), "b", 4)),
                                k.project.createCall(side).with(right, odd))),
                k.b("act.say", "text", k.t("Das Feld ist fertig.", "The field is done.")));
    }

    private static void lumberjack(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.in(k.b("ctl.while", "c", k.b("op.and", "a", k.b("op.lt", "a", k.b("sen.count", "item", "#logs"), "b", 32),
                        "b", k.b("sen.near", "block", "#logs", "n", 16))),
                        k.b("act.minenear", "block", "#logs", "n", 16),
                        k.b("act.collect", "n", 6)),
                // Wenn das Laub zerfällt, fallen noch Stämme herunter.
                k.in(k.b("ctl.repeat", "n", 4), k.b("act.collect", "n", 16), k.b("ctl.wait", "n", 5)),
                k.b("act.say", "text", k.b("op.join", "a", k.t("Stämme: ", "Logs: "), "b", k.b("sen.count", "item", "#logs"))));
    }

    private static void stairs(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.in(k.b("ctl.repeat", "n", 20),
                        k.b("inv.tool", "where", "front"),
                        k.b("act.mine", "where", "front_up"),
                        k.b("act.mine", "where", "front"),
                        k.b("act.mine", "where", "front_down"),
                        k.in(k.b("ctl.if", "c", k.b("op.or", "a", k.b("sen.danger", "what", "lava"), "b", k.b("sen.danger", "what", "drop"))),
                                k.b("act.say", "text", k.t("Vorsicht, hier geht es nicht weiter!", "Careful, no further here!")),
                                k.b("ctl.stop")),
                        k.b("move.walk", "dir", "forward", "n", 1)));
    }

    private static void guard(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.in(k.b("ctl.forever"),
                        k.in(k.b("ctl.if", "c", k.b("sen.mob", "mob", "#hostile", "n", 4)),
                                k.b("inv.weapon"), k.b("act.hitmob", "mob", "#hostile")),
                        k.in(k.b("ctl.if", "c", k.b("op.lt", "a", k.b("sen.stat", "what", "food"), "b", 14)), k.b("act.eat"))));
        k.script(30, 230, k.b("event.full"),
                k.b("act.say", "text", k.t("Dein Inventar ist voll!", "Your inventory is full!")), k.b("act.sound"));
        k.script(30, 310, k.b("event.health", "n", 6),
                k.b("act.say", "text", k.t("Wenig Leben, das Makro stoppt.", "Low health, the macro stops.")), k.b("ctl.stop"));
    }

    private static void generator(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.b("inv.good", "item", "#pickaxes", "n", 5),
                k.b("act.keepmine", "on", "on", "block", "cobblestone"));
        k.script(30, 150, k.b("event.key", "key", "key.keyboard.r"),
                k.b("act.keepmine", "on", "toggle", "block", "cobblestone"));
        k.script(30, 240, k.b("event.worn", "what", "hand", "n", 5),
                k.in(k.in(k.b("ctl.ifelse", "c", k.b("sen.good", "item", "#pickaxes", "n", 5)), 0,
                        k.b("inv.good", "item", "#pickaxes", "n", 5)), 1,
                        k.b("act.say", "text", k.t("Keine gute Spitzhacke mehr, ich höre auf.", "No good pickaxe left, I am stopping.")),
                        k.b("act.sound"),
                        k.b("ctl.stop")));
    }

    private static void sideways(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.b("nat.on", "on", "on"),
                k.b("act.keepmine", "on", "on", "block", Ids.RIPE),
                k.b("move.keep", "dir", "left", "on", "on"));
        k.script(30, 170, k.b("event.stuck", "n", new Range(0.5, 1)),
                k.b("move.keep", "dir", "reverse", "on", "on"));
        k.script(30, 260, k.b("event.full"),
                k.b("act.say", "text", k.t("Dein Inventar ist voll!", "Your inventory is full!")), k.b("act.sound"), k.b("ctl.stop"));
    }

    private static void angler(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.b("nat.on", "on", "on"),
                k.in(k.b("ctl.until", "c", k.b("op.or", "a", k.b("sen.full"), "b", k.b("sen.worn", "what", "hand", "n", 5))),
                        k.b("act.fish"),
                        k.b("ctl.waitrange", "a", 0.3, "b", 1.5),
                        k.in(k.b("ctl.if", "c", k.b("op.chance", "n", 10)), k.b("nat.look"))),
                k.b("act.say", "text", k.t("Fertig geangelt.", "Done fishing.")),
                k.b("act.sound"));
    }

    private static void monsterFarm(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.b("nat.on", "on", "on"),
                k.b("inv.weapon"),
                k.b("act.keephit", "on", "on", "mob", "#hostile", "a", 0, "b", 0.3),
                k.in(k.b("ctl.forever"),
                        k.b("move.lookmob", "mob", "#hostile", "n", 4),
                        k.in(k.b("ctl.if", "c", k.b("op.lt", "a", k.b("sen.stat", "what", "food"), "b", 14)), k.b("act.eat")),
                        k.b("ctl.waitrange", "a", 0.1, "b", 0.4)));
        k.script(30, 290, k.b("event.health", "n", 8),
                k.b("act.say", "text", k.t("Wenig Leben, das Makro stoppt.", "Low health, the macro stops.")), k.b("ctl.stop"));
    }

    private static void pit(Kit k) {
        String one = k.t("Ecke 1", "corner 1");
        String two = k.t("Ecke 2", "corner 2");
        k.script(30, 30, k.b("event.key", "key", "key.keyboard.b"),
                k.b("move.save", "v", one), k.b("act.say", "text", k.t("Erste Ecke gemerkt.", "First corner remembered.")));
        k.script(30, 120, k.b("event.key", "key", "key.keyboard.n"),
                k.b("move.save", "v", two), k.b("act.say", "text", k.t("Zweite Ecke gemerkt.", "Second corner remembered.")));
        k.script(30, 210, k.b("event.key", "key", "key.keyboard.m"),
                k.b("act.area", "a", one, "b", two, "n", 3),
                k.b("act.say", "text", k.t("Die Grube ist fertig.", "The pit is done.")), k.b("act.sound"));
    }

    private static void toggleKeys(Kit k) {
        k.script(30, 30, k.b("event.start"),
                k.b("act.say", "text", k.t("R: laufen, V: abbauen, B: schlagen, N: natürlich bewegen", "R: walk, V: mine, B: hit, N: natural movement")));
        k.script(30, 120, k.b("event.key", "key", "key.keyboard.r"), k.b("move.keep", "dir", "forward", "on", "toggle"));
        k.script(30, 210, k.b("event.key", "key", "key.keyboard.v"), k.b("act.keepmine", "on", "toggle", "block", Ids.ANY));
        k.script(30, 300, k.b("event.key", "key", "key.keyboard.b"),
                k.b("act.keephit", "on", "toggle", "mob", "#hostile", "a", 0, "b", 0.2));
        k.script(30, 390, k.b("event.key", "key", "key.keyboard.n"), k.b("nat.on", "on", "toggle"));
    }

    /** Kurzschreibweise zum Zusammensetzen. */
    private record Kit(Project project, Lang lang) {
        String t(String de, String en) {
            return lang == Lang.EN ? en : de;
        }

        Block b(String op, Object... args) {
            Block b = project.create(op);
            for (int i = 0; i < args.length; i += 2) {
                String name = (String) args[i];
                if (!name.equals("name")) {
                    b.def.input(name); // Tippfehler sofort melden
                }
                if (args[i + 1] instanceof Block v) {
                    b.with(name, v);
                } else if (args[i + 1] instanceof Range r) {
                    b.with(name, Range.tidy(Values.str(r.from()) + "-" + Values.str(r.to()), lang));
                } else {
                    b.with(name, Values.str(args[i + 1]));
                }
            }
            return b;
        }

        Block var(String name) {
            return b("var.get", "v", name);
        }

        Block in(Block outer, Block... inner) {
            return in(outer, 0, inner);
        }

        Block in(Block outer, int branch, Block... inner) {
            outer.setBranch(branch, chain(inner));
            return outer;
        }

        Block chain(Block... blocks) {
            for (int i = 0; i + 1 < blocks.length; i++) {
                blocks[i].setNext(blocks[i + 1]);
            }
            return blocks[0];
        }

        void script(int x, int y, Block... blocks) {
            Block first = chain(blocks);
            first.x = x;
            first.y = y;
            project.scripts.add(first);
        }

        Proc proc(String name, int x, int y, Block... body) {
            Proc proc = project.addProc(name);
            define(proc, x, y, body);
            return proc;
        }

        void define(Proc proc, int x, int y, Block... body) {
            Block define = project.create("own.define");
            define.proc = proc;
            define.setNext(chain(body));
            define.x = x;
            define.y = y;
            project.scripts.add(define);
        }
    }
}
