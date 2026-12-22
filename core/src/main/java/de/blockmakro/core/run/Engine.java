package de.blockmakro.core.run;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.Values;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.Wear;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.Category;
import de.blockmakro.core.model.InputDef;
import de.blockmakro.core.model.Proc;
import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Führt ein Projekt Tick für Tick aus. Alle Skripte laufen abwechselnd im Spiel-Thread.
 *
 * <p>Das Spiel friert nie ein: Jedes Skript darf je Tick nur eine begrenzte Zahl Blöcke
 * ausführen. Eine Schleife gibt außerdem nach jedem Durchlauf bis zum nächsten Tick ab, wenn
 * im Durchlauf weder gewartet noch gerechnet wurde. Ohne diese Regel würde eine Schleife, die
 * nur einen Sensor abfragt, denselben Wert hundertmal je Tick lesen.
 */
public final class Engine {
    public enum State { IDLE, RUNNING, PAUSED }

    /** Meldung für Editor und Spielanzeige. {@code blockId} ist 0, wenn kein Block betroffen ist. */
    public record Notice(Txt text, boolean error, int blockId) {
    }

    private static final int OPS_PER_TICK = 400;
    private static final int MAX_DEPTH = 150;
    private static final int MAX_SCRIPTS = 50;

    public final GameApi game;
    private final Map<String, Object> vars = new LinkedHashMap<>();
    private final Map<String, List<Object>> lists = new LinkedHashMap<>();
    private final List<Script> scripts = new ArrayList<>();
    private final Map<Block, Object> eventMemory = new HashMap<>();
    private final Map<Integer, Long> glow = new HashMap<>();
    private final Set<GameApi.Key> held = EnumSet.noneOf(GameApi.Key.class);
    private final Set<GameApi.Key> latched = EnumSet.noneOf(GameApi.Key.class);
    /** Dauerabbau: welche Blöcke im Fadenkreuz abgebaut werden, null = aus. */
    private String mining;
    /** Der Block, der es eingeschaltet hat. Er leuchtet so lange. */
    private int miningBy;
    /** Baut gerade der Dauerabbau und nicht ein Block wie "baue ab"? */
    private boolean digging;
    private long minedAt;
    private Project program = new Project("");
    private State state = State.IDLE;
    private Notice notice;
    private boolean stepping;
    private boolean listening;
    private long now;
    private long timerStart;

    public Engine(GameApi game) {
        this.game = game;
    }

    // ---------------------------------------------------------------- Steuerung

    public State state() {
        return state;
    }

    public Notice notice() {
        return notice;
    }

    public void clearNotice() {
        notice = null;
    }

    public Project program() {
        return program;
    }

    /** Startet das ganze Projekt. Es läuft eine Kopie, Änderungen im Editor wirken beim nächsten Start. */
    public void start(Project source) {
        load(source);
        for (Block b : program.scripts) {
            if (b.def.op.equals("event.start")) {
                spawn(b, b.next);
            }
        }
        listening = program.scripts.stream()
                .anyMatch(b -> b.def.op.startsWith("event.") && !b.def.op.equals("event.start"));
        if (scripts.isEmpty() && !listening) {
            state = State.IDLE;
            notice = new Notice(Txt.of("Es fehlt ein Startblock aus „Ereignisse“.",
                    "A start block from “Events” is missing."), true, 0);
        }
    }

    /** Führt nur den Stapel aus, zu dem dieser Block gehört. */
    public void startAt(Project source, int blockId) {
        load(source);
        listening = false;
        Block b = program.find(blockId);
        if (b == null || b.def.isReporter()) {
            state = State.IDLE;
            return;
        }
        Block first = b.root();
        if (first.def.op.equals("own.define")) {
            state = State.IDLE;
            notice = new Notice(Txt.of("Eine Definition läuft nur, wenn ihr Block benutzt wird.",
                    "A definition only runs when its block is used."), true, b.id);
            return;
        }
        spawn(first, first.def.takesPrev() ? first : first.next);
    }

