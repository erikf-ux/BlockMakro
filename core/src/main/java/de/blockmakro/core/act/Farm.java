package de.blockmakro.core.act;

import de.blockmakro.core.Ids;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.core.run.Ctx;
import de.blockmakro.core.run.MacroError;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Erntet alle reifen Pflanzen im Umkreis und sät sie neu. Fehlt Saatgut, sammelt die Figur zuerst ein,
 * was beim Ernten herausgefallen ist. Was sich nicht erreichen lässt, bleibt stehen, und von Zuckerrohr
 * das unterste Stück, damit es nachwächst.
 */
public final class Farm extends Job {
    private enum Phase { SEARCH, HARVEST, COLLECT, SOW }

    /** Eine Stelle auf dem Feld und was dort wächst. */
    private record Spot(int[] pos, String crop) {
    }

    private final double radius;
    private Phase phase = Phase.SEARCH;
    private GoTo.Search search;
    private List<Spot> open = new ArrayList<>();
    private final List<Spot> bare = new ArrayList<>();
    private Spot cut;
    private int walks;

    public Farm(double radius) {
        this.radius = radius;
    }

    @Override
    void failed(MacroError e) {
        // Diese Stelle klappt nicht, zum Beispiel weil der Acker zertreten ist. Weiter mit der nächsten.
        if (e instanceof GoTo.NoWay && phase == Phase.HARVEST) {
            open.clear();
        }
    }

    @Override
    boolean plan(Ctx c) {
        GameApi g = c.game;
        switch (phase) {
            case SEARCH -> {
                if (search == null) {
                    search = new GoTo.Search(g, Ids.RIPE, radius);
                }
                if (!search.work(g, 5000)) {
                    return false;
                }
                for (int[] p : search.found) {
                    String id = g.block(p[0], p[1], p[2]).id();
                    // Von hohem Zuckerrohr fällt alles darüber von selbst herunter.
                    if (!Ids.regrows(id) || !g.fits(Ids.RIPE, p[0], p[1] - 1, p[2])) {
                        open.add(new Spot(p, id));
                    }
                }
                phase = Phase.HARVEST;
                return open.isEmpty();
            }
            case HARVEST -> {
                if (cut != null) {
                    sow(g, cut);
                    cut = null;
                    return false;
                }
                open.removeIf(s -> !g.fits(Ids.RIPE, s.pos[0], s.pos[1], s.pos[2]));
                Spot next = open.stream().filter(s -> Dig.aim(g, s.pos) != null).min(nearest(g)).orElse(null);
                if (next != null) {
                    open.remove(next);
                    walks = 0;
                    cut = next;
                    go(new Dig(next.pos[0], next.pos[1], next.pos[2]));
                } else if (!open.isEmpty()) {
                    if (++walks > 3) {
                        // Der Weg endet zwar in der Nähe, aber die Stelle ist trotzdem verdeckt.
                        open.remove(open.stream().min(nearest(g)).orElseThrow());
                        walks = 0;
                    } else {
                        go(GoTo.toReach(g, open.stream().sorted(nearest(g)).map(Spot::pos).toList()));
                    }
                } else {
                    walks = 0;
                    phase = Phase.COLLECT;
                    go(GoTo.collect(radius + 2, Integer.MAX_VALUE));
                }
            }
            case COLLECT -> {
                open = bare;
                phase = Phase.SOW;
            }
            case SOW -> {
                open.removeIf(s -> Hands.count(g, Ids.seed(s.crop)) == 0 || !g.block(s.pos[0], s.pos[1], s.pos[2]).air());
                Spot next = open.stream().filter(s -> Use.canPlace(g, s.pos)).min(nearest(g)).orElse(null);
                if (next != null) {
                    open.remove(next);
                    walks = 0;
                    go(Use.placeAt(Ids.seed(next.crop), next.pos[0], next.pos[1], next.pos[2]));
                } else if (!open.isEmpty()) {
                    next = open.stream().min(nearest(g)).orElseThrow();
                    if (++walks > 1) {
                        open.remove(next);
                        walks = 0;
                    } else {
                        go(GoTo.beside(next.pos));
                    }
                } else {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Sät gleich neu, wenn dort etwas wachsen kann. Fehlt Saatgut oder verdecken andere Pflanzen den Boden,
     * kommt die Stelle am Ende noch einmal dran.
     */
    private void sow(GameApi g, Spot s) {
        String seed = Ids.seed(s.crop);
        String soil = g.block(s.pos[0], s.pos[1] - 1, s.pos[2]).id();
        if (seed == null || !soil.equals(s.crop.equals("nether_wart") ? "soul_sand" : "farmland")
                || !g.block(s.pos[0], s.pos[1], s.pos[2]).air()) {
            return;
        }
        if (Hands.count(g, seed) > 0 && Use.canPlace(g, s.pos)) {
            go(Use.placeAt(seed, s.pos[0], s.pos[1], s.pos[2]));
        } else {
            bare.add(s);
        }
    }

    private static Comparator<Spot> nearest(GameApi g) {
        return Comparator.comparingDouble(s -> View.eyeDistance(g, s.pos[0], s.pos[1], s.pos[2]));
    }
}
