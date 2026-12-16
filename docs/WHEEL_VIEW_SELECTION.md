# Selecting music or navigation with the steering wheel controls

**Reference for the first test branch `test/scrolling-live-progress` as of `40e0d89`.**
The second branch removed the BAP NEXT/PREVIOUS switching described here. See
[the direct up/down key test](TEST_MFA_UP_DOWN.md) for its input path and settings,
and [the AA cancellation test](TEST_NAV_CANCEL.md) for the later experiment.
The lack of cancellation forwarding described below applies to the first branch and main.

The first test branch incorporates commit `4e7c440f2299cfadb81d0de8d500e02c60e8c894`
alongside the existing scrolling and LIVE features. It affects the **MQB path
with Android Auto (AA) navigation on the Media page**.

## Controls

During active AA guidance, open the Audio menu on the instrument cluster.

- BAP `DedicatedAudioControl` NEXT (`controlType=1`) selects music.
- PREVIOUS (`controlType=2`) selects navigation.
- Repeating the same direction keeps the current view.
- New guidance starts in the navigation view. Rerouting and new maneuvers preserve the
  selection. Ending the route, disconnecting or starting a new AA session resets it.

On the Golf 7 wheel layout under discussion, the intended buttons are the up and down
keys beside OK, usually down for NEXT and up for PREVIOUS. This mapping still needs
verification in the car. The code sees BAP commands from the cluster and cannot identify
the physical symbols on the keys. Separate track buttons keep their existing input path.

The feature requires `SHOW_NAV=true` and `SHOW_MEDIA=true`. AA must be both the active
phone connection and the active audio source. The system must be on and the BAP audio
action slot free. Only NEXT and PREVIOUS for the current list (`listType=0`) with a
positive step count are intercepted. The firmware handles other commands as usual.
Controls on PQ and the native navigation path stay unchanged. AID uses the feature
when routed through the MQB media path. Display type alone does not determine routing.

Navigation, track title scrolling and street name scrolling keep updating in the
background. Scrolling events preserve the selected view. Switching views displays
the current text window and keeps the scroll position. The stock fallback display
remains available if music metadata is missing.

## How the output path is selected

### MQB

`ClusterCaps.isNavCapable()` calls
`APIFactory.getAPIFactory().getConfigurationService().isNavigationFeatureSelected()`.
In the supplied HMI, this reads head unit feature flag **367**. A value of `true`
selects navsd and `false` selects the Media page. A successful read is cached for
the lifetime of the HMI. If the API is unavailable or throws an exception, the
reader uses the Media page for now and retries later.

This check reads the **head unit's navigation configuration**. It does not query the
cluster's resolution, color capability, AID status, part number or available navigation
symbols. The phrase “navigation-capable cluster” is shorthand here. The receiving
cluster must also support navsd and be coded for it. Changing this flag alone cannot
add native navigation or a missing cluster function.

### PQ

Once the PQ audio path initializes, `AANavReader.navCapable()` checks
`mqbpq.navsd.functions.ManeuverDescriptor.isActive()`. The stage must have registered
an instance in `init()`. Without that instance the reader selects the Media page.
The reader checks again each time it selects an output path.

## Stop guidance on the native Navigation page

The cluster firmware controls this menu and the sequence of user actions. During
AA navigation, AAtoKombi reports active guidance via `RGStatus`, so the cluster can offer
its usual stop confirmation. A user subsequently saw this menu on the Golf 7
monochrome MQB cluster running main. After confirmation the compass appeared on
the cluster while Maps continued guidance on the head unit.

The original `RGActDeact` stage (BAP function 34) handles a confirmed stop request.
In the HMI examined, `controlType=1` calls its `stopRouteGuidance()` handler, which checks
the **internal** navigation state. State 0 returns result 4. States 1 and 2 call
`NavigationService.stopRouteGuidance()`. On the first branch AAtoKombi changes the displayed
guidance state but does not forward the stop request to the phone. Seeing the menu
therefore does not establish that it can stop Google Maps or Waze. Factory navigation
keeps its existing controls.

An AA implementation would need to handle a confirmed request in `RGActDeact` during
AA guidance, forward the request to AA and wait for phone feedback before completing
the action. Setting `NavState.ACTIVE=false` alone hides the display temporarily. Guidance
continues on the phone and the next AA update would restore the display.

The available DSI interface exposes `navFocusNotification(int, boolean)` and lacks
a dedicated `stopNavigation()` method. The stock HMI already sends
`navFocusNotification(1, true)` when native guidance becomes active. Testing that
focus request with Maps, Waze and each firmware version would establish whether the
app ends guidance or simply gives up focus. Whether an additional native change to
`libgal` is needed remains open. **This port does not implement cancellation.**

## Changes and tests

- `MediaViewMode.java` and the MQB `DedicatedAudioControl.java` came unchanged from
  the referenced commit. The latter replaces the complete stock class and adds the
  selection logic in `startResult()`.
- The port includes the selection condition in MQB `CurrentStationInfo` and the three
  lifecycle calls in `AANavReader`. It preserves scrolling, UTF-8 limits and the existing
  time and LIVE formatting. Only comments changed in `Config.java`.
- Updated `ClusterCaps` comments explain the head unit feature check. The detection
  algorithm is unchanged.
- Both tests from the commit are included. The routing test also exercises real
  scrolling callbacks while music is selected and checks PQ output selection.
- `tests/host/HostHmiRunner.java` and the test runner support JDK 8. The converted
  JXE contains vendor classes suitable for compilation, but some cannot run on a
  desktop JVM, for example because abstract methods have Code attributes. The test
  loads the real mod code and creates API doubles for vendor dependencies in memory.
  Their constructors only initialize the superclass. Other concrete methods throw
  exceptions. The test does not emulate the HMI or the BAP bus. Both the original
  JAR and AAtoKombi.jar stay unchanged, and the test doubles are excluded from the build.
- The README, architecture notes and test documentation were updated and this guide added.
- The shim, `libgal`, Windows launchers and toolbox files remain unchanged.

The full JAR build against the supplied HMI passed with Java 1.3 output. The text,
scrolling, progress and navigation mapping tests passed, as did selection and routing
tests with JVM verification. The fields, signatures and supertypes of
`DedicatedAudioControl` visible in `javap -p` match the supplied stock class.
The physical buttons, display changes, switching between radio, USB and AA, and
reconnection still require in-car testing. A successful build alone cannot establish
compatibility with other firmware versions or all behavior of the ported audio logic.
