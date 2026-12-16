# Testing AA guidance cancellation from the MFA stop menu

This change builds on `06baf80` on `test/mfa-up-down-forced-media`. The build used
the supplied HMI and GAL files from the VW MST2-ZR unit. The change leaves `main`
and the first scrolling test branch untouched.

## What this test does

After the driver confirms “Stop guidance”, the native MQB navigation command
`RG_ActDeact` (BAP function **34**, `controlType=1`) reaches AAtoKombi. With
Android Auto (AA) guidance active on the native Navigation page, the test sends
one focus notification.

```java
dsiAndroidAuto2.navFocusNotification(Constants.NAVFOCUS_NATIVE, true);
// Native focus is 1. The true flag marks an unsolicited notification from the head unit.
```

The stock `NavigationListener.updateGuidanceActive(true)` makes this exact DSI call
when VW guidance starts. This is consistent with the theory that starting VW guidance
stops Maps. **The call requests a focus change. Whether it stops the route depends
on how the app responds.** Test Maps and Waze with the specific phone and AA version
to distinguish a route ending from an app simply ceasing to send guidance data.
The test starts no artificial VW route. Direct UP/DOWN and track events do not
trigger cancellation. The instrument cluster still controls the confirmation menu.

## Feedback and failures

1. The display follows the actual AA state while the request is pending.
2. A **new** IPC sequence with status `INACTIVE=2` or `UNAVAILABLE=0` in the same
   AA session confirms the end of guidance as reported by AA. The reader clears
   the display, then BAP receives result `0` (success).
3. `ACTIVE=1`, `REROUTING=3`, unknown values and an unchanged sequence leave the request
   unconfirmed. A disconnect or session change still clears the display. Neither event
   establishes that Maps ended its route.
4. After **five seconds** without confirmation, the next reader cycle sends result `1`
   (failure). There is no automatic retry. If AA is still active, the reader sends the
   active guidance state to the cluster again. Whether the cluster immediately returns
   from the compass to the route still needs an in-car test.
5. The code skips the focus call if the DSI service is missing, the phone is disconnected
   or the reader's last observation is stale. It catches send failures. Duplicate BAP
   start requests while cancellation is pending do not trigger another focus change.

Aborting a BAP transaction ends the wait for that transaction only. It cannot undo a focus
change already sent. Later AA updates still reach the display without generating a second
result for the abandoned transaction. Native VW guidance and AA cancellation keep separate
state, so a change in the VW route cannot prematurely confirm an AA stop. Stock handling
remains in effect when AA output is inactive.

## Settings and scope

The current defaults in `jar/src/de/aatokombi/Config.java` are shown below.

```java
public static final boolean TEST_AA_NAV_CANCEL = true;
public static final boolean TEST_LOG_NAV_CANCEL = true;
public static final boolean TEST_FORCE_MEDIA_NAVIGATION = false;
```

The third setting changed from **true to false** after `06baf80`. A navigation-capable MQB
unit therefore uses the native Navigation page and its stop menu again. Direct up/down
selection on the Media page remains available. To run that separate test, set
`TEST_FORCE_MEDIA_NAVIGATION=true` on the PC and rebuild. This bypasses the new AA
cancellation handling on the native page.

The new handling is limited to the **MQB navsd path**. An MQB AID sending the same
BAP command also uses this path, but no AID has been tested. There is no additional
stop key for PQ or the media navigation fallback. PQ, scrolling and LIVE remain
available. Set `TEST_AA_NAV_CANCEL=false` and rebuild to disable AA cancellation.
All settings are PC build switches.

## Vehicle test

1. Install the new `AAtoKombi.jar` and restart the HMI or unit. If this unit already
   has the previous test version's patched `libgal`, replacing the JAR is sufficient
   because the library is byte-for-byte identical. For a first installation, follow
   the normal installation procedure.
2. With the vehicle stationary, connect Maps and start a route. Open the native
   Navigation page on the MFA.
