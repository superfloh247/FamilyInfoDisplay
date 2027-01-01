# Meldungen-Tile: HomeConnect-Meldungen neben HomeMatic-Störungen

Kurzes Design (kleine Änderung), approved im Gespräch am 2027-01-01.

## Warum
Das Familien-Display zeigt Störungen bisher nur von HomeMatic (§7.9). HomeConnect-Meldungen
der Bosch-Geräte — z. B. die Maschinenpflege-/Filterreinigungserinnerung — tauchen nirgends
auf. Die Familie soll sehen, was mit Waschmaschine und Geschirrspüler nicht in Ordnung ist,
ohne die HomeConnect-App zu öffnen.

## Was gebaut wird
Ein Tile in Spalte 1 ganz oben, das beide Quellen in **einem** Panel zeigt — nur solange es
Meldungen gibt. Eine Zeile pro Meldung, Gerät benannt, Fehler und Hinweise farblich getrennt.

## Goals
- HomeConnect-Events aus ioBroker (`homeconnect.0.<device>.events.<Event>`, `Present`) anzeigen
- Unterscheidung Fehler (Alert) vs. Hinweis (Warn), Fehler zuerst sortiert
- betroffenes Gerät beim Namen nennen („Waschmaschine", „Geschirrspüler")
- leer = Tile ausgeblendet, fade in/out wie heute

## Non-Goals
- keine Quittierung/Bedienung der Meldungen (read-only, wie HomeMatic)
- kein eigenes Einstellungs-Toggle (Sichtbarkeit kommt von den Meldungen, nicht vom Nutzer)
- kein zweites Poll-Intervall für HomeConnect
- keine neuen Permissions oder Dependencies

## Constraints
- UI-Strings Deutsch, in `strings.xml` bzw. wie HomeMatic hartcodiert
- ioBroker `restful` auf dem LAN, kein Auth; Antwortfelder heißen `val`
- ein Client pro Quelle in `data/`, kein Compose in `data/`
- Spalte 1 darf nicht zubauen: max. 4 Zeilen + `+ n weitere`

## Ansätze (ausgesprochen, A gewählt)
- **A — gemeinsames Modell, ein Poller** (gewählt): `Meldung(device, text, severity)` in `data/`,
  eine Fetch-Funktion kombiniert HomeMatic und HomeConnect, ein `Poller<List<Meldung>>`, ein Tile.
  Übernimmt das HomeMatic-Muster 1:1 und lässt `HomeScreen` unverändert (ein Slot).
- B — zwei Poller, Tile mischt zwei StateFlows: schnellere HomeConnect-Updates, aber zwei States,
  „aktiv wenn einer was hat" im HomeScreen und Sortierung bei jedem Update — mehr Code, gleicher Bildschirm.
- C — HomeConnect-Events im `HomeMaticClient`: eine Klasse weniger, aber ein Client für zwei Adapter,
  gegen „ein Client pro Quelle".

## Entscheidungen (mein Vorschlag, korrigierbar)
- **Schwere**: HomeConnect `ProgramAborted` = Fehler; Salz/Klarspüler/Filter/Maschinenpflege und
  `ProgramFinished` = Hinweis. HomeMatic bleibt wie heute: `UNREACH` und Batterie leer = Fehler,
  Batterie schwach und Thermostatfehler = Hinweis.
- **`ProgramFinished` anzeigen**: das Geräte-Tile blendet aus, sobald das Gerät still steht — ohne
  dieses Event wäre „Programm fertig" unsichtbar.
- **Gerätename** aus ioBroker `general.name` („Waschmaschine WAV28G43"), Modell-Token (Großbuchstaben
  mit Ziffer) abgeschnitten; Namen einmal geholt und gecacht, wie HomeMatic die Objektnamen cacht.
- **Unbekannte Events**: Label aus dem Suffix gebildet, als Hinweis — ein neues Event des Adapters
  taucht auf, statt zu verschwinden.
- **Sortierung**: Fehler vor Hinweisen, dann Gerät, dann Text; dedup pro Gerät+Text.
- **Refresh**: 10 min wie HomeMatic; fehlgeschlagener Fetch behält die letzte Liste.

## Dem Builder überlassen
- genaue deutsche Labels der sechs bekannten Events
- wo die HomeMatic→`Meldung`-Abbildung liegt (Daten-Schicht, nicht Tile)
- Tests: Present/Off-Filter, Labels, Namens-Abschneiden, unbekannte Events, Slots im HomeScreen
- Spec-Abschnitte §7.1 und §7.9 auf das gemeinsame Tile aktualisiert
