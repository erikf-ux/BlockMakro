package de.blockmakro.core.ui;

/** Zeichenfläche. Jede Minecraft-Version übersetzt diese wenigen Befehle in ihre eigene Grafik. */
public interface Canvas {
    void fill(int x0, int y0, int x1, int y1, int argb);

    void text(String s, int x, int y, int argb, boolean shadow);

    /** Verschiebt und vergrößert alles Folgende bis zum passenden {@link #pop()}. */
    void push(double dx, double dy, double scale);

    void pop();

    /** Begrenzt das Zeichnen auf ein Rechteck. Verschachtelte Rechtecke werden geschnitten. */
    void clip(int x0, int y0, int x1, int y1);

    void unclip();

    /** Ab hier liegt alles über dem bisher Gezeichneten. */
    void layer();

    /** Zeichnet das Bild eines Items in 16 x 16. */
    void item(String id, int x, int y);
}
