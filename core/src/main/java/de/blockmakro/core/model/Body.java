package de.blockmakro.core.model;

/** Was ein laufender Block von der Figur braucht. Dauerfunktionen, die dasselbe brauchen, warten so lange. */
public enum Body {
    /** Nichts, was eine Dauerfunktion stören würde, zum Beispiel "warte" oder "springe". */
    NONE(false, false, false),
    /** Laufen mit festem Blick. Der Dauerabbau arbeitet weiter und hält die Figur an, bis ein Block fertig ist. */
    STROLL(true, false, false),
    /** Nur den Blick. */
    HEAD(false, true, false),
    /** Beine und Blick, zum Beispiel zu einem Ziel laufen. */
    TRAVEL(true, true, false),
    /** Hände und Blick, zum Beispiel essen. Laufen geht nebenher. */
    HANDS(false, true, true),
    /** Alles, zum Beispiel platzieren. */
    ALL(true, true, true);

    public final boolean legs;
    public final boolean head;
    public final boolean hands;

    Body(boolean legs, boolean head, boolean hands) {
        this.legs = legs;
        this.head = head;
        this.hands = hands;
    }
}
