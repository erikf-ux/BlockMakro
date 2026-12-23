package de.blockmakro.core.run;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Range;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.game.GameApi.BlockInfo;
import de.blockmakro.core.game.GameApi.Hit;
import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.game.GameApi.Mob;
import de.blockmakro.core.game.Wear;
import de.blockmakro.core.model.Block;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dauerfunktionen: laufen, springen, abbauen, schlagen und Rechtsklick. Sie arbeiten neben den Skripten
 * weiter, bis sie ausgeschaltet werden oder das Makro stoppt.
 *
 * <p>Braucht ein Block die Hände oder die Beine selbst, zum Beispiel zum Platzieren, warten sie so lange.
 */
public final class Toggles {
    /** Jede davon hält ein Makro auch ohne laufendes Skript am Leben. */
    public enum Kind { WALK, JUMP, MINE, HIT, USE }

    private static final Map<String, Txt> WAYS = Map.of("forward", Txt.of("vorwärts", "forward"), "back", Txt.of("rückwärts", "backward"),
            "left", Txt.of("nach links", "left"), "right", Txt.of("nach rechts", "right"),
            "forward_left", Txt.of("vorwärts links", "forward left"), "forward_right", Txt.of("vorwärts rechts", "forward right"),
            "back_left", Txt.of("rückwärts links", "backward left"), "back_right", Txt.of("rückwärts rechts", "backward right"));

    /** Nach so vielen Ticks gilt ein Block als zu hart, um beim Laufen darauf zu warten. */
    private static final int TOO_HARD = 20 * 15;

    private final Engine engine;
    private final GameApi g;
    /** Was an ist und welcher Block es eingeschaltet hat. Der leuchtet so lange. */
    private final Map<Kind, Integer> on = new LinkedHashMap<>();
    private final Set<Key> keys = EnumSet.noneOf(Key.class);
    private String way = "forward";
    private String mine = Ids.ANY;
    private String mob = "#hostile";
    private Range rest = new Range(0, 0);

    private int[] digging;
    private int digTicks;
    private boolean still;
    private long hitAt = -1;
    private boolean pressing;
    /** Linie, auf der der Dauerlauf bleiben soll: Anfang und Richtung in Grad. */
    private double lineX;
    private double lineZ;
    private double lineYaw = Double.NaN;

    Toggles(Engine engine) {
        this.engine = engine;
        this.g = engine.game;
    }

    // ---------------------------------------------------------------- Laufrichtungen

    /** Tasten für eine Laufrichtung, auch schräg wie "forward_left". */
    public static Set<Key> keys(String way) {
        Set<Key> out = EnumSet.noneOf(Key.class);
        for (String part : way.split("_")) {
            out.add(switch (part) {
                case "back" -> Key.BACK;
                case "left" -> Key.LEFT;
                case "right" -> Key.RIGHT;
                default -> Key.FORWARD;
            });
        }
        return out;
    }

    public static String opposite(String way) {
        StringBuilder out = new StringBuilder();
        for (String part : way.split("_")) {
            out.append(out.isEmpty() ? "" : "_").append(switch (part) {
                case "back" -> "forward";
                case "left" -> "right";
                case "right" -> "left";
                default -> "back";
            });
        }
        return out.toString();
    }

    public static Txt name(String way) {
        return WAYS.getOrDefault(way, Txt.same(way));
    }

    /** Richtung, in die diese Tasten die Figur bewegen, in Grad neben dem Blick. NaN, wenn sie steht. */
    static double angle(Set<Key> pressed) {
        int forward = (pressed.contains(Key.FORWARD) ? 1 : 0) - (pressed.contains(Key.BACK) ? 1 : 0);
        int right = (pressed.contains(Key.RIGHT) ? 1 : 0) - (pressed.contains(Key.LEFT) ? 1 : 0);
        return forward == 0 && right == 0 ? Double.NaN : Math.toDegrees(Math.atan2(right, forward));
    }

    // ---------------------------------------------------------------- schalten

