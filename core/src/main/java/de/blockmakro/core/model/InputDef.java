package de.blockmakro.core.model;

import de.blockmakro.core.Txt;
import java.util.List;

/** Beschreibt ein Eingabefeld eines Blocks. */
public record InputDef(String name, Kind kind, String def, List<Opt> options) {

    public enum Kind {
        /** Zahl oder runder Block. */
        NUM,
        /** Text oder runder Block. */
        TEXT,
        /** Bedingung: nur sechseckige Blöcke. */
        BOOL,
        /** Feste Auswahlliste. */
        MENU,
        /** Item aus der Auswahl oder runder Block. */
        ITEM,
        /** Spielblock aus der Auswahl oder runder Block. */
        BLOCK,
        MOB, KEY, VAR, LIST, MSG
    }

    /** Eintrag einer festen Auswahlliste. */
    public record Opt(String id, Txt label) {
    }

    /** Kann man hier einen Block hineinstecken? */
    public boolean takesBlocks() {
        return switch (kind) {
            case NUM, TEXT, BOOL, ITEM, BLOCK -> true;
            default -> false;
        };
    }

    /** Darf man direkt tippen? */
    public boolean typed() {
        return kind == Kind.NUM || kind == Kind.TEXT;
    }

    public boolean accepts(BlockDef block) {
        return takesBlocks() && block.isReporter() && (kind != Kind.BOOL || block.shape == Shape.BOOLEAN);
    }

    public Txt optionLabel(String id) {
        for (Opt o : options) {
            if (o.id.equals(id)) {
                return o.label;
            }
        }
        return Txt.same(id);
    }
}
