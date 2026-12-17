# AAtoKombi — Android Auto navigation on the MIB2 STD2 instrument cluster

> [!CAUTION]
> **UNTESTED ON MIB HARDWARE — BOOT LOOP RISK ON ALL FIRMWARE VERSIONS**
>
> **Do not install or try this branch on a unit unless you have a verified way to recover it.**
> A startup failure can make the toolbox inaccessible. Keep the original files off the unit
> and verify that you can restore them even if the HMI and toolbox menu never open.
> A successful PC build and screenshots from earlier versions cannot establish that this branch will boot.
>
> [Check your firmware profile and the limits of testing](docs/FIRMWARE.md)

Original project by: [**kkrvch**](https://github.com/kkrvch/mib-std2-kombibridge)

---

Show Android Auto turn-by-turn navigation (and player info) on the
instrument cluster of a **VW MIB2 STD2 / MST2** unit (TechniSat / Preh).

> [!IMPORTANT]
> Most programming and potential future changes are carried out with **AI assistance**.
> As a result, updates may be limited and should not be assumed to be thoroughly tested.
> **Use this project entirely at your own risk.**

<p align="center">
  <img src="docs/img/cluster-nav-amundsen.jpg" alt="Android Auto turn-by-turn in the real Navigation menu on a nav-capable (Amundsen) MIB2 STD2 cluster" width="640">
  <br>
  <em>MIB2 <strong>with</strong> navigation (Amundsen): AA guidance driving the cluster's real Navigation menu.</em>
</p>

This test branch is based on `main` and targets both **MQB** (`mqbab2`) and **PQ** (`mqbpq`).
The [firmware profile](#firmware-compatibility) and vehicle configuration determine where
turn-by-turn directions appear. P0253T now has an experimental **native arrow** adapter.
It has passed host tests only. The photos show earlier development builds.

## ☕ Support this project

Kombibridge is a free hobby project, maintained in my spare time.

⭐ Starring this repository is already a great way to show your support and is more than enough!

❤️ If you'd still like to support the project financially (Keep in mind, I didn’t write much), feel free to reach out to me directly, and I'll share the available options.

## Demo

<p align="center">
  <img src="docs/img/cluster-nav.jpg" alt="Android Auto turn-by-turn in the media widget on a non-nav (Bolero) MIB2 STD2 cluster" width="640">
  <br>
  <em>On a unit <strong>without</strong> navigation (Bolero): AA turn-by-turn injected into the cluster's media now-playing widget.</em>
</p>

<p align="center">
  <img src="docs/img/cluster-media.jpg" alt="Android Auto now-playing track with an ASCII progress bar (media mode) on a MIB2 STD2 instrument cluster" width="640">
  <br>
  <em><strong>Media mode:</strong> the real now-playing track (artist / album / title) with an ASCII progress
  bar (<code>SHOW_MEDIA_PROGRESS</code>, off by default), shown when no route guidance is active.</em>
</p>

### SEAT Virtual Cluster (Digital Cockpit)

<p align="center">
  <img src="docs/img/cluster-nav-seat-maneuver.jpg" alt="Android Auto turn-by-turn maneuver (arrow + street) on a SEAT Digital Cockpit / Virtual Cluster" width="410">
  <img src="docs/img/cluster-media-seat.jpg" alt="Kombibridge now-playing track on a SEAT Digital Cockpit while the car's native navigation runs on the cluster and Android Auto navigation is off" width="410">
  <br>
  <em>SEAT with the full <strong>Digital Cockpit</strong> (Virtual Cluster). <strong>Left:</strong> Android Auto
  turn-by-turn on the cluster during AA guidance. <strong>Right:</strong> with AA navigation off and the car's
  own (native) navigation active, Kombibridge shows the now-playing track on the cluster.</em>
</p>

<p align="center">
  <img src="docs/img/cluster-cover-seat.jpg" alt="Android Auto album cover art on a SEAT Digital Cockpit / colour Virtual Cluster, with the now-playing track and ASCII progress bar" width="640">
  <br>
  <em><strong>Cover art</strong> (<code>SHOW_COVER_ART</code>, AID / colour Virtual Cockpit only): the Android Auto
  album cover pushed to the cluster alongside the now-playing track and the
  <code>SHOW_MEDIA_PROGRESS</code> bar. Both switches are off by default.</em>
</p>

### VW MQB analogue cluster (mono centre display)
BETTER PICTURES SOON

<p align="center">
  <img src="docs/img/cluster-nav-vw-mono.jpg" alt="Android Auto turn-by-turn maneuver arrow (arrow + street) in the small monochrome centre display" width="410">
  <img src="docs/img/cluster-media-vw-mono.jpg" alt="Kombibridge now-playing track (artist / album / title / progress bar) in the small monochrome centre display" width="410">
  <br>
  <em>The cluster (small monochrome centre display between analogue gauges (MFD/MFA)),
  with both output paths working independently.
  <strong>Left:</strong> Android Auto turn-by-turn maneuver via the navigation path.
  <strong>Right:</strong> the real now-playing track (artist / album / title progress bar) via the media path.</em>
</p>

### Older PQ cluster (color centre display)

<p align="center">
  <img src="docs/img/cluster-nav-pq.jpg" alt="Android Auto turn-by-turn maneuver arrow in the small color centre display of an older PQ MIB2 STD2 cluster" width="410">
  <img src="docs/img/cluster-media-pq.jpg" alt="Kombibridge now-playing track (artist / album / title) in the small color centre display of an older PQ MIB2 STD2 cluster" width="410">
  <br>
  <em>The older <strong>PQ</strong> cluster (small color centre display between analogue gauges (MFD/MFA)),
  with both output paths working independently.
  <strong>Left:</strong> Android Auto turn-by-turn maneuver via the navigation path.
  <strong>Right:</strong> the real now-playing track (artist / album / title) via the media path.</em>
</p>

---

## How it works

```
 Android Auto (phone)
      │  turn-by-turn + now-playing live inside Google's libext.google.gal.receiver.so,
      │  but the stock SAL never registers those endpoints
      ▼
 ┌─ shim/ ── patched libgal ────────────────────────────────┐
 │ registers Google's Navigation + MediaPlaybackStatus      │
 │ endpoints itself and asks the phone for AA protocol 1.7; │
 │ writes the maneuver, road, distance, lane guidance and   │
 │ destination distance + ETA to /dev/shmem/aa_nav, and the │
 │ now-playing track to /dev/shmem/aa_media                 │
 └──────────────────────────────────────────────────────────┘
      ▼
 ┌─ jar/ ── HMI Java mod (-Xbootclasspath/p) ───────────────┐
 │ Reads the shmem files and selects the output.            │
 │ standard / legacy / native02 with navigation available   │
 │    -> Navigation menu via navsd                          │
 │ media profile or no native navigation                    │
 │    -> Media widget via audiosd                           │
 └──────────────────────────────────────────────────────────┘
      ▼
 Instrument cluster shows the live maneuver / track
```

Two firmware facts make this possible — the AA nav/media data is present in the GAL library but
never registered by the stock SAL, and the cluster's media widget is drawable while its nav slot
stays gated on a non-nav unit. Full write-up with the binary evidence:
**[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)**; the nav-capable path:
**[`docs/NAVIGATION_VIA_NAVSD.md`](docs/NAVIGATION_VIA_NAVSD.md)**.

---

## Repository layout

```
jar/      HMI Java mod  → builds AAtoKombi.jar
  src/        our sources (incl. faithful shadows of several stock classes: the audio + AA targets
              and the navsd nav functions)
  compat/     build-time factory generator and adapters for earlier HMI versions
  build.sh    one-command build (javac + jar)
  lib/        ← MIBHMI.jar (staged here by build.sh from the MIBHMI.jxe)

shim/     native libgal patch → builds the patched .so   (files + RE specs: shim/README.md)
  build.sh    compile + link + inject
  lib/        ← put unit's libext.google.gal.receiver.so here

docs/     ARCHITECTURE.md          — the design + notes
          NAVIGATION_VIA_NAVSD.md  — the nav-capable (navsd Navigation-menu) output path

build.sh          one-button build of BOTH artifacts from the toolbox dumps (all in Docker)
build.bat         Windows launcher for build.ps1 (Docker Desktop with Linux containers)
docker/           the build toolchain image (JDK 8 + clang + lld + pyelftools)
tools/            optional firmware-extraction / shadow-verification helpers
```

The on-device **deployment** (SD card, Green Engineering Menu, activate/deactivate scripts)
lives in a separate toolbox repository —
https://github.com/MrGame11/mib-std2-pq-zr-toolbox_AAtoKombi — this repo
only builds the two artifacts.

---

## Firmware compatibility

The default `HMI_PROFILE=auto` selects a build from your own HMI interfaces.
See [Firmware profiles and test evidence](docs/FIRMWARE.md) for
[issue #1](https://github.com/MrGame11/mib-std2-AAtoKombi/issues/1), build overrides and recovery checks.

| Profile | Scope | Validation for this change |
| --- | --- | --- |
| `standard` | Existing 04xx integration for MQB and PQ | Built and host-tested on a compatible reference |
| `legacy` | Experimental 03xx support with stock AA target, audio and compatible native navigation | P0369T ARM excerpt and simulated HMI differences only |
| `native02` | Experimental 02xx integration for native arrows on compatible MQB and PQ clusters, with a media fallback | Built with P0253T files and tested against firmware API stubs |
| `media` | Earlier DSI with AA navigation and tracks in the media widget only | Explicit selection and automatic fallback tested with P0253T inputs |

All three compatibility profiles leave the original AA target in place and disable AA cover art.
The scrolling, steering wheel and cancellation experiments remain on separate branches.
The native menu shows turn instructions using the cluster's own symbols. The mod does
not mirror a phone map. Without a usable navigation channel, directions use the media widget.

On P0253T, `auto` checks the early NavSD layout on both stacks. The new
[`native02` adapter](docs/NAVIGATION_VIA_NAVSD.md#early-navsd-on-p0253t) feeds the
firmware's own maneuver, distance, street and trip functions. MQB also has a lane row.
This requires a navigation-equipped MIB and a cluster that already supports native
guidance. Use `HMI_PROFILE=media` to keep AA directions in the media widget on this firmware.
See [What to provide for a firmware check](docs/FIRMWARE.md#what-to-provide-for-a-firmware-check)
before sharing any files.

## Patch the unit (step by step)

You build the two artifacts **against the exact files from your own unit**, then deploy them back
with the toolbox. The original development firmware was **`MST2_EU_SK_ZR_P0480T`**.
The build requires compatible Java interfaces and a recognised GAL layout.

> For a pure **FTP + Telnet** install/build/rollback flow, follow
> [`docs/INSTALL_FTP_TELNET.md`](docs/INSTALL_FTP_TELNET.md) instead (Still requires toolbox to enable FTP/Telnet).

### 0. Prerequisites (once)
- **The deployment toolbox** — Install the [**Modified Toolbox**](https://github.com/MrGame11/mib-std2-pq-zr-toolbox_AAtoKombi) and make sure it is properly configured for your unit.
  **Already have the [MIB STD2 Toolbox](https://github.com/olli991/mib-std2-pq-zr-toolbox) installed?** No need to fully wipe and reinstall! Simply use the built-in **Update** function to upload and install the [**modified Toolbox version**](https://github.com/MrGame11/mib-std2-pq-zr-toolbox_AAtoKombi).
- **Docker** — the whole build runs in containers (jxe2jar + the JDK 8 / clang / lld / pyelftools
  toolchain), so nothing else needs installing.

### 1. Pull the two files off the unit (with the toolbox)
Use the toolbox's **"Dump files"** menu item to copy these from the unit to your computer:
- **`MIBHMI.jxe`** — the HMI executable (from `/tsd/hmi/ifs/`). `build.sh` turns it into the HMI
  compile classpath (`MIBHMI.jar`) for you, inside Docker.
- **`libext.google.gal.receiver.so`** — the stock GAL library (from `/tsd/lib/sal/gal/`). This is
  the file we patch, so it **must be the copy from the unit** (different firmware builds differ —
  that's exactly what the shim's auto-resolve handles).

> Keep off-unit backups of the original files, including `runHMI.sh` and
> `libext.google.gal.receiver.so`. Verify that you can restore them without the HMI.

### 2. Build both artifacts

On Windows, start [`build.bat`](docs/WINDOWS_BUILD.md) with Docker Desktop running.
On Linux or macOS, use the following command.

```sh
./build.sh /path/to/your/MIBHMI.jxe /path/to/your/libext.google.gal.receiver.so
# -> dist/AAtoKombi.jar                  (the HMI mod)
# -> dist/libext.google.gal.receiver.so  (the patched libgal)
```
Everything runs in Docker: it converts the `.jxe` to a jar, builds the toolchain image (cached
after the first run), compiles both artifacts inside the container with the repo bind-mounted, and
drops the two deployables in `dist/`. The build resolves addresses from the supplied library and compiles against your
`MIBHMI.jar`. Review the reported profile and effective settings. A failed build can leave
older files in `dist/`. Only use the two outputs of the same successful run.
Both launchers also save `00-AAtoKombi-UNTESTED.txt` alongside them. This is a PC warning
for the tester. Leave it on the PC.

### 3. Deploy both artifacts back to the unit (with the toolbox)

> [!CAUTION]
> **STOP BEFORE INSTALLING. This branch is untested on every MIB version.**
> **Do not enable it without a verified way to recover from a boot loop.**
> The external toolbox may start installation immediately. Do not expect another warning on the MIB.

Put the two `dist/` outputs onto the toolbox SD card, then run the toolbox's Enable step:
- copy `dist/AAtoKombi.jar` to the SD `custom/java/` folder,
- copy `dist/libext.google.gal.receiver.so` to the SD `custom/sal/` folder.

The Enable step then installs the jar onto the HMI `-Xbootclasspath/p` (in `runHMI.sh`) and swaps in
the patched libgal (keeping a backup of the original).

If the toolbox remains accessible, its Disable action removes the jar from the bootclasspath
and restores the original library. A boot loop may prevent you from reaching that menu.

### 4. Verify on the unit
- Start AA navigation and check the Navigation menu on a suitably configured `standard`,
  `legacy` or `native02` unit. Check the media tab for `media` builds and units without native navigation.
  End the route and confirm that the cluster follows factory navigation again.
  With no route active, play music and check the title and artist.
- If something's off, check that `/dev/shmem/aa_nav` and `/dev/shmem/aa_media` exist and advance
  while the phone is connected (the patched libgal writes them) and the `MIBLogger` output for
  `AANavReader` / `ShmemMediaReader` lines.

### Options
Edit `jar/src/de/aatokombi/Config.java` and rebuild. Check the effective switches printed
by the build for the selected firmware profile.

- `SHOW_NAV` — show AA turn-by-turn instructions on the selected output. Default on.
- `SHOW_MEDIA` — show the real now-playing track in the media widget when not navigating. Default on.
- `SHOW_MEDIA_PROGRESS` — add an ASCII playback progress bar to the now-playing track. Default off.
- `SHOW_COVER_ART` — push the AA album cover to the cluster (AID / colour Virtual Cockpit).
  Requires `standard` and `SHOW_MEDIA`. Default off.
- `SUPPRESS_NAV_ACTIVE_PLACEHOLDER` — hide the stock *"Navigation on the mobile device is active"*
  cluster placeholder. Default on in `standard` and `legacy`. In `native02` it applies only
  during native AA guidance on MQB. Disabled in `media`.
- `LOG_LEVEL` — log verbosity (`TRACE` … `SILENT`).

Deeper build notes: [`docs/`](docs/) and [`shim/README.md`](shim/README.md).

---

## Credits
Kombibridge is a port of **[adi961/mib2-android-auto-vc](https://github.com/adi961/mib2-android-auto-vc)**
(Android Auto navigation on the cluster for MIB2 **High** / MHI2) to MIB2 **STD2** / MST2. The HMI
side — the AA target handling, the navigation handler, and the `de.adi961.miblogger` logger — comes
from that project. adi961's mod in turn builds on the LSD/bootclasspath work of
[grajen3](https://github.com/grajen3/mib2-lsd-patching) and
[andrewleech](https://github.com/andrewleech). The STD2 shim and the media-widget approach are new
here.

---

## License

[![License: CC BY-NC 4.0](https://img.shields.io/badge/License-CC_BY--NC_4.0-lightgrey.svg)](https://creativecommons.org/licenses/by-nc/4.0/)
  
