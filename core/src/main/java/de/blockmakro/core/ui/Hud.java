package de.blockmakro.core.ui;

import static de.blockmakro.core.Txt.of;

import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.Wear;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.run.Engine;
import java.util.List;

/** Kleine Anzeige im Spiel: läuft gerade ein Makro, welche Werte haben die Variablen, gab es einen Fehler? */
public final class Hud {
    private static final int BACK = 0xB0101828;
    private Engine.Notice last;
    private long since;

    public void render(Canvas c, Host host, Engine engine, Settings settings, String stopKey) {
        Labels l = new Labels(host, settings.lang);
        Painter p = new Painter(c, host, Theme.DARK);
        int x = 4;
        int y = 4;
        if (engine.state() != Engine.State.IDLE) {
            boolean paused = engine.state() == Engine.State.PAUSED;
            Project program = engine.program();
            String title = program.name;
            String line = paused ? l.get(of("Pause", "Paused"))
                    : l.get(of("Stopp mit {0}", "Stop with {0}").with(stopKey));
            int w = Math.max(host.textWidth(title), host.textWidth(line)) + 24;
            p.round(x, y, w, 26, BACK);
            p.icon(paused ? Painter.PAUSE : Painter.PLAY, x + 6, y + 5, paused ? Theme.GLOW : 0xFF5BD37A);
            p.text(title, x + 17, y + 5, Theme.WHITE);
            p.text(line, x + 17, y + 15, 0xFFB4C0D8);
            y += 29;
            if (engine.keepsMining()) {
                GameApi.Item tool = engine.game.item(engine.game.slot());
                String s = l.get(tool.maxDamage() <= 0 ? of("Dauerabbau an", "Keep mining on")
                        : of("Dauerabbau an, Werkzeug {0} %", "Keep mining on, tool {0} %").with(Math.floor(Wear.percent(tool))));
                p.round(x, y, host.textWidth(s) + 12, 13, BACK);
                p.text(s, x + 6, y + 3, Theme.WHITE);
                y += 15;
            }
            y = values(p, engine, program.vars, false, x, y);
            values(p, engine, program.lists, true, x, y);
        }
        Engine.Notice n = engine.notice();
        if (n != last) {
            last = n;
            since = System.currentTimeMillis();
        }
        if (n != null && System.currentTimeMillis() - since < (n.error() ? 9000 : 4000)) {
            List<String> lines = Painter.wrap(host, "BlockMakro: " + l.get(n.text()), 220);
            int w = 0;
            for (String s : lines) {
                w = Math.max(w, host.textWidth(s) + 16);
            }
            int ny = engine.state() == Engine.State.IDLE ? 4 : 60;
            p.round(4, ny, w, lines.size() * 10 + 8, n.error() ? 0xD07A1F14 : BACK);
            int ty = ny + 5;
            for (String s : lines) {
                p.text(s, 12, ty, Theme.WHITE);
                ty += 10;
            }
        }
    }

    private int values(Painter p, Engine engine, List<Project.Var> vars, boolean list, int x, int y) {
        for (Project.Var v : vars) {
            if (v.show) {
                String s = p.fit(v.name + ": " + engine.show(v.name, list), 200);
                p.round(x, y, p.host.textWidth(s) + 12, 13, BACK);
                p.text(s, x + 6, y + 3, Theme.WHITE);
                y += 15;
            }
        }
        return y;
    }
}
