package de.blockmakro.core.act;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.Item;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.Task;

/**
 * Ein Handgriff, nach dem die Figur wieder in die alte Richtung schaut. Sonst würde "gehe vorwärts"
 * nach "baue den Block links ab" nach links laufen.
 *
 * <p>Beim Dauerabbau kommen auch die Neigung und das Werkzeug zurück. Sonst ginge es nach dem
 * Essen mit dem Brot in der Hand weiter oder nach einem Kampf mit dem Boden statt mit dem Stein.
 */
public final class Steady implements Task {
    private final Task task;
    private final boolean mining;
    private final float yaw;
    private final float pitch;
    private final Item tool;
    private boolean done;

    public Steady(GameApi g, boolean mining, Task task) {
        this.task = task;
        this.mining = mining;
        this.yaw = g.yaw();
        this.pitch = g.pitch();
        this.tool = g.item(g.slot());
    }

    @Override
    public boolean tick(Ctx c) {
        done = done || task.tick(c);
        if (!done || mining && !holdTool(c.game)) {
            return false;
        }
        return View.turn(c.game, yaw, mining ? pitch : c.game.pitch());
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
