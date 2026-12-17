# AAtoKombi firmware profiles

> [!CAUTION]
> **UNTESTED ON MIB HARDWARE — BOOT LOOP RISK ON ALL FIRMWARE VERSIONS**
>
> **Do not try this branch on a unit without a verified way to recover it.**
> Keep the original files off the unit. Make sure you can restore them even if
> the HMI and the toolbox menu never open. This includes 04xx and the `standard` profile.

[Issue #1](https://github.com/MrGame11/mib-std2-AAtoKombi/issues/1) reports two independent
build problems on older MST2 units. The HMI exposes different Java interfaces, and the
ARM compiler generates different instructions for the Android Auto (AA) version request.
The build inspects the HMI and the GAL receiver library separately. The firmware train
alone cannot establish compatibility.

## What works and what remains unverified

| Input | HMI profile | AA directions on MQB and PQ | Evidence |
| --- | --- | --- | --- |
| Local 04xx-compatible reference | `standard` | Native Navigation page on suitably equipped and coded vehicles, media widget otherwise | Build and host tests passed. With the same compiled shim, the patched GAL library is byte-for-byte identical to the previous injector's output. |
| `MST2_EU_SK_ZR_P0369T`, 5Q0035864B H30 | `legacy` expected | Native page if the navigation APIs match and the vehicle supports it, media widget otherwise | Experimental. The ARM excerpt from the issue was emulated. Java fallback was tested with a newer HMI from which selected APIs were removed. The original P0369T JXE and complete GAL library were unavailable. |
| `MST2_EU_SK_ZR_P0253T`, 5Q0035864A | `native02` | Native arrows, street, distance and remaining trip details on compatible clusters. MQB also has lane guidance. Media fallback available. | Experimental. Built with the [reported JXE, JAR and GAL](https://github.com/MrGame11/mib-std2-AAtoKombi/issues/1#issuecomment-7311558653). Host tests exercise both adapters with simulated stock functions. |
| Early DSI with an unrecognized NavSD layout or an explicit media-only build | `media` | AA track and guidance in the media widget. The Navigation page stays under firmware control. | Tested with an explicit selection on P0253T and simulated layout changes. The early audio and GAL checks must still pass. |

None of these changes has run on a bench unit or in a car. Other 02xx, 03xx and 04xx
builds may differ. Loading in QNX/J9 and actual cluster output still require hardware
testing. The work requires no firmware upgrade for the Canton-equipped car in the issue.
The audio system itself remains untested.

## What to provide for a firmware check

**No installation is needed to collect the build inputs.** We already have the P0253T
pair from the issue. For P0369T or another unexamined build, the most useful inputs are
the following two original files from **one unit running one software version**.

| File | Location on the unit | What it establishes |
| --- | --- | --- |
| `MIBHMI.jxe` | `/tsd/hmi/ifs/MIBHMI.jxe` | The most important input for native arrows. It contains the HMI classes for navigation, cluster configuration, BAP stages and message formats. The build converts it to `MIBHMI.jar`. |
| `libext.google.gal.receiver.so` | `/tsd/lib/sal/gal/libext.google.gal.receiver.so` | The original AA receiver. Needed to check the protocol request, endpoint tables and the complete library build for this exact firmware. |

In the [modified toolbox](https://github.com/MrGame11/mib-std2-pq-zr-toolbox_AAtoKombi)
use **Customisation → Navi → Dump files (stock libgal + HMI, for building)**.
Look in `dump/<train>/<serial>/hmi/` and `dump/<train>/<serial>/gal/` on the SD card.
Use the dump function only. The Enable action installs the mod.

- If the toolbox gives you `tsd.mibstd2.hmi.ifs`, extract just the JXE locally with
  `python3 tools/unpack-ifs.py /path/to/tsd.mibstd2.hmi.ifs`. A converted `MIBHMI.jar`
  from that same JXE is enough for an initial Java API review. The full build uses the JXE.
- If AAtoKombi is already installed, the live GAL file may be patched. The toolbox prefers
  `libext.google.gal.receiver.so.aatokombi.bak` when present. Verify that the backup is
  the original for the current firmware. Do not mix versions.
- Include the exact software train, MIB part number and hardware revision, vehicle and
  model year, cluster type (MQB or PQ if known), and whether **factory navigation already
  shows arrows on the cluster's Navigation page**. A cropped photo of stock guidance is
  useful. An installed factory navigation system alone does not confirm cluster support.
- For a failed PC build, include the selected profile, the full console output and
  `jar/build/standard.log` if present. A build log alone cannot replace the original
  classes when investigating a new firmware interface.
- Share firmware privately only if you have permission to do so. Keep binaries out of
  public issues and Git. Remove serial numbers, VINs, addresses and route details from
  reports, paths, photos and logs. A complete device backup is unnecessary.

## Where the directions appear

On the **Navigation page**, the cluster draws its own arrows from data such as the
maneuver type, direction and distance. On the **Media page**, the mod uses the title and
artist rows for turn instructions. Both are in the instrument cluster. Neither path
mirrors the phone's map.

Native arrows depend on three things.

1. The phone must send navigation data. The GAL receiver requests AA protocol 1.7 for both paths.
2. The HMI needs compatible BAP navigation functions (`navsd`, function group 50).
   The `standard` and `legacy` builds supply these functions. The `native02` adapter
   supplies AA data to the unit's own functions.
3. The vehicle must support navigation and the cluster must subscribe to the navigation data.
   On `standard` and `legacy`, `ClusterCaps` checks the MQB navigation setting and
   `NavOutput` checks for the PQ `ManeuverDescriptor` stage. On `native02`, both stacks
   require the early navigation setting and initialized navigation stages. The reader
   chooses the media widget when these checks fail. It cannot tell if the cluster
   silently ignores a message.

MQB has a separate lane function and separate values for remaining time and destination
distance. PQ combines those two destination values and has no separate AA lane row on
the native page. The phone, app and cluster determine which details are visible.
See [Navigation via navsd](NAVIGATION_VIA_NAVSD.md) for individual functions.

### How P0253T gets native arrows

Both stock P0253T `NavSDBindingFactoryAll` classes create a `ManeuverDescriptor` for
their respective stack. The stock MQB message exposes a maneuver property and PQ
uses a maneuver array. A [compile-only check](../tests/diagnostics/NativeArrowFields.java)
can write `mainElement` and `direction` in both message formats. It generated identical
bytecode against the P0253T and 04xx reference JARs.

The surrounding services differ. The P0253T MQB class extends `ManeuverDescriptorStage`.
The 04xx implementation uses `Function`, `NavigationService` and a listener. P0253T lacks
those APIs and the expected `APIFactory` and `ConfigurationService` in the newer MQB packages.
On PQ, the older stage lacks the named getters used by this branch, including
`getDirection()` and `getMainElement()`. The complete maneuver implementations compile
against the 04xx reference and fail against P0253T.

The [early NavSD adapter](NAVIGATION_VIA_NAVSD.md#early-navsd-on-p0253t) uses
`BAPStageContext`, the interface through which those original functions read values.
It supplies a temporary maneuver, street, next distance, destination and remaining
time. MQB also receives lanes and symbol mode. Requests travel through the unit's BAP
dispatcher. The original objects retain control of the message format, listeners,
timers and PQ array requests. No converted firmware method body ships in the mod.

On both P0253T stacks the original controller checks feature **281** before selecting
the regional no-navigation factory. The adapter checks this setting even on EU cars,
where the normal factory alone gives no proof of navigation support. It also checks
the active audio stack, the dispatcher and every required stage. The `media` profile
remains available if the cluster does not display native directions.

The shared reader now clears the last output it used when the route ends or the
output changes. A delayed NavSD start or a lost adapter can move an existing 02xx
frame between outputs without waiting for another turn. Replaying a frame cannot
reset its timeout. Remaining-time rounding uses a wider intermediate to keep large
positive durations within the existing 99 h 59 min limit.

## Building

Use **both originals from the same unit and software version**. Replace the sample paths.

```sh
./build.sh /path/to/MIBHMI.jxe /path/to/libext.google.gal.receiver.so
```

`HMI_PROFILE=auto` is the default. The build reports the profile, effective settings
and GAL patch locations. After success, check `jar/build/profile` and `jar/build/Config.java`.
The source file `jar/src/de/aatokombi/Config.java` stays unchanged. After a failed build,
do not use any files left in `dist/`.

For diagnostics, force a profile. `standard` reports the original compiler errors without
retrying. `legacy` requires matching named services. `native02` rejects unmatched early
NavSD layouts. `media` skips the navigation adapters and requires the earlier audio
accessors. ELF and factory checks still apply.

```sh
HMI_PROFILE=standard ./build.sh /path/to/MIBHMI.jxe /path/to/libext.google.gal.receiver.so
HMI_PROFILE=legacy ./build.sh /path/to/MIBHMI.jxe /path/to/libext.google.gal.receiver.so
HMI_PROFILE=native02 ./build.sh /path/to/MIBHMI.jxe /path/to/libext.google.gal.receiver.so
HMI_PROFILE=media ./build.sh /path/to/MIBHMI.jxe /path/to/libext.google.gal.receiver.so
```

The Docker image uses `eclipse-temurin:8-jdk-jammy` and invokes the individual scripts
with `sh`. On Windows, use [`build.bat` or `build.ps1`](WINDOWS_BUILD.md). Both launchers
pass `HMI_PROFILE` to Docker and print the effective configuration.

`build.sh` and `build.ps1` display the [recovery warning](../WARNING-UNTESTED.txt)
before starting and again after a successful build. They save it as
`00-AAtoKombi-UNTESTED.txt` alongside the two outputs for the tester to read on the PC.
The separate toolbox controls activation on the MIB and may begin installing without
another warning.

## Comparison with the proposal in issue #1

### Version request

`Controller::sendVersionRequest` constructs six bytes in network order. The sequence
`00 01 00 01 00 07` requests message 1 and AA version 1.7. AAtoKombi uses the 1.7
`NavigationState` messages. If the session negotiates an older version, the current
parser receives no usable AA guidance.

- **04xx reference.** A dedicated `MOV` supplies the final byte, written directly to
  `[r0,#5]`. The patch still changes just that immediate.
- **P0369T excerpt.** After `ADD r1,r0,#4`, `r1` points to the last field.
  `STRB r3,[r1,#1]` writes the last byte. The same zero in `r3` supplies other
  bytes, so changing the original zero would corrupt the message header.
- **Issue proposal.** Replace the `ADD` at `+0x2c` with `MOV r1,#7` and the store at
  `+0x48` with `STRB r1,[r0,#5]`. This writes the desired byte in the excerpt but
  leaves a number in `r1`. The excerpt does not show whether every subsequent path
  can tolerate that change. A different instruction order or a direct store needs
  separate handling.
- **This branch.** The injector tracks constants and pointers relative to the result
  of `operator new[](6)`. It must account for exactly one write to each of the six
  bytes. For the shared-zero case it replaces the last two adjacent byte stores with
  `MOV r3,#0x700` and `STRH r3,[r0,#4]`. On little-endian ARM the aligned halfword
  writes `00 07`, preserving `r1` and the flags. The next unconditional `LDRB` must
  overwrite the temporary register without using it as an address. The injector
  derives the register number from the instructions.

The injector [`shim/inject.py`](../shim/inject.py) confines the analysis to one ARM32 function symbol.
It checks the file range, the call through the PLT entry for `_Znaj` and the instruction
sequence. Unexpected register use, branches, duplicate stores or truncated sequences
stop the build. The search needs no fixed function addresses.

It also checks the two 40-byte virtual function tables for `NavigationStatusEndpoint`
and `MediaPlaybackStatusEndpoint`, including the `routeMessage` entry at `+0x1c`.
It maps the address of the dynamic relocations through `PT_LOAD`. The extra program
header can occupy the GNU build ID area or unused space. Other overlapping sections
are rejected. The initialization and shutdown call sites are still located automatically.
These checks cover only part of the C++ layout. The receiver, callbacks, timers and
session transitions still need testing on hardware.

### Java and BAP

The issue describes changes to `AndroidAutoTarget`, `CurrentStationInfo` and
`MfaViewKeys`, a stub for the key panel instance lookup and `MFA_UP_DOWN_SWITCH=false`.
It contains no complete Java diff. The P0253T compiler log also reports missing ExBox
and DSI interfaces and renamed BAP accessors. Disabling a feature can still leave
references that the compiler must resolve.

1. With `DSIAndroidAuto` and no `DSIAndroidAuto2`, `auto` first checks `native02`.
   If a factory, feature flag, stage or required data key fails the compatibility
   checks on either stack, it selects `media`. Generated NavSD sources stay separate,
   so a partial adapter cannot enter that JAR. Tool and Java compilation errors still
   stop the build. With the newer DSI, `auto` compiles the full classes first. It retries with
   `legacy` only for recognized JDK 8 diagnostics in classes that profile replaces.
   The first attempt's diagnostics remain in `jar/build/standard.log`. Other errors
   stop the build.
2. `standard` keeps the existing Android Auto, audio and navigation classes.
   `StationDisplay` holds the text and active audio stage for each BAP stack.
   `AANavReader` delegates output selection and navigation updates to `NavOutput`.
   `ShmemMediaReader.CoverArt` passes covers to the full AA target.
3. `legacy`, `native02` and `media` use the firmware's AA target, `CurrentStationInfo` and
   `CurrentStationHandle`. [`jar/compat/GenerateFactories.java`](../jar/compat/GenerateFactories.java)
   uses JDK 8's ASM to inspect the simple factory methods in each stack's
   `AudioSDBindingFactoryAll` and generate Java source for its bindings. Only
   `createNewCurrentStationInfoStage` creates the new `AAStationInfo` subclass.
   The checked inputs have 38 MQB and 18 PQ bindings. The tool rejects complex or
   ambiguous factories. The mod JAR excludes the generator and converted JXE method bodies.
4. `AAStationInfo.init` calls the stock initializer. `LegacyReaders` starts shared
   timers for `/dev/shmem/aa_nav` and `/dev/shmem/aa_media`. If a timer fails to
   start, the next initialization can retry. `process` sends a custom status only
   for audio component 6, connection 3 (AA) and available content. Other sources
   and errors go to the original method. `uninitialize` detaches the active instance.
   Unit-specific factory overrides, event ordering and firmware handling of status
   messages need hardware validation.
5. `legacy` uses named MQB services and PQ accessors. `native02` and `media` identify renamed
   protected methods by data pool keys 1470 and 2910004 and by the return types of
   the status and delegate methods. The generator accounts for the byte order of
   large JXE constants and calls the original methods on the unit. Ambiguity stops
   generation.

| Feature | `standard` | `legacy` | `native02` | `media` |
| --- | --- | --- | --- | --- |
| Track and guidance in the media widget | Yes | Yes | Yes | Only AA output path |
| AA arrows on the native Navigation page | Requires coding and equipment | Also requires compatible services | Requires compatible early NavSD and coding | Disabled |
| Native street, maneuver distance, remaining distance and time | MQB and PQ | MQB and PQ | MQB and PQ | Disabled |
| Native lane guidance | MQB | MQB | MQB | Disabled |
| AA album art | Configurable | Disabled | Disabled | Disabled |
| Suppress the stock active-navigation placeholder | Configurable | Configurable | MQB during native AA guidance, configurable | Disabled |
| Extra wheel controls and cancellation experiments | Separate test branches only | Disabled | Disabled | Disabled |

The table lists implemented paths. The actual display depends on the phone, app,
cluster and equipment. An approach bar can replace the numeric distance. When native
guidance is available, the media widget can continue to show the current track.

The target is Java 1.3 class files (version 47). The standard build removes the
`org/dsi/ifc/androidauto2/Constants` compile stub before packaging. The older profiles
compile without it. `NavigationHandler` keeps the two focus values 1 and 2 locally so the
shared readers' constant pools contain no references to `androidauto2`. The alternate
[media output](../jar/compat/media/NavOutput.java) avoids the newer navigation services.

## Branches

The `test/firmware-03xx-02xx` branch is based on `main` and compatibility
commit `7175b54`. The two earlier test branches supplied the Windows launchers and line
ending rules. The scrolling, wheel selection and cancellation experiments remain
separate. The table records the local branches used in the original comparison.

| Starting point | Local compatibility branch | Scope |
| --- | --- | --- |
| `main` at `1d36ae3` | `work` | Preserves the features of main. |
| `test/scrolling-live-progress` at `40e0d89` | `compat/scrolling-live-progress` | Keeps scrolling and the LIVE indicator. Only `standard` replaces `DedicatedAudioControl` for wheel selection. |
| `test/mfa-up-down-forced-media` at `a48d066` | `compat/mfa-up-down-forced-media` | Keeps scrolling and the LIVE indicator. Only `standard` includes `MfaViewKeys`, `RGActDeact` and `NativeNavigationFocus`. The original default for `TEST_FORCE_MEDIA_NAVIGATION` is `false`. |

The MFA branch includes the scrolling changes from the first test branch. Both were
ported separately. In the MFA port an optional callback separates cancellation polling
from the reader. The compatibility profiles omit key interception, experimental cancellation
and their diagnostics. `standard` retains each branch's original defaults. The `native02`
adapter belongs to the firmware branch only.

## Host tests and reproduction

### Optional native arrow field check

With a converted `MIBHMI.jar` and JDK 8, run the following from the repository root.
This compiles only the assignments to the MQB and PQ message fields. It runs no
firmware code, sends nothing to the cluster and is excluded from the deployable JAR.
A successful compile leaves service integration and on-device rendering unverified.

```sh
mkdir -p jar/build/arrow-check
javac -source 1.3 -target 1.3 -nowarn -cp jar/lib/MIBHMI.jar \
  -d jar/build/arrow-check tests/diagnostics/NativeArrowFields.java
```

### Build and display tests

The firmware branch was checked on Linux using `build.sh` and the command-line
`build.ps1` launcher with PowerShell 7.4 and Docker. For P0253T and the 04xx reference,
the two launchers produced matching Java class files and identical patched libraries
for each input pair. The GAL output for each pair also matched its previous build.
On the 04xx reference only `AANavReader`, `NavOutput` and MQB `StationDisplay` changed
in the compiled mod. Checks covered the warning before input validation, the repeated
warning at the end and the copy in the output directory. Windows double-click launch,
the Windows dialog and Docker Desktop on Windows remain untested.

Before the `native02` adapter, the three local compatibility branches were built with the 04xx reference, a
deliberately reduced HMI and the P0253T HMI. All nine combinations passed mapping,
packaging and display tests. Host tests use API stubs and recording BAP strings.
They cover four rows on MQB and three on PQ, track title and artist, active guidance,
clearing the display and binding the two subclasses. They check fallback after a failed
service call, detaching the active instance, the effective switches and the absence of
`androidauto2` references in the older profiles. The host never executes stock JXE methods.

The firmware branch now passes mapping, packaging and audio tests under all four
profiles. On `native02`, [Native02Test](../tests/compat/native02/Native02Test.java)
uses the generated bindings and the real reader, stage wrappers and iterators. It
substitutes recording functions, a simulated dispatcher and a test configuration.
It checks both stacks, late initialization, feature selection, queued disconnects,
symbol mode, the MQB AA placeholder, turns, roundabouts, distance inputs, lanes,
remaining travel time, rerouting, expiry, teardown and reinitialization. Two logged
`test failure` exceptions are intentional. Each simulates a failed maneuver update
and checks restoration of stock data and fallback to media. These tests do not run
the original formatters, serialize BAP traffic or evaluate the physical display.

Run the Java tests from the project root using JDK 8. Use the same `MIBHMI` path for the
build and the tests.

```sh
export MIBHMI=/absolute/path/to/MIBHMI.jar
./jar/build.sh
./tests/jar/run.sh
./tests/compat/run.sh
```

`python3 tests/compat/test_profiles.py -v` needs a JAR that supports `standard`.
It creates temporary copies, removes ExBox classes and renames newer media, DAB and
key methods. It checks automatic selection, a forced standard build, an unknown factory
and an unrelated Java error. To include P0253T, point `MIBHMI02` at the original converted
early JAR while keeping `MIBHMI` set to the standard input.

```sh
MIBHMI02=/path/to/P0253T/MIBHMI.jar python3 tests/compat/test_profiles.py -v
```

The additional tests cover automatic `native02` selection, an explicit `media` build,
an unrecognized navigation feature, a changed PQ input after successful MQB generation
and rejection of that layout when `native02` is forced. On the separate scrolling
and MFA branches, `./tests/text/run.sh` adds text tests. The relevant routing, key and
cancellation tests in `tests/jar/run.sh` run under `standard`. The MFA cancellation
diagnostics require writable `/dev/shmem` on the test host.

### Native tests

Use Python 3 with `pyelftools` and a C++ compiler with AddressSanitizer and
UndefinedBehaviorSanitizer. Installing `unicorn` also enables ARM instruction emulation.

```sh
python3 tests/shim/test_protocol.py -v
python3 tests/shim/test_libgal.py /path/to/libext.google.gal.receiver.so
CXX=g++ ./tests/shim/run.sh
```

ARM emulation covered both variants for minor values 0, 7 and 255, including
surrounding bytes, registers and flags. Library tests also alter tables, overlap a
section and change the allocation call in memory. Parser and fuzz tests ran under both
sanitizers.

| Reference | SHA-256 prefixes of HMI JAR / GAL | Observed version patch offsets | Init / shutdown |
| --- | --- | --- | --- |
| Local 04xx-compatible inputs | `76b115b12593` / `ecae1648c802` | `0x7314c`, 1.3 → 1.7 | `0x746f8` / `0x74604` |
| P0253T from the issue | `171536b9a6e7` / `1e327e8cffb7` | `0x5e64c` and `0x5e650`, 1.0 → 1.7 | `0x67890` / `0x6779c` |

All three local ports passed the Docker build with P0253T and the local 04xx reference.
The reference used a previously converted JAR from the identical JXE. Converting the
P0253T JXE (`d29a0ce4b914…`) with `jxe2jar` produced the same 14,134 paths and CRCs as
the attached JAR. The offsets document these specific inputs and may shift even between
dumps of the same version. Keep firmware, derived JARs and patched libraries out of Git.

## Hardware checks still needed

1. For P0369T, first run a complete PC build with the original JXE and GAL. Review the
   profile, diagnostics and automatic patch locations. If they differ from expectations,
   leave the unit unchanged.
2. Back up the originals and verify [recovery access](INSTALL_FTP_TELNET.md) before the
   first start. Test on a recoverable bench unit first. Keep each JAR and library pair together.
3. Compare HMI startup, radio, Bluetooth, factory navigation and audio before and after
   an AA session. Check `/dev/shmem/aa_nav`, `/dev/shmem/aa_media` and
   `/dev/shmem/aatokombi.log` during the session. Test changing tracks, starting a route,
   rerouting, ending guidance, disconnecting and reconnecting.
4. Check MQB and PQ separately. On a properly configured unit, check native navigation
   under `standard`, `legacy` and `native02`. For P0253T, verify factory arrows before AA,
   then check a left turn, a right turn, a roundabout, the approach display and the
   return to factory guidance after disconnect. Check the MQB placeholder and lanes
   separately from PQ array updates. Under `media`, check the media widget and confirm
   factory navigation still works. If startup or display problems occur, disable the
   mod and restore the originals using the recovery method verified beforehand.
