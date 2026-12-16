import de.vw.mib.bap.mqbab2.generated.navsd.serializer.ManeuverDescriptor_Status;
import de.vw.mib.bap.mqbpq.generated.navsd.serializer.ManeuverDescriptor_ManeuverDescription;
import de.vw.mib.bap.mqbpq.generated.navsd.serializer.ManeuverDescriptor_StatusArray;

/**
 * Optional compile-only check against a unit's converted MIBHMI.jar.
 * Checks the two arrow payload shapes. It sends nothing and never runs on the MIB.
 * Keep this separate from the media profile tests, which do not require navsd.
 */
final class NativeArrowFields {
    static void mqb(ManeuverDescriptor_Status status, int arrow, int direction) {
        status.maneuver_1.mainElement = arrow;
        status.maneuver_1.direction = direction;
    }

    static void pq(ManeuverDescriptor_StatusArray status, int arrow, int direction) {
        ManeuverDescriptor_ManeuverDescription entry =
                new ManeuverDescriptor_ManeuverDescription(status.getArrayHeader());
        entry.mainElement = arrow;
        entry.direction = direction;
        status.getArrayData().add(entry);
    }
}
