package de.blockmakro.core.ui;

import de.blockmakro.core.SimGame;
import de.blockmakro.core.lib.Examples;
import de.blockmakro.core.run.Engine;
import java.awt.Color;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/** Erzeugt Bilder des Editors zum Anschauen: java … Preview Zielordner. */
public final class Preview {
    static final int W = 960;
    static final int H = 540;

    final TestHost host = new TestHost();
    final SimGame game = new SimGame();
    final Editor editor;

    Preview() throws Exception {
        Path dir = Files.createTempDirectory("blockmakro");
        Settings s = new Settings(dir.resolve("settings.json"));
        s.lesson = -1;
        editor = new Editor(host, new Engine(game), s, new Projects(dir.resolve("projekte")));
        editor.resize(W, H);
    }

    void shot(String file, double mx, double my) throws Exception {
        shot(file, mx, my, 2);
    }

    void shot(String file, double mx, double my, int scale) throws Exception {
        ImageCanvas c = null;
        for (int i = 0; i < 2; i++) {
            c = new ImageCanvas(W, H, scale, new Color(0x6E9A57));
            editor.render(c, mx, my);
        }
        if (!c.balanced()) {
            throw new IllegalStateException("push/pop oder clip/unclip nicht ausgeglichen: " + file);
        }
        ImageIO.write(c.image, "png", new File(file));
        System.out.println(file + "  " + c.fills + " Rechtecke");
    }

    static void scene(String file, double mx, double my, Consumer<Preview> setup) throws Exception {
        Preview p = new Preview();
        p.editor.render(new ImageCanvas(W, H, 1, Color.BLACK), 0, 0);
        setup.accept(p);
        p.shot(file, mx, my);
    }

    public static void main(String[] args) throws Exception {
        String out = args[0] + "/";
        scene(out + "1_stripmine.png", 500, 300, p -> {
            p.editor.openExample(Examples.ALL.get(0));
            p.editor.palette.show(de.blockmakro.core.model.Category.CONTROL);
        });
        scene(out + "2_farm.png", 500, 300, p -> {
            p.editor.openExample(Examples.ALL.get(1));
            p.editor.settings.easy = false;
            p.editor.palette.show(de.blockmakro.core.model.Category.SENSE);
        });
        scene(out + "3_tutorial.png", 700, 480, p -> {
            de.blockmakro.core.model.Project t = new de.blockmakro.core.model.Project("Mein Makro");
            de.blockmakro.core.model.Block hat = t.create("event.start");
            de.blockmakro.core.model.Block walk = t.create("move.walk").with("n", "3");
            hat.setNext(walk);
            walk.setNext(t.create("ctl.while"));
            hat.x = 40;
            hat.y = 40;
            t.scripts.add(hat);
            p.editor.openNew(t);
            p.editor.settings.lesson = 6;
            p.editor.palette.show(de.blockmakro.core.model.Category.CONTROL);
        });
        scene(out + "4_projekte.png", 500, 300, p -> {
            p.editor.openExample(Examples.ALL.get(2));
            p.editor.openExample(Examples.ALL.get(3));
            p.editor.dialogs.projects();
        });
        scene(out + "5_hilfe.png", 300, 200, p -> p.editor.dialogs.help());
        scene(out + "6_auswahl.png", 470, 260, p -> {
            p.editor.openExample(Examples.ALL.get(0));
            p.editor.dialogs.pick(de.blockmakro.core.lib.Library.get("sen.is").input("block"), "stone", v -> { });
        });
        scene(out + "7_fehler.png", 700, 480, p -> {
            p.game.set(0, 64, 1, "bedrock");
            p.editor.openExample(Examples.ALL.get(3));
            p.editor.engine.start(p.editor.work.project);
            for (int i = 0; i < 100; i++) {
                p.editor.engine.tick();
                p.game.physics();
            }
        });
        scene(out + "8_laeuft_dunkel.png", 700, 480, p -> {
            p.game.groundY = 100;
            p.editor.settings.dark = true;
            p.editor.openExample(Examples.ALL.get(0));
            p.editor.engine.start(p.editor.work.project);
            for (int i = 0; i < 60; i++) {
                p.editor.engine.tick();
                p.game.physics();
            }
        });
        scene(out + "9_ziehen.png", 420, 118, p -> {
            p.editor.openExample(Examples.ALL.get(2));
            p.editor.palette.show(de.blockmakro.core.model.Category.CONTROL);
            p.editor.render(new ImageCanvas(W, H, 1, Color.BLACK), 0, 0);
            p.editor.mouseDown(110, 95, 0, false, false);
            p.editor.mouseMove(200, 100);
            p.editor.render(new ImageCanvas(W, H, 1, Color.BLACK), 200, 100);
            p.editor.mouseMove(420, 118);
        });
        scene(out + "10_eigener_block.png", 470, 260, p -> {
            p.editor.openExample(Examples.ALL.get(1));
            p.editor.dialogs.ownBlock(p.editor.work.project.procs.get(1));
        });
        scene(out + "11_server.png", 470, 260, p -> {
            p.host.server = "mc.beispiel.de";
            p.editor.openExample(Examples.ALL.get(4));
            p.editor.openPopup(500, 200, java.util.List.of(new Editor.Entry("Diesen Stapel ausführen", () -> { }),
                    new Editor.Entry("Verdoppeln", () -> { }), new Editor.Entry("Kopieren", () -> { }),
                    new Editor.Entry("Löschen", () -> { }, false, true)));
        });
    }
}
