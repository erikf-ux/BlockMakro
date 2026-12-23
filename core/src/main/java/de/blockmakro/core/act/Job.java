package de.blockmakro.core.act;

import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/** Eine größere Aufgabe aus vielen kleinen Schritten, zum Beispiel ein ganzes Feld ernten. */
abstract class Job implements Task {
    private Task step;

    /** Plant mit {@link #go} den nächsten Schritt oder wartet einen Tick. Liefert true, wenn alles fertig ist. */
    abstract boolean plan(Ctx c);

    /** Ein Schritt hat nicht geklappt. Wer weitermachen will, überschreibt das. */
    void failed(MacroError e) {
        throw e;
    }

    final void go(Task next) {
        step = next;
    }

    @Override
    public final boolean tick(Ctx c) {
        // Was sofort fertig ist, kostet keinen Tick. Mehr als ein paar Schritte auf einmal macht aber niemand.
        for (int i = 0; i < 4; i++) {
            if (step == null) {
                if (plan(c)) {
                    return true;
                }
                if (step == null) {
                    return false;
                }
            }
            MacroError problem = null;
            try {
                if (!step.tick(c)) {
                    return false;
                }
            } catch (MacroError e) {
                problem = e;
            }
            end(c);
            if (problem != null) {
                failed(problem);
            }
        }
        return false;
    }

    @Override
    public final void end(Ctx c) {
        if (step != null) {
            Task done = step;
            step = null;
            done.end(c);
        }
    }
}
