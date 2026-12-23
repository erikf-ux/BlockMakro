package de.blockmakro.core.model;

import de.blockmakro.core.Lang;
import de.blockmakro.core.Txt;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Flow;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bauplan einer Blockart: Aussehen, Eingaben, Hilfe und Verhalten. */
public final class BlockDef {
    /** Verhalten eines Befehls. */
    public interface Cmd {
        Flow run(Ctx c);
    }

    /** Verhalten eines Werteblocks. */
    public interface Eval {
        Object get(Ctx c);
    }

    private static final Pattern SLOT = Pattern.compile("\\{(\\w+)}");

    public final String op;
    public final Category cat;
    public final Shape shape;
    /** Eine Beschriftung je Zeile. Zeile 2 steht über dem zweiten Zweig. */
    public final List<Txt> rows;
    public final Txt help;
    public final List<InputDef> inputs;
    /** Zahl der Zweige, in die Befehle passen. */
    public final int branches;
    public final boolean loop;
    /** Im Einsteigermodus sichtbar. */
    public final boolean easy;
    /** Was der Block von der Figur braucht, solange er läuft. */
    public final Body body;
    public final Cmd cmd;
    public final Eval eval;

    private final List<List<Object>> tokensDe = new ArrayList<>();
    private final List<List<Object>> tokensEn = new ArrayList<>();

    public BlockDef(String op, Category cat, Shape shape, List<Txt> rows, Txt help, List<InputDef> inputs,
            int branches, boolean loop, boolean easy, Body body, Cmd cmd, Eval eval) {
        this.op = op;
        this.cat = cat;
        this.shape = shape;
        this.rows = List.copyOf(rows);
        this.help = help;
        this.inputs = List.copyOf(inputs);
        this.branches = branches;
        this.loop = loop;
        this.easy = easy;
        this.body = body;
        this.cmd = cmd;
        this.eval = eval;
        for (Txt row : rows) {
            tokensDe.add(split(row.de()));
            tokensEn.add(split(row.en()));
        }
    }

    /** Platzhalter für einen Block aus einer neueren Fassung der Mod. */
    public static BlockDef unknown(String op, boolean reporter) {
        String name = op.replace('{', '(').replace('}', ')');
        return new BlockDef(op, Category.OWN, reporter ? Shape.REPORTER : Shape.STACK,
                List.of(Txt.of("unbekannter Block: " + name, "unknown block: " + name)),
                Txt.of("Diesen Block kennt deine Fassung der Mod nicht. Er bleibt im Projekt erhalten.",
                        "Your version of the mod does not know this block. It stays in the project."),
                List.of(), 0, false, false, Body.NONE, null, null);
    }

    public boolean isUnknown() {
        return cmd == null && eval == null && shape != Shape.HAT;
    }

    private List<Object> split(String text) {
        List<Object> out = new ArrayList<>();
        Matcher m = SLOT.matcher(text);
        int at = 0;
        while (m.find()) {
            addText(out, text.substring(at, m.start()));
            out.add(input(m.group(1)));
            at = m.end();
        }
        addText(out, text.substring(at));
        return out;
    }

    private static void addText(List<Object> out, String s) {
        String t = s.trim();
        if (!t.isEmpty()) {
            out.add(t);
        }
    }

    /** Texte (String) und Eingabefelder (InputDef) einer Zeile in Lesereihenfolge. */
    public List<Object> tokens(int row, Lang lang) {
        return (lang == Lang.EN ? tokensEn : tokensDe).get(row);
    }

    public InputDef input(String name) {
        for (InputDef i : inputs) {
            if (i.name().equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException(op + ": unbekanntes Feld " + name);
    }

    public boolean isReporter() {
        return shape == Shape.REPORTER || shape == Shape.BOOLEAN;
    }

    /** Darf darunter etwas angehängt werden? */
    public boolean takesNext() {
        return shape == Shape.HAT || shape == Shape.STACK;
    }

    /** Darf er unter einem anderen Block hängen? */
    public boolean takesPrev() {
        return shape == Shape.STACK || shape == Shape.CAP;
    }
}
