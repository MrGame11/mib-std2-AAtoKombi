# Navigation via navsd (nav-capable / Amundsen units)

> [!CAUTION]
> **This branch is untested on MIB hardware. Do not install without verified recovery.**
> Native AA navigation applies to `standard`, compatible `legacy` and experimental `native02` builds.
> The [`media` profile](FIRMWARE.md) leaves the firmware's native navigation intact.

An alternative output half for head units whose cluster **is** coded for navigation (e.g. Amundsen).
Instead of rendering the maneuver text in the media now-playing widget (see
[ARCHITECTURE.md](ARCHITECTURE.md)), it drives the real cluster **Navigation** menu through the
navsd BAP function group (LSG 50).

The input half is unchanged: the patched GAL receiver (`shim/`) writes Android Auto turn-by-turn to
`/dev/shmem/aa_nav`. This module reads that and feeds the navsd functions.

## Why a second path

On a non-nav-coded cluster the navsd group is never subscribed — the cluster effectively says "do
not send me navigation", and force-starting navsd only disturbs the phone/audio BAP. That is
Blocker 2 in [ARCHITECTURE.md](ARCHITECTURE.md), and it is why the media-widget path exists.

On a nav-capable cluster the navsd group **is** subscribed, so the maneuver can be drawn where it
belongs: arrow + distance + street, with the cluster's own approach-segment animation.

## Early NavSD on P0253T

The `native02` profile uses the existing Android Auto reader and P0253T's own BAP
functions. Several of these functions are final and their protected input methods have
short, firmware-specific names. Each still accepts a `BAPStageContext`. This interface
lets the adapter provide AA inputs to individual functions without changing the shared
navigation data or reimplementing the cluster protocol.

### Build checks

[GenerateFactories](../jar/compat/GenerateFactories.java) reads each stack's
`NavSDBindingFactoryAll` and checks the constructor and each binding. The P0253T
factories have 43 MQB and 9 PQ bindings. The generated classes wrap 9 and 5 of them,
respectively. The other methods still construct the original classes or return null.
The mod ships no replacements for the regional factories. On P0253T, `Arabic`
inherits some bindings but provides its own street stage. The resulting incomplete
set keeps AA guidance on the media path. `NarNoNavi` uses its own bindings.

The generator verifies the function IDs, property or array interfaces, base classes and
required data lookups, including the early AA flag in `InfoStates`. It checks the feature
flag tested before the controller creates `NavSDBindingFactoryNarNoNavi` on both stacks.
These checks identify the observed layout. A matching layout cannot prove that a
different firmware gives every field the same meaning.

### Data supplied during guidance

The [stage adapter](../jar/compat/native02/AANavStage.java.in) forwards initialization,
teardown, BAP requests, acknowledgements and unrelated reads to the stock objects. Each
function receives the latest complete frame when its update runs on the BAP thread.

| Function | MQB ID | PQ ID | Input or response during native AA guidance |
| --- | --- | --- | --- |
| Guidance type | 39 | — | Use symbol mode 0, including direct `SetGet` replies. The stock stage retains its requested mode. |
| Information state | 38 | — | If `SUPPRESS_NAV_ACTIVE_PLACEHOLDER` is enabled, hide only AA flag 3110002. The CarPlay flag 3010002 passes through. |
| Guidance status | 17 | 17 | Set route state 732 to active for the relevant functions. Report active even if a cached factory override would report idle. |
| Maneuver | 23 | 22 | Supply one row of list 751 with the main element, direction, level and side streets. MQB uses a property. PQ retains its array comparison, change notifications and `GetArray` responses. |
| Distance to turn | 18 | 18 | Supply meters, approach flag and percentage via list 741. The stock formatter selects units and decides when to show a bar or a number. |
| Turn street | 20 | 20 | Supply the street or rerouting notice in list 744. Clear the previous signpost. |
| Destination distance | 21 | 21 | List 749 uses unit 255 to request conversion from meters. Missing distance has a cleared validity flag on MQB and value −1 on PQ. |
| Remaining time | 22 | 21 | Set 1110059 to duration mode 0. Supply hours and minutes in 1110060. Missing duration uses −1 for both. PQ combines time and distance. |
| Lane guidance | 24 | — | List 742 carries up to six lanes selected by `AANavReader.selectLanes`. Respect the driver's setting 731 and switch off the row when no lanes arrive. |

### Activation and recovery

1. The audio stage starts the reader. [NavOutput](../jar/compat/native02/NavOutput.java)
   checks the active audio stack, feature flag 281, dispatcher availability and the
   complete set of initialized navigation functions from one factory. On EU units
   `NavSDBindingFactoryAll` can exist without navigation, so the factory alone is insufficient.
