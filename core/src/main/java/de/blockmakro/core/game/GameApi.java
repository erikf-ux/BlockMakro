package de.blockmakro.core.game;

import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import java.util.List;

/**
 * Alles, was die Makros vom Spiel brauchen. Jede Minecraft-Version bringt dafür eine eigene
 * Umsetzung mit. Es gibt hier absichtlich nur Dinge, die auch ein Spieler mit Tastatur
 * und Maus kann: kein Teleport, kein Sofortabbau, keine größere Reichweite.
 */
public interface GameApi {

    enum Key { FORWARD, BACK, LEFT, RIGHT, JUMP, SNEAK, SPRINT }

    /** Seiten eines Blocks: unten, oben, Norden, Süden, Westen, Osten. */
    int[][] FACES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    /**
     * Eigenschaften eines Blocks, so weit die Makros sie brauchen.
     *
     * @param top höchste Stelle der Kollisionsform: 0 = begehbar, 1 = voller Block, 1.5 = Zaun
     * @param hardness Härte, negativ = unzerstörbar
     * @param maxAge letzte Wachstumsstufe einer Pflanze oder -1
     * @param interactive reagiert auf Rechtsklick (Truhe, Werkbank, Tür …)
     */
    record BlockInfo(String id, double top, boolean replaceable, boolean water, boolean lava, boolean harmful,
            double hardness, int age, int maxAge, boolean interactive, boolean loaded) {
        public static final BlockInfo AIR = new BlockInfo("air", 0, true, false, false, false, 0, 0, -1, false, true);
        public static final BlockInfo UNLOADED = new BlockInfo("air", 0, false, false, false, true, -1, 0, -1, false, false);

        public boolean air() {
            return id.equals("air") || id.equals("cave_air") || id.equals("void_air");
        }

        public boolean passable() {
            return top <= 0;
        }

        /** Nichts zum Abbauen: Luft oder reine Flüssigkeit. */
        public boolean empty() {
            return air() || id.equals("water") || id.equals("lava");
        }

        public boolean ripe() {
            return maxAge >= 0 && age >= maxAge;
        }

        /** Passt der Block zu einer Kennung oder Gruppe aus der Auswahl? */
        public boolean matches(String pattern) {
            return pattern.equals(Ids.RIPE) ? ripe() && Ids.crop(id) || Ids.fruit(id) : Ids.matches(pattern, id);
        }
    }

    /** Item in einem Inventarplatz. */
    record Item(String id, int count, int damage, int maxDamage, boolean food) {
        public static final Item EMPTY = new Item("air", 0, 0, 0, false);

        public boolean empty() {
            return count <= 0;
        }
    }

    /** Mob, Spieler oder Item am Boden. {@code handle} gehört der jeweiligen Minecraft-Version. */
    record Mob(String id, Type type, double x, double y, double z, double height, double distance, Object handle) {
        public enum Type { HOSTILE, ANIMAL, OTHER, PLAYER, ITEM }

        public boolean matches(String pattern) {
            return switch (pattern) {
                case "#hostile" -> type == Type.HOSTILE;
                case "#animal" -> type == Type.ANIMAL;
                case "#mob" -> type != Type.PLAYER && type != Type.ITEM;
                case "#player" -> type == Type.PLAYER;
                case "#item" -> type == Type.ITEM;
                default -> type != Type.ITEM && pattern.equals(id);
            };
        }
    }

    /** Treffer eines Blickstrahls: ein Block mit Seite oder ein Mob. */
    record Hit(int x, int y, int z, int face, Mob mob) {
        public boolean isBlock() {
            return mob == null;
        }

        public boolean at(int bx, int by, int bz) {
            return mob == null && x == bx && y == by && z == bz;
        }
    }

    enum Craft { OK, NO_RECIPE, NEED_TABLE, MISSING }

    enum Trade { OK, NOT_OPEN, NO_OFFER, SOLD_OUT, MISSING }

    enum Click { LEFT, RIGHT, SHIFT }

    /** Rüstungsteil: Platz am Körper (36 Füße bis 39 Kopf) und wie gut es schützt. */
    record Armor(int slot, double points) {
    }

    // ---------------------------------------------------------------- Spieler

    /** Ist man in einer Welt und am Leben? */
    boolean alive();

    double x();

    double y();

    double z();

    double eyeY();

    float yaw();

    float pitch();

    void look(float yaw, float pitch);

    boolean onGround();

    boolean inWater();

    boolean creative();

    double reach();

    /** health, food, level, air oder armor. */
    double stat(String name);

    /** Trifft das gerade zu? water, diving, ground, sneak, sprint, fire, ride, sleep oder glide. */
    boolean is(String state);

    /**
     * Drückt eine Bewegungstaste oder lässt sie los. Losgelassen werden nur Tasten, die das Makro
     * gedrückt hat, der Spieler kann also nebenher selbst steuern. Geht auch ohne Welt.
     */
    void key(Key key, boolean down);

    /** Hält der Spieler gerade selbst diese Taste? Bei offenem Fenster immer nein. */
    boolean keyDown(String key);

    /**
     * Drückt eine Taste der Tastatur wie ein Spieler oder lässt sie los. Das löst alles aus, was im Spiel
     * auf dieser Taste liegt. Loslassen geht auch ohne Welt.
     */
    void press(String key, boolean down);

