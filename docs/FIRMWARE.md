# Firmwareprofile für AAtoKombi

> [!CAUTION]
> **TESTBRANCH — AUF KEINEM MIB GETESTET. GEFAHR EINER STARTSCHLEIFE.**
>
> **Ohne erprobte Rettungsmöglichkeit nicht am MIB ausprobieren.** Sichere die
> Originaldateien extern. Prüfe vorab, ob du sie auch dann wiederherstellen kannst,
> wenn die Bedienoberfläche und das Toolbox-Menü nicht mehr starten.
> Diese Warnung gilt auch für das Profil `standard` und für 04xx.

[Issue #1](https://github.com/MrGame11/mib-std2-AAtoKombi/issues/1) beschreibt zwei verschiedene Probleme beim Bauen mit älteren MST2-Geräten. Die Firmware stellt andere Java-Schnittstellen bereit und der ARM-Compiler erzeugt eine andere Versionsanfrage für Android Auto (AA). Der Build untersucht die HMI und die GAL-Bibliothek unabhängig voneinander. Die Train-Nummer allein entscheidet über keines der beiden Ergebnisse.

## Stand und Grenzen

| Eingabe | HMI-Profil | Umfang | Nachweis |
| --- | --- | --- | --- |
| Lokale 04xx-kompatible Referenz | `standard` | Bisherige AA-Integration, Medienanzeige und natives Navigationsmenü auf entsprechend codierten Geräten, MQB und PQ | Build und Hosttests. Bei gleichem Shim-Blob ist die gepatchte GAL-Bibliothek bytegleich zum bisherigen Injector. |
| `MST2_EU_SK_ZR_P0369T`, 5Q0035864B H30 | `legacy` vorgesehen | Medienanzeige und kompatible native `navsd`-Dienste, MQB und PQ | Experimentell. ARM-Ausschnitt aus dem Issue emuliert. Java-Fallback mit gezielt reduzierter neuerer HMI getestet. Die originale 0369T-JXE und vollständige GAL-Bibliothek lagen nicht vor. |
| `MST2_EU_SK_ZR_P0253T`, 5Q0035864A | `media` | AA-Abbiegehinweise und Musiktitel im Medienfenster, MQB und PQ. Das native Navigationsmenü bleibt bei der Serienfunktion. | Experimentell. JXE, JAR und GAL aus dem [Kommentar zu P0253T](https://github.com/MrGame11/mib-std2-AAtoKombi/issues/1#issuecomment-7311558653) verarbeitet. Beide Komponenten gebaut und auf dem Host geprüft. |

Kein Profil wurde im Rahmen dieser Änderung auf einem Steuergerät, Prüfstand oder im Fahrzeug ausgeführt. Die Testbranches bleiben ungetestet am Gerät. Andere 02xx-, 03xx- oder 04xx-Stände können abweichen. Ein erfolgreicher Build belegt weder das Laden durch die QNX/J9-Laufzeit noch die Anzeige im Kombiinstrument. Für das im Issue erwähnte Canton-System ist kein Firmwarewechsel vorgesehen. Das Audiosystem selbst wurde nicht geprüft.

## Wo erscheinen die Abbiegehinweise?

Das **native Navigationsfeld** ist die Seite „Navigation“ im Kombiinstrument. Das
Kombiinstrument zeichnet dort aus einzelnen Daten wie Richtung und Entfernung seine
eigenen Pfeile. Die **Medienseite** verwendet die Textzeilen für Titel und Interpret
auch für Abbiegehinweise. Beide Anzeigen befinden sich im Tacho. Keines der Profile
überträgt die Karte des Smartphones.

Für das native Feld müssen drei Voraussetzungen zusammenkommen.

1. Das Telefon muss Navigationsdaten liefern. Die GAL-Bibliothek fordert AA-Protokoll
   1.7 an. Diese Verbindung ist für beide Ausgabepfade dieselbe.
2. Der Build braucht passende Java-Schnittstellen für die BAP-Navigationsfunktionen
   (`navsd`, Funktionsgruppe 50). Diese sind in `standard` und `legacy` eingebunden.
3. Das Fahrzeug muss für Navigation ausgestattet und codiert sein und das Kombiinstrument
   die Navigationsdaten abfragen. Auf MQB liest `ClusterCaps` die Navigationseinstellung
   des MIB. Auf PQ prüft `NavOutput`, ob die PQ-Funktion `ManeuverDescriptor` aktiv ist.
   Erkennt die Software keinen nutzbaren Navigationspfad, wählt sie die Medienseite.
   Die Erkennung bestätigt den tatsächlichen Empfang im Tacho nicht.

| Softwarestand | AA im nativen Navigationsfeld | Technischer Unterschied |
| --- | --- | --- |
| 04xx-Referenz | Bei passender Ausstattung und Codierung vorgesehen | Die neuere HMI stellt die benötigten Dienste bereit. Der Build verwendet den vollständigen AA-Target und die MQB- und PQ-Navigationsfunktionen. |
| P0369T | Im Profil `legacy` vorgesehen, für genau dieses MIB unbestätigt | Die laut Issue fehlenden Methoden betreffen unter anderem AA, Medien und Tasten. Die Serienklassen übernehmen diese Aufgaben. Die native Ausgabe setzt weiterhin kompatible Navi-Dienste voraus. |
| P0253T | Derzeit nur Medienseite für AA | Die Original-JAR enthält `NavSDBindingFactoryAll` und `ManeuverDescriptor` für MQB und PQ. Die neueren MQB-Schnittstellen `APIFactory`, `ConfigurationService` und `NavigationService` fehlen in den erwarteten Paketen. Das Profil `media` belässt die serienmäßige Navigation unangetastet. |

Ein vorhandenes Werksnavi bei P0253T zeigt, dass das Fahrzeug eigene Fahrhinweise
darstellen kann. Für Android Auto wäre eine Anbindung an die älteren BAP-Funktionen
mit eigener Prüfung für MQB und PQ erforderlich. Ein erzwungenes `HMI_PROFILE=legacy`
oder eine Änderung der Protokollversion allein ergänzt diese Anbindung nicht.

Auch bei nativer Ausgabe unterscheidet sich der Umfang. MQB hat unter anderem eine
eigene Funktion für Spurhinweise und getrennte Werte für Restzeit und Zielentfernung.
Der PQ-Pfad fasst beide Zielwerte zusammen und enthält keine eigene AA-Spurzeile
im Navigationsmenü. Die sichtbaren Angaben hängen von Telefon, App und Tacho ab.

## Bauen

Immer **beide Originaldateien aus demselben Gerät und Softwarestand** verwenden. Der normale Aufruf genügt. Die Pfade im Beispiel sind anzupassen.

```sh
./build.sh /pfad/MIBHMI.jxe /pfad/libext.google.gal.receiver.so
```

`HMI_PROFILE=auto` ist voreingestellt. `build.sh` reicht die Variable über Docker durch. Der Build gibt das Profil, die tatsächlich verwendeten Konstanten und die Adressen der GAL-Änderungen aus. `jar/build/profile` enthält das erfolgreiche Profil, `jar/build/Config.java` die zugehörigen Schalter. Die Quelldatei `jar/src/de/aatokombi/Config.java` bleibt unverändert. Im Fehlerfall keine eventuell noch vorhandenen Dateien aus `dist/` verwenden.

Für die Diagnose kann man einen bestimmten Pfad verlangen. `standard` zeigt die ursprünglichen Compilerfehler ohne automatischen zweiten Versuch. `legacy` setzt passende benannte Dienste voraus, `media` die älteren Audio-Zugriffe. Ein erzwungenes Profil umgeht keine ELF- oder Factory-Prüfungen.

```sh
HMI_PROFILE=standard ./build.sh /pfad/MIBHMI.jxe /pfad/libext.google.gal.receiver.so
HMI_PROFILE=legacy ./build.sh /pfad/MIBHMI.jxe /pfad/libext.google.gal.receiver.so
```

Das Projekt nutzt das Docker-Basisimage `eclipse-temurin:8-jdk-jammy`. Die Docker-Schritte rufen die untergeordneten Skripte mit `sh` auf. Für Windows gibt es [`build.bat` und `build.ps1`](WINDOWS_BUILD.md). Beide Startwege reichen `HMI_PROFILE` an Docker weiter und zeigen die wirksame Konfiguration an.

`build.sh` und `build.ps1` zeigen die [Warnung](../WARNING-UNTESTED.txt) vor dem Build und erneut nach erfolgreichem Abschluss. Im Ausgabeordner bleibt sie unter `00-AAtoKombi-UNTESTED.txt` neben den beiden Dateien erhalten. Die Warnung ist für den PC bestimmt. Das Aktivierungsmenü auf dem MIB gehört zur separaten Toolbox. Dort kann die Installation ohne erneute Warnung beginnen.

## Vergleich mit dem Vorschlag aus dem Issue

### Versionsanfrage

`Controller::sendVersionRequest` baut sechs Bytes in Netzwerkreihenfolge auf. `00 01 00 01 00 07` steht für Nachricht 1 und AA 1.7. AAtoKombi benötigt 1.7 für `NavigationState`. Eine Sitzung unterhalb dieser Version liefert dem vorhandenen Parser keine AA-Navigation.

* Auf der 04xx-Referenz hat das letzte Byte ein eigenes `MOV` und wird direkt nach `[r0,#5]` geschrieben. Genau dieses Immediate wird weiterhin geändert.
* Im 0369T-Ausschnitt zeigt `r1` nach `ADD r1,r0,#4` auf das letzte Feld. `STRB r3,[r1,#1]` schreibt das letzte Byte. Die Null in `r3` wird gleichzeitig für weitere Bytes benötigt. Ein Ändern der ursprünglichen Null würde den Nachrichtenkopf beschädigen.
* Der Vorschlag im Issue ersetzt bei `+0x2c` das `ADD` durch `MOV r1,#7` und bei `+0x48` den Schreibzugriff durch `STRB r1,[r0,#5]`. Das setzt im gezeigten Ausschnitt das gewünschte Byte. `r1` enthält danach eine Zahl. Die Unschädlichkeit dieses Registerwechsels auf allen Folgepfaden ist aus dem Ausschnitt nicht belegbar. Verschobene Befehle und die direkte Variante brauchen bei dieser Lösung weitere Fälle.
* Der neue Injector verfolgt Konstanten und Zeiger relativ zum Ergebnis von `operator new[](6)`. Er akzeptiert nur eindeutig erklärte, einmalige Schreibzugriffe auf alle sechs Bytes. Bei der geteilten Null ersetzt er die beiden letzten benachbarten Stores durch `MOV r3,#0x700` und `STRH r3,[r0,#4]`. Auf Little-Endian-ARM schreibt das ausgerichtete Halbwort `00 07`. `r1` und die Flags bleiben erhalten. Der nächste unbedingte `LDRB` muss das Hilfsregister überschreiben, ohne es als Adresse zu lesen. Die Registernummer wird aus dem Code ermittelt.

`shim/inject.py` begrenzt die Analyse auf das eindeutige ARM32-Funktionssymbol und prüft dessen Dateibereich, den Aufruf über den PLT-Eintrag für `_Znaj` und das Befehlsmuster. Unbekannte Registerverwendungen, Sprünge, doppelte Stores und abgeschnittene Sequenzen führen zum Abbruch. Die Erkennung braucht keine festen Funktionsadressen.

Zusätzlich prüft der Injector die beiden 40-Byte-Tabellen für `NavigationStatusEndpoint` und `MediaPlaybackStatusEndpoint` mit dem erwarteten `routeMessage`-Eintrag bei `+0x1c`. Er übersetzt die Adresse der dynamischen Relokationen über `PT_LOAD`. Der zusätzliche Programmeintrag darf wie bisher den Bereich der GNU-Build-ID nutzen oder in freiem Platz liegen. Andere überlappende Sektionen werden abgelehnt. Die automatische Suche der Aufrufe für Initialisierung und Abschaltung bleibt erhalten. Diese Prüfungen decken nur Teile des C++-Layouts ab. Empfänger, Rückrufe, Timer und Sitzungswechsel müssen am Gerät bestätigt werden.

### Java und BAP

Der Bericht nennt Anpassungen an `AndroidAutoTarget`, `CurrentStationInfo` und `MfaViewKeys`, einen Ersatz für die Tasteninstanz und `MFA_UP_DOWN_SWITCH=false`. Ein vollständiger Java-Diff fehlt. Der Compilerbericht für P0253T zeigt zusätzlich fehlende ExBox- und DSI-Schnittstellen sowie umbenannte BAP-Zugriffe. Das Deaktivieren einer Funktion allein beseitigt die fehlenden Symbole beim Kompilieren nicht.

1. `auto` erkennt die alte `DSIAndroidAuto` ohne `DSIAndroidAuto2` und wählt `media`. Sonst kompiliert es zuerst die vollständigen Klassen. Nur bei passenden JDK-8-Diagnosen in ersetzbaren Klassen versucht es `legacy`. Die erste Diagnose bleibt in `jar/build/standard.log`. Andere Fehler brechen den Build ab.
2. `standard` behält die bisherigen Klassen für Android Auto, Audio und Navigation. Die Texte und der aktive Audio-Baustein liegen jetzt pro BAP-Stack in `StationDisplay`. `AANavReader` übergibt die Wahl des Ausgabepfads und die Aktualisierung der Navigationsfunktionen an `NavOutput`. Cover werden über `ShmemMediaReader.CoverArt` an den vollständigen AA-Target weitergereicht.
3. `legacy` und `media` verwenden den AA-Target, `CurrentStationInfo` und `CurrentStationHandle` der Firmware. `jar/compat/GenerateFactories.java` liest mit dem ASM von JDK 8 die einfachen Fabrikmethoden beider `AudioSDBindingFactoryAll` aus der eigenen JAR. Es erzeugt Java-Quelltext für deren Bindungen. Nur `createNewCurrentStationInfoStage` erzeugt die neue Unterklasse `AAStationInfo`. Die geprüften Eingaben enthalten 38 MQB- und 18 PQ-Bindungen. Komplexe oder uneindeutige Fabriken werden abgelehnt. Weder der Generator noch konvertierte JXE-Methodenkörper werden in die Mod-JAR übernommen.
4. `AAStationInfo.init` ruft die Originalinitialisierung auf. `LegacyReaders` startet die gemeinsam genutzten Timer für `/dev/shmem/aa_nav` und `/dev/shmem/aa_media`. Nach einem fehlgeschlagenen Timerstart ist ein weiterer Versuch bei der nächsten Initialisierung möglich. Nur für Audiokomponente 6, Verbindung 3 (AA) und vorhandenen Inhalt sendet `process` den eigenen Status. Andere Quellen und Fehler gehen an die Originalmethode. `uninitialize` entfernt die aktive Instanz. Gerätespezifische Fabriken mit eigenen Überschreibungen, die Ereignisreihenfolge und die Verarbeitung der Statusmeldungen durch die Firmware sind noch am Gerät zu prüfen.
5. `legacy` verwendet die benannten MQB-Dienste und PQ-Zugriffe. `media` erkennt umbenannte geschützte Methoden anhand der Datenspeicherschlüssel 1470 und 2910004 sowie der Rückgabetypen von Status und Delegate. Der Generator berücksichtigt die Bytefolge großer JXE-Konstanten und ruft auf dem Gerät die Originalmethoden auf. Bei Mehrdeutigkeit bricht er ab.

| Funktion | `standard` | `legacy` | `media` |
| --- | --- | --- | --- |
| Titel und Navigation im Medienfenster | je nach Codierung und Konfiguration | je nach Codierung und Konfiguration | einziger AA-Ausgabepfad |
| Natives AA-Navigationsmenü | bei passender Codierung | bei passender Codierung und API | aus |
| Cover aus AA | konfigurierbar | aus | aus |
| Unterdrückung des serienmäßigen Navi-Hinweises | konfigurierbar | konfigurierbar | aus |
| Zusätzliche Tasten- und Abbruchtests der Testbranches | branchabhängig | aus | aus |

Die bisherigen Java-1.3-Klassendateien (Version 47) bleiben das Ziel. Der Standardbuild entfernt den Compiler-Platzhalter `org/dsi/ifc/androidauto2/Constants` vor dem Packen. Die älteren Profile kompilieren ohne ihn. `NavigationHandler` hält die beiden Fokuswerte 1 und 2 lokal, damit auch die Konstantentabellen der gemeinsamen Leser keine Verweise auf `androidauto2` enthalten. Der alternative `NavOutput` für `media` verhindert Verweise auf die neueren Navigationsdienste.

## Branches

Der veröffentlichte Testbranch `test/firmware-03xx-02xx` basiert auf `main` und dem
Kompatibilitäts-Commit `7175b54`. Aus den beiden bisherigen Testbranches stammen
die Windows-Startskripte und die Regeln für Zeilenenden. Lauftext, Tastenumschaltung
und Abbruchtest bleiben separat. Die Tabelle dokumentiert die drei lokalen Stände
aus der ursprünglichen Kompatibilitätsprüfung.

| Grundlage | Lokaler Stand mit der Änderung | Besonderheiten |
| --- | --- | --- |
| `main` bei `1d36ae3` | `work` | Behält den Funktionsumfang von main. |
| `test/scrolling-live-progress` bei `40e0d89` | `compat/scrolling-live-progress` | Lauftext und LIVE-Anzeige bleiben erhalten. Nur `standard` ersetzt `DedicatedAudioControl` für die Tastensteuerung. |
| `test/mfa-up-down-forced-media` bei `a48d066` | `compat/mfa-up-down-forced-media` | Lauftext und LIVE-Anzeige bleiben erhalten. Nur `standard` enthält `MfaViewKeys`, `RGActDeact` und `NativeNavigationFocus`. `TEST_FORCE_MEDIA_NAVIGATION` bleibt in der Ausgangskonfiguration `false`. |

Der zweite Testbranch enthält die Lauftextänderungen des ersten. Beide sind separat portiert. Beim MFA-Testbranch entkoppelt eine optionale Rückruffunktion die Abbruchprüfung vom Leser. In beiden älteren Profilen entfallen der Tasteneingriff, der experimentelle Navigationsabbruch und zugehörige Diagnoseausgaben. Die bisherigen branchspezifischen Standardwerte bleiben für `standard` erhalten.

## Tests und Reproduktion

Für `test/firmware-03xx-02xx` wurden unter Linux sowohl `build.sh` als auch der
Kommandozeilenaufruf von `build.ps1` mit PowerShell 7.4 und Docker geprüft. Bei
P0253T und der 04xx-Referenz stimmten die Java-Klassen und die gepatchte Bibliothek
mit den vor der Warnung getesteten Ergebnissen überein. Geprüft wurden auch die
Warnung vor der Eingabeprüfung, die Wiederholung am Ende und die Textdatei im
Ausgabeordner. Der Doppelklick, der Dialog und Docker Desktop unter Windows
wurden nicht auf einem Windows-PC ausgeführt.

Die drei Branches wurden jeweils mit der 04xx-kompatiblen Referenz, einer künstlich reduzierten HMI und der P0253T-HMI gebaut. Alle neun Kombinationen bestanden die Mapping-, Paket- und Anzeigetests. Die Hosttests prüfen die erzeugten Klassen mit API-Ersatzklassen und aufzeichnenden BAP-Zeichenketten. Sie prüfen unter anderem MQB mit vier und PQ mit drei Zeilen, Titel und Interpret, aktive Route, das Ende der Anzeige sowie die Bindung der beiden Unterklassen. Bei einem fehlgeschlagenen Dienstzugriff prüfen sie den Rückweg zur Serienmethode. Sie prüfen außerdem das Abmelden der aktiven Instanz, die wirksamen Schalter und das Fehlen von Verweisen auf `androidauto2` in den älteren Profilen. Die serienmäßigen JXE-Methoden werden auf dem PC nicht ausgeführt.

Für die Java-Tests im Projektstamm JDK 8 verwenden. `MIBHMI` muss für Build und Tests auf dieselbe Datei zeigen.

```sh
export MIBHMI=/absoluter/pfad/MIBHMI.jar
./jar/build.sh
./tests/jar/run.sh
./tests/compat/run.sh
```

`python3 tests/compat/test_profiles.py -v` verwendet eine **standardfähige** JAR als Eingabe und legt temporäre Testkopien an. Es entfernt ExBox-Klassen und ändert Namen neuerer Medien-, DAB- und Tastenmethoden. Es prüft die automatische Auswahl, den erzwungenen Standardbuild, eine unbekannte Factory und einen unabhängigen Java-Fehler. Das ist eine Simulation von API-Unterschieden. Auf den Testbranches gibt es zusätzlich `./tests/text/run.sh`. Die jeweiligen Routing-, Tasten- und Abbruchtests in `tests/jar/run.sh` laufen für `standard`. Die Diagnose des MFA-Abbruchs benötigt ein beschreibbares `/dev/shmem` im Testsystem.

Für die nativen Tests werden Python 3 mit `pyelftools` und ein C++-Compiler mit AddressSanitizer und UndefinedBehaviorSanitizer benötigt. Mit `unicorn` führt der Protokolltest zusätzlich die ARM-Befehle aus.

```sh
python3 tests/shim/test_protocol.py -v
python3 tests/shim/test_libgal.py /pfad/libext.google.gal.receiver.so
CXX=g++ ./tests/shim/run.sh
```

Die ARM-Emulation prüfte beide Varianten für 0, 7 und 255 einschließlich Nachbarbytes, Registern und Flags. Die Bibliothekstests prüfen auch veränderte Tabellen, eine überlappende Sektion und einen unbekannten Allokationsaufruf in Speicherkopien. Die nativen Parser- und Fuzztests liefen mit beiden Sanitizern.

| Referenz | SHA-256-Anfang der HMI-JAR / GAL | Beobachtete Datei-Offsets der Protokolländerung | Init / Shutdown |
| --- | --- | --- | --- |
| Lokale 04xx-kompatible Eingaben | `76b115b12593` / `ecae1648c802` | `0x7314c`, 1.3 → 1.7 | `0x746f8` / `0x74604` |
| P0253T aus dem Issue | `171536b9a6e7` / `1e327e8cffb7` | `0x5e64c` und `0x5e650`, 1.0 → 1.7 | `0x67890` / `0x6779c` |

Die Docker-Pipeline wurde für alle drei Branches mit den Eingaben für P0253T und der lokalen 04xx-Referenz geprüft. Für die Referenz wurde die bereits konvertierte JAR der identischen JXE verwendet. Die P0253T-JXE (`d29a0ce4b914…`) wurde mit `jxe2jar` konvertiert. Alle 14.134 Archivpfade und CRCs stimmen mit der angehängten JAR überein. Die Offsets dienen der Nachvollziehbarkeit und können sich schon bei anderen Auszügen desselben Softwarestands verschieben. Firmware, abgeleitete JARs und gepatchte Bibliotheken gehören nicht ins Repository.

## Noch ausstehender Gerätetest

1. Für 0369T zuerst den vollständigen Build mit der eigenen JXE und der originalen GAL-Bibliothek wiederholen. Profil, Diagnose und automatisch gefundene Änderungen kontrollieren. Bei einer Abweichung die Originaldateien beibehalten.
2. Originaldateien sichern und den [Rückweg](INSTALL_FTP_TELNET.md) vor dem ersten Start sicherstellen. Zuerst auf einem Prüfstand mit Wiederherstellungszugang testen. JAR und GAL immer als zusammengehöriges Paar behandeln.
3. HMI-Start, Radio, Bluetooth, Seriennavigation und Audio vor und nach einer AA-Sitzung vergleichen. Während der Sitzung `/dev/shmem/aa_nav`, `/dev/shmem/aa_media` und `/dev/shmem/aatokombi.log` prüfen. Titelfolge, Route, Neuberechnung, Routenende, Trennen und erneutes Verbinden abdecken.
4. MQB und PQ getrennt prüfen. Auf einem Gerät mit passender Codierung die native Navigation für `standard` und `legacy` prüfen. Für `media` die Hinweise im Medienfenster und die unveränderte Seriennavigation prüfen. Bei Start- oder Anzeigeproblemen die Modifikation deaktivieren und beide Originale wiederherstellen.
