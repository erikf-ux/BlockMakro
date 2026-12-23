package de.blockmakro.core.run;

import de.blockmakro.core.model.Block;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

/** Ein laufendes Skript mit seinem Stapel aus Schleifen, Bedingungen und eigenen Blöcken. */
public final class Script {

    /** Merkzettel eines Blocks, der mehrmals gefragt wird, zum Beispiel einer Schleife. */
    public static final class Memo {
        public boolean visited;
        public double count;
        public double limit;
        long tick;
        long data;
    }

    enum Kind { TOP, LOOP, IF, CALL }

    static final class Frame {
        final Kind kind;
        final Block owner;
        final Map<String, Object> params;
        Block cur;
        Memo memo;

        Frame(Kind kind, Block owner, Block cur, Map<String, Object> params) {
            this.kind = kind;
            this.owner = owner;
            this.cur = cur;
            this.params = params;
        }
    }

    final Block first;
    final Deque<Frame> stack = new ArrayDeque<>();
    Task task;
    Ctx taskCtx;
    /** So viele Ticks zögert die Figur noch, bevor die Handlung beginnt. */
    int delay;
    /** Zählt jede Änderung an Variablen und Listen, siehe {@link Engine}. */
    long data;
    boolean done;
    /** Hat dieses Skript im laufenden Einzelschritt schon einen Block ausgeführt? */
    boolean stepped;
    int depth;
    Block evaluating;

    Script(Block first) {
        this.first = first;
    }

    /** Merkt, dass gerechnet wurde. Rechenschleifen dürfen dadurch mehrmals je Tick laufen. */
    public void touchData() {
        data++;
    }

    /** Wert eines Parameters im innersten eigenen Block. */
    public Object param(String name) {
        for (Frame f : stack) {
            if (f.kind == Kind.CALL) {
                Object v = f.params.get(name);
                return v == null ? "" : v;
            }
        }
        return "";
    }

    /** Block, der gerade an der Reihe ist. */
    Block current() {
        if (task != null) {
            return taskCtx.block;
        }
        for (Frame f : stack) {
            if (f.cur != null) {
                return f.cur;
            }
        }
        return null;
    }
}
