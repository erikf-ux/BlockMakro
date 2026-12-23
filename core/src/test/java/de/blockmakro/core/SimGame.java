package de.blockmakro.core;

import de.blockmakro.core.game.GameApi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Nachgebautes Mini-Minecraft für Tests ohne das echte Spiel. Beschleunigung, Reibung, Sprung,
 * Reichweite und Abbauzeit folgen den Formeln des Originals.
 */
public final class SimGame implements GameApi {
    private static final double HALF = 0.3;

    public final Map<Long, String> world = new HashMap<>();
    public final Map<Long, Integer> age = new HashMap<>();
    public final Item[] inv = new Item[41];
    public final List<Item> chest = new ArrayList<>();
    public final List<Mob> mobs = new ArrayList<>();
    public final List<String> said = new ArrayList<>();
    public final List<String> chatted = new ArrayList<>();
    public final Set<String> keys = new HashSet<>();
    public final Set<Key> pressed = EnumSet.noneOf(Key.class);
    public int groundY = 63;
    public double px = 0.5;
    public double py = 64;
    public double pz = 0.5;
    public double vx;
    public double vy;
    public double vz;
    public float yaw;
    public float pitch;
    public boolean ground = true;
    public boolean alive = true;
    public boolean creative;
    public double food = 20;
    public double health = 20;
    public int time = 1000;
    public int selected;
    public boolean chestOpen;
    public int ticks;
    public int mined;
    public double maxTurn;
    public final Set<String> states = new HashSet<>();
    public String dimension = "overworld";
    public boolean left;
    /** Rechtsklicks: insgesamt und auf welche Mobs. */
    public int clicks;
    public final List<String> clicked = new ArrayList<>();
    /** Tiere, die schon gefüttert sind. */
    public final Set<Object> fed = new HashSet<>();
    /** Offenes Fenster: Überschrift, Beschriftungen, Klicks und Angebote wie an der Steinsäge. */
    public String title = "Truhe";
    public final Map<Integer, String> names = new HashMap<>();
    public final List<String> windowClicks = new ArrayList<>();
    public int options;
    public final List<Integer> chosen = new ArrayList<>();
    public Item answer = Item.EMPTY;
    private int answerAt = -1;
    /** Simulierte Tasten mit Tick und ob der Spieler gerade selbst tippt. */
    public final List<String> keyLog = new ArrayList<>();
    public boolean typing;
    public final List<String> struck = new ArrayList<>();
    /** So viele Ticks braucht die Waffe zum Ausholen. */
    public int swing = 1;
    /** Ticks bis zum nächsten Biss, -1 heißt: hier ist kein Wasser. */
    public int biteAfter = 40;
    public int casts;
    /** Pfeile, die mit ganz gespanntem Bogen geflogen sind. */
    public int shots;
    private int drawn;
    /** Angebote des Händlers: Ware, Menge, Preis-Item, Preis, wie oft noch. */
    public final List<Object[]> offers = new ArrayList<>();
    public boolean traderOpen;
    private int bobber = -1;
    private int swung = -100;
    private boolean pressing;
    private int pressDelay;
    private boolean sneaking;
    private boolean bumped;
    private double progress;
    private long digging = Long.MIN_VALUE;
    private int using;
    private boolean useDown;
    private Item crafted = Item.EMPTY;

    public SimGame() {
        java.util.Arrays.fill(inv, Item.EMPTY);
        for (int i = 0; i < 27; i++) {
            chest.add(Item.EMPTY);
        }
    }