    /** Ist etwas offen, in das der Spieler selbst tippt, also der Chat oder der Editor? */
    boolean typing();

    // ---------------------------------------------------------------- Welt

    BlockInfo block(int x, int y, int z);

    /** Passt dieser Block zur Auswahl? Zuckerrohr gilt als reif, wenn darunter noch ein Stück stehen bleibt. */
    default boolean fits(String pattern, int x, int y, int z) {
        BlockInfo b = block(x, y, z);
        return b.matches(pattern)
                || pattern.equals(Ids.RIPE) && Ids.regrows(b.id()) && block(x, y - 1, z).id().equals(b.id());
    }

    int light(int x, int y, int z);

    /** 0 = 6 Uhr morgens, 6000 = Mittag, 18000 = Mitternacht. */
    int dayTime();

    boolean raining();

    /** Kennung der Dimension, zum Beispiel overworld oder the_nether. */
    String dimension();

    /** Trennt die Verbindung oder schließt die Einzelspielerwelt, wie über das Pausenmenü. */
    void leave();

    /** Mobs, Spieler und Items im Umkreis, nächste zuerst. */
    List<Mob> mobs(double radius);

    // ---------------------------------------------------------------- Fadenkreuz

    /** Was gerade im Fadenkreuz ist, null bei nichts in Reichweite. */
    Hit target();

    /** Erster Block auf der Linie vom Auge durch diesen Punkt, null bei nichts in Reichweite. */
    Hit ray(double x, double y, double z);

    /** Hält einen Tick lang die linke Maustaste auf dem Block im Fadenkreuz. */
    void mine();

    /** Geht auch ohne Welt. */
    void stopMining();

    /** Ein Rechtsklick. */
    void use();

    /**
     * Benutzt das Item in der Hand, zum Beispiel zum Essen, und hält dafür die rechte Maustaste. Der Block
     * im Fadenkreuz bleibt dabei unberührt. Loslassen geht auch ohne Welt.
     */
    void holdUse(boolean down);

    boolean using();

    /**
     * Hält die rechte Maustaste genau wie ein Spieler. Das klickt fünfmal je Sekunde auf das, was im
     * Fadenkreuz ist. Loslassen geht auch ohne Welt.
     */
    void pressUse(boolean down);

    /** Angelschnur: -1 nicht ausgeworfen, 0 wartet, 1 etwas hat angebissen. */
    int bobber();

    /** Schlägt zu, wie ein Linksklick. */
    void hit();

    /** Wie weit die Waffe wieder ausgeholt ist, 0 bis 1. */
    double hitReady();

    // ---------------------------------------------------------------- Inventar

    /** 0 bis 8 Schnellleiste, 9 bis 35 Rucksack, 36 bis 39 Rüstung, 40 zweite Hand. */
    Item item(int slot);

    int slot();

    void slot(int hotbar);

    /** Tauscht einen Platz mit einem Platz der Schnellleiste oder mit der zweiten Hand (40). */
    void swap(int slot, int hotbar);

    /** Was dieses Item als Rüstung taugt, null wenn es keine ist. */
    Armor armor(int slot);

    /** Wirft ein Item oder den ganzen Stapel weg. */
    void drop(int slot, boolean all);

    /** Wie schnell das Werkzeug aus diesem Platz den Block abbaut. */
    double toolSpeed(int slot, int x, int y, int z);

    /** Schaden je Sekunde mit dem Item aus diesem Platz als Waffe. */
    double weaponDamage(int slot);

    /** Zahl der Plätze im offenen Behälter, -1 wenn keiner offen ist. */
    int containerSize();

    Item containerItem(int slot);

    /** Überschrift des offenen Fensters, leer wenn keines offen ist. */
    String containerTitle();

    /** Angezeigter Name des Items auf diesem Platz im Behälter. Auf Servern sind das oft Beschriftungen von Menüs. */
    String containerName(int slot);

    /** Klickt auf einen Platz im Behälter. */
    void clickContainer(int slot, Click click);

    /** Wählt im offenen Fenster ein Angebot, etwa an Steinsäge oder Zaubertisch. Liefert false, wenn das nicht geht. */
    boolean choose(int option);

    /** Umschalt-Klick auf einen Platz im Behälter oder im eigenen Inventar. */
    void quickMove(boolean fromContainer, int slot);

    void closeContainer();

    /** Legt die Zutaten für ein Item aus, wie ein Klick im Rezeptbuch. */
    Craft craft(String item);

    /** Legt die Ware für ein Angebot des offenen Händlers aus, wie ein Klick auf das Angebot. Das erste hat Nummer 0. */
    Trade trade(int offer);

    /** Was gerade im Ergebnisfeld von Werkbank oder Händler liegt. */
    Item craftResult();

    /** Umschalt-Klick auf das Ergebnisfeld. */
    void takeCraft();

    // ---------------------------------------------------------------- Ausgabe

    /** Zeigt eine Nachricht nur dem Spieler selbst. */
    void say(String text);

    /** Sendet eine Nachricht oder, mit / am Anfang, einen Befehl. */
    void chat(String text);

    void sound();

    /** Anzeigename eines Blocks, Items oder Mobs in der Sprache des Spiels. */
    Txt name(String id);
}
