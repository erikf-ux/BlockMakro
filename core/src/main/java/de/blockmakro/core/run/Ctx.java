package de.blockmakro.core.run;

import de.blockmakro.core.Ids;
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

    public double num(String name) {
        return Values.num(value(name));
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
