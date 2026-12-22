package de.blockmakro.core.ui;

import de.blockmakro.core.model.Project;
import de.blockmakro.core.model.ProjectIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Projekte auf der Festplatte: je Projekt eine JSON-Datei, der Dateiname ist der Projektname.
 * Dateien von anderen kann man einfach in den Ordner legen. Gelöschtes wandert in "papierkorb".
 */
public final class Projects {
    private static final String END = ".json";

    public record Info(String name, FileTime changed) {
    }

    private final Path dir;

    public Projects(Path dir) {
        this.dir = dir;
    }

    public Path dir() {
        return dir;
    }

    public List<Info> list() {
        List<Info> out = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : (Iterable<Path>) files::iterator) {
                    String n = f.getFileName().toString();
                    if (n.endsWith(END) && Files.isRegularFile(f)) {
                        out.add(new Info(n.substring(0, n.length() - END.length()), Files.getLastModifiedTime(f)));
                    }
                }
            } catch (IOException e) {
                return out;
            }
        }
        out.sort(Comparator.comparing(Info::changed).reversed());
        return out;
    }

    public boolean exists(String name) {
        return Files.exists(file(name));
    }

    private Path file(String name) {
        try {
            return dir.resolve(name + END);
        } catch (InvalidPathException e) {
            // Manche Systeme erlauben keine Umlaute in Dateinamen.
            return dir.resolve(name.replaceAll("[^ -~]", "_") + END);
        }
    }

    public Project load(String name) throws IOException {
        try {
            Project p = ProjectIO.read(Files.readString(file(name)));
            p.name = name;
            return p;
        } catch (IllegalArgumentException e) {
            throw new IOException("Die Datei ist beschädigt: " + e.getMessage(), e);
        }
    }

    public void save(Project p) throws IOException {
        Files.createDirectories(dir);
        writeSafely(file(p.name), ProjectIO.write(p));
    }

    /** Erst daneben schreiben, dann ersetzen. So bleibt bei einem Absturz die alte Datei heil. */
    static void writeSafely(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, text);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    public void rename(String from, String to) throws IOException {
        if (Files.exists(file(from))) {
            Files.move(file(from), file(to));
        }
    }

    public void delete(String name) throws IOException {
        if (Files.exists(file(name))) {
            Path bin = dir.resolve("papierkorb");
            Files.createDirectories(bin);
            Files.move(file(name), bin.resolve(name + END), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Entfernt Zeichen, die in Dateinamen nicht erlaubt sind. */
    public static String clean(String name) {
        String s = name.replaceAll("[^\\p{L}\\p{N} _.()-]", " ").replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^\\.+|\\.+$", "").trim();
        s = s.length() > 40 ? s.substring(0, 40).trim() : s;
        return s.isEmpty() ? "Projekt" : s;
    }

    /** Freier Name: hängt bei Bedarf eine Nummer an. */
    public String free(String wish) {
        String base = clean(wish);
        String name = base;
        for (int i = 2; exists(name); i++) {
            name = base + " " + i;
        }
        return name;
    }
}
