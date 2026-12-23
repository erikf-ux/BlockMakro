# BlockMakro

Makros für Minecraft aus bunten Blöcken bauen, so wie in Scratch: laufen, abbauen, bauen, Truhen, Craften, Schleifen, Bedingungen, Variablen und eigene Blöcke. Alles passiert direkt im Spiel, auf Deutsch oder Englisch.

## Installieren

1. [Fabric Loader](https://fabricmc.net/use/installer/) für Minecraft **1.21.11** installieren.
2. [Fabric API](https://modrinth.com/mod/fabric-api) für 1.21.11 herunterladen.
3. Die Fabric API und `blockmakro-1.2.0-mc1.21.11.jar` in den Ordner `mods` legen.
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

Fertige Beispiele findest du im Editor unter „?“: Stripmine, Weizenfarm, Baumfäller, Treppe nach unten, Aufpasser, Bruchstein-Generator, Seitwärts ernten, Angler, Monsterfarm, Grube ausheben und Umschalten per Taste.

## Dauerfunktionen

Diese Blöcke halten eine Taste für dich gedrückt, während andere Blöcke weiterarbeiten. Jeder lässt sich an-, aus- und umschalten. Sie bleiben an, auch wenn das Skript zu Ende ist, bis du sie ausschaltest oder das Makro stoppst.

| Block | Wirkung |
| --- | --- |
| Dauerlauf nach links an | läuft in eine von acht Richtungen, dein Blick bleibt, wo er ist |
| Dauerabbau an für alles | baut ab, was im Fadenkreuz ist, mit normaler Geschwindigkeit und Reichweite |
| Dauerschlagen an auf Monster | schlägt zu, sobald so ein Mob im Fadenkreuz und die Waffe ausgeholt ist, nie auf Spieler |
| Dauer-Rechtsklick an | hält die rechte Maustaste, zum Beispiel zum Säen beim Laufen |
| Dauerspringen an | hält die Sprungtaste |

- **Mit einer Taste umschalten:** „wenn Taste R gedrückt wird“ und darunter zum Beispiel „Dauerlauf vorwärts umschalten“. Das Makro muss dafür laufen. Fertig zusammengebaut ist das im Beispiel „Umschalten per Taste“.
- **Nebenbei anderes tun:** Beim Platzieren, Essen und an der Truhe machen sie Pause. Danach geht es mit demselben Werkzeug an derselben Stelle weiter.
- **Neue Richtung:** Ein zweiter Dauerlauf ersetzt den ersten. „In die Gegenrichtung“ dreht ihn um.

### Nach vorne schauen, seitwärts laufen, weiter abbauen

1. „Dauerabbau an für alles“ und darunter „Dauerlauf nach links an“.
2. Die Figur schaut weiter nach vorne und geht erst weiter, wenn der Block vor ihr ganz abgebaut ist. So bleibt nichts stehen.
3. Am Ende der Reihe hilft „wenn ich 1 Sekunden feststecke“ mit „Dauerlauf in die Gegenrichtung an“.

Für Felder gibt es bei Dauerabbau die Auswahl „Reife Pflanzen“, dann bleibt Unreifes stehen. Das Beispiel „Seitwärts ernten“ zeigt alles zusammen.

## Werte von/bis

In jedes Zahlenfeld passt auch ein Bereich: Tippe `2 bis 5` oder kurz `2-5`. Der Block nimmt dann jedes Mal einen zufälligen Wert dazwischen. Bei Anzahlen sind es ganze Zahlen, bei Sekunden und Grad auch alles dazwischen. Fertige Blöcke dafür sind „warte 0,5 bis 2 Sekunden“, „gehe vorwärts 1 bis 3 Blöcke“ und „drehe dich nach rechts um 85 bis 95 Grad“.

## Natürliche Bewegungen

„natürlich bewegen an“ macht die Figur weniger roboterhaft:

- Drehungen beschleunigen und bremsen weich, sind mal schneller und mal langsamer und enden nicht immer auf demselben Grad.
- Der Blick wandert beim Laufen und Abbauen ein wenig, bleibt aber auf demselben Block.
- Beim Abbauen und Platzieren zielt sie nicht immer genau auf die Mitte.
- Vor jedem Schritt zögert sie kurz.

Kleine Abweichungen gleicht die Figur aus. Sie kommt also auch nach vielen Drehungen und langen Wegen richtig an. In der Kategorie „Natürlich“ stellst du Drehtempo, Abweichung, Zögern und kurze Pausen beim Laufen mit eigenen Werten von/bis ein.

Das ist nur für das Aussehen gedacht. Auf Servern, die Makros verbieten, bleiben sie auch damit verboten.

## Große Aufgaben in einem Block

| Block | Was er macht |
| --- | --- |
| ernte und säe im Umkreis 8 | erntet Felder, Melonen, Kürbisse und Zuckerrohr, sät neu und sammelt ein |
| klicke reihum auf Kuh im Umkreis 8 mit Weizen | geht zu jedem Tier: füttern, scheren oder melken |
| angle einmal | auswerfen, auf den Biss warten, einholen |
| baue 5 Blöcke nach oben | Turm unter dir bauen |
| baue 10 Blöcke Brücke | schleichend über einen Abgrund bauen |
| baue alles zwischen Ort 1 und Ort 2 ab | einen Bereich ausheben, immer mit dem besten Werkzeug |
| fülle alles zwischen Ort 1 und Ort 2 mit Bruchstein | Böden, Mauern und Plattformen bauen oder Löcher füllen |
| tausche beim Händler Angebot 1, so oft es geht | handeln, nach „klicke rechts auf Dorfbewohner“ |
| ziehe die beste Rüstung an | vergleicht alles im Inventar |

**Orte merken:** „merke diesen Ort in Ort 1“ speichert, wo du stehst. „laufe zum Ort Ort 1“ bringt dich zurück, und mit „für jeden Eintrag“ läufst du eine ganze Liste von Orten ab.

**Bereiche füllen:** Bei „1 Blöcke hoch“ entsteht eine Schicht auf dem Boden, mit 4 eine Mauer oder ein Klotz. Bei 0 wird der Boden selbst ergänzt, zum Beispiel über einem Loch. In Gruben, die tiefer als drei Blöcke sind, springt die Figur nicht hinunter.

## Tasten und Fenster

Was kein eigener Block kann, geht oft mit einem Tastendruck oder einem Klick im Fenster:

| Block | Wozu |
| --- | --- |
| drücke Taste F für 0,1 Sekunden | löst alles aus, was auf dieser Taste liegt, auch von anderen Mods |
| klicke im Fenster links auf Platz 14 | Menüs auf Servern und besondere Behälter, Platz 1 ist oben links |
| wähle Angebot 2 im Fenster | Steinsäge, Zaubertisch und Webstuhl |
| Titel des Fensters, Name auf Platz 14 im Fenster | lesen, was gerade offen ist |

Beispiel Zaubertisch: „öffne Behälter vorne“, „lege Diamantschwert in den Behälter“, „lege Lapislazuli in den Behälter“, „wähle Angebot 3 im Fenster“, „nimm Diamantschwert aus dem Behälter“.

## Haltbarkeit prüfen

| Block | Wozu |
| --- | --- |
| wenn Haltbarkeit in der Hand unter 10 % fällt | startet ein Skript, kurz bevor etwas kaputtgeht |
| Haltbarkeit in der Hand unter 10 %? | Bedingung für „falls“ und „solange“ |
| habe ich Spitzhacke mit mindestens 10 % Haltbarkeit? | prüft, ob noch Ersatz da ist |
| nimm Spitzhacke mit mindestens 10 % Haltbarkeit | wechselt zum Ersatz, ohne Ersatz hält das Makro an |
| Haltbarkeit in der Hand in % | der Wert selbst, auch in Punkten |

Statt „in der Hand“ gehen auch die zweite Hand, jedes Rüstungsteil und die schwächste Rüstung. Das Beispiel „Bruchstein-Generator“ zeigt alles zusammen.

## Gut zu wissen

- **Nur normale Eingaben:** kein Teleport, kein Sofortabbau, keine größere Reichweite.
- **Fremde Server:** Dort sind Makros gesperrt, weil viele Server sie verbieten. Im Editor kannst du sie für einen Server freischalten, wenn die Regeln es erlauben.
- **Pause beim Bauen:** Im Einzelspieler steht die Welt still, solange der Editor offen ist und kein Makro läuft.
- **Automatischer Stopp:** beim Tod, beim Wechsel der Welt und wenn die Verbindung abbricht. Mit „verlasse die Welt“ kann ein Makro auch selbst gehen, zum Beispiel bei wenig Leben.
- **Chat:** „wenn im Chat … steht“ reagiert auf andere Spieler und auf das Spiel, nicht auf dich selbst.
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
