package de.aatokombi;

import de.adi961.miblogger.MIBLogger;
import de.vw.mib.asl.internal.androidauto.target.NavigationHandler;
import de.vw.mib.asl.internal.androidauto.target.ShmemMediaReader;
import de.vw.mib.bap.mqbab2.navsd.functions.AANavReader;

/** Start the same IPC readers from audio init without replacing the unit's AA target. */
public final class LegacyReaders {
    private static ShmemMediaReader media;

    public static synchronized void start() {
        try {
            if (Config.SHOW_NAV) AANavReader.ensureStarted(new NavigationHandler());
        } catch (Throwable t) {
            MIBLogger.getInstance().error("Legacy navigation init: " + t);
        }
        try {
            if (Config.SHOW_MEDIA && media == null) {
                ShmemMediaReader reader = new ShmemMediaReader(null);
                if (reader.start()) media = reader;
            }
        } catch (Throwable t) {
            MIBLogger.getInstance().error("Legacy media init: " + t);
        }
    }

    private LegacyReaders() {}
}
