package de.blockmakro.core.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;

/** Zeichnet den Editor in ein Bild, mit den Buchstabenbreiten der Minecraft-Schrift. */
public final class ImageCanvas implements Canvas {
    public final BufferedImage image;
    private final Graphics2D g;
    private final Deque<AffineTransform> transforms = new ArrayDeque<>();
    private final Deque<Shape> clips = new ArrayDeque<>();
    private final Font font = new Font("DejaVu Sans", Font.PLAIN, 1);
    public int fills;

    public ImageCanvas(int width, int height, int scale, Color background) {
        image = new BufferedImage(width * scale, height * scale, BufferedImage.TYPE_INT_RGB);
        g = image.createGraphics();
        g.setColor(background);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.scale(scale, scale);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setComposite(AlphaComposite.SrcOver);
    }

    static int advance(int c) {
        return switch (c) {
            case ' ', 'I', 't', '[', ']', '"', '(', ')', '*', '{', '}' -> 4;
            case '!', '\'', ',', '.', ':', ';', 'i', '|', '’' -> 2;
            case 'l', '`' -> 3;
            case 'f', 'k', '<', '>', '„', '“', '”' -> 5;
            case '@', '~', '…' -> 7;
            default -> 6;
        };
    }

    public static int width(String s) {
        return s.codePoints().map(ImageCanvas::advance).sum();
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        fills++;
        g.setColor(new Color(argb, true));
        g.fillRect(x0, y0, x1 - x0, y1 - y0);
    }

    @Override
    public void text(String s, int x, int y, int argb, boolean shadow) {
        g.setColor(new Color(argb, true));
        float at = x;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            int adv = advance(cp);
            Font f = font.deriveFont(8.6f);
            double real = g.getFontMetrics(f).getStringBounds(ch, g).getWidth();
            AffineTransform old = g.getTransform();
            g.translate(at, y + 7);
            if (real > adv - 0.2) {
                g.scale((adv - 0.2) / real, 1);
            }
            g.setFont(f);
            g.drawString(ch, 0f, 0f);
            g.setTransform(old);
            at += adv;
            i += Character.charCount(cp);
        }
    }

    @Override
    public void push(double dx, double dy, double scale) {
        transforms.push(g.getTransform());
        g.translate(dx, dy);
        g.scale(scale, scale);
    }

    @Override
    public void pop() {
        g.setTransform(transforms.pop());
    }

    @Override
    public void clip(int x0, int y0, int x1, int y1) {
        AffineTransform t = g.getTransform();
        Shape before = g.getClip();
        clips.push(before == null ? t.createTransformedShape(new java.awt.Rectangle(-10000, -10000, 30000, 30000))
                : t.createTransformedShape(before));
        g.clipRect(x0, y0, x1 - x0, y1 - y0);
    }

    @Override
    public void unclip() {
        AffineTransform t = g.getTransform();
        g.setTransform(new AffineTransform());
        g.setClip(clips.pop());
        g.setTransform(t);
    }

    @Override
    public void layer() {
    }

    @Override
    public void item(String id, int x, int y) {
        int h = Math.abs(id.hashCode());
        g.setColor(Color.getHSBColor(h % 360 / 360f, 0.35f, 0.55f + h / 360 % 4 * 0.1f));
        g.fillRect(x + 1, y + 1, 14, 14);
        g.setColor(new Color(0, 0, 0, 60));
        g.fillRect(x + 1, y + 11, 14, 4);
    }

    /** Alle Klammern geschlossen? Sonst wären spätere Bilder verschoben. */
    public boolean balanced() {
        return transforms.isEmpty() && clips.isEmpty();
    }
}
