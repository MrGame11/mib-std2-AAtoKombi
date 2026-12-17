import de.aatokombi.Config;
import de.vw.mib.asl.internal.androidauto.target.NavigationHandler;
import de.vw.mib.bap.datatypes.BAPString;
import de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay;
import de.vw.mib.bap.mqbab2.navsd.functions.NavOutput;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;

/** Exercise both real renderers against the selected firmware's serializer field descriptors. */
public final class AudioProfileTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    // HostHmiRunner deliberately throws on every stock method. An unavailable source
    // getter must reach the original process(), and teardown must detach the stage first.
    private static void checkDelegation(Object stage, String pkg) throws Exception {
        Field active = Class.forName(pkg + "StationDisplay").getDeclaredField("INSTANCE");
        active.setAccessible(true);
        active.set(null, stage);
        for (String action : new String[]{"process", "uninitialize"}) {
            try {
                if (action.equals("process")) stage.getClass().getMethod(action, int.class).invoke(stage, -1);
                else stage.getClass().getMethod(action).invoke(stage);
                throw new AssertionError("Did not call stock " + action);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                check(cause instanceof UnsupportedOperationException
                        && cause.getMessage().endsWith("/CurrentStationInfo." + action), cause.toString());
            }
        }
        check(active.get(null) == null, "detached on uninitialize");
    }

    private static void test(boolean pq, boolean compat) throws Exception {
        String stack = pq ? "mqbpq" : "mqbab2";
        String base = "de.vw.mib.bap." + stack;
        String pkg = base + ".audiosd.functions.";
        if (compat) {
            Object factory = Class.forName(pkg + "AudioSDBindingFactoryAll").newInstance();
            Object stage = factory.getClass().getMethod("createNewCurrentStationInfoStage").invoke(factory);
            check(stage.getClass().getName().equals(pkg + "AAStationInfo"), stack + " binding");
            check(stage.getClass().getSuperclass().getName().equals(pkg + "CurrentStationInfo"), "stock parent");
            checkDelegation(stage, pkg);
        }
        Class<?> status = Class.forName(base + ".generated.audiosd.serializer.CurrentStationInfo_Status");
        Object entity = status.newInstance();
        String[] fields = pq ? new String[]{"infotext_1", "infotext_2", "infotext_3"}
                : new String[]{"primaryInformation", "secondaryInformation", "tertiaryInformation",
                               "quaternaryInformation"};
        BAPString[] rows = new BAPString[fields.length];
        for (int i = 0; i < fields.length; i++) {
            Field field = status.getField(fields[i]);
            field.setAccessible(true);
            field.set(entity, rows[i] = new BAPString());
        }
        Method render = Class.forName(pkg + "StationDisplay").getDeclaredMethod("render", status, int.class);
        render.setAccessible(true);
        NavigationHandler.aaRouteGuidanceActive = false;
        StationDisplay.mediaTitle = null;
        check(!StationDisplay.hasContent(), "no override at boot");
        StationDisplay.mediaTitle = "Song";
        StationDisplay.mediaArtist = "Artist";
        StationDisplay.mediaAlbum = "Album";
        StationDisplay.mediaDurSec = 200;
        render.invoke(null, entity, 2);
        check("Apple CarPlay".equals(rows[0].value), "non-AA source");
        render.invoke(null, entity, 3);
        check("Song".equals(rows[pq ? 1 : 0].value), stack + " title");
        check("Artist".equals(rows[pq ? 0 : 1].value), stack + " artist");
        if (!pq || !Config.SHOW_MEDIA_PROGRESS) check("Album".equals(rows[2].value), "album");

        NavigationHandler.aaRouteGuidanceActive = true;
        StationDisplay.navPrimary = "100 m";
        StationDisplay.navSecondary = "Park";
        StationDisplay.navTertiary = "Left";
        StationDisplay.navQuaternary = "1 km";
        check(StationDisplay.hasContent(), "navigation active");
        render.invoke(null, entity, 3);
        check("100 m".equals(rows[0].value) && "Park".equals(rows[1].value), stack + " navigation");
        check((pq ? "Left 1 km" : "Left").equals(rows[2].value), stack + " turn");
        if (!pq) check("1 km".equals(rows[3].value), "MQB destination");
        NavigationHandler.aaRouteGuidanceActive = false;
        StationDisplay.mediaTitle = null;
        check(!StationDisplay.hasContent(), "stock fallback on disconnect");
    }

    public static void main(String[] args) throws Exception {
        String profile = System.getProperty("profile");
        boolean compat = !profile.equals("standard");
        if (compat) {
            check(!Config.SHOW_COVER_ART, "stock target cannot apply AA cover art");
            for (Field field : Config.class.getFields()) {
                if (field.getName().matches("MFA_UP_DOWN_SWITCH|TEST_AA_NAV_CANCEL|TEST_LOG_MFA_KEYS|TEST_LOG_NAV_CANCEL"))
                    check(!field.getBoolean(null), "unsafe legacy switch " + field.getName());
            }
        }
        if (profile.equals("media") || profile.equals("native02")) {
            check(!NavOutput.useNativeNavigation(), "media fallback before NavSD initialization");
            if (profile.equals("media")) check(!Config.SUPPRESS_NAV_ACTIVE_PLACEHOLDER, "stock placeholder");
        }
        test(false, compat);
        test(true, compat);
        System.out.println("AudioProfileTest PASS: " + profile + " MQB + PQ");
    }
}
