package de.blockmakro.core.ui;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Lang;
import de.blockmakro.core.Txt;
import de.blockmakro.core.lib.Library;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.BlockDef;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.InputDef.Kind;
import de.blockmakro.core.model.Proc;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Beschriftungen in der gewählten Sprache, auch Namen von Items, Tasten und Mobs. */
final class Labels {
    final Host host;
    Lang lang;
    private final Map<Host.Catalog, Map<String, String>> names = new EnumMap<>(Host.Catalog.class);

    Labels(Host host, Lang lang) {
        this.host = host;
        this.lang = lang;
    }

    /** Vergisst die Namen, zum Beispiel weil das Spiel jetzt eine andere Sprache hat. */
    void forgetNames() {
        names.clear();
    }

    String get(Txt t) {
        return t.get(lang);
    }

    int width(String s) {
        return host.textWidth(s);
    }

    /** Texte und Felder einer Zeile in Lesereihenfolge. */
    List<Box.Part> parts(Block b, int row) {
        List<Box.Part> out = new ArrayList<>();
        String op = b.def.op;
        if (op.equals("var.get") || op.equals("list.get")) {
            text(out, b.lit.getOrDefault(b.def.inputs.get(0).name(), "?"));
            return out;
        }
        if (op.startsWith("own.arg")) {
            text(out, b.lit.getOrDefault("name", "?"));
            return out;
        }
        if (b.proc != null) {
            if (op.equals("own.define")) {
                out.add(new Box.Part(null, get(b.def.rows.get(0)), null, false));
            }
            text(out, b.proc.name);
            for (Proc.Param p : b.proc.params) {
                if (op.equals("own.define")) {
                    out.add(new Box.Part(null, Box.shorten(host, p.name()), p.name(), p.bool()));
                } else {
                    out.add(slot(b, b.inputs().get(b.proc.params.indexOf(p))));
                }
            }
            return out;
        }
        for (Object token : b.def.tokens(row, lang)) {
            if (token instanceof InputDef in) {
                out.add(slot(b, in));
            } else {
                out.add(new Box.Part(null, (String) token, null, false));
            }
        }
        return out;
    }

    /** Selbst vergebene Namen können sehr lang sein und werden gekürzt. */
    private void text(List<Box.Part> out, String s) {
        out.add(new Box.Part(null, Box.shorten(host, s), null, false));
    }

    private Box.Part slot(Block b, InputDef in) {
        return new Box.Part(in, Box.shorten(host, value(in, b.lit.getOrDefault(in.name(), ""))), null, false);
    }

    /** Lesbarer Text für den gewählten Wert eines Felds. */
    String value(InputDef in, String v) {
        return switch (in.kind()) {
            case NUM, TEXT -> v;
            case BOOL -> "";
            case MENU -> get(in.optionLabel(v));
            case KEY -> host.keyName(v);
            case ITEM -> v.equals(Ids.ANY) ? get(Txt.of("alles", "everything")) : name(Host.Catalog.ITEMS, v);
            case BLOCK -> name(Host.Catalog.BLOCKS, v);
            case MOB -> name(Host.Catalog.MOBS, v);
            case VAR, LIST, MSG -> v.isEmpty() ? get(Txt.of("wählen", "choose")) : v;
        };
    }

    static Host.Catalog catalog(Kind kind) {
        return switch (kind) {
            case ITEM -> Host.Catalog.ITEMS;
            case MOB -> Host.Catalog.MOBS;
            default -> Host.Catalog.BLOCKS;
        };
    }

    String name(Host.Catalog which, String id) {
        Txt group = (which == Host.Catalog.MOBS ? Ids.MOB_GROUPS : Ids.GROUPS).get(id);
        if (group != null) {
            return get(group);
        }
        String name = index(which).get(id);
        return name == null ? id : name;
    }

    /** Gibt es dieses Item in der laufenden Minecraft-Version? */
    boolean known(Kind kind, String id) {
        return switch (kind) {
            case ITEM, BLOCK, MOB -> id.equals(Ids.ANY) || Ids.GROUPS.containsKey(id) || Ids.MOB_GROUPS.containsKey(id)
                    || index(catalog(kind)).containsKey(id);
            default -> true;
        };
    }

    private Map<String, String> index(Host.Catalog which) {
        return names.computeIfAbsent(which, k -> {
            Map<String, String> map = new HashMap<>();
            for (Host.Entry e : host.catalog(k)) {
                map.put(e.id(), e.name());
            }
            return map;
        });
    }

    /** Beschriftung als einfacher Text, für Suche und Hinweise. */
    String plain(BlockDef def) {
        StringBuilder out = new StringBuilder();
        for (int row = 0; row < def.rows.size(); row++) {
            for (Object token : def.tokens(row, lang)) {
                String s = token instanceof InputDef ? "…" : (String) token;
                out.append(out.isEmpty() ? "" : " ").append(s);
            }
        }
        return out.toString();
    }

    /** Sucht Blöcke, deren Text oder Hilfe alle Wörter enthält. Treffer im Text stehen vorn. */
    List<BlockDef> search(String query, boolean easyOnly) {
        String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        List<BlockDef> first = new ArrayList<>();
        List<BlockDef> second = new ArrayList<>();
        for (BlockDef d : Library.all()) {
            if (d.op.startsWith("own.") || easyOnly && !d.easy) {
                continue;
            }
            StringBuilder options = new StringBuilder(" ").append(get(d.cat.title));
            for (InputDef in : d.inputs) {
                in.options().forEach(o -> options.append(' ').append(get(o.label())));
            }
            String label = plain(d).toLowerCase(Locale.ROOT);
            String all = label + (options + " " + get(d.help)).toLowerCase(Locale.ROOT);
            boolean inLabel = true;
            boolean inAll = true;
            for (String w : words) {
                inLabel &= label.contains(w);
                inAll &= all.contains(w);
            }
            if (inLabel) {
                first.add(d);
            } else if (inAll) {
                second.add(d);
            }
        }
        first.addAll(second);
        return first;
    }
}
