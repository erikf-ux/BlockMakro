package de.blockmakro.core;

import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ein Wert von/bis. In Zahlenfeldern schreibt man ihn als "2 bis 5", "2 to 5" oder kurz "2-5". */
public record Range(double from, double to) {
    private static final String NUMBER = "([-+]?(?:\\d+(?:[.,]\\d*)?|[.,]\\d+))";
    private static final Pattern FORM = Pattern.compile("\\s*" + NUMBER + "\\s*(?:bis|to|\\.{2,3}|…|–|-)\\s*" + NUMBER + "\\s*",
            Pattern.CASE_INSENSITIVE);

    public Range {
        if (from > to) {
            double swap = from;
            from = to;
            to = swap;
        }
    }

    /** Liest einen Bereich. Liefert null, wenn der Text etwas anderes ist, zum Beispiel eine einzelne Zahl. */
    public static Range parse(String text) {
        if (text.length() < 3) {
            return null;
        }
        Matcher m = FORM.matcher(text);
        return m.matches() ? new Range(Values.num(m.group(1)), Values.num(m.group(2))) : null;
    }

    /** Schreibt einen Bereich einheitlich in der gewählten Sprache. Alles andere bleibt, wie es ist. */
    public static String tidy(String text, Lang lang) {
        Matcher m = text.length() < 3 ? null : FORM.matcher(text);
        return m == null || !m.matches() ? text : m.group(1) + (lang == Lang.EN ? " to " : " bis ") + m.group(2);
    }

    /** Macht aus dem, was jemand in ein Zahlenfeld getippt hat, immer eine Zahl oder einen Bereich. */
    public static String clean(String text, Lang lang) {
        String s = text.trim();
        if (Values.isNum(s) || parse(s) != null) {
            return tidy(s, lang);
        }
        Matcher first = Pattern.compile(NUMBER).matcher(s); // zum Beispiel ein halb getipptes "2 bi"
        return first.find() ? first.group() : "0";
    }

    /** Zufälliger Wert. Zwischen zwei ganzen Zahlen kommt wieder eine ganze Zahl heraus. */
    public double pick(Random random) {
        boolean whole = from == Math.rint(from) && to == Math.rint(to);
        return whole ? from + Math.floor(random.nextDouble() * (to - from + 1)) : any(random);
    }

    /** Zufälliger Wert, auch zwischen ganzen Zahlen. */
    public double any(Random random) {
        return from + random.nextDouble() * (to - from);
    }

    /** Derselbe Bereich, aber nicht über diese Grenzen hinaus. */
    public Range within(double min, double max) {
        return new Range(Math.max(min, Math.min(max, from)), Math.max(min, Math.min(max, to)));
    }
}