    private void load(Project source) {
        halt();
        program = ProjectIO.read(ProjectIO.write(source));
        vars.clear();
        lists.clear();
        program.vars.forEach(v -> vars.put(v.name, 0.0));
        program.lists.forEach(v -> lists.put(v.name, new ArrayList<>()));
        eventMemory.clear();
        glow.clear();
        notice = null;
        now = 0;
        minedAt = 0;
        timerStart = 0;
        state = State.RUNNING;
    }

    public void pause() {
        if (state == State.RUNNING) {
            state = State.PAUSED;
            stepping = false;
            releaseAll();
        }
    }

    public void resume() {
        if (state == State.PAUSED) {
            state = State.RUNNING;
            stepping = false;
        }
    }

    /** Führt in jedem Skript genau einen Block aus und hält dann wieder an. */
    public void step(Project source) {
        if (state == State.IDLE) {
            start(source);
        }
        if (state != State.IDLE) {
            state = State.RUNNING;
            stepping = true;
            scripts.forEach(s -> s.stepped = false);
        }
    }

    /** Hält alles an und lässt alle Tasten los. Dient auch als Not-Aus. */
    public void stop(Txt reason) {
        if (state != State.IDLE) {
            halt();
            notice = reason == null ? null : new Notice(reason, false, 0);
        }
    }

    private void halt() {
        for (Script s : scripts) {
            endTask(s);
        }
        scripts.clear();
        releaseAll();
        latched.clear();
        mining = null;
        stepping = false;
        listening = false;
        state = State.IDLE;
    }

    private void endTask(Script s) {
        if (s.task != null) {
            Task t = s.task;
            s.task = null;
            try {
                t.end(s.taskCtx);
            } catch (RuntimeException ignored) {
                // Aufräumen darf den Stopp nie verhindern.
            }
        }
    }

    private void releaseAll() {
        held.clear();
        for (GameApi.Key k : GameApi.Key.values()) {
            game.key(k, false);
        }
        game.holdUse(false);
        game.stopMining();
        digging = false;
    }

    private void fail(Block block, Txt text) {
        halt();
        notice = new Notice(text, true, block == null ? 0 : block.id);
    }

    // ---------------------------------------------------------------- Tick

    /** Einmal je Spieltick aufrufen, also 20-mal je Sekunde. */
    public void tick() {
        if (state != State.RUNNING) {
            return;
        }
        if (!game.alive()) {
            stop(Txt.of("Gestoppt, weil deine Figur nicht mehr im Spiel ist.",
                    "Stopped because your character is no longer in the game."));
            return;
        }
        now++;
        held.clear();
        if (!stepping || scripts.isEmpty()) {
            fireEvents();
        }
        for (Script s : List.copyOf(scripts)) {
            if (state != State.RUNNING) {
                return;
            }
            run(s);
        }
        scripts.removeIf(s -> s.done);
        if (state != State.RUNNING) {
            return;
        }
        for (GameApi.Key k : GameApi.Key.values()) {
            game.key(k, held.contains(k) || latched.contains(k));
        }
        if (mining != null) {
            keepDigging();
        }
        if (scripts.isEmpty() && !listening && mining == null) {
            halt();
            notice = new Notice(Txt.of("Fertig.", "Done."), false, 0);
        } else if (stepping && !scripts.isEmpty() && scripts.stream().allMatch(s -> s.stepped && s.task == null)) {
            pause();
        }
    }

    private void run(Script s) {
        int ops = OPS_PER_TICK;
        while (!s.done && state == State.RUNNING) {
            Block at = null;
            try {
                if (s.task != null) {
                    at = s.taskCtx.block;
                    glow.put(at.id, now);
                    if (!s.task.tick(s.taskCtx)) {
                        return;
                    }
                    endTask(s);
                    advance(s);
                    continue;
                }
                Script.Frame f = s.stack.peek();
                if (f == null) {
                    s.done = true;
                    return;
                }
                if (f.cur == null) {
                    if (leave(s)) {
                        return;
                    }
                    continue;
                }
                if (ops-- <= 0 || stepping && s.stepped) {
                    return;
                }
                s.stepped = true;
                at = f.cur;
                if (execute(s, f)) {
                    return;
                }
            } catch (MacroError e) {
                fail(s.evaluating != null ? s.evaluating : at, e.text);
                return;
            } catch (RuntimeException | StackOverflowError e) {
                fail(s.evaluating != null ? s.evaluating : at,
                        Txt.of("Unerwarteter Fehler: " + e, "Unexpected error: " + e));
                return;
            }
        }
    }