    public boolean on(Kind kind) {
        return on.containsKey(kind);
    }

    /** Hält irgendetwas das Makro am Laufen? */
    public boolean any() {
        return !on.isEmpty();
    }

    /** Arbeitet eine Dauerfunktion mit dem, was in der Hand ist? */
    public boolean needsTool() {
        return on(Kind.MINE) || on(Kind.HIT) || on(Kind.USE);
    }

    private void set(Kind kind, boolean value, Block by) {
        on.remove(kind);
        if (value) {
            on.put(kind, by.id);
        } else if (kind == Kind.MINE) {
            stopDigging();
        }
    }

    public void walk(boolean value, String direction, Block by) {
        if (value) {
            way = direction;
        }
        set(Kind.WALK, value, by);
    }

    /** Richtung des Dauerlaufs, auch die letzte, wenn er gerade aus ist. */
    public String way() {
        return way;
    }

    public void jump(boolean value, Block by) {
        set(Kind.JUMP, value, by);
    }

    /** @param only Kennung, Gruppe oder * für alles */
    public void mine(boolean value, String only, Block by) {
        mine = only;
        set(Kind.MINE, value, by);
    }

    /** @param pause so lange wartet die Figur zusätzlich, wenn die Waffe wieder ausgeholt ist */
    public void hit(boolean value, String pattern, Range pause, Block by) {
        mob = pattern;
        rest = pause;
        hitAt = -1;
        set(Kind.HIT, value, by);
    }

    public void use(boolean value, Block by) {
        set(Kind.USE, value, by);
    }

    /** Hält eine Taste wie Schleichen oder Sprinten, bis sie wieder gelöst wird. */
    public void key(Key key, boolean down) {
        if (down) {
            keys.add(key);
        } else {
            keys.remove(key);
        }
    }

    public boolean key(Key key) {
        return keys.contains(key);
    }

    /** Lässt die Maus los, ohne etwas auszuschalten. */
    void release() {
        stopDigging();
        hitAt = -1;
        lineYaw = Double.NaN;
        if (pressing) {
            pressing = false;
            g.pressUse(false);
        }
    }

    void reset() {
        release();
        on.clear();
        keys.clear();
        way = "forward";
    }

    // ---------------------------------------------------------------- ein Tick

    /**
     * Bleibt die Figur gerade stehen, weil ein Block noch nicht ganz abgebaut ist? Sonst würde das
     * Fadenkreuz beim Seitwärtslaufen weiterwandern, bevor etwas fertig wird.
     */
    boolean still() {
        return still;
    }

    /** Nach den Skripten, vor den Tasten. */
    void tick() {
        boolean free = !engine.busy(b -> b.hands) && g.containerSize() < 0;
        Hit target = free && !g.using() && (on(Kind.MINE) || on(Kind.HIT)) ? g.target() : null;
        dig(engine.head.swinging() ? null : target);
        strike(target);
        boolean click = on(Kind.USE) && free;
        if (click || pressing) {
            g.pressUse(click);
        }
        pressing = click;
        on.values().forEach(engine::glow);
    }

    /** Tasten, die in diesem Tick gedrückt sein sollen. */
    void press(Set<Key> out) {
        out.addAll(keys);
        boolean legs = !engine.busy(b -> b.legs) && g.containerSize() < 0;
        if (on(Kind.JUMP) && legs) {
            out.add(Key.JUMP);
        }
        if (!on(Kind.WALK) || !legs) {
            lineYaw = Double.NaN;
            return;
        }
        // Mit Dauerabbau läuft die Figur nur weiter, wenn der auch arbeiten kann. Sonst bliebe etwas stehen.
        if (still || on(Kind.MINE) && (engine.head.swinging() || engine.busy(b -> b.hands))) {
            return;
        }
        Set<Key> walk = keys(way);
        out.addAll(walk);
        double yaw = engine.head.yaw() + angle(walk);
        if (Double.isNaN(lineYaw) || Math.abs(Head.wrap(yaw - lineYaw)) > 0.05) {
            lineYaw = yaw;
            lineX = g.x();
            lineZ = g.z();
        }
    }

