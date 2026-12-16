package de.vw.mib.bap.mqbab2.navsd.functions;

/** Original DSIAndroidAuto units have no compatible navsd service API. Keep stock navsd intact. */
public final class NavOutput {
    private NavOutput() {}
    public static boolean useNativeNavigation() { return false; }
    static void refresh() { /* No AA navsd stages are registered in this profile. */ }
}
