package de.blockmakro.core;

/** Ein Text auf Deutsch und Englisch. */
public record Txt(String de, String en) {

    public static Txt of(String de, String en) {
        return new Txt(de, en);
    }

    /** Für Namen, die in beiden Sprachen gleich sind. */
    public static Txt same(String text) {
        return new Txt(text, text);
    }

    public String get(Lang lang) {
        return lang == Lang.EN ? en : de;
    }

    /** Setzt Werte für {0}, {1} … ein. */
    public Txt with(Object... values) {
        return new Txt(fill(de, Lang.DE, values), fill(en, Lang.EN, values));
    }

    private static String fill(String text, Lang lang, Object[] values) {
        for (int i = 0; i < values.length; i++) {
            Object v = values[i];
            text = text.replace("{" + i + "}", v instanceof Txt t ? t.get(lang) : Values.str(v));
        }
        return text;
    }
}
