package de.blockmakro.core;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Regeln für Werte in Skripten. Ein Wert ist eine Zahl, ein Text oder wahr/falsch
 * und wird bei Bedarf umgewandelt, so wie Kinder es aus Scratch kennen.
 */
public final class Values {
    private static final Pattern NUMBER = Pattern.compile("[-+]?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?");

    private Values() {
    }

    public static double num(Object v) {
        if (v instanceof Number n) {
            double d = n.doubleValue();
            return Double.isNaN(d) ? 0 : d;
        }
        if (v instanceof Boolean b) {
            return b ? 1 : 0;
        }
        Double d = v == null ? null : parse(v.toString());
        return d == null ? 0 : d;
    }

    public static boolean isNum(Object v) {
        return v instanceof Number || v instanceof String s && parse(s) != null;
    }

    /** Liest auch Zahlen mit deutschem Komma. */
    private static Double parse(String text) {
        String s = text.trim();
        if (s.indexOf(',') >= 0 && s.indexOf('.') < 0) {
            s = s.replace(',', '.');
        }
        return NUMBER.matcher(s).matches() ? Double.valueOf(s) : null;
    }

    public static String str(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof Number n) {
            double d = n.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                return Double.isNaN(d) ? "0" : d > 0 ? "∞" : "-∞";
            }
            if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                return Long.toString((long) d);
            }
            return new BigDecimal(d).round(new MathContext(10)).stripTrailingZeros().toPlainString();
        }
        return v.toString();
    }

    public static boolean bool(Object v) {
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof Number n) {
            return n.doubleValue() != 0;
        }
        String s = norm(v);
        return !(s.isEmpty() || s.equals("0") || s.equals("false"));
    }

    public static boolean eq(Object a, Object b) {
        return cmp(a, b) == 0;
    }

    /** Zahlen werden als Zahlen verglichen, alles andere als Text ohne Groß- und Kleinschreibung. */
    public static int cmp(Object a, Object b) {
        if (isNum(a) && isNum(b)) {
            double x = num(a);
            double y = num(b);
            return Math.abs(x - y) < 1e-9 ? 0 : Double.compare(x, y);
        }
        return norm(a).compareTo(norm(b));
    }

    private static String norm(Object v) {
        String s = str(v).trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("minecraft:")) {
            s = s.substring(10);
        }
        return switch (s) {
            case "wahr" -> "true";
            case "falsch" -> "false";
            default -> s;
        };
    }
}
