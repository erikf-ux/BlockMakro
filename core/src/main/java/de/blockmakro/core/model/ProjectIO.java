package de.blockmakro.core.model;

import de.blockmakro.core.Json;
import de.blockmakro.core.lib.Library;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Speichert Projekte als JSON und liest sie wieder ein. Unbekannte Blöcke bleiben dabei
 * unverändert erhalten, damit ein Projekt zwischen Versionen nichts verliert.
 */
public final class ProjectIO {
    public static final int FORMAT = 1;

    private ProjectIO() {
    }

    // ---------------------------------------------------------------- schreiben

    public static String write(Project p) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("format", FORMAT);
        out.put("name", p.name);
        out.put("vars", vars(p.vars));
        out.put("lists", vars(p.lists));
        List<Object> own = new ArrayList<>();
        for (Proc proc : p.procs) {
            own.add(proc(proc));
        }
        out.put("own", own);
        List<Object> scripts = new ArrayList<>();
        for (Block s : p.scripts) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("x", (double) Math.round(s.x));
            m.put("y", (double) Math.round(s.y));
            m.put("blocks", chain(s));
            scripts.add(m);
        }
        out.put("scripts", scripts);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("x", (double) Math.round(p.viewX));
        view.put("y", (double) Math.round(p.viewY));
        view.put("zoom", p.zoom);
        out.put("view", view);
        return Json.write(out);
    }

    /** Schreibt einen Teil eines Skripts für die Zwischenablage. */
    public static String writeChain(Block first, boolean withFollowers) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("blockmakro", "blocks");
        List<Object> own = new ArrayList<>();
        List<Object> blocks = withFollowers ? chain(first) : List.of(block(first));
        first.forEach(b -> {
            if (b.proc != null && own.stream().noneMatch(o -> b.proc.id.equals(Json.obj(o).get("id")))) {
                own.add(proc(b.proc));
            }
        });
        out.put("own", own);
        out.put("blocks", blocks);
        return Json.write(out);
    }

    private static List<Object> vars(List<Project.Var> list) {
        List<Object> out = new ArrayList<>();
        for (Project.Var v : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", v.name);
            m.put("show", v.show);
            out.add(m);
        }
        return out;
    }

    private static Map<String, Object> proc(Proc proc) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", proc.id);
        m.put("name", proc.name);
        List<Object> params = new ArrayList<>();
        for (Proc.Param q : proc.params) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("name", q.name());
            pm.put("bool", q.bool());
            params.add(pm);
        }
        m.put("params", params);
        return m;
    }

    private static List<Object> chain(Block first) {
        List<Object> out = new ArrayList<>();
        for (Block b = first; b != null; b = b.next) {
            out.add(block(b));
        }
        return out;
    }

    private static Map<String, Object> block(Block b) {
        if (b.raw != null) {
            return b.raw;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.id);
        m.put("op", b.def.op);
        if (b.proc != null) {
            m.put("own", b.proc.id);
        }
        if (!b.lit.isEmpty()) {
            m.put("args", new LinkedHashMap<>(b.lit));
        }
        if (!b.plug.isEmpty()) {
            Map<String, Object> plugs = new LinkedHashMap<>();
            b.plug.forEach((k, v) -> plugs.put(k, block(v)));
            m.put("plugs", plugs);
        }
        if (b.branch.length > 0) {
            List<Object> branches = new ArrayList<>();
            for (Block c : b.branch) {
                branches.add(chain(c));
            }
            m.put("branches", branches);
        }
        return m;
    }

    // ---------------------------------------------------------------- lesen

    /** @throws IllegalArgumentException wenn der Text kein Projekt ist */
    public static Project read(String json) {
        Map<String, Object> in = Json.obj(Json.parse(json));
        if (!in.containsKey("scripts")) {
            throw new IllegalArgumentException("Das ist kein BlockMakro-Projekt");
        }
        Project p = new Project(Json.str(in, "name", "Projekt"));
        readVars(in.get("vars"), p.vars);
        readVars(in.get("lists"), p.lists);
        Reader reader = new Reader(p, true);
        for (Object o : Json.arr(in.get("own"))) {
            Proc proc = readProc(Json.obj(o));
            if (p.proc(proc.id) == null) {
                p.procs.add(proc);
                reader.procs.put(proc.id, proc);
            }
        }
        for (Object o : Json.arr(in.get("scripts"))) {
            Map<String, Object> m = Json.obj(o);
            Block first = reader.chain(Json.arr(m.get("blocks")));
            if (first != null) {
                first.x = Json.num(m, "x", 40);
                first.y = Json.num(m, "y", 40);
                p.scripts.add(first);
            }
        }
        Map<String, Object> view = Json.obj(in.get("view"));
        p.viewX = Json.num(view, "x", 0);
        p.viewY = Json.num(view, "y", 0);
        p.zoom = Math.max(0.4, Math.min(2, Json.num(view, "zoom", 1)));
        addMissingNames(p);
        return p;
    }

    /** Liest Blöcke aus der Zwischenablage. Liefert null, wenn der Text etwas anderes enthält. */
    public static Block readChain(String json, Project target) {
        Map<String, Object> in;
        try {
            in = Json.obj(Json.parse(json));
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!"blocks".equals(in.get("blockmakro"))) {
            return null;
        }
        Reader reader = new Reader(target, false);
        for (Object o : Json.arr(in.get("own"))) {
            Proc proc = readProc(Json.obj(o));
            Proc same = target.proc(proc.id);
            if (same == null || !same.name.equals(proc.name) || !same.params.equals(proc.params)) {
                same = target.addProc(proc.name); // aus einem anderen Projekt: eigene Nummer vergeben
                same.params.addAll(proc.params);
            }
            reader.procs.put(proc.id, same);
        }
        Block first = reader.chain(Json.arr(in.get("blocks")));
        addMissingNames(target, first);
        return first;
    }

    private static void readVars(Object in, List<Project.Var> out) {
        for (Object o : Json.arr(in)) {
            Map<String, Object> m = Json.obj(o);
            String name = Json.str(m, "name", "");
            if (!name.isEmpty() && Project.find(out, name) == null) {
                out.add(new Project.Var(name, Json.bool(m, "show", false)));
            }
        }
    }

    private static Proc readProc(Map<String, Object> m) {
        Proc proc = new Proc(Json.str(m, "id", "p?"), Json.str(m, "name", "?"));
        for (Object o : Json.arr(m.get("params"))) {
            Map<String, Object> pm = Json.obj(o);
            proc.params.add(new Proc.Param(Json.str(pm, "name", "?"), Json.bool(pm, "bool", false)));
        }
        return proc;
    }

    /** Baut Blöcke aus den gelesenen Daten. */
    private static final class Reader {
        final Project p;
        /** Nummern aus der Datei übernehmen (ganzes Projekt) oder neue vergeben (Einfügen). */
        final boolean keepIds;
        final Map<String, Proc> procs = new HashMap<>();

        Reader(Project p, boolean keepIds) {
            this.p = p;
            this.keepIds = keepIds;
        }

        Block chain(List<Object> blocks) {
            Block first = null;
            Block last = null;
            for (Object o : blocks) {
                Block b = block(Json.obj(o), last == null && blocks.size() == 1);
                if (last == null) {
                    first = b;
                } else if (last.def.takesNext() && b.def.takesPrev()) {
                    last.setNext(b);
                } else {
                    break; // passt nicht zusammen, der Rest wäre nicht ausführbar
                }
                last = b;
            }
            return first;
        }

        /** @param reporterOk ob hier auch ein Werteblock stehen darf */
        Block block(Map<String, Object> m, boolean reporterOk) {
            String op = Json.str(m, "op", "?");
            Proc proc = procs.get(Json.str(m, "own", ""));
            BlockDef def = Library.find(op);
            if (def == null || needsProc(op) && proc == null || def.isReporter() && !reporterOk) {
                Block b = p.create(BlockDef.unknown(op, false));
                b.raw = m;
                return b;
            }
            int id = (int) Json.num(m, "id", 0);
            Block b = new Block(keepIds && id > 0 ? id : p.nextId, def);
            p.nextId = Math.max(p.nextId, b.id + 1);
            if (proc != null) {
                Project.bind(b, proc);
            }
            Map<String, Object> args = Json.obj(m.get("args"));
            Map<String, Object> plugs = Json.obj(m.get("plugs"));
            for (InputDef in : b.inputs()) {
                if (args.get(in.name()) instanceof String s) {
                    b.lit.put(in.name(), s);
                }
                if (plugs.get(in.name()) instanceof Map<?, ?> pm && in.takesBlocks()) {
                    Block plug = plug(Json.obj(pm));
                    if (plug.raw != null || in.accepts(plug.def)) {
                        b.with(in.name(), plug);
                    }
                }
            }
            if (op.startsWith("own.arg")) {
                b.lit.put("name", Json.str(args, "name", "?"));
            }
            List<Object> branches = Json.arr(m.get("branches"));
            for (int i = 0; i < b.branch.length && i < branches.size(); i++) {
                Block first = chain(Json.arr(branches.get(i)));
                if (first != null && first.def.takesPrev()) {
                    b.setBranch(i, first);
                }
            }
            return b;
        }

        private static boolean needsProc(String op) {
            return op.equals("own.define") || op.equals("own.call");
        }

        private Block plug(Map<String, Object> m) {
            BlockDef def = Library.find(Json.str(m, "op", "?"));
            if (def != null && def.isReporter()) {
                return block(m, true);
            }
            Block b = p.create(BlockDef.unknown(Json.str(m, "op", "?"), true));
            b.raw = m;
            return b;
        }
    }

    /** Legt alle Variablen und Listen an, die Blöcke benutzen. */
    public static void addMissingNames(Project p) {
        for (Block s : p.scripts) {
            addMissingNames(p, s);
        }
    }

    /** Legt Variablen und Listen an, die benutzt, aber nicht aufgeführt sind. */
    private static void addMissingNames(Project p, Block first) {
        if (first == null) {
            return;
        }
        first.forEach(b -> {
            for (InputDef in : b.inputs()) {
                String name = b.lit.getOrDefault(in.name(), "");
                List<Project.Var> list = in.kind() == InputDef.Kind.VAR ? p.vars
                        : in.kind() == InputDef.Kind.LIST ? p.lists : null;
                if (list != null && !name.isEmpty() && Project.find(list, name) == null) {
                    list.add(new Project.Var(name, false));
                }
            }
        });
    }
}
