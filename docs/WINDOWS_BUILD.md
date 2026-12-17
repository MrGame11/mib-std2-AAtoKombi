# Building AAtoKombi on Windows

> [!CAUTION]
> **UNTESTED ON MIB HARDWARE — DO NOT INSTALL WITHOUT VERIFIED RECOVERY.**
> A boot loop may prevent you from opening the HMI or the toolbox menu.
> Keep copies of the original files off the unit and verify that you can restore
> them without either menu. This applies to every firmware profile.

## Build with Docker Desktop

1. Extract the complete source archive. Start Docker Desktop with Linux containers.
2. Double-click `build.bat`. The console displays the warning before you select any
   files. If Windows Forms is available, a dialog also displays the warning.
3. Select `MIBHMI.jxe` and the **original** `libext.google.gal.receiver.so` from the
   same unit and software version. You can also drag both files onto `build.bat`.
4. After a successful build, check the [firmware profile](FIRMWARE.md) and effective
   settings. The default `dist` folder contains the JAR, the patched library and
   `00-AAtoKombi-UNTESTED.txt`. A failed build may leave older files in that folder.

## Run from PowerShell

Pass the two input paths and, optionally, an output directory.

```powershell
.\build.bat "C:\MIB\MIBHMI.jxe" "C:\MIB\libext.google.gal.receiver.so" "C:\AA-Build"
```

The default is `HMI_PROFILE=auto`. For diagnostics, set `$env:HMI_PROFILE = 'standard'`
before building to request the full profile. With the P0253T files, automatic selection
checks for `native02`. Use `$env:HMI_PROFILE = 'media'` to keep AA directions in the
media widget or `$env:HMI_PROFILE = 'native02'` to report an unsupported early navigation
layout as a build error. Set `$env:HMI_PROFILE = 'auto'` to restore automatic selection.

The PC build only creates local files. The separate toolbox can start modifying
the MIB as soon as you select the activation command. Do not expect another warning
on the unit.
