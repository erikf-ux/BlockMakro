package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import de.blockmakro.core.run.Task;

/** Wirft die Angel aus, wartet auf einen Biss und holt sie wieder ein. */
public final class Fish implements Task {
    /** Ohne Verzauberung dauert ein Biss höchstens gut eine halbe Minute, unter einem Dach doppelt so lang. */
    private static final int PATIENCE = 20 * 90;

    private int casts;
    private int pause;
    private int waited;
    private int react = -1;
    private boolean reeled;

    @Override
    public boolean tick(Ctx c) {
        GameApi g = c.game;
        int bobber = g.bobber();
        if (reeled) {
            // Der Fang fliegt noch einen Moment lang zur Figur.
            pause = bobber < 0 ? pause + 1 : pause;
            return pause > 12 || ++waited > 60;
        }
        if (bobber < 0) {
            if (!Hands.holdItem(g, "fishing_rod") || pause-- > 0) {
                return false;
            }
            if (++casts > 4) {
                throw new MacroError("Die Angel lässt sich hier nicht auswerfen.", "The fishing rod cannot be cast here.");
            }
            g.use();
            pause = 15;
            return false;
        }
        casts = 0;
        if (bobber > 0) {
            if (react < 0) {
                react = c.engine.natural.on ? 3 + c.engine.random.nextInt(9) : 2;
            }
            if (react-- == 0) {
                g.use();
                reeled = true;
                pause = 0;
                waited = 0;
            }
            return false;
        }
        react = -1;
        if (++waited > PATIENCE) {
            throw new MacroError("Hier beißt nichts an. Schau so, dass der Schwimmer im Wasser landet.",
                    "Nothing is biting here. Look so that the bobber lands in water.");
        }
        return false;
    }
}
