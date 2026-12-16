# AAtoKombi unter Windows bauen

> [!CAUTION]
> **AM MIB UNGETESTET — OHNE ERPROBTE RETTUNGSMÖGLICHKEIT NICHT AUSPROBIEREN!**
> Eine Startschleife kann die Bedienoberfläche und das Toolbox-Menü blockieren.
> Sichere die Originaldateien extern. Prüfe, ob du sie auch ohne diese Menüs
> wiederherstellen kannst. Das gilt für alle Firmwareprofile.

1. Entpacke den vollständigen Quellcode. Starte Docker Desktop mit Linux-Containern.
2. Öffne `build.bat`. Vor der Dateiauswahl erscheint die Warnung in der Konsole und
   bei verfügbarer Windows-Oberfläche zusätzlich in einem Dialog.
3. Wähle die `MIBHMI.jxe` und die **originale** `libext.google.gal.receiver.so` desselben
   Geräts und Softwarestands. Alternativ kannst du beide Dateien auf `build.bat` ziehen.
4. Kontrolliere nach erfolgreichem Build das [Firmwareprofil](FIRMWARE.md) und die
   wirksamen Schalter. In `dist` liegen die JAR, die gepatchte Bibliothek und die
   Warnung `00-AAtoKombi-UNTESTED.txt`. Bei einem Fehler können dort ältere Dateien liegen.

In PowerShell kannst du die Pfade und einen optionalen Ausgabeordner angeben.

```powershell
.\build.bat "C:\MIB\MIBHMI.jxe" "C:\MIB\libext.google.gal.receiver.so" "C:\AA-Build"
```

Die Automatik verwendet `HMI_PROFILE=auto`. Mit `$env:HMI_PROFILE = 'standard'`
kannst du für die Diagnose den vollständigen Build anfordern. Danach stellt
`$env:HMI_PROFILE = 'auto'` die automatische Auswahl wieder her.

Der PC-Build installiert nichts am MIB. Die separate Toolbox kann bei der
Aktivierung sofort Änderungen am Gerät vornehmen. Verlasse dich dort nicht auf
einen weiteren Warndialog.
