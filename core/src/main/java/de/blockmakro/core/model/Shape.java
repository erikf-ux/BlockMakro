package de.blockmakro.core.model;

/** Form eines Blocks und damit auch, wo er hinpasst. */
public enum Shape {
    /** Startet ein Skript, nichts darüber. */
    HAT,
    /** Befehl, passt zwischen andere. */
    STACK,
    /** Letzter Befehl, nichts darunter. */
    CAP,
    /** Rund, liefert einen Wert. */
    REPORTER,
    /** Sechseckig, liefert wahr oder falsch. */
    BOOLEAN
}
