package de.blockmakro.mc;

import de.blockmakro.core.ui.Canvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** Übersetzt die Zeichenbefehle des Editors in die Grafik dieser Minecraft-Version. */
final class McCanvas implements Canvas {
    private final GuiGraphics g;
    private final Font font;

    McCanvas(GuiGraphics g, Font font) {
        this.g = g;
        this.font = font;
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y1, argb);
    }

    @Override
    public void text(String s, int x, int y, int argb, boolean shadow) {
        g.drawString(font, s, x, y, argb, shadow);
    }

    @Override
    public void push(double dx, double dy, double scale) {
        g.pose().pushMatrix();
        g.pose().translate((float) dx, (float) dy);
        g.pose().scale((float) scale, (float) scale);
    }

    @Override
    public void pop() {
        g.pose().popMatrix();
    }

    @Override
    public void clip(int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    @Override
    public void unclip() {
        g.disableScissor();
    }

    @Override
    public void layer() {
        g.nextStratum();
    }

    @Override
    public void item(String id, int x, int y) {
        ItemStack stack = Names.icon(id);
        if (!stack.isEmpty()) {
            g.renderItem(stack, x, y);
        }
    }
}