    /** Führt den aktuellen Block aus. Liefert true, wenn das Skript bis zum nächsten Tick wartet. */
    private boolean execute(Script s, Script.Frame f) {
        Block b = f.cur;
        glow.put(b.id, now);
        if (b.def.cmd == null) {
            throw new MacroError("Diesen Block kennt deine Fassung der Mod nicht.",
                    "Your version of the mod does not know this block.");
        }
        if (f.memo == null) {
            f.memo = new Script.Memo();
        }
        Ctx c = new Ctx(this, s, b, f.memo);
        Flow flow = b.def.cmd.run(c);
        f.memo.visited = true;
        switch (flow) {
            case NEXT -> advance(s);
            case BRANCH_0, BRANCH_1 -> {
                f.memo.tick = now;
                f.memo.data = s.data;
                push(s, new Script.Frame(b.def.loop ? Script.Kind.LOOP : Script.Kind.IF, b,
                        b.branch[flow == Flow.BRANCH_0 ? 0 : 1], null));
            }
            case TASK -> s.taskCtx = c;
            case WAIT -> {
                return true;
            }
            case CALL -> call(s, c);
            case BREAK -> {
                leaveTo(s, Script.Kind.LOOP);
                advance(s);
            }
            case CONTINUE -> {
                leaveTo(s, Script.Kind.LOOP);
                return yieldAfterLoop(s);
            }
            case RETURN -> {
                leaveTo(s, Script.Kind.CALL);
                advance(s);
            }
            case STOP_SCRIPT -> s.done = true;
            case STOP_OTHERS -> {
                for (Script o : scripts) {
                    if (o != s) {
                        endTask(o);
                        o.done = true;
                    }
                }
                advance(s);
            }
            case STOP_ALL -> {
                halt();
                notice = new Notice(Txt.of("Vom Skript gestoppt.", "Stopped by the script."), false, 0);
            }
        }
        return false;
    }

    private void push(Script s, Script.Frame frame) {
        if (s.stack.size() >= MAX_DEPTH) {
            throw new MacroError("Ein eigener Block ruft sich zu oft selbst auf.",
                    "A custom block calls itself too many times.");
        }
        s.stack.push(frame);
    }

    private void call(Script s, Ctx c) {
        Proc proc = c.block.proc;
        Block define = proc == null ? null : program.definition(proc);
        if (define == null) {
            throw new MacroError("Zu diesem Block fehlt die Definition.", "This block has no definition.");
        }
        Map<String, Object> params = new HashMap<>();
        for (InputDef in : c.block.inputs()) {
            params.put(in.name(), in.kind() == InputDef.Kind.BOOL ? c.bool(in.name()) : c.value(in.name()));
        }
        push(s, new Script.Frame(Script.Kind.CALL, c.block, define.next, params));
    }

    /** Geht zum Block unter dem aktuellen. */
    private static void advance(Script s) {
        Script.Frame f = s.stack.peek();
        f.cur = f.cur.next;
        f.memo = null;
    }

    /** Ein Zweig ist zu Ende. Liefert true, wenn bis zum nächsten Tick gewartet wird. */
    private boolean leave(Script s) {
        Script.Frame ended = s.stack.pop();
        if (s.stack.isEmpty()) {
            s.done = true;
            return true;
        }
        if (ended.kind == Script.Kind.LOOP) {
            return yieldAfterLoop(s);
        }
        advance(s);
        return false;
    }

    private boolean yieldAfterLoop(Script s) {
        Script.Memo m = s.stack.peek().memo;
        return m.tick == now && m.data == s.data;
    }

