package de.vw.mib.bap.mqbpq.audiosd.functions;

import de.aatokombi.Config;
import de.vw.mib.asl.internal.androidauto.target.NavigationHandler;
import de.vw.mib.bap.mqbpq.generated.audiosd.serializer.CurrentStationInfo_Status;

/** Shared by the full audio shadow and the compatibility subclass of the firmware stage. */
public final class StationDisplay {
    private StationDisplay() {}

    // ===== AAtoKombi injection ==============================================================
    private static final int PQ_LINE_MAX = 48;   // one under the 49-char infotext BAPString capacity
    static volatile CurrentStationInfo INSTANCE = null;

    /** True once instantiated → this unit runs the mqbpq (PQ) stack. */
    public static boolean isActive() { return INSTANCE != null; }

    /** Refresh the widget. Called by the MQB shadow's pokeNav() fan-out. Never throws. */
    public static void poke() {
        CurrentStationInfo i = INSTANCE;
        if (i != null) {
            try { i.process(-1); } catch (Throwable t) {}
        }
    }

    /** Clamp injected text so an over-long line can't overflow the infotext BAPString. Null -> "". */
    private static String clampLine(String s) {
        if (s == null) return "";
        return s.length() > PQ_LINE_MAX ? s.substring(0, PQ_LINE_MAX) : s;
    }

    static void render(CurrentStationInfo_Status currentStationInfo_Status, int connType) {
        String string;
        switch (connType) {
            case 1: {
                string = "MirrorLink\u2122";
                break;
            }
            case 2: {
                string = "Apple CarPlay";
                break;
            }
            case 3: {
                string = "Android Auto";
                break;
            }
            case 4: {
                string = "Baidu CarLife";
                break;
            }
            default: {
                string = "";
            }
        }
        // While AA (connType==3) is connected, show live nav or the now-playing track in the 3
        // lines instead of the "Android Auto" label. Everything routes through the media widget,
        // so nav-capability is not consulted (nav-in-media always allowed).
        try {
            String navPrimary = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.navPrimary;
            String navSecondary = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.navSecondary;
            String navTertiary = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.navTertiary;
            String navQuaternary = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.navQuaternary;
            String mediaTitle = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.mediaTitle;
            String mediaArtist = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.mediaArtist;
            String mediaAlbum = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.mediaAlbum;
            int mediaPosSec = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.mediaPosSec;
            int mediaDurSec = de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.mediaDurSec;

            if (Config.SHOW_NAV
                    && connType == 3
                    && NavigationHandler.aaRouteGuidanceActive
                    && navPrimary != null && navPrimary.length() > 0) {
                // 3 lines: arrow+distance / street (replaced by the lane row of the junction ahead
                // while the phone sends one) / maneuver word, already carrying the roundabout exit
                // number, plus what MQB puts in its fourth slot -- the distance and time to the
                // destination. PQ has no fourth line, so those two share this one; PQ_LINE_MAX
                // keeps the result inside the field.
                String line3 = navTertiary != null ? navTertiary : "";
                if (navQuaternary != null && navQuaternary.length() > 0) {
                    line3 = (line3.length() > 0) ? (line3 + " " + navQuaternary) : navQuaternary;
                }
                currentStationInfo_Status.infotext_1.setContent(clampLine(navPrimary));
                currentStationInfo_Status.infotext_2.setContent(clampLine(navSecondary));
                currentStationInfo_Status.infotext_3.setContent(clampLine(line3));
                return;
            }
            // otherwise (AA connected, no active route guidance) show the now-playing track, using
            // the stock media field assignment so it reads like a native track: infotext_1=artist,
            // infotext_2=title, infotext_3=album (or a progress bar in place of album when
            // SHOW_MEDIA_PROGRESS is on \u2014 PQ has no 4th line for it).
            if (Config.SHOW_MEDIA && connType == 3 && mediaTitle != null && mediaTitle.length() > 0) {
                String bar = Config.SHOW_MEDIA_PROGRESS ? progressBar(mediaPosSec, mediaDurSec) : "";
                String line3 = (bar.length() > 0) ? bar : (mediaAlbum != null ? mediaAlbum : "");
                currentStationInfo_Status.infotext_1.setContent(clampLine(mediaArtist));
                currentStationInfo_Status.infotext_2.setContent(clampLine(mediaTitle));
                currentStationInfo_Status.infotext_3.setContent(clampLine(line3));
                return;
            }
        } catch (Throwable t) {
        }
        currentStationInfo_Status.infotext_1.setContent(clampLine(string));
        currentStationInfo_Status.infotext_2.setEmptyString();
        currentStationInfo_Status.infotext_3.setEmptyString();
    }

    // ASCII progress for the 3rd line, e.g. "1:23 ----|----- 3:45". "" when duration unknown.
    private static final int BAR_WIDTH = 12;
    private static String progressBar(int posSec, int durSec) {
        if (durSec <= 0) return "";
        if (posSec < 0) posSec = 0;
        if (posSec > durSec) posSec = durSec;
        int pos = (int) ((long) posSec * (BAR_WIDTH - 1) / durSec);
        if (pos < 0) pos = 0; else if (pos > BAR_WIDTH - 1) pos = BAR_WIDTH - 1;
        StringBuffer b = new StringBuffer();
        b.append(fmtMMSS(posSec)).append(' ');
        for (int i = 0; i < BAR_WIDTH; i++) b.append(i == pos ? '|' : '-');
        b.append(' ').append(fmtMMSS(durSec));
        return b.toString();
    }

    // Seconds -> "m:ss".
    private static String fmtMMSS(int sec) {
        int m = sec / 60;
        int s = sec % 60;
        return m + ":" + (s < 10 ? "0" : "") + s;
    }
}
