package de.vw.mib.bap.mqbab2.navsd.functions;

/** Native navigation is only linked when the firmware supplies matching BAP services. */
public final class NavOutput {
    private NavOutput() {}

    // Nav-capable for the active stack. PQ (PQ audiosd shadow live): the mqbpq navsd functions are
    // built only on a nav-coded PQ unit, so their existence IS the signal. MQB: ClusterCaps.
    public static boolean useNativeNavigation() {
        if (de.vw.mib.bap.mqbpq.audiosd.functions.StationDisplay.isActive()) {
            return de.vw.mib.bap.mqbpq.navsd.functions.ManeuverDescriptor.isActive();
        }
        return ClusterCaps.isNavCapable();
    }

    static boolean needsRefresh() { return false; }

    static void refresh() {
        // MQB navsd shadows (no-op on PQ):
        ActiveRgType.poke();
        RGStatus.poke();
        ManeuverDescriptor.poke();
        DistanceToNextManeuver.poke();
        TurnToInfo.poke();
        LaneGuidance.poke();                 // fn 24
        DistanceToDestination.poke();        // fn 21
        TimeToDestination.poke();            // fn 22
        // PQ navsd shadows (no-op on MQB; PQ has no ActiveRgType/RGStatus):
        de.vw.mib.bap.mqbpq.navsd.functions.RouteGuidanceStatus.poke();
        de.vw.mib.bap.mqbpq.navsd.functions.ManeuverDescriptor.poke();
        de.vw.mib.bap.mqbpq.navsd.functions.DistanceToNextManeuver.poke();
        de.vw.mib.bap.mqbpq.navsd.functions.TurnToInfo.poke();
        de.vw.mib.bap.mqbpq.navsd.functions.DistanceTimeToDestination.poke();   // PQ merges fn 21+22
    }
}
