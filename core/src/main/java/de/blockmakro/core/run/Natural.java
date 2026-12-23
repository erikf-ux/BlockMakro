package de.blockmakro.core.run;

import de.blockmakro.core.Range;

/** Werte für natürliche Bewegungen. Ausgeschaltet bewegt sich die Figur immer gleich schnell und ganz genau. */
public final class Natural {
    private static final Range SPEED = new Range(180, 420);
    private static final Range OFFSET = new Range(0.5, 2);
    private static final Range DELAY = new Range(0.05, 0.25);

    public boolean on;
    /** Drehtempo in Grad je Sekunde. */
    public Range speed = SPEED;
    /** Um so viel Grad weicht der Blick vom genauen Ziel ab. */
    public Range offset = OFFSET;
    /** So viele Sekunden zögert die Figur vor jedem Schritt. */
    public Range delay = DELAY;
    /** Nach so vielen Sekunden Laufen bleibt die Figur kurz stehen, null = nie. */
    public Range every;
    /** Und zwar so viele Sekunden lang. */
    public Range rest = new Range(0, 0);

    void reset() {
        on = false;
        speed = SPEED;
        offset = OFFSET;
        delay = DELAY;
        every = null;
    }
}
