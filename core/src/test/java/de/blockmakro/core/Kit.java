package de.blockmakro.core;

import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.run.Engine;

/** Kleine Helfer, um Skripte in Tests kurz zu schreiben. */
public final class Kit {
    public final SimGame game = new SimGame();
    public final Engine engine = new Engine(game);
    public final Project project = new Project("Test");

    /** Block mit Werten: {@code b("move.walk", "dir", "forward", "n", "5")}. */
    public Block b(String op, Object... args) {
        Block b = project.create(op);
        for (int i = 0; i < args.length; i += 2) {
            if (args[i + 1] instanceof Block v) {
                b.with((String) args[i], v);
            } else {
                b.with((String) args[i], Values.str(args[i + 1]));
            }
        }
        return b;
    }

    public Block in(Block outer, Block... inner) {
        return in(outer, 0, inner);
    }

    public Block in(Block outer, int branch, Block... inner) {
        outer.setBranch(branch, chain(inner));
        return outer;
    }

    public static Block chain(Block... blocks) {
        for (int i = 0; i + 1 < blocks.length; i++) {
            blocks[i].setNext(blocks[i + 1]);
        }
        return blocks.length == 0 ? null : blocks[0];
    }

    public Block var(String name) {
        return b("var.get", "v", name);
    }

    public Kit script(Block... blocks) {
        project.scripts.add(chain(blocks));
        return this;
    }

    public Kit start(Block... blocks) {
        Block hat = b("event.start");
        hat.setNext(chain(blocks));
        project.scripts.add(hat);
        return this;
    }

    /** Startet das Projekt und lässt es höchstens so viele Ticks laufen. Liefert die gebrauchten Ticks. */
    public int run(int maxTicks) {
        engine.start(project);
        return more(maxTicks);
    }

    public int more(int maxTicks) {
        for (int i = 0; i < maxTicks; i++) {
            if (engine.state() != Engine.State.RUNNING) {
                return i;
            }
            engine.tick();
            game.physics();
        }
        return maxTicks;
    }

    public String error() {
        Engine.Notice n = engine.notice();
        return n != null && n.error() ? n.text().de() : null;
    }
}
