package de.blockmakro.core.run;

/** Eine Handlung, die mehrere Ticks dauern kann, zum Beispiel Laufen oder Abbauen. */
public interface Task {
    /** Arbeitet einen Tick lang. Liefert true, sobald die Handlung fertig ist. */
    boolean tick(Ctx c);

    /** Räumt auf. Wird auch bei Abbruch aufgerufen. */
    default void end(Ctx c) {
    }
}