    /** Verlässt alles bis zur innersten Schleife oder zum innersten eigenen Block. */
    private static void leaveTo(Script s, Script.Kind kind) {
        for (Script.Frame f : s.stack) {
            if (f.kind == kind) {
                while (s.stack.pop() != f) {
                    // innere Bedingungen und Schleifen verwerfen
                }
                return;
            }
            if (f.kind == Script.Kind.CALL) {
                break;
            }
        }
        if (kind == Script.Kind.CALL) {
            throw new MacroError("Das geht nur in der Definition eines eigenen Blocks.",
                    "This only works inside the definition of a custom block.");
        }
        throw new MacroError("Das geht nur in einer Schleife.", "This only works inside a loop.");
    }

    Object eval(Script s, Block reporter) {
        Block before = s.evaluating;
        s.evaluating = reporter;
        if (reporter.def.eval == null) {
            throw new MacroError("Diesen Block kennt deine Fassung der Mod nicht.",
                    "Your version of the mod does not know this block.");
        }
        Object v = reporter.def.eval.get(new Ctx(this, s, reporter, null));
        s.evaluating = before;
        return v;
    }

    // ---------------------------------------------------------------- Ereignisse

    private void spawn(Block hat, Block first) {
        if (scripts.size() >= MAX_SCRIPTS || scripts.stream().anyMatch(s -> !s.done && s.first == hat)) {
            return;
        }
        Script s = new Script(hat);
        s.stack.push(new Script.Frame(Script.Kind.TOP, null, first, null));
        scripts.add(s);
        glow.put(hat.id, now);
    }

    private void fireEvents() {
        for (Block hat : program.scripts) {
            if (!hat.def.op.startsWith("event.") || state != State.RUNNING) {
                continue;
            }
            Script probe = new Script(hat);
            Ctx c = new Ctx(this, probe, hat, null);
            try {
                boolean fire = switch (hat.def.op) {
                    case "event.key" -> rises(hat, game.keyDown(c.menu("key")));
                    case "event.health" -> rises(hat, game.stat("health") < c.num("n"));
                    case "event.worn" -> rises(hat, Wear.percent(Wear.at(game, c.menu("what"))) < c.num("n"));
                    case "event.full" -> rises(hat, freeSlots() == 0);
                    case "event.when" -> rises(hat, c.bool("c"));
                    case "event.timer" -> {
                        long every = Math.max(1, Math.round(c.num("n") * 20));
                        yield now % every == 0;
                    }
                    default -> false;
                };
                if (fire) {
                    spawn(hat, hat.next);
                }
            } catch (MacroError e) {
                fail(probe.evaluating != null ? probe.evaluating : hat, e.text);
            } catch (RuntimeException e) {
                fail(hat, Txt.of("Unerwarteter Fehler: " + e, "Unexpected error: " + e));
            }
        }
    }

    /** Meldet nur den Moment, in dem etwas wahr wird. */
    private boolean rises(Block hat, boolean value) {
        boolean before = Boolean.TRUE.equals(eventMemory.put(hat, value));
        return value && !before;
    }

    public int freeSlots() {
        int free = 0;
        for (int i = 0; i < 36; i++) {
            if (game.item(i).empty()) {
                free++;
            }
        }
        return free;
    }

    /**
     * Prüft eine getippte Chatnachricht. Liefert true, wenn sie ein Befehl an das Makro war
     * und nicht gesendet werden soll.
     */
    public boolean onChat(String text) {
        boolean used = false;
        if (state == State.RUNNING) {
            for (Block hat : program.scripts) {
                String word = hat.lit.getOrDefault("text", "").trim();
                if (hat.def.op.equals("event.chat") && !word.isEmpty() && word.equalsIgnoreCase(text.trim())) {
                    spawn(hat, hat.next);
                    used = true;
                }
            }
        }
        return used;
    }

