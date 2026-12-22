package de.blockmakro.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kleiner JSON-Leser und -Schreiber. Eigener Code statt einer Bibliothek,
 * damit der Kern von keiner Minecraft-Version abhängt.
 */
public final class Json {
    private final String text;
    private int pos;

    private Json(String text) {
        this.text = text;
    }

    /** Liefert Map, List, String, Double, Boolean oder null. */
    public static Object parse(String text) {
        Json j = new Json(text);
        Object value = j.value(0);
        j.space();
        if (j.pos < text.length()) {
            throw j.error("Zeichen nach dem Ende");
        }
        return value;
    }

    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(out, value, 0);
        return out.toString();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> arr(Object value) {
        return value instanceof List<?> l ? (List<Object>) l : List.of();
    }

    public static String str(Map<String, Object> map, String key, String fallback) {
        return map.get(key) instanceof String s ? s : fallback;
    }

    public static double num(Map<String, Object> map, String key, double fallback) {
        return map.get(key) instanceof Number n ? n.doubleValue() : fallback;
    }

    public static boolean bool(Map<String, Object> map, String key, boolean fallback) {
        return map.get(key) instanceof Boolean b ? b : fallback;
    }

    private static void write(StringBuilder out, Object value, int depth) {
        switch (value) {
            case null -> out.append("null");
            case Map<?, ?> map -> {
                boolean flat = map.values().stream().noneMatch(v -> v instanceof Map || v instanceof List);
                out.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    if (!first) {
                        out.append(flat ? ", " : ",");
                    }
                    first = false;
                    if (!flat) {
                        line(out, depth + 1);
                    }
                    quote(out, e.getKey().toString());
                    out.append(": ");
                    write(out, e.getValue(), depth + 1);
                }
                if (!flat && !first) {
                    line(out, depth);
                }
                out.append('}');
            }
            case List<?> list -> {
                out.append('[');
                for (int i = 0; i < list.size(); i++) {
                    if (i > 0) {
                        out.append(',');
                    }
                    line(out, depth + 1);
                    write(out, list.get(i), depth + 1);
                }
                if (!list.isEmpty()) {
                    line(out, depth);
                }
                out.append(']');
            }
            case Number n -> out.append(Values.str(n));
            case Boolean b -> out.append(b);
            default -> quote(out, value.toString());
        }
    }

    private static void line(StringBuilder out, int depth) {
        out.append('\n').append(" ".repeat(depth));
    }

    private static void quote(StringBuilder out, String s) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\t' -> out.append("\\t");
                case '\r' -> out.append("\\r");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private IllegalArgumentException error(String what) {
        return new IllegalArgumentException(what + " (Stelle " + pos + ")");
    }

    private void space() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    private Object value(int depth) {
        if (depth > 500) {
            throw error("Zu tief verschachtelt");
        }
        space();
        if (pos >= text.length()) {
            throw error("Unerwartetes Ende");
        }
        char c = text.charAt(pos);
        switch (c) {
            case '{' -> {
                Map<String, Object> map = new LinkedHashMap<>();
                pos++;
                space();
                if (take('}')) {
                    return map;
                }
                do {
                    space();
                    String key = string();
                    space();
                    expect(':');
                    map.put(key, value(depth + 1));
                    space();
                } while (take(','));
                expect('}');
                return map;
            }
            case '[' -> {
                List<Object> list = new ArrayList<>();
                pos++;
                space();
                if (take(']')) {
                    return list;
                }
                do {
                    list.add(value(depth + 1));
                    space();
                } while (take(','));
                expect(']');
                return list;
            }
            case '"' -> {
                return string();
            }
            default -> {
                for (String word : new String[] {"true", "false", "null"}) {
                    if (text.startsWith(word, pos)) {
                        pos += word.length();
                        return word.equals("null") ? null : (Object) word.equals("true");
                    }
                }
                int start = pos;
                while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0) {
                    pos++;
                }
                try {
                    return Double.valueOf(text.substring(start, pos));
                } catch (NumberFormatException e) {
                    throw error("Unbekannter Wert");
                }
            }
        }
    }

    private boolean take(char c) {
        if (pos < text.length() && text.charAt(pos) == c) {
            pos++;
            return true;
        }
        return false;
    }

    private void expect(char c) {
        if (!take(c)) {
            throw error("Erwartet: " + c);
        }
    }

    private String string() {
        expect('"');
        StringBuilder out = new StringBuilder();
        while (true) {
            if (pos >= text.length()) {
                throw error("Text ohne Ende");
            }
            char c = text.charAt(pos++);
            if (c == '"') {
                return out.toString();
            }
            if (c != '\\') {
                out.append(c);
                continue;
            }
            if (pos >= text.length()) {
                throw error("Text ohne Ende");
            }
            char e = text.charAt(pos++);
            switch (e) {
                case 'n' -> out.append('\n');
                case 't' -> out.append('\t');
                case 'r' -> out.append('\r');
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'u' -> {
                    if (pos + 4 > text.length()) {
                        throw error("Unvollständiges Zeichen");
                    }
                    try {
                        out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                    } catch (NumberFormatException x) {
                        throw error("Unbekanntes Zeichen");
                    }
                    pos += 4;
                }
                default -> out.append(e);
            }
        }
    }
}
