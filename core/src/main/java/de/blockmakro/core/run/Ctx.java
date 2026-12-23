package de.blockmakro.core.run;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Range;
import de.blockmakro.core.Values;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.model.Block;

/** Was ein Block beim Ausführen sieht: seine Eingaben, sein Skript und das Spiel. */
public final class Ctx {
    public final Engine engine;
    public final Script script;
    public final Block block;
    /** Merkzettel des Blocks, solange er läuft (Zähler, Grenzen). Bei Werteblöcken null. */
    public final Script.Memo memo;
    public final GameApi game;

    Ctx(Engine engine, Script script, Block block, Script.Memo memo) {
        this.engine = engine;
        this.script = script;
        this.block = block;
        this.memo = memo;
        this.game = engine.game;
    }

    public Object value(String name) {
        Block plug = block.plug.get(name);
        return plug != null ? engine.eval(script, plug) : block.lit.getOrDefault(name, "");
    }

    /** Zahl eines Felds. Bei einem Bereich wie "2 bis 5" jedes Mal eine zufällige dazwischen. */
    public double num(String name) {
        Object v = value(name);
        Range range = v instanceof String s ? Range.parse(s) : null;
        return range == null ? Values.num(v) : range.pick(engine.random);
    }

    /** Wie {@link #num}, aber auch zwischen ganzen Zahlen fließend. Für Sekunden und Grad. */
    public double real(String name) {
        Object v = value(name);
        Range range = v instanceof String s ? Range.parse(s) : null;
        return range == null ? Values.num(v) : range.any(engine.random);
    }

    /** Bereich aus zwei Feldern, auch wenn sie vertauscht sind. */
    public Range range(String from, String to) {
        return new Range(num(from), num(to));
    }

    public int integer(String name) {
        return (int) Math.max(-3e7, Math.min(3e7, Math.floor(num(name))));
    }

    public String str(String name) {
        return Values.str(value(name));
    }

    public boolean bool(String name) {
        return Values.bool(value(name));
    }

    /** Gewählter Eintrag einer Liste. */
    public String menu(String name) {
        return block.lit.getOrDefault(name, "");
    }

    /** Kennung eines Items oder Blocks, auch wenn sie aus einer Variablen kommt. */
    public String id(String name) {
        return Ids.norm(value(name));
    }

    public Flow task(Task task) {
        script.task = task;
        return Flow.TASK;
    }
}
