package de.blockmakro.core.ui;

import java.util.ArrayList;
import java.util.List;

/** Grundformen, Symbole und Text. Alles besteht aus Rechtecken, passend zum Pixelstil des Spiels. */
public final class Painter {
    private static final int[] ROUND = {2, 1};
    private static final int[] SMALL = {1};

    // Symbole als Pixelbilder, # ist gefüllt.
    static final String[] PLAY = {"##.....", "####...", "######.", "#######", "######.", "####...", "##....."};
    static final String[] PAUSE = {"##.##", "##.##", "##.##", "##.##", "##.##", "##.##", "##.##"};
    static final String[] STOP = {"#######", "#######", "#######", "#######", "#######", "#######", "#######"};
    static final String[] STEP = {"##..##", "###.##", "######", "######", "######", "###.##", "##..##"};
    static final String[] UNDO = {"..#.....", ".##.....", "######..", ".##...#.", "..#....#", ".......#", "...####."};
    static final String[] REDO = {".....#..", ".....##.", "..######", ".#...##.", "#....#..", "#.......", ".####..."};
    static final String[] CLOSE = {"#.....#", "##...##", ".##.##.", "..###..", ".##.##.", "##...##", "#.....#"};
    static final String[] GEAR = {"..#.#..", ".#####.", "##...##", ".#...#.", "##...##", ".#####.", "..#.#.."};
    static final String[] HELP = {".####.", "##..##", "....##", "..###.", "..##..", "......", "..##.."};
    static final String[] FOLDER = {"###.....", "#..#####", "#......#", "#......#", "#......#", "########"};
    static final String[] PLUS = {"..##..", "..##..", "######", "######", "..##..", "..##.."};
    static final String[] MINUS = {"......", "......", "######", "######", "......", "......"};
    static final String[] SEARCH = {".###...", "#...#..", "#...#..", "#...#..", ".####..", "....##.", ".....##"};
    static final String[] ARROW = {"#####", ".###.", "..#.."};
    static final String[] TRASH = {"..###..", "#######", ".#...#.", ".#.#.#.", ".#.#.#.", ".#.#.#.", ".#####."};
    static final String[] CENTER = {"##...##", "#.....#", "...#...", "..###..", "...#...", "#.....#", "##...##"};
    static final String[] CHECK = {"......#", ".....##", "#...##.", "##.##..", ".###...", "..#...."};

    public final Canvas c;
    public final Host host;
    public final Theme theme;

    public Painter(Canvas c, Host host, Theme theme) {
        this.c = c;
        this.host = host;
        this.theme = theme;
    }

    void fill(int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0) {
            c.fill(x, y, x + w, y + h, color);
        }
    }

    /** Füllt eine Form, deren oberste und unterste Zeilen um diese Pixel eingerückt sind. */
    void inset(int x, int y, int w, int h, int[] insets, int color) {
        int n = Math.min(insets.length, h / 2);
        for (int i = 0; i < n; ) {
            int run = i;
            while (run < n && insets[run] == insets[i]) {
                run++;
            }
            fill(x + insets[i], y + i, w - 2 * insets[i], run - i, color);
            fill(x + insets[i], y + h - run, w - 2 * insets[i], run - i, color);
            i = run;
        }
        fill(x, y + n, w, h - 2 * n, color);
    }

    void round(int x, int y, int w, int h, int color) {
        inset(x, y, w, h, h < 10 ? SMALL : ROUND, color);
    }

    /** Rechteck mit Rand. */
    void box(int x, int y, int w, int h, int color, int border) {
        round(x, y, w, h, border);
        round(x + 1, y + 1, w - 2, h - 2, color);
    }

    void pill(int x, int y, int w, int h, int color) {
        inset(x, y, w, h, circle(h), color);
    }

    void hex(int x, int y, int w, int h, int color) {
        inset(x, y, w, h, point(h), color);
    }

    private static int[] circle(int h) {
        double r = Math.min(h / 2.0, 9);
        int[] out = new int[(int) r];
        for (int i = 0; i < out.length; i++) {
            double d = r - i - 0.5;
            out[i] = (int) Math.round(r - Math.sqrt(r * r - d * d));
        }
        return out;
    }

    private static int[] point(int h) {
        int[] out = new int[h / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = Math.min(hexInset(h), h / 2 - i);
        }
        return out;
    }

    /** Wie weit die Spitzen eines Sechsecks nach innen gehen. */
    static int hexInset(int h) {
        return Math.min(9, h / 2);
    }

    void icon(String[] art, int x, int y, int color) {
        for (int row = 0; row < art.length; row++) {
            String line = art[row];
            for (int i = 0; i < line.length(); ) {
                if (line.charAt(i) != '#') {
                    i++;
                    continue;
                }
                int from = i;
                while (i < line.length() && line.charAt(i) == '#') {
                    i++;
                }
                fill(x + from, y + row, i - from, 1, color);
            }
        }
    }

    void text(String s, int x, int y, int color) {
        c.text(s, x, y, color, false);
    }

    void center(String s, int x, int y, int w, int color) {
        text(s, x + (w - host.textWidth(s)) / 2, y, color);
    }

    /** Kürzt mit "…", wenn der Text zu breit ist. */
    String fit(String s, int width) {
        return fit(host, s, width);
    }

    static String fit(Host host, String s, int width) {
        if (host.textWidth(s) <= width) {
            return s;
        }
        int n = s.length();
        while (n > 0 && host.textWidth(s.substring(0, n) + "…") > width) {
            n--;
        }
        return s.substring(0, n).stripTrailing() + "…";
    }

    /** Bricht Text an Leerzeichen um. */
    static List<String> wrap(Host host, String s, int width) {
        List<String> out = new ArrayList<>();
        for (String paragraph : s.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && host.textWidth(next) > width) {
                    out.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(next);
                }
            }
            out.add(line.toString());
        }
        return out;
    }

    int paragraph(String s, int x, int y, int width, int color) {
        for (String line : wrap(host, s, width)) {
            text(line, x, y, color);
            y += 10;
        }
        return y;
    }

    /** Zeichnet ein Item verkleinert auf die gewünschte Kantenlänge. */
    void item(String id, int x, int y, int size) {
        c.push(x, y, size / 16.0);
        c.item(id, 0, 0);
        c.pop();
    }
}
