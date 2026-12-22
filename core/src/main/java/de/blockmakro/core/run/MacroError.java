package de.blockmakro.core.run;

import de.blockmakro.core.Txt;

/** Fehler in einem Skript. Er wird direkt am auslösenden Block angezeigt. */
public final class MacroError extends RuntimeException {
    public final Txt text;

    public MacroError(String de, String en) {
        this(Txt.of(de, en));
    }

    public MacroError(Txt text) {
        super(text.de(), null, false, false);
        this.text = text;
    }
}