    /**
     * Zu welcher Seite der Blick ausweichen soll, damit der Dauerlauf auf seiner Linie bleibt:
     * 1 rechts, -1 links, 0 egal. Kleine Abweichungen heben sich dadurch auf langen Wegen auf.
     */
    int side() {
        if (Double.isNaN(lineYaw)) {
            return 0;
        }
        double a = Math.toRadians(lineYaw);
        double right = -(g.x() - lineX) * Math.cos(a) - (g.z() - lineZ) * Math.sin(a);
        return right > 0.12 ? -1 : right < -0.12 ? 1 : 0;
    }

    private void dig(Hit target) {
        still = false;
        if (!on(Kind.MINE)) {
            return;
        }
        if (engine.mined()) {
            digging = null; // ein Block wie "baue ab" ist gerade selbst dran
            return;
        }
        if (!fits(target)) {
            stopDigging();
            return;
        }
        if (digging == null || !target.at(digging[0], digging[1], digging[2])) {
            digging = new int[] {target.x(), target.y(), target.z()};
            digTicks = 0;
        }
        String before = g.block(digging[0], digging[1], digging[2]).id();
        engine.mine();
        still = ++digTicks < TOO_HARD && g.block(digging[0], digging[1], digging[2]).id().equals(before);
    }

    private void stopDigging() {
        still = false;
        if (digging != null) {
            digging = null;
            g.stopMining();
        }
    }

    private boolean fits(Hit hit) {
        if (hit == null || !hit.isBlock()) {
            return false;
        }
        BlockInfo b = g.block(hit.x(), hit.y(), hit.z());
        return b.matches(mine) && (b.hardness() >= 0 || g.creative());
    }

    private void strike(Hit target) {
        if (!on(Kind.HIT)) {
            return;
        }
        Mob m = target == null ? null : target.mob();
        if (m == null || m.type() == Mob.Type.PLAYER || !m.matches(mob) || g.hitReady() < 0.95) {
            hitAt = -1;
            return;
        }
        if (hitAt < 0) {
            hitAt = engine.now() + Math.round(rest.any(engine.random) * 20);
        }
        if (engine.now() >= hitAt) {
            hitAt = -1;
            g.hit();
        }
    }

    /** Zeigt der Blick aus dieser Richtung noch auf denselben Block wie jetzt? */
    boolean keepsTarget(double yaw, double pitch) {
        Hit now = on(Kind.MINE) || engine.mined() ? g.target() : null;
        if (now == null || !now.isBlock()) {
            return true;
        }
        double p = Math.toRadians(pitch);
        double y = Math.toRadians(yaw);
        Hit then = g.ray(g.x() - Math.sin(y) * Math.cos(p) * 3, g.eyeY() - Math.sin(p) * 3, g.z() + Math.cos(y) * Math.cos(p) * 3);
        return then != null && then.at(now.x(), now.y(), now.z());
    }

    // ---------------------------------------------------------------- Anzeige

    /** Was gerade an ist, für die Anzeige im Spiel. */
    public List<Txt> describe() {
        List<Txt> out = new ArrayList<>();
        for (Kind k : on.keySet()) {
            GameApi.Item tool = g.item(g.slot());
            out.add(switch (k) {
                case WALK -> Txt.of("Dauerlauf {0}", "Keep walking {0}").with(name(way));
                case JUMP -> Txt.of("Dauerspringen an", "Keep jumping on");
                case MINE -> tool.maxDamage() <= 0 ? Txt.of("Dauerabbau an", "Keep mining on")
                        : Txt.of("Dauerabbau an, Werkzeug {0} %", "Keep mining on, tool {0} %").with(Math.floor(Wear.percent(tool)));
                case HIT -> Txt.of("Dauerschlagen an", "Keep attacking on");
                case USE -> Txt.of("Dauer-Rechtsklick an", "Keep right-clicking on");
            });
        }
        return out;
    }
}