    public static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    public void set(int x, int y, int z, String id) {
        world.put(key(x, y, z), id);
    }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, String id) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    set(x, y, z, id);
                }
            }
        }
    }

    /** Legt ein abgenutztes Item in einen Platz. */
    public void worn(int slot, String id, int left, int max) {
        inv[slot] = new Item(id, 1, max - left, max, false);
    }

    public void give(int slot, String id, int count) {
        inv[slot] = new Item(id, count, 0, id.contains("pickaxe") || id.contains("_axe") ? 250 : 0, id.equals("bread"));
    }

    public String id(int x, int y, int z) {
        String s = world.get(key(x, y, z));
        return s != null ? s : y == groundY ? "grass_block" : y < groundY ? "stone" : "air";
    }

    // ---------------------------------------------------------------- ein Spieltick

    public void physics() {
        ticks++;
        double forward = (pressed.contains(Key.FORWARD) ? 1 : 0) - (pressed.contains(Key.BACK) ? 1 : 0);
        double left = (pressed.contains(Key.LEFT) ? 1 : 0) - (pressed.contains(Key.RIGHT) ? 1 : 0);
        double size = Math.max(1, Math.hypot(forward, left));
        double scale = 0.98 / size * (sneaking ? 0.3 : 1);
        sneaking = pressed.contains(Key.SNEAK); // wirkt wie im Original erst im nächsten Tick
        boolean sprint = pressed.contains(Key.SPRINT) && forward > 0;
        double accel = ground ? 0.1 * (sprint ? 1.3 : 1) : 0.02 * (sprint ? 1.3 : 1);
        double sin = Math.sin(Math.toRadians(yaw));
        double cos = Math.cos(Math.toRadians(yaw));
        vx += (left * cos - forward * sin) * scale * accel;
        vz += (forward * cos + left * sin) * scale * accel;
        if (inWater()) {
            if (pressed.contains(Key.JUMP)) {
                vy += 0.04;
            }
        } else if (pressed.contains(Key.JUMP) && ground) {
            vy = 0.42;
            if (sprint) {
                vx -= sin * 0.2;
                vz += cos * 0.2;
            }
        }
        double friction = ground ? 0.546 : 0.91;
        move();
        if (inWater()) {
            if (bumped && !hits(px + vx, py + vy + 0.6, pz + vz)) {
                vy = 0.3; // aus dem Wasser an Land, wie im Original
            }
            vx *= 0.8;
            vz *= 0.8;
            vy = vy * 0.8 - 0.005;
        } else {
            vy = (vy - 0.08) * 0.98;
            vx *= friction;
            vz *= friction;
        }
        for (Mob m : List.copyOf(mobs)) {
            if (m.type() == Mob.Type.ITEM && Math.hypot(m.x() - px, m.z() - pz) < 1.2 && Math.abs(m.y() - py) < 1.2) {
                mobs.remove(m);
                collect(m.id());
            }
        }
        if (bobber >= 0) {
            bobber++;
        }
        if (ticks == answerAt) {
            chest.set(1, answer);
        }
        pressDelay = Math.max(0, pressDelay - 1);
        if (pressing && pressDelay == 0 && using == 0) { // wie im Original kein neuer Klick, solange ein Item benutzt wird
            pressDelay = 4;
            use();
        }
        if (using > 0 && inv[selected].id().equals("bow")) {
            drawn++;
            if (!useDown && !pressing) {
                shots += drawn >= 20 ? 1 : 0;
                using = 0;
            }
        } else if (useDown || pressing) {
            if (using > 0 && --using == 0) {
                food = Math.min(20, food + 5);
                take(selected, 1);
            } else if (using == 0 && inv[selected].food() && food < 20) {
                using = 32;
            }
        } else {
            using = 0;
        }
    }

    private void move() {
        double dy = vy;
        double ny = py + dy;
        boolean landed = false;
        if (hits(px, ny, pz)) {
            if (dy < 0) {
                ny = topBelow(px, py, pz);
                landed = true;
            } else {
                ny = py;
            }
            vy = 0;
        }
        py = ny;
        boolean wasGround = ground;
        ground = landed;
        bumped = false;
        for (int axis = 0; axis < 2; axis++) {
            double nx = axis == 0 ? px + vx : px;
            double nz = axis == 1 ? pz + vz : pz;
            if (!hits(nx, py, nz)) {
                if (sneaking && wasGround && !hits(nx, py - 0.6, nz)) {
                    continue; // schleichend fällt man nicht
                }
                px = nx;
                pz = nz;
            } else if ((ground || wasGround) && !hits(nx, py + 0.6, nz)) {
                double top = topBelow(nx, py + 0.6, nz);
                px = nx;
                pz = nz;
                py = Math.max(py, top);
            } else {
                bumped = true;
                if (!inWater()) {
                    vx = axis == 0 ? 0 : vx;
                    vz = axis == 1 ? 0 : vz;
                }
            }
        }
    }

    private boolean hits(double x, double y, double z) {
        for (int bx = floor(x - HALF); bx <= floor(x + HALF - 1e-7); bx++) {
            for (int bz = floor(z - HALF); bz <= floor(z + HALF - 1e-7); bz++) {
                for (int by = floor(y) - 1; by <= floor(y + 1.8); by++) {
                    double top = block(bx, by, bz).top();
                    if (top > 0 && y < by + top - 1e-7 && y + 1.8 > by + 1e-7) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private double topBelow(double x, double y, double z) {
        double best = -100;
        for (int bx = floor(x - HALF); bx <= floor(x + HALF - 1e-7); bx++) {
            for (int bz = floor(z - HALF); bz <= floor(z + HALF - 1e-7); bz++) {
                for (int by = floor(y) + 1; by > y - 6; by--) {
                    double top = block(bx, by, bz).top();
                    if (top > 0 && by + top <= y + 1e-6) {
                        best = Math.max(best, by + top);
                        break;
                    }
                }
            }
        }
        return best;
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }

    private void take(int slot, int n) {
        Item it = inv[slot];
        inv[slot] = it.count() <= n ? Item.EMPTY : new Item(it.id(), it.count() - n, it.damage(), it.maxDamage(), it.food());
    }

    private void collect(String id) {
        for (int i = 0; i < 36; i++) {
            if (inv[i].id().equals(id) && inv[i].count() > 0 && inv[i].count() < 64) {
                give(i, id, inv[i].count() + 1);
                return;
            }
        }
        for (int i = 0; i < 36; i++) {
            if (inv[i].empty()) {
                give(i, id, 1);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- GameApi

    @Override
    public boolean alive() {
        return alive;
    }

    @Override
    public double x() {
        return px;
    }

    @Override
    public double y() {
        return py;
    }

    @Override
    public double z() {
        return pz;
    }

    @Override
    public double eyeY() {
        return py + (sneaking ? 1.27 : 1.62);
    }

    @Override
    public float yaw() {
        return yaw;
    }

    @Override
    public float pitch() {
        return pitch;
    }

    @Override
    public void look(float newYaw, float newPitch) {
        maxTurn = Math.max(maxTurn, Math.max(Math.abs(newYaw - yaw), Math.abs(newPitch - pitch)));
        yaw = newYaw;
        pitch = newPitch;
    }

    @Override
    public boolean onGround() {
        return ground;
    }

    @Override
    public boolean inWater() {
        return id(floor(px), floor(py + 0.2), floor(pz)).equals("water");
    }

    @Override
    public boolean creative() {
        return creative;
    }

    @Override
    public double reach() {
        return 4.5;
    }

    @Override
    public double stat(String name) {
        return name.equals("food") ? food : name.equals("health") ? health : 0;
    }

    @Override
    public boolean is(String state) {
        return switch (state) {
            case "water" -> inWater();
            case "ground" -> ground;
            case "sneak" -> sneaking;
            default -> states.contains(state);
        };
    }

    @Override
    public String dimension() {
        return dimension;
    }

    @Override
    public void leave() {
        left = true;
        alive = false;
    }

    @Override
    public void key(Key key, boolean down) {
        if (down) {
            pressed.add(key);
        } else {
            pressed.remove(key);
        }
    }

    @Override
    public boolean keyDown(String key) {
        return keys.contains(key);
    }

    @Override
    public BlockInfo block(int x, int y, int z) {
        String id = id(x, y, z);
        return switch (id) {
            case "air" -> BlockInfo.AIR;
            case "water" -> new BlockInfo(id, 0, true, true, false, false, 100, 0, -1, false, true);
            case "lava" -> new BlockInfo(id, 0, true, false, true, true, 100, 0, -1, false, true);
            case "short_grass" -> new BlockInfo(id, 0, true, false, false, false, 0, 0, -1, false, true);
            case "torch", "sugar_cane" -> new BlockInfo(id, 0, false, false, false, false, 0, 0, -1, false, true);
            case "wheat" -> new BlockInfo(id, 0, false, false, false, false, 0, age.getOrDefault(key(x, y, z), 0), 7, false, true);
            case "farmland" -> solid(id, 0.9375, 0.6, false);
            case "stone_slab" -> solid(id, 0.5, 2, false);
            case "oak_fence" -> solid(id, 1.5, 2, false);
            case "bedrock" -> solid(id, 1, -1, false);
            case "oak_leaves" -> solid(id, 1, 0.2, false);
            case "oak_log" -> solid(id, 1, 2, false);
            case "obsidian" -> solid(id, 1, 50, false);
            case "chest", "crafting_table" -> solid(id, 1, 2.5, true);
            case "dirt", "grass_block" -> solid(id, 1, 0.6, false);
            default -> solid(id, 1, 1.5, false);
        };
    }

    private static BlockInfo solid(String id, double top, double hardness, boolean interactive) {
        return new BlockInfo(id, top, false, false, false, false, hardness, 0, -1, interactive, true);
    }

    @Override
    public int light(int x, int y, int z) {
        return y > groundY ? 15 : 0;
    }

    @Override
    public int dayTime() {
        return time;
    }

    @Override
    public boolean raining() {
        return false;
    }

    @Override
    public List<Mob> mobs(double radius) {
        List<Mob> out = new ArrayList<>();
        for (Mob m : mobs) {
            double d = Math.sqrt(Math.pow(m.x() - px, 2) + Math.pow(m.y() - py, 2) + Math.pow(m.z() - pz, 2));
            if (d <= radius) {
                out.add(new Mob(m.id(), m.type(), m.x(), m.y(), m.z(), m.height(), d, m.handle()));
            }
        }
        out.sort(Comparator.comparingDouble(Mob::distance));
        return out;
    }

    @Override
    public Hit target() {
        double p = Math.toRadians(pitch);
        double y = Math.toRadians(yaw);
        double[] dir = {-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
        for (Mob m : mobs(3)) {
            double[] from = {px, eyeY(), pz};
            double t = box(from, dir, m.x() - 0.3, m.y(), m.z() - 0.3, m.x() + 0.3, m.y() + m.height(), m.z() + 0.3)[0];
            if (t >= 0 && t <= 3) {
                return new Hit(0, 0, 0, 0, m);
            }
        }
        return cast(dir);
    }

    @Override
    public Hit ray(double x, double y, double z) {
        double dx = x - px;
        double dy = y - eyeY();
        double dz = z - pz;
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return cast(new double[] {dx / l, dy / l, dz / l});
    }

    private Hit cast(double[] dir) {
        double[] from = {px, eyeY(), pz};
        Hit best = null;
        double nearest = reach();
        for (int x = floor(px - 5); x <= px + 5; x++) {
            for (int y = floor(py - 5); y <= py + 7; y++) {
                for (int z = floor(pz - 5); z <= pz + 5; z++) {
                    double[] o = outline(x, y, z);
                    if (o == null) {
                        continue;
                    }
                    double[] t = box(from, dir, x + o[0], y, z + o[0], x + 1 - o[0], y + o[1], z + 1 - o[0]);
                    if (t[0] >= 0 && t[0] < nearest) {
                        nearest = t[0];
                        best = new Hit(x, y, z, (int) t[1], null);
                    }
                }
            }
        }
        return best;
    }

    /** Einrückung und Höhe der Umrissform, null bei Luft und Flüssigkeit. */
    private double[] outline(int x, int y, int z) {
        BlockInfo b = block(x, y, z);
        if (b.empty()) {
            return null;
        }
        return switch (b.id()) {
            case "short_grass" -> new double[] {0.125, 0.8};
            case "sugar_cane" -> new double[] {0.125, 1};
            case "torch" -> new double[] {0.4, 0.6};
            case "wheat" -> new double[] {0, (b.age() + 1) / 8.0};
            default -> new double[] {0, Math.min(1, b.top())};
        };
    }

    private static double[] box(double[] from, double[] dir, double... b) {
        double near = -1e9;
        double far = 1e9;
        int face = 0;
        int[][] faces = {{4, 5}, {0, 1}, {2, 3}};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(dir[i]) < 1e-12) {
                if (from[i] < b[i] || from[i] > b[i + 3]) {
                    return new double[] {-1, 0};
                }
                continue;
            }
            double t0 = (b[i] - from[i]) / dir[i];
            double t1 = (b[i + 3] - from[i]) / dir[i];
            double lo = Math.min(t0, t1);
            if (lo > near) {
                near = lo;
                face = faces[i][t0 < t1 ? 0 : 1];
            }
            far = Math.min(far, Math.max(t0, t1));
        }
        return new double[] {near <= far && far >= 0 ? Math.max(0, near) : -1, face};
    }

    @Override
    public void mine() {
        Hit h = target();
        if (h == null || !h.isBlock()) {
            return;
        }
        long k = key(h.x(), h.y(), h.z());
        if (k != digging) {
            digging = k;
            progress = 0;
        }
        BlockInfo b = block(h.x(), h.y(), h.z());
        double speed = toolSpeed(selected, h.x(), h.y(), h.z());
        progress += b.hardness() == 0 || creative ? 1 : b.hardness() < 0 ? 0 : speed / b.hardness() / 30;
        if (progress >= 1) {
            world.put(k, "air");
            mined++;
            digging = Long.MIN_VALUE;
            wear();
            collect(b.id().equals("stone") ? "cobblestone" : b.id());
            // Über einem abgebauten Rohr fällt der Rest herunter.
            for (int y = h.y() + 1; b.id().equals("sugar_cane") && id(h.x(), y, h.z()).equals("sugar_cane"); y++) {
                world.put(key(h.x(), y, h.z()), "air");
                collect("sugar_cane");
            }
        }
    }

    private void wear() {
        Item it = inv[selected];
        if (it.maxDamage() > 0) {
            inv[selected] = it.damage() + 1 >= it.maxDamage() ? Item.EMPTY
                    : new Item(it.id(), 1, it.damage() + 1, it.maxDamage(), false);
        }
    }

    @Override
    public void stopMining() {
        digging = Long.MIN_VALUE;
        progress = 0;
    }

    @Override
    public void use() {
        clicks++;
        Hit h = target();
        if (h != null && !h.isBlock()) {
            clicked.add(h.mob().id());
            traderOpen |= h.mob().id().equals("villager");
            if (h.mob().type() == Mob.Type.ANIMAL && inv[selected].id().equals("wheat") && fed.add(h.mob().handle())) {
                take(selected, 1);
            }
            return;
        }
        if (inv[selected].id().equals("fishing_rod")) {
            if (bobber < 0) {
                casts++;
                bobber = 0;
            } else {
                if (bobber() == 1) {
                    collect("cod");
                }
                bobber = -1;
            }
            return;
        }
        if (inv[selected].id().equals("bow")) {
            using = 1;
            drawn = 0;
            return;
        }
        if (inv[selected].food() && food < 20) {
            using = 32;
            return;
        }
        if (h == null) {
            return;
        }
        if (block(h.x(), h.y(), h.z()).interactive() && !sneaking) {
            chestOpen = true;
            return;
        }
        Item it = inv[selected];
        if (it.empty() || it.id().equals("diamond")) {
            return;
        }
        int[] f = FACES[h.face()];
        int x = h.x() + f[0];
        int y = h.y() + f[1];
        int z = h.z() + f[2];
        if (block(h.x(), h.y(), h.z()).replaceable()) {
            x = h.x();
            y = h.y();
            z = h.z();
        }
        String placed = it.id().equals("wheat_seeds") ? "wheat" : it.id();
        if (placed.equals("wheat") && !id(x, y - 1, z).equals("farmland")) {
            return;
        }
        boolean solid = !placed.equals("wheat") && !placed.equals("torch");
        boolean inMe = x + 1 > px - HALF && x < px + HALF && z + 1 > pz - HALF && z < pz + HALF && y + 1 > py && y < py + 1.8;
        if (!block(x, y, z).replaceable() || solid && inMe) {
            return;
        }
        set(x, y, z, placed);
        age.remove(key(x, y, z));
        take(selected, 1);
    }

    @Override
    public void pressUse(boolean down) {
        pressing = down;
    }

    public boolean pressing() {
        return pressing;
    }

    @Override
    public int bobber() {
        return bobber < 0 ? -1 : biteAfter >= 0 && bobber >= biteAfter && bobber < biteAfter + 30 ? 1 : 0;
    }

    @Override
    public void holdUse(boolean down) {
        useDown = down;
    }

    @Override
    public boolean using() {
        return using > 0;
    }

    @Override
    public void hit() {
        swung = ticks;
        Hit h = target();
        if (h != null && h.mob() != null) {
            struck.add(h.mob().id());
            mobs.removeIf(m -> m.handle() == h.mob().handle());
        }
    }

    @Override
    public double hitReady() {
        return Math.min(1, (ticks - swung) / (double) swing);
    }

    @Override
    public Item item(int slot) {
        return inv[slot];
    }

    @Override
    public int slot() {
        return selected;
    }

    @Override
    public void slot(int hotbar) {
        selected = hotbar;
    }

    @Override
    public void swap(int slot, int hotbar) {
        Item a = inv[slot];
        inv[slot] = inv[hotbar];
        inv[hotbar] = a;
    }

    @Override
    public Armor armor(int slot) {
        String id = inv[slot].id();
        double points = id.startsWith("diamond") ? 3 : id.startsWith("iron") ? 2 : id.startsWith("leather") ? 1 : 0;
        return id.endsWith("_helmet") ? new Armor(39, points) : id.endsWith("_chestplate") ? new Armor(38, points)
                : id.endsWith("_boots") ? new Armor(36, points) : null;
    }

    @Override
    public void drop(int slot, boolean all) {
        take(slot, all ? 64 : 1);
    }

    @Override
    public double toolSpeed(int slot, int x, int y, int z) {
        String tool = inv[slot].id();
        String b = id(x, y, z);
        boolean rock = b.contains("stone") || b.contains("ore") || b.equals("obsidian") || b.equals("deepslate");
        if (tool.endsWith("_pickaxe") && rock || tool.endsWith("_axe") && b.endsWith("_log")) {
            return 6;
        }
        return rock ? 0.3 : 1;
    }

    @Override
    public double weaponDamage(int slot) {
        String id = inv[slot].id();
        return id.endsWith("_sword") ? 10 : id.endsWith("_axe") ? 9 : 2;
    }

    @Override
    public Trade trade(int offer) {
        if (!traderOpen) {
            return Trade.NOT_OPEN;
        }
        if (offer < 0 || offer >= offers.size()) {
            return Trade.NO_OFFER;
        }
        Object[] o = offers.get(offer);
        if ((int) o[4] <= 0) {
            return Trade.SOLD_OUT;
        }
        for (int i = 0; i < 36; i++) {
            if (inv[i].id().equals(o[2]) && inv[i].count() >= (int) o[3]) {
                deal = o;
                paid = i;
                crafted = new Item((String) o[0], (int) o[1], 0, 0, false);
                return Trade.OK;
            }
        }
        return Trade.MISSING;
    }

    private Object[] deal;
    private int paid;

    @Override
    public int containerSize() {
        return chestOpen ? 27 : traderOpen ? 3 : -1;
    }

    @Override
    public String containerTitle() {
        return containerSize() >= 0 ? title : "";
    }

    @Override
    public String containerName(int slot) {
        return names.getOrDefault(slot, chest.get(slot).id());
    }

    @Override
    public void clickContainer(int slot, Click click) {
        windowClicks.add(click + " " + slot);
        if (click == Click.SHIFT) {
            quickMove(true, slot);
        }
    }

    @Override
    public boolean choose(int option) {
        if (option >= options) {
            return false;
        }
        chosen.add(option);
        answerAt = ticks + 4;
        return true;
    }

    @Override
    public void press(String key, boolean down) {
        keyLog.add((down ? "+" : "-") + key + "@" + ticks);
    }

    @Override
    public boolean typing() {
        return typing;
    }

    @Override
    public Item containerItem(int slot) {
        return chest.get(slot);
    }

    @Override
    public void quickMove(boolean fromContainer, int slot) {
        if (fromContainer) {
            Item it = chest.get(slot);
            for (int i = 9; i < 36; i++) {
                if (inv[i].empty()) {
                    inv[i] = it;
                    chest.set(slot, Item.EMPTY);
                    return;
                }
            }
        } else {
            for (int i = 0; i < 27; i++) {
                if (chest.get(i).empty()) {
                    chest.set(i, inv[slot]);
                    inv[slot] = Item.EMPTY;
                    return;
                }
            }
        }
    }

    @Override
    public void closeContainer() {
        chestOpen = false;
        traderOpen = false;
    }

    @Override
    public Craft craft(String item) {
        if (!item.equals("stick")) {
            return item.equals("chest") ? Craft.NEED_TABLE : Craft.NO_RECIPE;
        }
        for (int i = 0; i < 36; i++) {
            if (inv[i].id().equals("oak_planks") && inv[i].count() >= 2) {
                take(i, 2);
                crafted = new Item("stick", 4, 0, 0, false);
                return Craft.OK;
            }
        }
        return Craft.MISSING;
    }

    @Override
    public Item craftResult() {
        return crafted;
    }

    @Override
    public void takeCraft() {
        if (deal != null) {
            // Umschalt-Klick tauscht wie im Original weiter, bis die ausgelegte Ware weg ist.
            while (inv[paid].count() >= (int) deal[3] && inv[paid].id().equals(deal[2]) && (int) deal[4] > 0) {
                take(paid, (int) deal[3]);
                deal[4] = (int) deal[4] - 1;
                for (int i = 0; i < crafted.count(); i++) {
                    collect(crafted.id());
                }
            }
            deal = null;
            crafted = Item.EMPTY;
            return;
        }
        for (int i = 0; i < crafted.count(); i++) {
            collect(crafted.id());
        }
        crafted = Item.EMPTY;
    }

    @Override
    public void say(String text) {
        said.add(text);
    }

    @Override
    public void chat(String text) {
        chatted.add(text);
    }

    @Override
    public void sound() {
    }

    @Override
    public Txt name(String id) {
        return Txt.same(id);
    }
}
