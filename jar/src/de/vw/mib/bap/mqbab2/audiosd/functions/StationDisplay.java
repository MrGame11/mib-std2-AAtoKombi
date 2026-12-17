package de.vw.mib.bap.mqbab2.audiosd.functions;

import de.aatokombi.Config;
import de.adi961.miblogger.MIBLogger;
import de.vw.mib.bap.mqbab2.generated.audiosd.serializer.CurrentStationInfo_Status;

/** Shared by the full audio shadow and the compatibility subclass of the firmware stage. */
public final class StationDisplay {
    private StationDisplay() {}

    // AAtoKombi nav-in-media injection. AANavReader sets these (road + distance) while AA route
    // guidance is active, then calls pokeNav() to refresh. render() shows them
    // in place of the static "Android Auto" label -> the cluster Media widget displays the nav text.
    public static volatile String navPrimary = null;
    public static volatile String navSecondary = null;
    public static volatile String navTertiary = null;
    public static volatile String navQuaternary = null;
    // AAtoKombi now-playing-in-media injection. ShmemMediaReader sets these (real AA track) from the
    // patched GAL MediaPlaybackStatusEndpoint. render() shows them in place of
    // the static "Android Auto" label while AA is connected and no nav guidance is active.
    public static volatile String mediaTitle = null;
    public static volatile String mediaArtist = null;
    public static volatile String mediaAlbum = null;
    // AAtoKombi now-playing progress (Config.SHOW_MEDIA_PROGRESS). ShmemMediaReader sets these from
    // the GAL MediaPlaybackStatus (position) / MediaPlaybackMetadata (duration).
    public static volatile int mediaPosSec = 0;
    public static volatile int mediaDurSec = 0;
    // AAtoKombi feature switches (SHOW_NAV / SHOW_MEDIA / ...) live in de.aatokombi.Config.
    static volatile CurrentStationInfo INSTANCE = null;

    public static boolean isActive() { return INSTANCE != null; }

    /** Legacy stages delegate to the stock audio path until there is text to show. */
    public static boolean hasContent() {
        String nav = navPrimary;
        String title = mediaTitle;
        return (Config.SHOW_NAV && de.vw.mib.asl.internal.androidauto.target.NavigationHandler.aaRouteGuidanceActive
                && nav != null && nav.length() > 0) || (Config.SHOW_MEDIA && title != null && title.length() > 0);
    }

    public static void pokeNav() {
        CurrentStationInfo i = INSTANCE;
        if (i != null) {
            try { i.process(-1); } catch (Throwable t) {}
        }
        // Fan out to the PQ audiosd shadow (reads these same holders); no-op on MQB. Guarded.
        try { de.vw.mib.bap.mqbpq.audiosd.functions.StationDisplay.poke(); } catch (Throwable t) {}
    }

    // Clamp our injected text to 72 chars so an over-long title/street can never overflow the
    // CurrentStationInfo BAPString serializer and blank the widget. Null -> "".
    private static String clampLine(String s) {
        if (s == null) return "";
        return s.length() > 72 ? s.substring(0, 72) : s;
    }

    // The cluster's Q4 slot shows ~24 characters — everything we put there has to fit unscrolled.
    private static final int Q4_WIDTH = 24;

    // Scrubber-style progress for the Q4 slot, e.g. "1:23 -----|------ 3:45": a uniform '-' track with
    // a single '|' play-marker at the current position, elapsed/total on the sides. Constant rendered
    // width (BAR_WIDTH-1 dashes + one marker) so the line doesn't stretch under the cluster's
    // proportional font as progress advances. ASCII-only. Returns "" when there's no known duration.
    private static final int BAR_WIDTH = 12;
    private static String progressBar(int posSec, int durSec) {
        if (durSec <= 0) return "";
        if (posSec < 0) posSec = 0;
        if (posSec > durSec) posSec = durSec;
        int pos = (int) ((long) posSec * (BAR_WIDTH - 1) / durSec);
        if (pos < 0) pos = 0; else if (pos > BAR_WIDTH - 1) pos = BAR_WIDTH - 1;
        StringBuffer b = new StringBuffer(Q4_WIDTH);
        b.append(fmtMMSS(posSec)).append(' ');
        for (int i = 0; i < BAR_WIDTH; i++) b.append(i == pos ? '|' : '-');
        b.append(' ').append(fmtMMSS(durSec));
        return b.toString();
    }

    // Seconds -> "m:ss" (minutes uncapped so long podcasts still read correctly).
    private static String fmtMMSS(int sec) {
        int m = sec / 60;
        int s = sec % 60;
        return m + ":" + (s < 10 ? "0" : "") + s;
    }

