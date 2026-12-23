package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.run.Task;

/**
 * Ein Handgriff, nach dem die Figur wieder in die alte Richtung schaut. Sonst würde "gehe vorwärts"
 * nach "baue den Block links ab" nach links laufen.
 *
 * <p>Bei Dauerabbau und Dauerschlagen kommen auch die Neigung und das Werkzeug zurück. Sonst ginge es
 * nach dem Essen mit dem Brot in der Hand weiter oder nach einem Kampf mit dem Boden statt mit dem Stein.
 */
public final class Steady implements Task {
    private final Task task;
    private final double yaw;
    /** Neigung, zu der es zurückgeht. NaN heißt: so lassen, wie sie dann ist. */
    private double pitch;
    private final Item tool;
    private boolean done;

    /**
     * @param pitch auch die Neigung zurückholen
     * @param tool auch das Werkzeug wieder in die Hand nehmen
     */
    public Steady(Engine e, boolean pitch, boolean tool, Task task) {
        this.task = task;
        this.yaw = e.head.yaw();
        this.pitch = pitch ? e.head.pitch() : Double.NaN;
        this.tool = tool ? e.game.item(e.game.slot()) : Item.EMPTY;
    }

    @Override
    public boolean tick(Ctx c) {
        if (!done) {
            if (!task.tick(c)) {
                return false;
            }
            done = true;
            pitch = Double.isNaN(pitch) ? c.engine.head.pitch() : pitch;
        }
        return holdTool(c.game) && c.engine.head.turn(yaw, pitch);
    }

    private boolean holdTool(GameApi g) {
        if (tool.empty() || g.item(g.slot()).id().equals(tool.id())) {
            return true;
        }
        int slot = Hands.find(g, tool::equals);
        return slot < 0 || Hands.hold(g, slot);
    }

    @Override
    public void end(Ctx c) {
        task.end(c);
    }
}