3. Use ↑/↓ to open the usual stop menu. Back out or decline first and verify Maps
   continues. Reopen the menu and confirm “Stop guidance”.
4. **Check the MFA and Maps on the MIB or phone separately.** Does Maps actually
   stop? Does only the MFA display disappear? Does audio stay connected? Does the
   route reappear after another maneuver?
5. Start another Maps route. Verify that MFA guidance returns and can be stopped again.
   Then start a native VW route and check that its start and stop menus work as before.
6. Before rebooting, save `/dev/shmem/aatokombi_nav_cancel.log` over FTP. The RAM log
   stores only timestamps and fixed status messages. It excludes streets, destinations,
   media and phone data. It starts over after 128 lines, with a maximum size of about
   24 KiB. The toolbox has no additional log export.

### Key log entries

| Message | Meaning |
| --- | --- |
| `FOCUS_REQUEST_SENT native=1 unsolicited=true` | The DSI call returned without a local exception. |
| `STOP_CONFIRMED` | AA sent a fresh status of 0 or 2 in the same session. Check the actual route in Maps as well. |
| `TIMEOUT_NO_STOP_CONFIRMATION` | No matching feedback arrived before the deadline. |
| `DISCONNECTED_NO_CONFIRMATION` / `SESSION_CHANGED_NO_CONFIRMATION` | The connection or session ended without confirmation that the app stopped. |
| `SEND_FAILED` / `SEND_UNAVAILABLE` / `NO_ACTIVE_AA_SESSION` | No usable way to send the request or no current active session. |
| `TRANSPORT_REMOVED` / `TRANSPORT_CHANGED` | A change in the HMI or DSI lifecycle ended the pending operation. |
| `TRANSACTION_ABANDONED` | The BAP transaction was reset or aborted. The focus change remains in effect. |

## File changes since `06baf80`

- `RGActDeact.java` replaces the full stock MQB class. It intercepts a confirmed AA stop
  before stock processing and adds feedback handling, timeout and cleanup. It preserves
  the supplied HMI's native start, stop, destination selection and HMI event handling.
  Reconstruction restored the timer constant to **120000 ms** after the JXE converter
  swapped its bytes, omitted unused constants without converted values, removed
  annotations and adapted `NoClassDefFoundError` construction to Java 1.3. Replacing the
  whole class accounts for most of the file's size.
- `NavCancellation.java` tracks the session, sequence, request, confirmation and timeout.
- `NativeNavigationFocus.java` checks the prerequisites and sends the native DSI focus request.
- `NavCancelLog.java` provides a bounded log for this test.
- `AndroidAutoTarget.java` supplies the DSI transport after registration and removes it
  on deregistration or shutdown. It checks DSI registration and phone connectivity
  before sending a request.
- `AANavReader.java` reports each valid snapshot before skipping repeated sequences.
  It checks cancellation state after processing, including when data is missing or
  invalid. It never fabricates an inactive state.
- `Config.java` adds two cancellation switches and disables the media override by default.
- `NavCancellationTest` and `NavCancellationRoutingTest` use a host-only `Function`
  service facade. Both are part of `tests/jar/run.sh`.
- The README, architecture notes and existing test guides were updated and this guide added.
- The shim, `libgal`, toolbox and Windows build scripts remain unchanged.

## PC checks

The full JAR build against the supplied HMI passed with Java 1.3 output. The existing
text, scrolling, progress, navigation and key tests passed alongside the new cancellation
tests. The latter cover the exact DSI call, missing, incorrect and late confirmations,
rerouting, disconnects, session changes, duplicate requests, send failures and the
five-second timeout. The actual `RGActDeact` replacement and IPC reader run together
with recording HMI service facades, including tests for native VW start and stop
handling. The host does not execute vendor method bodies.

Separate builds and JAR tests passed with the media override enabled and with AA
cancellation disabled. The shipped JAR excludes test code, HMI facades and the
compile-only constants class. Real BAP delivery and Maps or Waze behavior still
require an in-car test.
