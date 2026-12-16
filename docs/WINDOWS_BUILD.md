# Building on Windows

The Windows launcher builds the same two files as `build.sh`, namely `AAtoKombi.jar`
and `libext.google.gal.receiver.so`. The build runs in Linux containers and uses
`jar/src/de/aatokombi/Config.java` for settings such as scrolling, scroll speed and
the media progress display with its `LIVE` indicator.

## Usage

1. Install and start Docker Desktop. Select **Linux containers**. Docker Desktop can
   use WSL 2. You do not need to install a separate Linux distribution for the build
   commands, Git Bash, a local JDK or Python.
2. Extract or clone the full source of this branch. When updating an existing Windows
   checkout, make sure the shell scripts retain LF line endings.
3. Adjust `Config.java` before building if needed.
4. Double-click `build.bat` and select `MIBHMI.jxe` and the **unmodified original**
   `libext.google.gal.receiver.so` from the same unit. You can also drag both files
   onto `build.bat` in either order. The launcher identifies them by extension.
5. On success, the results are in `dist`. When you start the launcher by double-clicking,
   the output folder opens automatically and the console stays open for review.

You can pass explicit paths and an optional output directory from PowerShell.

```powershell
.\build.bat "C:\MIB dump\MIBHMI.jxe" "C:\MIB dump\libext.google.gal.receiver.so" "C:\AA build"
```

Run the PowerShell script directly to skip the final pause for a keypress.

```powershell
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 "C:\MIB dump\MIBHMI.jxe" "C:\MIB dump\libext.google.gal.receiver.so"
```

`ExecutionPolicy Bypass` applies only to that PowerShell process. The saved execution
policy stays unchanged. A failed build returns exit code 1. Files in `dist` may be left
over from an earlier build. Use them only after the current run reports success.

As with `build.sh`, the launcher caches the JXE conversion using the input's SHA-256
hash. Both launchers use `jar/lib/MIBHMI.jar` and `jar/lib/.MIBHMI.jxe.sha256`.
The first build downloads the Docker images and toolchain. You can set `JXE2JAR_IMAGE`
in the environment as on Linux or macOS. Installation on the unit still uses the toolbox.

## Windows port and changes

The port is based on Windows build commit `6f5fc56dca27d1980fcacbaa9adc071cee24558f`.

- `build.bat` was carried over unchanged with Windows line endings (CRLF).
- `build.ps1` extends the original CRLF check for `docker/entrypoint.sh` to
  `jar/build.sh` and `shim/build.sh`. The error message names the affected file.
- `.gitattributes` retains the four original rules and adds LF for `*.ps1`.
- `.gitignore` adds `output/`. The port omits the original rules for unused temporary
  directories under the old project name, internal research, CarPlay tools and `.venv/`.
- `README.md` integrates the Windows instructions into the existing test branch
  documentation, shows paths with spaces and explains the role of WSL 2.
- `docs/WINDOWS_BUILD.md` adds this guide and list of changes.

The steering wheel selection commit `4e7c440f2299cfadb81d0de8d500e02c60e8c894` was
separate from the Windows port. The Windows changes left Java and shim sources,
`Config.java`, `build.sh`, the Dockerfile and toolbox files unchanged.

## Checks performed during the port

- PowerShell syntax checks and 13 workflow tests passed on Linux with PowerShell 7.4.6
  and a simulated Docker command. Coverage included the first build, cache reuse, paths
  with spaces and square brackets, reversed inputs, an already staged GAL file, missing
  input, Docker failure, the wrong container mode, conversion failure, missing conversion
  output, image and compilation failures, and CRLF in each of the three shell scripts.
  Successful cases also checked the outputs and the hash cache shared with `build.sh`.
- A real JAR build against the supplied HMI passed, as did the existing text, scrolling,
  progress and navigation mapping tests.
- A clean rebuild of the entire Docker toolchain image in the cloud could not finish
  because DNS resolution for the Ubuntu package servers failed.
- Windows PowerShell 5.1, the Windows file dialogs, drag and drop and Docker Desktop
  still need testing on Windows. The simulated workflows do not cover the Windows UI.