    static void render(CurrentStationInfo_Status currentStationInfo_Status, int connType) {
        int n;
        String string;
        switch (connType) {
            case 1: {
                string = "MirrorLink\u2122";
                n = 72;
                break;
            }
            case 2: {
                string = "Apple CarPlay";
                n = 72;
                break;
            }
            case 3: {
                string = "Android Auto";
                n = 72;
                break;
            }
            case 4: {
                string = "Baidu CarLife";
                n = 72;
                break;
            }
            default: {
                string = "";
                n = 0;
            }
        }
        // AAtoKombi: while AA (connType==3) is connected, override the static "Android Auto" label
        // with live nav (route guidance active) or the now-playing track. The whole injection is
        // wrapped: if ANY of our code throws — or a string would overflow the BAPString and break the
        // status serialization — we fall back to the stock label instead of blanking the widget
        // (a black media menu was seen once on a cold first launch). All our text is length-clamped.
        try {
            if (Config.SHOW_NAV
                    && connType == 3
                    && !de.vw.mib.bap.mqbab2.navsd.functions.NavOutput.useNativeNavigation()
                    && de.vw.mib.asl.internal.androidauto.target.NavigationHandler.aaRouteGuidanceActive
                    && navPrimary != null && navPrimary.length() > 0) {
                // Cluster renders top->bottom: secondary(S2), tertiary(T3), PRIMARY(P1,big), quaternary(Q4).
                //   S2 = street, or the lane row of the junction ahead while the phone sends one ;
                //   T3 = maneuver word (+ roundabout exit #) ; P1 = arrow + distance ("► 300 m") ;
                //   Q4 = distance + time to the destination.  AANavReader.publishMedia composes all four.
                // (*_Type don't drive font/icons here — positional; the big font is the PRIMARY slot.)
                string = clampLine(navPrimary);
                // pi_Type=0 renders all four lines including Q4 (measured on the cluster with a
                // four-marker layout). pi_Type=72 (the "Android Auto" label type) selects a 3-line
                // layout that drops the quaternary slot, so time/exit in Q4 was never shown.
                n = 0;
                currentStationInfo_Status.secondaryInformation.setContent(clampLine(navSecondary));
                currentStationInfo_Status.si_Type = 0;
                currentStationInfo_Status.tertiaryInformation.setContent(clampLine(navTertiary));
                currentStationInfo_Status.ti_Type = 0;
                // Q4 belongs to the route: distance and time to the destination. The now-playing
                // title used to scroll here as a marquee and no longer does -- the route wants all
                // four rows, and music is fully visible whenever no route is guiding.
                String navQ4 = clampLine(navQuaternary);          // null-safe -> ""
                currentStationInfo_Status.quaternaryInformation.setContent(navQ4);
                currentStationInfo_Status.qi_Type = 0;
                if (Config.LOG_LEVEL <= MIBLogger.DEBUG) MIBLogger.getInstance().debug("CurrentStationInfo: nav-in-media p='" + navPrimary + "' s='" + navSecondary + "' t='" + navTertiary + "' q4='" + navQ4 + "'");
            }
            // otherwise (AA connected, no active route guidance) show the REAL now-playing track.
            else if (Config.SHOW_MEDIA && connType == 3 && mediaTitle != null && mediaTitle.length() > 0) {
                string = clampLine(mediaTitle);                       // line 1: track title
                n = 72;
                currentStationInfo_Status.secondaryInformation.setContent(clampLine(mediaArtist));
                currentStationInfo_Status.si_Type = mediaArtist != null && mediaArtist.length() != 0 ? 73 : 0;
                currentStationInfo_Status.tertiaryInformation.setContent(clampLine(mediaAlbum));
                currentStationInfo_Status.ti_Type = mediaAlbum != null && mediaAlbum.length() != 0 ? 74 : 0;
                // Optional Q4 progress bar; n=0 selects the 4-line layout (pi_Type note above).
                String bar = Config.SHOW_MEDIA_PROGRESS ? progressBar(mediaPosSec, mediaDurSec) : "";
                if (bar.length() > 0) {
                    n = 0;
                    currentStationInfo_Status.quaternaryInformation.setContent(clampLine(bar));
                    currentStationInfo_Status.qi_Type = 0;
                }
                if (Config.LOG_LEVEL <= MIBLogger.DEBUG) MIBLogger.getInstance().debug("CurrentStationInfo: track-in-media t='" + mediaTitle + "' a='" + mediaArtist + "' al='" + mediaAlbum + "' bar='" + bar + "'");
            }
        } catch (Throwable t) {
            // Never let our injection blank the cluster — revert to the plain "Android Auto" label.
            try {
                currentStationInfo_Status.secondaryInformation.setContent("");
                currentStationInfo_Status.si_Type = 0;
                currentStationInfo_Status.tertiaryInformation.setContent("");
                currentStationInfo_Status.ti_Type = 0;
                currentStationInfo_Status.quaternaryInformation.setContent("");
                currentStationInfo_Status.qi_Type = 0;
            } catch (Throwable t2) { /* ignore */ }
            if (connType == 3) { string = "Android Auto"; n = 72; }
            try { MIBLogger.getInstance().error("CurrentStationInfo: injection failed, fell back to label: " + t); } catch (Throwable t3) {}
        }
        currentStationInfo_Status.primaryInformation.setContent(clampLine(string));
        currentStationInfo_Status.pi_Type = n;
    }
}
