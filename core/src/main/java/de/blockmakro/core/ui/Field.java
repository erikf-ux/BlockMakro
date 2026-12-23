package de.blockmakro.core.ui;

import java.util.function.IntPredicate;

/** Einzeiliges Textfeld mit Markierung und Zwischenablage. */
final class Field {
    private static final int MARK = 0xFFB9D3FF;

    String text;
    private int caret;
    private int anchor;
    private int scroll;
    private final int max;
    private final IntPredicate allowed;

    Field(String text, int max, IntPredicate allowed) {
        this.text = text;
        this.max = max;
        this.allowed = allowed;
        this.anchor = 0;
        this.caret = text.length();
    }

    static Field any(String text, int max) {
        return new Field(text, max, c -> c >= 32 && c != 127);
    }

    /** Für Zahlen und Bereiche wie "2 bis 5". Andere Buchstaben als in "bis" und "to" kommen nicht an. */
    static Field number(String text) {
        return new Field(text, 24, c -> c >= '0' && c <= '9' || "-+., –…bisoBISOtT".indexOf(c) >= 0);
    }

    void clear() {
        text = "";
        caret = 0;
        anchor = 0;
    }

    void typed(int codePoint) {
        if (allowed.test(codePoint)) {
            insert(new String(Character.toChars(codePoint)));
        }
    }

    private void insert(String s) {
        StringBuilder clean = new StringBuilder();
        s.codePoints().filter(allowed).forEach(clean::appendCodePoint);
        int from = Math.min(caret, anchor);
        int to = Math.max(caret, anchor);
        int room = max - (text.length() - (to - from));
        String add = clean.length() > room ? clean.substring(0, Math.max(0, room)) : clean.toString();
        text = text.substring(0, from) + add + text.substring(to);
        caret = from + add.length();
        anchor = caret;
    }

    /** Liefert true, wenn die Taste zum Textfeld gehört. */
    boolean key(Keys.Press k, Host host) {
        switch (k.key()) {
            case LEFT -> caret = caret != anchor && !k.shift() ? Math.min(caret, anchor) : Math.max(0, caret - 1);
            case RIGHT -> caret = caret != anchor && !k.shift() ? Math.max(caret, anchor) : Math.min(text.length(), caret + 1);
            case HOME -> caret = 0;
            case END -> caret = text.length();
            case BACKSPACE, DELETE -> {
                if (caret == anchor) {
                    anchor = k.key() == Keys.BACKSPACE ? Math.max(0, caret - 1) : Math.min(text.length(), caret + 1);
                }
                insert("");
                return true;
            }
            case A, C, X, V -> {
                if (!k.ctrl()) {
                    return false;
                }
                String marked = text.substring(Math.min(caret, anchor), Math.max(caret, anchor));
                switch (k.key()) {
                    case A -> {
                        anchor = 0;
                        caret = text.length();
                    }
                    case V -> insert(host.clipboard().replace('\n', ' '));
                    default -> {
                        if (!marked.isEmpty()) {
                            host.setClipboard(marked);
                            if (k.key() == Keys.X) {
                                insert("");
                            }
                        }
                    }
                }
                return true;
            }
            default -> {
                return false;
            }
        }
        if (!k.shift()) {
            anchor = caret;
        }
        return true;
    }

    /** Setzt die Schreibmarke an die angeklickte Stelle. */
    void click(Host host, double relativeX) {
        int at = 0;
        while (at < text.length() && host.textWidth(text.substring(0, at + 1)) - 3 + scrollOffset(host) < relativeX) {
            at++;
        }
        caret = at;
        anchor = at;
    }

    private int scrollOffset(Host host) {
        return -host.textWidth(text.substring(0, Math.min(scroll, text.length())));
    }

    void render(Painter p, int x, int y, int w, int color, boolean focus) {
        scroll = Math.min(scroll, text.length());
        if (caret < scroll) {
            scroll = caret;
        }
        while (p.host.textWidth(text.substring(scroll, caret)) > w - 2) {
            scroll++;
        }
        String shown = text.substring(scroll);
        while (p.host.textWidth(shown) > w) {
            shown = shown.substring(0, shown.length() - 1);
        }
        if (focus && caret != anchor) {
            int from = Math.max(scroll, Math.min(caret, anchor));
            int to = Math.min(scroll + shown.length(), Math.max(caret, anchor));
            if (to > from) {
                int x0 = p.host.textWidth(text.substring(scroll, from));
                int x1 = p.host.textWidth(text.substring(scroll, to));
                p.fill(x + x0, y - 1, x1 - x0, 10, MARK);
            }
        }
        p.text(shown, x, y, color);
        if (focus && System.currentTimeMillis() / 500 % 2 == 0) {
            p.fill(x + p.host.textWidth(text.substring(scroll, caret)), y - 1, 1, 10, color);
        }
    }
}
