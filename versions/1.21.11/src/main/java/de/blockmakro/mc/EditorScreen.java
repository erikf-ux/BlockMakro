package de.blockmakro.mc;

import com.mojang.blaze3d.platform.InputConstants;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.ui.Editor;
import de.blockmakro.core.ui.Keys;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Zeigt den Blockeditor als Fenster im Spiel und reicht Maus und Tastatur weiter. */
public final class EditorScreen extends Screen {
    private final Editor editor;

    EditorScreen(Editor editor) {
        super(Component.literal("BlockMakro"));
        this.editor = editor;
    }

    public boolean typing() {
        return editor.typing();
    }

    /** Bildschirmpixel je Editorpixel. Ohne eigene Einstellung so groß, dass alles gut hineinpasst. */
    private int scale() {
        int wish = editor.settings.size;
        int fits = Math.max(1, Math.min(minecraft.getWindow().getWidth() / 720, minecraft.getWindow().getHeight() / 400));
        return wish > 0 ? Math.max(1, Math.min(wish, fits + 1)) : fits;
    }

    /** Umrechnung von Spielkoordinaten in Editorkoordinaten. */
    private double factor() {
        return (double) minecraft.getWindow().getGuiScale() / scale();
    }

    @Override
    protected void init() {
        editor.opened();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int s = scale();
        editor.resize(minecraft.getWindow().getWidth() / s, minecraft.getWindow().getHeight() / s);
        McCanvas canvas = new McCanvas(g, font);
        canvas.push(0, 0, 1 / factor());
        double f = factor();
        editor.render(canvas, minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) * f,
                minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) * f);
        canvas.pop();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Kein Unschärfe-Hintergrund: Während das Makro läuft, soll man das Spiel sehen.
    }

    /** Im Einzelspieler steht die Welt still, solange man nur Blöcke zusammenbaut. */
    @Override
    public boolean isPauseScreen() {
        return editor.engine.state() == Engine.State.IDLE;
    }

    @Override
    public void removed() {
        editor.closed();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        editor.mouseDown(event.x() * factor(), event.y() * factor(), event.button(), event.hasControlDown(), event.hasShiftDown());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        editor.mouseUp(event.x() * factor(), event.y() * factor(), event.button());
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        editor.mouseMove(x * factor(), y * factor());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        editor.wheel(x * factor(), y * factor(), vertical != 0 ? vertical : horizontal, minecraft.hasControlDown(),
                minecraft.hasShiftDown());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!editor.typing() && BlockMakroClient.editorKey().matches(event)) {
            onClose();
            return true;
        }
        editor.key(new Keys.Press(key(event.key()), InputConstants.getKey(event).getName(), event.hasControlDown(),
                event.hasShiftDown()));
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        editor.typed(event.codepoint());
        return true;
    }

    private static Keys key(int code) {
        return switch (code) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> Keys.ENTER;
            case GLFW.GLFW_KEY_ESCAPE -> Keys.ESCAPE;
            case GLFW.GLFW_KEY_BACKSPACE -> Keys.BACKSPACE;
            case GLFW.GLFW_KEY_DELETE -> Keys.DELETE;
            case GLFW.GLFW_KEY_LEFT -> Keys.LEFT;
            case GLFW.GLFW_KEY_RIGHT -> Keys.RIGHT;
            case GLFW.GLFW_KEY_UP -> Keys.UP;
            case GLFW.GLFW_KEY_DOWN -> Keys.DOWN;
            case GLFW.GLFW_KEY_HOME -> Keys.HOME;
            case GLFW.GLFW_KEY_END -> Keys.END;
            case GLFW.GLFW_KEY_TAB -> Keys.TAB;
            case GLFW.GLFW_KEY_SPACE -> Keys.SPACE;
            case GLFW.GLFW_KEY_F1 -> Keys.F1;
            case GLFW.GLFW_KEY_KP_ADD, GLFW.GLFW_KEY_EQUAL -> Keys.PLUS;
            case GLFW.GLFW_KEY_KP_SUBTRACT, GLFW.GLFW_KEY_MINUS -> Keys.MINUS;
            case GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_KP_0 -> Keys.ZERO;
            default -> letter(code);
        };
    }

    /** Buchstaben nach der Beschriftung der Tastatur, sonst wären Y und Z auf deutschen Tastaturen vertauscht. */
    private static Keys letter(int code) {
        String name = code >= GLFW.GLFW_KEY_A && code <= GLFW.GLFW_KEY_Z || code == GLFW.GLFW_KEY_RIGHT_BRACKET
                || code == GLFW.GLFW_KEY_SLASH ? GLFW.glfwGetKeyName(code, 0) : null;
        return switch (name == null ? "" : name) {
            case "a" -> Keys.A;
            case "c" -> Keys.C;
            case "d" -> Keys.D;
            case "f" -> Keys.F;
            case "s" -> Keys.S;
            case "v" -> Keys.V;
            case "x" -> Keys.X;
            case "y" -> Keys.Y;
            case "z" -> Keys.Z;
            case "+" -> Keys.PLUS;
            case "-" -> Keys.MINUS;
            default -> Keys.OTHER;
        };
    }
}
