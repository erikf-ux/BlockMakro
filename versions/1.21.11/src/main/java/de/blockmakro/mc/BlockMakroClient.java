package de.blockmakro.mc;

import com.mojang.blaze3d.platform.InputConstants;
import de.blockmakro.core.Lang;
import de.blockmakro.core.Txt;
import de.blockmakro.core.run.Engine;
import de.blockmakro.core.ui.Editor;
import de.blockmakro.core.ui.Hud;
import de.blockmakro.core.ui.Projects;
import de.blockmakro.core.ui.Settings;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Einstieg der Mod: Tasten, Spieltakt, Anzeige und Chatbefehle. */
public final class BlockMakroClient implements ClientModInitializer {
    private static final Txt EMERGENCY = Txt.of("Not-Aus: alles gestoppt.", "Emergency stop: everything stopped.");
    private static final Txt NEW_WORLD = Txt.of("Gestoppt, weil du die Welt gewechselt hast.",
            "Stopped because you changed the world.");
    private static final Txt LOCKED = Txt.of("Auf diesem Server sind Makros gesperrt. Im Editor kannst du sie freischalten.",
            "Macros are locked on this server. You can unlock them in the editor.");

    private static McGame game;
    private static Engine engine;
    private static McHost host;
    private static Settings settings;
    private static Projects projects;
    private static Editor editor;
    private static KeyMapping editorKey;
    private static KeyMapping startKey;
    private static KeyMapping stopKey;

    private final Hud hud = new Hud();
    private ClientLevel world;

    @Override
    public void onInitializeClient() {
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("blockmakro");
        game = new McGame();
        engine = new Engine(game);
        settings = new Settings(dir.resolve("einstellungen.json"));
        projects = new Projects(dir.resolve("projekte"));
        host = new McHost(projects.dir());

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("blockmakro", "tasten"));
        editorKey = key("editor", GLFW.GLFW_KEY_K, category);
        startKey = key("start", GLFW.GLFW_KEY_J, category);
        stopKey = key("notaus", GLFW.GLFW_KEY_H, category);

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            if (editor != null) {
                editor.saveNow();
            }
        });
        ClientSendMessageEvents.ALLOW_CHAT.register(text -> !engine.onChat(text));
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            Minecraft mc = Minecraft.getInstance();
            boolean own = sender != null && mc.player != null && sender.id().equals(mc.player.getUUID());
            if (!own) {
                engine.onHear(message.getString());
            }
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && !game.isSaying()) {
                engine.onHear(message.getString());
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("blockmakro", "anzeige"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.screen instanceof EditorScreen)) {
                hud.render(new McCanvas(g, mc.font), host, engine, settings, stopKey.getTranslatedKeyMessage().getString());
            }
        });
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category category) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.blockmakro." + name, InputConstants.Type.KEYSYM, code, category));
    }

    public static McGame game() {
        return game;
    }

    public static Engine engine() {
        return engine;
    }

    static KeyMapping editorKey() {
        return editorKey;
    }

    /** Der Editor entsteht erst beim ersten Benutzen, denn vorher sind Schrift und Namen noch nicht geladen. */
    public static Editor editor() {
        if (editor == null) {
            if (settings.first && !Minecraft.getInstance().getLanguageManager().getSelected().startsWith("de")) {
                settings.lang = Lang.EN;
            }
            editor = new Editor(host, engine, settings, projects);
        }
        return editor;
    }

    public static void openEditor() {
        Minecraft.getInstance().setScreen(new EditorScreen(editor()));
    }

    private void tick(Minecraft mc) {
        if (mc.level != world) {
            world = mc.level;
            engine.stop(NEW_WORLD);
        }
        while (editorKey.consumeClick()) {
            if (mc.level != null) {
                openEditor();
            }
        }
        while (startKey.consumeClick()) {
            toggle();
        }
        stopKey.consumeClick();
        if (engine.state() != Engine.State.IDLE && emergency(mc)) {
            engine.stop(EMERGENCY);
        }
        if (engine.state() != Engine.State.IDLE && !Editor.allowed(host, settings)) {
            engine.stop(LOCKED);
        }
        game.beginTick();
        if (!mc.isPaused()) {
            engine.tick();
        }
    }

    /** Der Not-Aus wirkt auch bei offenem Fenster, nur nicht beim Tippen. */
    private static boolean emergency(Minecraft mc) {
        boolean typing = mc.screen instanceof ChatScreen || mc.screen instanceof EditorScreen e && e.typing();
        return !typing && game.held(stopKey);
    }

    private static void toggle() {
        if (engine.state() != Engine.State.IDLE) {
            engine.stop(Txt.of("Gestoppt.", "Stopped."));
        } else if (!Editor.allowed(host, settings)) {
            game.say(LOCKED.get(settings.lang));
        } else if (game.alive()) {
            engine.start(editor().project());
        }
    }
}
