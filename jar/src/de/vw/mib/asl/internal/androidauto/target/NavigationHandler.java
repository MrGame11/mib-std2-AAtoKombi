package de.vw.mib.asl.internal.androidauto.target;

import de.adi961.miblogger.MIBLogger;

/**
 * AAtoKombi route-guidance state holder (media-widget path).
 *
 * The output path is chosen at runtime by {@link de.vw.mib.bap.mqbab2.navsd.functions.ClusterCaps}:
 * on a nav-capable cluster AANavReader drives the real navsd Navigation menu (LSG 50); on a
 * non-nav STD2 the cluster never subscribes to navsd, so AANavReader instead routes the AA
 * navigation text into the audio now-playing widget (via
 * {@link de.vw.mib.bap.mqbab2.audiosd.functions.CurrentStationInfo}).
 *
 * This handler is used only on the media-widget path: it tracks the route-guidance-active state
 * that gates the CurrentStationInfo injection. It makes no navsd / NavBAP calls of its own.
 */
public class NavigationHandler {

    // The full AA target also supplies these focus values. The shared-memory path
    // must work on a unit whose DSI does not provide androidauto2.Constants.
    public static final int NAVFOCUS_NATIVE = 1;
    public static final int NAVFOCUS_PROJECTED = 2;

    public static volatile boolean aaRouteGuidanceActive = false;

    public NavigationHandler() {
    }

    public void navigationFocus(int focus) {
        aaRouteGuidanceActive = (focus == NAVFOCUS_PROJECTED);
        MIBLogger.getInstance().debug("navigationFocus focus=" + focus + " aaRouteGuidanceActive=" + aaRouteGuidanceActive);
    }
}
