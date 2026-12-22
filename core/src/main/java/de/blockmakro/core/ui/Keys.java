package de.blockmakro.core.ui;

/** Tasten, auf die der Editor reagiert, unabhängig von der Fensterbibliothek des Spiels. */
public enum Keys {
    ENTER, ESCAPE, BACKSPACE, DELETE, LEFT, RIGHT, UP, DOWN, HOME, END, TAB, SPACE, F1,
    A, C, D, F, S, V, X, Y, Z, PLUS, MINUS, ZERO, OTHER;

    /** Ein Tastendruck. {@code name} ist die Kennung des Spiels, zum Beispiel key.keyboard.r. */
    public record Press(Keys key, String name, boolean ctrl, boolean shift) {
    }
}
