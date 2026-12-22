package de.blockmakro.core.model;

import de.blockmakro.core.lib.Library;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;

/** Ein Makro-Projekt: alle Skripte, Variablen, Listen und eigenen Blöcke. */
public final class Project {

    /** Variable oder Liste. */
    public static final class Var {
        public String name;
        /** Wird der Wert im Spiel angezeigt? */
        public boolean show;

        public Var(String name, boolean show) {
            this.name = name;
            this.show = show;
        }
    }

    public String name;
    public final List<Block> scripts = new ArrayList<>();
    public final List<Var> vars = new ArrayList<>();
    public final List<Var> lists = new ArrayList<>();
    public final List<Proc> procs = new ArrayList<>();
    public double viewX;
    public double viewY;
    public double zoom = 1;
    int nextId = 1;

    public Project(String name) {
        this.name = name;
    }

    public Block create(String op) {
        return create(Library.get(op));
    }

    public Block create(BlockDef def) {
        return new Block(nextId++, def);
    }

    /** Ruft einen eigenen Block auf. */
    public Block createCall(Proc proc) {
        Block b = create("own.call");
        bind(b, proc);
        return b;
    }

    /** Verbindet einen Block mit einem eigenen Block und legt fehlende Eingaben an. */
    public static void bind(Block b, Proc proc) {
        b.proc = proc;
        for (InputDef in : b.inputs()) {
            b.lit.putIfAbsent(in.name(), in.def());
        }
    }

    /** Tiefe Kopie mit neuen Nummern. */
    public Block copy(Block source, boolean withFollowers) {
        Block b = new Block(nextId++, source.def);
        b.lit.putAll(source.lit);
        b.proc = source.proc;
        b.raw = source.raw;
        source.plug.forEach((k, v) -> b.with(k, copy(v, false)));
        for (int i = 0; i < source.branch.length; i++) {
            b.setBranch(i, source.branch[i] == null ? null : copy(source.branch[i], true));
        }
        if (withFollowers && source.next != null) {
            b.setNext(copy(source.next, true));
        }
        b.x = source.x;
        b.y = source.y;
        return b;
    }

    public void forEach(Consumer<Block> visitor) {
        for (Block s : List.copyOf(scripts)) {
            s.forEach(visitor);
        }
    }

    public Block find(int id) {
        Block[] hit = new Block[1];
        forEach(b -> {
            if (b.id == id) {
                hit[0] = b;
            }
        });
        return hit[0];
    }

    public static Var find(List<Var> list, String name) {
        for (Var v : list) {
            if (v.name.equals(name)) {
                return v;
            }
        }
        return null;
    }

    public Proc proc(String id) {
        for (Proc p : procs) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    public Proc addProc(String procName) {
        int n = procs.size() + 1;
        while (proc("p" + n) != null) {
            n++;
        }
        Proc p = new Proc("p" + n, procName);
        procs.add(p);
        return p;
    }

    /** Definition eines eigenen Blocks oder null. */
    public Block definition(Proc proc) {
        for (Block s : scripts) {
            if (s.proc == proc && s.def.op.equals("own.define")) {
                return s;
            }
        }
        return null;
    }

    /** Benennt eine Variable, Liste oder Nachricht überall um. */
    public void rename(InputDef.Kind kind, String from, String to) {
        List<Var> list = kind == InputDef.Kind.VAR ? vars : kind == InputDef.Kind.LIST ? lists : List.of();
        Var v = find(list, from);
        if (v != null) {
            v.name = to;
        }
        forEach(b -> {
            for (InputDef in : b.inputs()) {
                if (in.kind() == kind && from.equals(b.lit.get(in.name()))) {
                    b.lit.put(in.name(), to);
                }
            }
        });
    }

    /** Alle Nachrichtennamen, die im Projekt vorkommen. */
    public List<String> messages() {
        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        forEach(b -> {
            for (InputDef in : b.inputs()) {
                if (in.kind() == InputDef.Kind.MSG) {
                    names.add(b.lit.getOrDefault(in.name(), ""));
                }
            }
        });
        names.remove("");
        return new ArrayList<>(names);
    }

    public int blockCount() {
        int[] n = new int[1];
        forEach(b -> n[0]++);
        return n[0];
    }
}
