package de.vw.mib.bap.mqbab2.navsd.functions;

/** Explicit media-only profile or unrecognized early NavSD layout. Keep stock NavSD intact. */
public final class NavOutput {
    private NavOutput() {}
    public static boolean useNativeNavigation() { return false; }
    static boolean needsRefresh() { return false; }

    static void refresh() { /* No AA navsd stages are registered in this profile. */ }
}
