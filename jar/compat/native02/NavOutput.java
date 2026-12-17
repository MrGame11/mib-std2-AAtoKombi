package de.vw.mib.bap.mqbab2.navsd.functions;

import de.adi961.miblogger.MIBLogger;

/**
 * Early DSIAndroidAuto. Each NavSD factory owns one set of stages. Only a complete,
 * initialized set on the active, navigation-equipped stack may receive AA updates.
 */
public final class NavOutput {
    public static final int STATUS = 0, MANEUVER = 1, DISTANCE = 2, STREET = 3, DESTINATION = 4;
    public static final int TYPE = 5, INFO = 6, TIME = 7, LANES = 8;
    private static final int[] MQB_ORDER = {TYPE, INFO, STATUS, MANEUVER, DISTANCE, STREET, DESTINATION, TIME, LANES};
    private static final int[] PQ_ORDER = {STATUS, MANEUVER, DISTANCE, STREET, DESTINATION};
    private static volatile NavOutput mqb, pq;
    private static NavOutput published; // owned by the single reader

    public interface Stage {
        void requestUpdate();
        void clearFrame();
    }

    /** Publish the values together so a stock callback cannot read a half-written NavState. */
    public static final class Frame {
        public final int element = NavState.mainElement;
        public final int direction = NavState.direction;
        public final int level = NavState.zLevelGuidance;
        public final String sides = NavState.sideStreets;
        public final String street = NavState.street;
        public final int meters = Math.max(0, NavState.distanceMeters);
        public final int bar = NavState.approaching && meters > 0 ? 1 : 0;
        public final int percent = Math.min(300, meters) * 100 / 300;
        public final int destination = NavState.destinationMeters;
        private final int[] duration = NavState.destinationSeconds > 0
                ? AANavReader.remainingHoursMinutes(NavState.destinationSeconds) : new int[]{-1, -1};
        public final int hours = duration[0], minutes = duration[1];
        private final int[] lanes = NavState.lanes;
        private final int[] keep = AANavReader.selectLanes(lanes);
        public final int laneCount = keep.length;

        public int laneValue(int column, int index) {
            int lane = keep[index];
            if (column == 0) return lanes[1 + 2 * lane];
            if (column == 6) return lanes[2 + 2 * lane];
            if (column == 2) {
                if (index == 0 && lane > 0) return 23; // more lanes on the left
                if (index == laneCount - 1 && lane < lanes[0] - 1) return 24;
                return 1; // normal lane
            }
            return 0; // unspecified markings, lane available
        }
    }

    private final boolean isPQ;
    private final int[] order;
    private final Stage[] stages;
    private volatile Frame frame;
    private volatile boolean failed;

    public NavOutput(boolean isPQ) {
        this.isPQ = isPQ;
        order = isPQ ? PQ_ORDER : MQB_ORDER;
        stages = new Stage[order.length];
    }

    public synchronized void attach(int slot, Stage stage) {
        stages[slot] = stage;
        for (int i = 0; i < stages.length; i++) if (stages[i] == null) return;
        failed = false;
        if (isPQ) pq = this;
        else mqb = this;
    }

    public synchronized void detach(int slot, Stage stage) {
        if (stages[slot] != stage) return;
        // The control unit is shutting down. Drop cached inputs without posting new
        // work to a pool that may already be discarding its registrations.
        frame = null;
        for (int i = 0; i < stages.length; i++) {
            if (stages[i] != null) stages[i].clearFrame();
        }
        stages[slot] = null;
        if (isPQ && pq == this) pq = null;
        if (!isPQ && mqb == this) mqb = null;
    }

    public Frame frame() { return frame; }
    public boolean isPQ() { return isPQ; }

    private static NavOutput selected() {
        try {
            // The build checks both stock NarNoNavi decisions before enabling this profile.
            if (de.vw.mib.bap.mqbpq.audiosd.functions.StationDisplay.isActive()) {
                NavOutput output = pq;
                de.vw.mib.bap.mqbpq.ServiceManager services = de.vw.mib.bap.mqbpq.ServiceManager.serviceManager;
                if (output != null && !output.failed && services != null && services.bapDispatcher != null
                        && services.configurationManager != null && services.configurationManager.isFeatureFlagSet(281))
                    return output;
            } else if (de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay.isActive()) {
                NavOutput output = mqb;
                de.vw.mib.bap.mqbab2.ServiceManager services = de.vw.mib.bap.mqbab2.ServiceManager.serviceManager;
                if (output != null && !output.failed && services != null && services.bapDispatcher != null
                        && services.configurationManager != null && services.configurationManager.isFeatureFlagSet(281))
                    return output;
            }
        } catch (Throwable unavailable) {
            // Configuration can become available after audio starts. Retry on the next poll.
        }
        return null;
    }

    public static boolean useNativeNavigation() { return selected() != null; }

    static boolean needsRefresh() {
        NavOutput output = selected();
        return output != published || (output != null && output.frame == null)
                || NavState.ACTIVE != (output != null);
    }

    static void refresh() {
        NavOutput output = NavState.ACTIVE ? selected() : null;
        if (published != output) {
            if (published != null) published.send(null);
            published = output;
            MIBLogger.getInstance().info(output == null ? "Early NavSD released"
                    : "Early NavSD selected on " + (output.isPQ ? "PQ" : "MQB"));
        }
        if (output != null) output.send(new Frame());
    }

    /** A stage failed either during dispatch or later on the BAP thread. */
    public synchronized void failed(int slot, Throwable failure) {
        if (failed) return;
        failed = true;
        // Re-read stock values even for stages already updated before the fault.
        send(null);
        MIBLogger.getInstance().error("Early NavSD update failed at " + slot + ": " + failure);
    }

    private synchronized void send(Frame next) {
        if ((next == null && frame == null) || (next != null && failed)) return;
        if ((isPQ ? pq : mqb) != this) {
            frame = null;
            return;
        }
        frame = next;
        // MQB selects symbol guidance before reporting an active route. PQ has no type stage.
        for (int i = 0; i < order.length; i++) {
            int slot = order[i];
            try {
                stages[slot].requestUpdate();
            } catch (Throwable failure) {
                if (next != null) {
                    failed(slot, failure);
                    return;
                }
                // During recovery let every remaining stage restore its own value.
            }
        }
    }
}
