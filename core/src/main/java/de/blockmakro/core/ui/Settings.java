package de.blockmakro.core.ui;

import de.blockmakro.core.Json;
import de.blockmakro.core.Lang;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Einstellungen des Editors, gespeichert neben den Projekten. */
public final class Settings {
    public Lang lang = Lang.DE;
    /** Einsteigermodus: nur die wichtigsten Blöcke. */
    public boolean easy = true;
    public boolean dark;
    /** Größe der Oberfläche: 0 automatisch, sonst fester Faktor. */
    public int size;
    /** Beim Start den Editor schließen, damit man das Spiel sieht. */
    public boolean closeOnStart = true;
    public String project = "";
    /** Nächster Schritt des Tutorials, -1 wenn es beendet ist. */
    public int lesson;
    /** Fremde Server, auf denen Makros freigeschaltet sind. */
    public final TreeSet<String> servers = new TreeSet<>();

    /** Allererster Start, es gab noch keine gespeicherten Einstellungen. */
    public final boolean first;

    private final Path file;

    public Settings(Path file) {
        this.file = file;
        this.first = file == null || !Files.exists(file);
        if (first) {
            return;
        }
        try {
            Map<String, Object> in = Json.obj(Json.parse(Files.readString(file)));
            lang = Json.str(in, "lang", "de").equals("en") ? Lang.EN : Lang.DE;
            easy = Json.bool(in, "easy", true);
            dark = Json.bool(in, "dark", false);
            size = (int) Math.max(0, Math.min(6, Json.num(in, "size", 0)));
            closeOnStart = Json.bool(in, "closeOnStart", true);
            project = Json.str(in, "project", "");
            lesson = (int) Json.num(in, "lesson", 0);
            for (Object s : Json.arr(in.get("servers"))) {
                servers.add(String.valueOf(s));
            }
        } catch (IOException | IllegalArgumentException e) {
            // Beschädigte Datei: mit den Standardwerten weitermachen.
        }
    }

    public void save() {
        if (file == null) {
            return;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("lang", lang == Lang.EN ? "en" : "de");
        out.put("easy", easy);
        out.put("dark", dark);
        out.put("size", size);
        out.put("closeOnStart", closeOnStart);
        out.put("project", project);
        out.put("lesson", lesson);
        out.put("servers", new ArrayList<>(List.copyOf(servers)));
        try {
            Projects.writeSafely(file, Json.write(out));
        } catch (IOException e) {
            // Nicht gespeicherte Einstellungen sind ärgerlich, aber kein Grund zum Absturz.
        }
    }
}
