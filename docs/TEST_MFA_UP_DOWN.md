# Second test branch — direct up/down keys and forced media output

`test/mfa-up-down-forced-media` branched from the first test branch at `40e0d89`.
It includes scrolling, the LIVE indicator, time formatting and the Windows build.

**Current default.** This branch now includes the [cancellation test](TEST_NAV_CANCEL.md).
To support it, `TEST_FORCE_MEDIA_NAVIGATION` now defaults to **false**. For the forced
media and key test described here, set the switch to **true** on the PC and rebuild.
The previous package at `06baf80` defaulted to `true`.

## What this test does

- A direct DSI `KEY_MFW_UP` event selects the navigation view on the Media page.
- `KEY_MFW_DOWN` selects music on that page. Repeated presses in the same direction
  keep the selected view. A new route starts in the navigation view.
- `TEST_FORCE_MEDIA_NAVIGATION=true` sends Android Auto (AA) guidance to the **Media
  page** from HMI startup, even on a head unit with built-in navigation.
- This branch removes the previous `DedicatedAudioControl` replacement. BAP NEXT,
  PREVIOUS, fast-forward and rewind keep their normal behavior.

Switching requires AA to be the active audio source, an active AA connection and
ongoing AA guidance. Enable `SHOW_NAV`, `SHOW_MEDIA` and `MFA_UP_DOWN_SWITCH`. The
keys select the content AAtoKombi displays on the Media page. The instrument cluster
still controls which top-level MFA page is open.

## What remains unconfirmed in the vehicle

The interface defines dedicated UP and DOWN codes. Whether the keys beside OK on a
Golf send those events to the head unit remains unknown. The supplied HMI's regular
`KeyListener` interface includes ambiguous arrow groups A and B but lacks dedicated
`KEY_MFW_UP/DOWN` identifiers. The test therefore observes the raw DSI KeyPanel
events before the configuration-dependent conversion.

If the cluster sends only BAP commands or handles the keypress internally, the listener
cannot react. It deliberately avoids falling back to the track buttons or ambiguous
A/B arrow groups because their mapping was unresolved in the first test.

The listener observes events and leaves stock actions enabled. If the cluster also sends
a BAP audio command, its normal action still runs. Watch for an unintended track change
or an additional MFA menu action. The code does not query the currently open MFA page.
During AA music and guidance, a forwarded UP/DOWN event can change the stored view
in the background.

## PC build settings

For the original media and key test, set these values in `jar/src/de/aatokombi/Config.java`.

```java
public static final boolean MFA_UP_DOWN_SWITCH = true;
public static final boolean TEST_FORCE_MEDIA_NAVIGATION = true;
public static final boolean TEST_LOG_MFA_KEYS = true;
```

Set `TEST_FORCE_MEDIA_NAVIGATION=false` and rebuild to restore automatic AA routing.
The test leaves coding and persistent settings on the head unit and cluster unchanged.
`ClusterCaps.isNavCapable()` still reports the actual head unit feature. Only
`useNativeNavigation()` for AA output is overridden. This preserves the stock navigation
listeners. The override also applies to PQ output. Physical key behavior remains
untested on MQB, PQ and AID.

With the override off, a navigation-capable unit uses the native Navigation page again.
The new view selection is inactive on that path. The current branch handles a confirmed
AA stop request through the separate [cancellation test](TEST_NAV_CANCEL.md).
The cluster draws the confirmation menu.

## Vehicle test and log

1. Build against files from your own unit, install the JAR and restart the HMI or unit.
   If the previous scrolling test's patched `libgal` is already installed on this unit,
   only the JAR needs updating because the library is unchanged.
2. With the vehicle stationary, connect AA, start music and a route, then open the
   Audio or Media page on the cluster. With the override enabled, AA guidance should
   appear there even on a navigation-capable unit.
3. Press ↑ and ↓ separately. Expect ↑ to select navigation and ↓ to select music.
   Then check the lower track buttons. Look for any other action accompanying the view change.
4. Save `/dev/shmem/aatokombi_keys.log` via FTP before rebooting. The log lives in RAM
   and is cleared by a reboot. The existing toolbox dump has no additional log export.

The log starts over after 128 lines, with a maximum size of about 32 KiB. It records
the time, numeric keyboard, key and status values, and the selected view. It excludes
names, titles, phone numbers and typed characters.

| Log entry | Meaning |
| --- | --- |
| `START ... UP=... DOWN=...` | Codes read from the running firmware. |
| `ATTACHED` | Registered for KEY2 notifications on the configured KeyPanel instance. |
| `KEY ... selected=true` | Accepted a verified UP/DOWN event to select the view. |
| `KEY ... selected=false` | Another key or status, invalid data or unmet conditions. |
| `DISABLED` | Constants were missing or ambiguous. The code does not guess key values. |
| `ATTACH FAILED` / `DSI error` | Could not attach the listener or set up notifications. |

An `ATTACHED` message with no `KEY` line only establishes that this listener received
no matching steering wheel event. The log helps check the mapping but covers only
a small part of the vehicle's bus traffic.

## Original implementation and changes through `06baf80`

- Removing `DedicatedAudioControl.java` restores the stock class for all BAP audio actions.
- `MfaViewKeys.java` adds a DSI KeyPanel listener tied to `AndroidAutoTarget` startup and
  shutdown. It uses the configured service instance, removes its own listeners and
  notifications when stopped and registers them again after the service reconnects.
- `MfaKeyCodes.java` reads runtime constants through reflection. It accepts only
  `KBD_MFW` or `KBD_MFW_3GP`, valid data and `KST_PRESSED` for unambiguous UP/DOWN
  codes. It rejects track, A/B, left/right, volume and voice keys as substitutes.
- `MfaKeyLog.java` adds a bounded in-memory log for checking the physical mapping.
- `MediaViewMode` now takes an explicit up/down selection without BAP parameters.
- `ClusterCaps.useNativeNavigation()` and `AANavReader` separate the output override
  from native navigation detection. MQB `CurrentStationInfo` respects the override.
  PQ also respects the selected music or navigation view.
- `Config.java` adds the three switches above and preserves the previous settings.
- Tests cover key filtering, context checks, repeated registration, removal, service
  reconnection, partial registration failure and ambiguous constants. Routing and
  scrolling tests were updated for the second variant.
- The README, architecture notes and test documentation were updated and this guide added.
- The shim, `libgal`, toolbox and Windows launchers remain unchanged.

The PC tests run the real mod code with simulated HMI and DSI interfaces. They cannot
verify physical key forwarding, CAN/BAP traffic or cluster rendering.

The full JAR build and text, scrolling, progress, navigation and key tests passed against
the supplied HMI. A separate build and the routing and key tests also passed with
`TEST_FORCE_MEDIA_NAVIGATION=false`. Automatic MQB and PQ routing is preserved with the
override off. [TEST_NAV_CANCEL.md](TEST_NAV_CANCEL.md) documents subsequent changes and tests.
