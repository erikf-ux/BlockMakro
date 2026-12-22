# BlockMakro

Makros für Minecraft aus bunten Blöcken bauen, so wie in Scratch: laufen, abbauen, bauen, Truhen, Craften, Schleifen, Bedingungen, Variablen und eigene Blöcke. Alles passiert direkt im Spiel, auf Deutsch oder Englisch.

## Installieren

1. [Fabric Loader](https://fabricmc.net/use/installer/) für Minecraft **1.21.11** installieren.
2. [Fabric API](https://modrinth.com/mod/fabric-api) für 1.21.11 herunterladen.
3. Die Fabric API und `blockmakro-1.0.1-mc1.21.11.jar` in den Ordner `mods` legen.
   - Windows: `%appdata%\.minecraft\mods`
   - macOS: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
4. Im Launcher das Fabric-Profil starten.

## Tasten

| Taste | Wirkung |
| --- | --- |
| K | Editor öffnen und schließen |
| J | Makro starten oder stoppen |
| H | Not-Aus: hält alles an und lässt alle Tasten los |

Ändern kannst du sie unter Optionen, Steuerung, Tastenbelegung.

## Das erste Makro

1. K drücken und dem Tutorial folgen, oder selbst anfangen:
2. Aus „Ereignisse“ den Block „wenn Makro startet“ auf die Fläche ziehen.
3. Aus „Steuerung“ den Block „solange … wiederhole“ darunter einrasten lassen.
4. Aus „Sensoren“ den Block „ist Block vorne frei?“ in das Sechseck stecken.
5. Aus „Bewegung“ den Block „gehe vorwärts 1 Blöcke“ in die Schleife legen.
6. Auf „Start“ klicken. Deine Figur läuft, bis etwas im Weg ist.

Fertige Beispiele findest du im Editor unter „?“: Stripmine, Weizenfarm, Baumfäller, Treppe nach unten und Aufpasser.

## Gut zu wissen

- **Nur normale Eingaben:** kein Teleport, kein Sofortabbau, keine größere Reichweite.
- **Fremde Server:** Dort sind Makros gesperrt, weil viele Server sie verbieten. Im Editor kannst du sie für einen Server freischalten, wenn die Regeln es erlauben.
- **Pause beim Bauen:** Im Einzelspieler steht die Welt still, solange der Editor offen ist und kein Makro läuft.
- **Automatischer Stopp:** beim Tod, beim Wechsel der Welt und wenn die Verbindung abbricht.
- **Blickrichtung:** Nach „baue den Block links ab“ schaut die Figur wieder geradeaus.
- **Einsteiger oder alle Blöcke:** Der Knopf oben rechts wechselt zwischen den wichtigsten und allen Blöcken.

## Projekte

Projekte speichern sich von selbst als JSON in `config/blockmakro/projekte`. Dateien von anderen legst du einfach in diesen Ordner. Über „Text exportieren“ und „Text importieren“ lassen sie sich auch per Nachricht verschicken.

## Selbst bauen

GitHub baut die .jar bei jeder Änderung automatisch: unter „Actions“ den letzten Lauf öffnen und unten „BlockMakro“ herunterladen.

Am eigenen Rechner brauchst du ein JDK 25:

```
./gradlew build
```

Die Datei liegt danach in `versions/1.21.11/build/libs`.

Der Spieltest startet ein echtes Minecraft und spielt alle Makros durch, auf GitHub läuft er bei jeder Änderung mit:

```
./gradlew spieltest
./gradlew spieltest -Pnur=baum,maus
```

Die zweite Zeile führt nur einzelne Tests aus.

## Eine weitere Minecraft-Version hinzufügen

Blöcke, Ausführung, Wegsuche, Editor und Speicherformat stecken in `core` und kennen kein Minecraft. Pro Version gibt es nur eine schmale Anbindung.

1. `versions/1.21.11` kopieren und nach der neuen Version benennen, zum Beispiel `versions/26.4.1`.
2. Den Namen in `gradle.properties` bei `minecraft_versionen` ergänzen, mit Komma getrennt.
3. Im neuen Ordner `gradle.properties` anpassen: Version der Fabric API und Java (25 ab Minecraft 26.1).
4. Ab 26.1 ist das Spiel nicht mehr verschleiert. In `build.gradle` heißt das Plugin dann `net.fabricmc.fabric-loom`, die Zeile `mappings` entfällt, und aus `modImplementation` wird `implementation`.
5. `./gradlew build` starten und melden lassen, was sich im Spiel geändert hat. Anpassungen sind nur in `versions/<Version>/src` nötig.

Gespeicherte Projekte funktionieren in jeder Version. Items, die es dort nicht gibt, markiert der Editor rot.

## Lizenz

MIT, siehe [LICENSE](LICENSE). Kein offizielles Minecraft-Produkt, nicht von Mojang oder Microsoft genehmigt.
