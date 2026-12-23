package de.blockmakro.core.model;

import de.blockmakro.core.Txt;

/** Blockkategorien mit ihrer Farbe. Weiße Schrift ist auf jeder Farbe gut lesbar. */
public enum Category {
    EVENTS("Ereignisse", "Events", 0xFFA86C08),
    MOVE("Bewegung", "Movement", 0xFF2F6FDE),
    NATURAL("Natürlich", "Natural", 0xFF6B7A12),
    ACTION("Aktionen", "Actions", 0xFF7C4DDB),
    INVENTORY("Inventar", "Inventory", 0xFF8F5B34),
    CONTROL("Steuerung", "Control", 0xFFC65D0E),
    SENSE("Sensoren", "Sensors", 0xFF0B7F93),
    MATH("Rechnen", "Math", 0xFF23863D),
    VARS("Variablen", "Variables", 0xFFC0392B),
    LISTS("Listen", "Lists", 0xFFA1466B),
    OWN("Eigene Blöcke", "My blocks", 0xFF4A5D7A);

    public final Txt title;
    public final int color;

    Category(String de, String en, int color) {
        this.title = Txt.of(de, en);
        this.color = color;
    }
}
