package de.blockmakro.core.ui;

/** Farben der Oberfläche, hell und dunkel. */
public record Theme(int bar, int barText, int barMuted, int panel, int panelText, int muted, int line, int hover,
        int work, int dot, int field, int fieldText, int shade) {

    public static final Theme LIGHT = new Theme(0xFF22304F, 0xFFFFFFFF, 0xFFB4C0D8, 0xFFF3F5FA, 0xFF22304F, 0xFF5F6B85,
            0xFFCDD4E2, 0xFFE1E7F3, 0xFFFCFDFF, 0xFFD5DBE8, 0xFFFFFFFF, 0xFF22304F, 0x99101828);
    public static final Theme DARK = new Theme(0xFF151B2A, 0xFFFFFFFF, 0xFF8E9BB5, 0xFF232B3E, 0xFFE8ECF5, 0xFFA3AEC4,
            0xFF3A455E, 0xFF323D57, 0xFF1B2232, 0xFF313B52, 0xFFFFFFFF, 0xFF22304F, 0xAA000000);

    public static final int GREEN = 0xFF23863D;
    public static final int AMBER = 0xFFB7791F;
    public static final int RED = 0xFFC0392B;
    public static final int BLUE = 0xFF2F6FDE;
    public static final int GLOW = 0xFFFFD43B;
    public static final int WHITE = 0xFFFFFFFF;

    /** Mischt zwei Farben. 0 ergibt a, 1 ergibt b. */
    public static int mix(int a, int b, double f) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = a >>> shift & 0xFF;
            int cb = b >>> shift & 0xFF;
            out |= ((int) Math.round(ca + (cb - ca) * f) & 0xFF) << shift;
        }
        return out;
    }

    public static int dark(int color, double f) {
        return mix(color, 0xFF000000, f);
    }

    public static int light(int color, double f) {
        return mix(color, WHITE, f);
    }
}
