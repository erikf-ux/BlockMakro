package de.blockmakro.core.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bedienelemente eines Bildes. Beim Zeichnen merkt sich jedes Element seine Fläche und was ein
 * Klick darauf tut. Dadurch stehen Aussehen und Verhalten immer an derselben Stelle.
 */
final class Ui {
    private record Zone(int x, int y, int w, int h, Runnable action) {
    }

    private record Area(int x, int y, int w, int h, String id, int max) {
    }

    private final List<Zone> zones = new ArrayList<>();
    private final List<Area> areas = new ArrayList<>();
    private final Map<String, Integer> scrolls = new HashMap<>();
    Painter p;
    double mx;
    double my;
    /** Hinweistext unter der Maus. */
    String tip;
    /** Falsch, solange etwas darüber liegt. Dann reagiert nichts auf die Maus. */
    boolean live;

    void begin(Painter painter, double mouseX, double mouseY) {
        p = painter;
        mx = mouseX;
        my = mouseY;
        zones.clear();
        areas.clear();
        tip = null;
    }

    /** Ab hier wird etwas über alles Bisherige gezeichnet. */
    void cover() {
        zones.clear();
        areas.clear();
        tip = null;
        live = true;
        p.c.layer();
    }

    boolean over(int x, int y, int w, int h) {
        return live && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void zone(int x, int y, int w, int h, Runnable action) {
        if (live) {
            zones.add(new Zone(x, y, w, h, action));
        }
    }

    boolean click(double x, double y) {
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone z = zones.get(i);
            if (x >= z.x && x < z.x + z.w && y >= z.y && y < z.y + z.h) {
                z.action.run();
                return true;
            }
        }
        return false;
    }

    /** Meldet einen rollbaren Bereich an und liefert, wie weit er gerollt ist. */
    int scroll(String id, int x, int y, int w, int h, int content) {
        int max = Math.max(0, content - h);
        int at = Math.max(0, Math.min(max, scrolls.getOrDefault(id, 0)));
        scrolls.put(id, at);
        if (live) {
            areas.add(new Area(x, y, w, h, id, max));
        }
        if (max > 0) {
            int size = Math.max(12, h * h / content);
            p.fill(x + w - 3, y + (h - size) * at / max, 2, size, Theme.mix(p.theme.line(), p.theme.muted(), 0.5));
        }
        return at;
    }

    void scrollTo(String id, int value) {
        scrolls.put(id, value);
    }

    boolean wheel(double x, double y, double amount) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            Area a = areas.get(i);
            if (x >= a.x && x < a.x + a.w && y >= a.y && y < a.y + a.h) {
                scrolls.put(a.id, (int) Math.max(0, Math.min(a.max, scrolls.getOrDefault(a.id, 0) - amount * 24)));
                return true;
            }
        }
        return false;
    }

    /** Gefüllter Knopf mit Symbol und Text. Beides darf fehlen. */
    void button(int x, int y, int w, int h, String[] icon, String label, int color, boolean enabled, String hint, Runnable action) {
        boolean hot = enabled && over(x, y, w, h);
        int fill = !enabled ? Theme.mix(color, p.theme.bar(), 0.7) : hot ? Theme.light(color, 0.15) : color;
        p.round(x, y, w, h, fill);
        int text = enabled ? Theme.WHITE : Theme.mix(Theme.WHITE, fill, 0.6);
        content(x, y, w, h, icon, label, text);
        if (over(x, y, w, h) && hint != null) {
            tip = hint;
        }
        if (enabled) {
            zone(x, y, w, h, action);
        }
    }

    /** Zurückhaltender Knopf mit Rand. */
    void plain(int x, int y, int w, int h, String[] icon, String label, boolean on, String hint, Runnable action) {
        boolean hot = over(x, y, w, h);
        p.box(x, y, w, h, on ? Theme.mix(p.theme.panel(), Theme.BLUE, 0.25) : hot ? p.theme.hover() : p.theme.panel(),
                on ? Theme.BLUE : p.theme.line());
        content(x, y, w, h, icon, label, p.theme.panelText());
        if (hot && hint != null) {
            tip = hint;
        }
        zone(x, y, w, h, action);
    }

    private void content(int x, int y, int w, int h, String[] icon, String label, int color) {
        int iconW = icon == null ? 0 : icon[0].length();
        int textW = label.isEmpty() ? 0 : p.host.textWidth(label);
        int gap = iconW > 0 && textW > 0 ? 4 : 0;
        int at = x + (w - iconW - gap - textW + 1) / 2;
        if (icon != null) {
            p.icon(icon, at, y + (h - icon.length) / 2, color);
        }
        if (!label.isEmpty()) {
            p.text(label, at + iconW + gap, y + (h - 7) / 2, color);
        }
    }

    /** Schalter mit Beschriftung. */
    void check(int x, int y, int w, String label, boolean on, Runnable action) {
        boolean hot = over(x, y, w, 16);
        if (hot) {
            p.round(x, y, w, 16, p.theme.hover());
        }
        p.box(x + 3, y + 3, 10, 10, on ? Theme.BLUE : p.theme.field(), on ? Theme.BLUE : p.theme.muted());
        if (on) {
            p.icon(Painter.CHECK, x + 5, y + 5, Theme.WHITE);
        }
        p.text(label, x + 18, y + 4, p.theme.panelText());
        zone(x, y, w, 16, action);
    }

    void field(Field f, int x, int y, int w, int h, boolean focus, Runnable onFocus) {
        p.box(x, y, w, h, p.theme.field(), focus ? Theme.BLUE : p.theme.line());
        f.render(p, x + 5, y + (h - 7) / 2, w - 10, p.theme.fieldText(), focus);
        zone(x, y, w, h, () -> {
            onFocus.run();
            f.click(p.host, mx - x - 5);
        });
    }
}