2. The reader publishes a snapshot for the active stack. The adapter requests an update
   with `processDatapoolChangeWithThreadChange`, using the stock logical control unit ID,
   function ID and update value −1. The controller resolves the current function and
   calls `process`. It retains control of actual BAP delivery, formatters and timers.
3. On stop, disconnect, session change or timeout, the reader drops the AA snapshot
   before requesting fresh stock output. A delayed request reads the current snapshot,
   so an old event cannot reintroduce a canceled route. Direct MQB mode replies check
   the current route even while the first or last update is still queued.
   Teardown clears cached inputs without issuing requests into a closing pool.
4. A dispatch or processing exception during AA guidance disables that adapter until
   reinitialization. It requests a stock refresh where possible. On the next poll the
   reader can move the same phone frame back to the media widget. It can also move an
   existing frame to native guidance after late initialization. Neither transition
   extends the stale-data timeout.

At INFO level, look for `Early NavSD selected on MQB` or `Early NavSD selected on PQ`
in the HMI log when a route starts, and `Early NavSD released` when it ends.
These messages report the reader's choice. The adapter cannot detect a cluster that
silently ignores navigation data. Verify that factory navigation already shows arrows
on the cluster. See the [firmware guide](FIRMWARE.md) for test coverage and the
explicit `media` fallback.

## Navigation functions on standard and legacy

The navsd functions are constructed by `NavSDBindingFactoryAll` via plain `new Xxx()`. Loading
faithful **shadows** of those classes ahead of the stock ones (`-Xbootclasspath/p`, the same
mechanism the rest of this project uses) makes the factory build ours instead. Each shadow is a
verbatim copy of the stock class with a small delta: while AA is guiding it fills its status from the
shared `NavState` instead of the nav engine. On a non-nav cluster it also drops the nav-service
listeners that assume a routing engine; on a nav-capable cluster it keeps them (detected at runtime,
see below) so the unit's own navigation still works when AA is inactive.

`AANavReader` polls `/dev/shmem/aa_nav` on the framework timer, maps the GAL fields to the VW
navsd constants (`ASLNavSDConstants`), writes them into `NavState`, and pokes each function
(`process(-1)` -> recompute -> BAP send). The reader starts from `AndroidAutoTarget` in
`standard` and from the audio stage via `LegacyReaders` in `legacy`. Both output paths
share this reader.

```
phone (AA) -> patched GAL (shim) -> /dev/shmem/aa_nav -> AANavReader -> NavState
                                                                              |
        ActiveRgType / RGStatus / ManeuverDescriptor / DistanceToNextManeuver / TurnToInfo
                                                                              |
                                                              cluster Navigation menu
```

## Falling back to the unit's own navigation (runtime `ClusterCaps`)

In `standard` and `legacy`, `NavOutput` chooses the path at runtime. On MQB,
`ClusterCaps.isNavCapable()` reads `ConfigurationService.isNavigationFeatureSelected()`
and caches a successful result. With PQ audio active, `NavOutput` checks whether the
PQ `ManeuverDescriptor` stage is active. The `media` build always uses the audio widget.

On a non-routing cluster (e.g. Bolero) the shadows speak only for Android Auto: when AA is inactive
they report idle and never touch the stock nav-service, so those `getNavigationService()` /
`getConfigurationService()` calls are skipped entirely — the safe default.

On a routing-capable cluster (e.g. Amundsen) the shadows register the stock nav-service listeners
and, while AA is inactive, fall back to the unit's own nav engine for the maneuver / distance /
turn-to-street / RG-status / rgtype — so the built-in navigation keeps drawing on the cluster
instead of being blanked by an idle override. When AA is guiding, `NavState.ACTIVE` takes priority.

## Native functions by cluster

The table describes the MQB functions in `standard` and `legacy`. The PQ implementation drives `RouteGuidanceStatus`,
`ManeuverDescriptor`, `DistanceToNextManeuver`, `TurnToInfo` and the combined
`DistanceTimeToDestination`. It has no separate AA lane row in the native menu.

| Function | fid | Drives | Source field |
|---|---|---|---|
| `ActiveRgType` | 39 | the gate: `rgtype = 0` (RGI_FROM_BAP_FUNCTION_MANEUVER_DESCRIPTOR) so the cluster draws our maneuver; stock `3` (MOST_MAP) waits for a map video we cannot supply | `NavState.ACTIVE` |
| `RGStatus` | 17 | route-guidance active flag | `NavState.ACTIVE` |
| `ManeuverDescriptor` | 23 | the arrow: `mainElement` + `direction` (+ a roundabout exit spoke in `sidestreets`) | GAL event + side/angle/exit number |
| `DistanceToNextManeuver` | 18 | distance to the turn + the approach-segment bargraph | GAL dist |
| `TurnToInfo` | 20 | the "turn into <street>" line | GAL road |
| `LaneGuidance` | 24 | the lane row of the junction ahead (a BAP **array**, max 6 lanes, not a property) | `NavState.lanes` |
| `DistanceToDestination` | 21 | distance to the destination | `NavState.destinationMeters` |
| `TimeToDestination` | 22 | remaining travel time (a duration, **not** an arrival clock) | `NavState.destinationSeconds` |