    /** Startet alle Skripte, die auf diese Nachricht warten. Laufende beginnen von vorn. */
    public List<Script> send(String message) {
        List<Script> started = new ArrayList<>();
        for (Block hat : program.scripts) {
            if (hat.def.op.equals("event.message") && message.equals(hat.lit.get("msg"))) {
                for (Script s : scripts) {
                    if (s.first == hat && !s.done) {
                        endTask(s);
                        s.done = true;
                    }
                }
                int before = scripts.size();
                spawn(hat, hat.next);
                if (scripts.size() > before) {
                    started.add(scripts.get(scripts.size() - 1));
                }
            }
        }
        return started;
    }

    public static boolean finished(Script s) {
        return s.done;
    }

    // ---------------------------------------------------------------- Dienste für Blöcke

    /** Hält eine Bewegungstaste nur in diesem Tick. */
    public void hold(GameApi.Key key) {
        held.add(key);
    }

    /** Hält eine Bewegungstaste, bis sie wieder gelöst wird. */
    public void latch(GameApi.Key key, boolean down) {
        if (down) {
            latched.add(key);
        } else {
            latched.remove(key);
        }
    }

    public boolean latched(GameApi.Key key) {
        return latched.contains(key);
    }

    /** Hält einen Tick lang die linke Maustaste, auch wenn mehrere Skripte es zugleich wollen nur einmal. */
    public void mine() {
        if (minedAt != now) {
            minedAt = now;
            game.mine();
        }
    }

    /**
     * Schaltet den Dauerabbau: Alles Passende im Fadenkreuz wird abgebaut, bis es wieder aus ist.
     *
     * @param only Kennung, Gruppe oder * für alles, null schaltet aus
     */
    public void keepMining(String only, Block by) {
        mining = only;
        miningBy = by.id;
        if (only == null && digging) {
            digging = false;
            game.stopMining();
        }
    }

    public boolean keepsMining() {
        return mining != null;
    }

    private void keepDigging() {
        glow.put(miningBy, now);
        if (minedAt == now) {
            digging = false; // ein Block baut gerade selbst ab
        } else if (!handsBusy() && !game.using() && game.containerSize() < 0 && fits(game.target())) {
            digging = true;
            mine();
        } else if (digging) {
            digging = false;
            game.stopMining();
        }
    }

    /** Braucht gerade ein Block die Hände, zum Beispiel zum Platzieren oder Essen? */
    private boolean handsBusy() {
        for (Script s : scripts) {
            if (s.task != null) {
                Category cat = s.taskCtx.block.def.cat;
                if (cat == Category.ACTION || cat == Category.INVENTORY) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean fits(GameApi.Hit hit) {
        if (hit == null || !hit.isBlock()) {
            return false;
        }
        GameApi.BlockInfo b = game.block(hit.x(), hit.y(), hit.z());
        return Ids.matches(mining, b.id()) && (b.hardness() >= 0 || game.creative());
    }

    public Object var(String name) {
        return vars.getOrDefault(name, 0.0);
    }

    public void setVar(String name, Object value) {
        vars.put(name, value instanceof String s && s.length() > 2000 ? s.substring(0, 2000) : value);
    }

    public List<Object> list(String name) {
        return lists.computeIfAbsent(name, k -> new ArrayList<>());
    }

    /** Wert einer Variablen oder Liste als Text für die Anzeige. */
    public String show(String name, boolean list) {
        if (!list) {
            return Values.str(var(name));
        }
        StringBuilder out = new StringBuilder();
        for (Object o : list(name)) {
            out.append(out.isEmpty() ? "" : ", ").append(Values.str(o));
            if (out.length() > 60) {
                return out.append(" …").toString();
            }
        }
        return out.toString();
    }

    public long now() {
        return now;
    }

    public double timer() {
        return (now - timerStart) / 20.0;
    }

    public void resetTimer() {
        timerStart = now;
    }

    /** Leuchtet der Block gerade, weil er ausgeführt wird? */
    public boolean active(int blockId) {
        if (state == State.PAUSED) {
            for (Script s : scripts) {
                Block b = s.current();
                if (b != null && b.id == blockId) {
                    return true;
                }
            }
            return false;
        }
        return state == State.RUNNING && now - glow.getOrDefault(blockId, -100L) <= 3;
    }

    public int running() {
        return scripts.size();
    }
}
