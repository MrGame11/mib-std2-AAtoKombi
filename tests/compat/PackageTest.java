import java.io.DataInputStream;
import java.io.File;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Check the deployable archive separately from the host test classpath. */
public final class PackageTest {
    private static void expect(JarFile jar, String name, boolean wanted) {
        if ((jar.getEntry(name + ".class") != null) != wanted)
            throw new AssertionError((wanted ? "Missing " : "Unexpected ") + name);
    }

    public static void main(String[] args) throws Exception {
        boolean standard = args[0].equals("standard");
        boolean native02 = args[0].equals("native02");
        boolean shadows = standard || args[0].equals("legacy");
        String base = "de/vw/mib/bap/";
        try (JarFile jar = new JarFile("jar/build/AAtoKombi.jar")) {
            for (Enumeration<JarEntry> list = jar.entries(); list.hasMoreElements();) {
                JarEntry entry = list.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class")) continue;
                try (DataInputStream data = new DataInputStream(jar.getInputStream(entry))) {
                    if (!name.startsWith("de/") || name.endsWith("/BAPString.class")
                            || data.readInt() != 0xcafebabe || data.readUnsignedShort() != 0
                            || data.readUnsignedShort() != 47) throw new AssertionError(name);
                    if (!standard) {
                        byte[] poolAndCode = new byte[(int) entry.getSize() - 8];
                        data.readFully(poolAndCode);
                        if (new String(poolAndCode, "ISO-8859-1").contains("org/dsi/ifc/androidauto2/"))
                            throw new AssertionError("Unexpected DSIAndroidAuto2 reference in " + name);
                    }
                }
            }
            expect(jar, "de/vw/mib/asl/internal/androidauto/target/AndroidAutoTarget", standard);
            expect(jar, "de/aatokombi/LegacyReaders", !standard);
            for (String stack : new String[]{"mqbab2", "mqbpq"}) {
                String audio = base + stack + "/audiosd/functions/";
                expect(jar, audio + "StationDisplay", true);
                expect(jar, audio + "CurrentStationInfo", standard);
                expect(jar, audio + "AudioSDBindingFactoryAll", !standard);
                expect(jar, audio + "AAStationInfo", !standard);
                String nav = base + stack + "/navsd/functions/";
                expect(jar, nav + "ManeuverDescriptor", shadows);
                expect(jar, nav + "NavSDBindingFactoryAll", native02);
                expect(jar, nav + "AANavStage", native02);
                expect(jar, nav + "NavSDBindingFactoryNarNoNavi", false);
            }
            String[] features = {"de/aatokombi/MfaViewKeys", base + "mqbab2/navsd/functions/RGActDeact",
                                 base + "mqbab2/audiosd/functions/DedicatedAudioControl"};
            for (String name : features)
                expect(jar, name, standard && new File("jar/src/" + name + ".java").exists());
        }
        System.out.println("PackageTest PASS: " + args[0]);
    }
}