`ActiveRgType.rgtype = 0` is the real gate (the analogue of the property-732 path on non-nav units,
but on the correct producer).

## GAL -> VW navsd mapping

- `event` (AA NextTurnEnum) -> `mainElement` (`MAIN_ELEMENT_*`): DEPART/NAME_CHANGE/STRAIGHT ->
  FOLLOW_STREET, TURN/SLIGHT/SHARP -> TURN, UTURN -> UTURN, ON/OFF_RAMP -> EXIT_*_RAMP / EXIT_*,
  FORK -> FORK_2, MERGE -> TURN_ON_MAINROAD, ROUNDABOUT -> ROUNDABOUT_TRS_*, DESTINATION -> ARRIVED.
- `side` (AA TurnSide) + `event` -> `direction`, the arrow rotation as a 0..255 CCW angle
  (0 = straight, 64 = left, 192 = right). Note: `128` (180°/down) does **not** render on the mono
  cluster, so a u-turn is mapped to 64/192 (the UTURN glyph needs a valid side to orient).
  Roundabouts use a precise bearing derived from the real `angle` (Maps) or synthesized from the
  exit `number` (Yandex) — see `mapDirection` / `effectiveAngle` in `AANavReader`.
- `dist` (GAL DistanceMeters) -> run through the stock formatter
  (`getFixFormatter().cnvDistance2KilometersExt`) so the value + unit match what the cluster
  expects; writing raw metres displays roughly 1/10 of the real distance.

## When the maneuver appears (distance gating)

AA names the next maneuver as soon as it is next on the route, so unfiltered the cluster holds a
right-turn arrow for the five kilometres before the turn (`AANavReader.maneuverImminent`):

| `dist` / `time` to the maneuver | `mainElement` | bargraph |
|---|---|---|
| `<= MANEUVER_NEAR_METERS` **or** `<= MANEUVER_NEAR_SECONDS` | the real maneuver | on |
| further than both | `FOLLOW_STREET`, `direction = 0` | off |

Two gates because 400 m is half a minute in town but twelve seconds on a motorway; the countdown is
the phone's `time_to_step_seconds` (IPC field 8, protocol 1.7), and `0` on either field means "not
said". Only the glyph waits — street, countdown and destination keep running.

Stock does the same, which is where the shape comes from: its enum carries `FOLLOW_STREET` (11) and
`PREPARE_*` (28..31) beside the real maneuvers, and `verifiedBapBargraphSetting` enables the bargraph
only for the real ones (`{3,4,5,13..27,32..35}`) — the bargraph *is* the approach signal. The stock
thresholds are in the native nav engine (Java only forwards the DSI array in
`HsmTargetBap.dsiNavigationUpdateBapManeuverDescriptor`), so the two numbers above are ours.

## Notes / limits

- `ManeuverDescriptor.maneuver_1.sidestreets` is junction side-road **geometry**, not a label —
  never put a road name there (it draws a spurious approach road; the street name belongs in
  `TurnToInfo`). It is left empty for ordinary maneuvers. For roundabouts only, `AANavReader`
  synthesizes one EXIT-road spoke at the taken-exit bearing (`buildRingSideStreets`) so the cluster
  draws the correct exit.
- Lanes and the destination distance/time arrive only on protocol **1.7** (`NavigationState` /
  `NavigationCurrentPosition`), which the shim now advertises. The three functions above are gated
  on `NavState` rather than on `getRouteGuidanceState() == 1`: the unit's own route guidance is not
  running while AA drives, and trusting it is what kept the lane row empty the first time round.
- The travel time is the phone's *remaining seconds*, not its pre-rendered ETA string, so no
  timezone or clock-skew question arises.
- The six-lane clamp and the drop-NOT_RECOMMENDED-off-the-head rule live in
  `AANavReader.selectLanes`, shared with the non-nav media widget's text lane row — one AA frame
  must not render two different rows.
- `NavState` starts inactive; set `ACTIVE = true` (and e.g. `street`, `mainElement`, `direction`)
  for a static bench plate with no phone connected.

## Hardware observations from earlier builds

- `direction` no longer uses only coarse side buckets: the exact `angle` and the roundabout exit
  `number` from `/dev/shmem/aa_nav` now drive a precise arrow (`effectiveAngle` / `mapDirection` in
  `AANavReader`). The AA sign convention was confirmed on a drive — Maps roundabouts use the real
  `angle`; Yandex sends `angle = 0`, so the bearing is synthesized from the exit `number`.
