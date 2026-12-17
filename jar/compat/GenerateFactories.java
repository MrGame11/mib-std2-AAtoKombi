import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.tree.*;

/**
 * JDK 8 build tool only. Read the unit's own simple AudioSD and NavSD factory bindings.
 * Converted JXE method bodies are not safe to run or copy into a bootclasspath JAR.
 * Accept only a trivial constructor and methods returning null or a new stage.
 */
public final class GenerateFactories implements Opcodes {
    private static void require(boolean valid, String where) {
        if (!valid) throw new IllegalArgumentException("Unsupported HMI factory: " + where);
    }

    private static boolean constructor(AbstractInsnNode insn, String owner) {
        if (insn.getOpcode() != INVOKESPECIAL) return false;
        MethodInsnNode call = (MethodInsnNode)insn;
        return call.owner.equals(owner) && call.name.equals("<init>") && call.desc.equals("()V");
    }

    private static ClassNode read(JarFile firmware, String name) throws Exception {
        require(firmware.getEntry(name + ".class") != null, name);
        ClassNode node = new ClassNode();
        try (InputStream input = firmware.getInputStream(firmware.getEntry(name + ".class"))) {
            new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return node;
    }

    private static void generate(JarFile firmware, String stack, Path out, boolean nav) throws Exception {
        String base = "de/vw/mib/bap/" + stack + "/";
        String service = nav ? "navsd" : "audiosd";
        String pkg = base + service + "/functions/";
        String factoryName = nav ? "NavSDBindingFactoryAll" : "AudioSDBindingFactoryAll";
        String name = pkg + factoryName;
        String api = base + "generated/" + service + "/" + (nav ? "NavSD" : "AudioSD") + "BindingFactory";
        String stage = base + "common/api/stages/BAPStage";
        ClassNode factory = read(firmware, name);
        require(factory.name.equals(name) && factory.superName.equals("java/lang/Object")
                && factory.interfaces.size() == 1 && factory.interfaces.contains(api)
                && factory.fields.isEmpty(), name);

        List<String> lines = new ArrayList<>();
        lines.add("package " + pkg.substring(0, pkg.length()-1).replace('/', '.') + ";");
        boolean pq = stack.equals("mqbpq");
        Map<String, String> bindings = new LinkedHashMap<>();
        if (nav) {
            lines.add("import de.vw.mib.bap.mqbab2.navsd.functions.NavOutput;");
            bindings.put(pq ? "RouteGuidanceStatus" : "RGStatus", "STATUS");
            bindings.put("ManeuverDescriptor", "MANEUVER");
            bindings.put("DistanceToNextManeuver", "DISTANCE");
            bindings.put("TurnToInfo", "STREET");
            bindings.put(pq ? "DistanceTimeToDestination" : "DistanceToDestination", "DESTINATION");
            if (!pq) {
                bindings.put("TimeToDestination", "TIME");
                bindings.put("LaneGuidance", "LANES");
                bindings.put("ActiveRgType", "TYPE");
                bindings.put("InfoStates", "INFO");
            }
        } else {
            bindings.put("CurrentStationInfo", "AAStationInfo");
        }
        lines.add("public class " + factoryName + " implements " + api.replace('/', '.') + " {");
        if (nav) lines.add("    private final NavOutput output = new NavOutput(" + pq + ");");
        boolean init = false;
        for (MethodNode m : factory.methods) {
            String where = name + "." + m.name;
            // jxe2jar can retain the J9-specific 0x2000 flag on constructors.
            int access = m.name.equals("<init>") ? (m.access & ~0x2000) : m.access;
            require(access == ACC_PUBLIC && m.tryCatchBlocks.isEmpty(), where);
            InsnList code = m.instructions;
            while (code.size() > 0 && code.getLast().getOpcode() == NOP) code.remove(code.getLast());
            if (m.name.equals("<init>")) {
                require(m.desc.equals("()V") && code.size() == 3 && code.get(0).getOpcode() == ALOAD
                        && ((VarInsnNode)code.get(0)).var == 0 && constructor(code.get(1), factory.superName)
                        && code.get(2).getOpcode() == RETURN, where);
                init = true;
                continue;
            }
            require(m.name.matches("createNew[A-Za-z0-9_]+Stage") && m.desc.equals("()L" + stage + ";")
                    && code.size() > 0 && code.getLast().getOpcode() == ARETURN, where);
            String result;
            if (code.size() == 2 && code.get(0).getOpcode() == ACONST_NULL) {
                result = "null";
            } else {
                require(code.size() == 4 && code.get(0).getOpcode() == NEW
                        && code.get(1).getOpcode() == DUP, where);
                String type = ((TypeInsnNode)code.get(0)).desc;
                require(type.matches(pkg + "[A-Za-z0-9_]+") && constructor(code.get(2), type), where);
                String simple = type.substring(pkg.length());
                result = "new " + simple + "()";
                if (bindings.containsKey(simple)) {
                    require(m.name.equals("createNew" + simple + "Stage"), where);
                    String role = bindings.remove(simple);
                    if (nav) {
                        require(read(firmware, type).superName.equals(base + "navsd/api/stages/" + simple + "Stage"), type);
                        boolean array = role.equals("LANES") || (pq && role.equals("MANEUVER"));
                        String kind = array ? "Rows" : "Value";
                        result = "new AANavStage." + kind + "(output, NavOutput." + role + ", " + result + ")";
                    } else {
                        result = "new " + role + "()";
                    }
                }
            }
            lines.add("    public " + stage.replace('/', '.') + " " + m.name + "() { return " + result + "; }");
        }
        require(init && bindings.isEmpty(), name + " missing constructor or bindings " + bindings.keySet());
        lines.add("}");
        Path file = out.resolve(name + ".java");
        Files.createDirectories(file.getParent());
        Files.write(file, lines, StandardCharsets.UTF_8);
        System.out.println("  " + name + ": " + (factory.methods.size()-1) + " bindings");
    }

    // jxe2jar can byte-swap large (ldc) integers. No converted constants run on the unit.
    private static boolean keyMatches(AbstractInsnNode id, int key) {
        if (id.getOpcode() == SIPUSH) return ((IntInsnNode)id).operand == key;
        if (id.getOpcode() != LDC) return false;
        Object constant = ((LdcInsnNode)id).cst;
        return Integer.valueOf(key).equals(constant) || Integer.valueOf(Integer.reverseBytes(key)).equals(constant);
    }

    // Older builds retain public lifecycle/serializer names but rename protected accessors.
    // Identify integer getters by the datapool key consumed by BAPStageContext.getInteger.
    // jxe2jar byte-swaps large (ldc) integers. Call the original getter on-device in both cases.
    private static String getter(ClassNode stage, String desc, int key) {
        String found = null;
        for (MethodNode m : stage.methods) {
            if (!m.desc.equals("()" + desc) || (m.access & ACC_PROTECTED) == 0) continue;
            if (key != 0) {
                InsnList code = m.instructions;
                if (code.size() < 5 || code.get(1).getOpcode() != GETFIELD
                        || code.get(3).getOpcode() != ICONST_0 || code.get(4).getOpcode() != INVOKEINTERFACE)
                    continue;
                MethodInsnNode call = (MethodInsnNode)code.get(4);
                if (!call.owner.endsWith("/BAPStageContext") || !call.name.equals("getInteger")
                        || !call.desc.equals("(II)I")) continue;
                if (!keyMatches(code.get(2), key)) continue;
            }
            require(found == null && m.name.matches("[A-Za-z_$][A-Za-z0-9_$]*"), stage.name + " ambiguous " + desc + "/" + key);
            found = m.name;
        }
        require(found != null, stage.name + " missing getter " + desc + "/" + key);
        return found;
    }

    private static void station(JarFile firmware, String stack, Path out, boolean media) throws Exception {
        String base = "de/vw/mib/bap/" + stack + "/";
        String source = "getCurrentAudioComponent()";
        String connection = "getSmarphoneIntegrationConnectionType()";
        String status = "dequeueBAPEntity", delegate = "getDelegate";
        if (media) {
            ClassNode stage = read(firmware, base + "audiosd/api/stages/CurrentStationInfoStage");
            source = getter(stage, "I", 1470) + "()";
            connection = getter(stage, "I", 2910004) + "()";
            status = getter(stage, "L" + base + "generated/audiosd/serializer/CurrentStationInfo_Status;", 0);
            delegate = getter(stage, "Lde/vw/mib/bap/functions/BAPFunctionControllerDelegate;", 0);
        } else if (stack.equals("mqbab2")) {
            source = "getSoundService().getCurrentAudioComponent()";
            connection = "getSmartphoneIntegrationService().getSmarphoneIntegrationActiveConnectionType()";
        }
        System.out.println("  " + stack + " audio=" + source + " connection=" + connection
                + " status=" + status + " delegate=" + delegate);
        String template = new String(Files.readAllBytes(Paths.get("compat/AAStationInfo.java.in")), StandardCharsets.UTF_8);
        String text = template.replace("@STACK@", stack).replace("@SOURCE@", source)
                .replace("@CONNECTION@", connection).replace("@STATUS@", status).replace("@DELEGATE@", delegate);
        Files.write(out.resolve(base + "audiosd/functions/AAStationInfo.java"), text.getBytes(StandardCharsets.UTF_8));
    }

    // P0253T has no ConfigurationService. Check the original decision for the no-navigation
    // factory on each stack. Neither the controller class nor its method has a stable name.
    private static void navigationFlag(JarFile firmware, String base) throws Exception {
        String noNav = base + "navsd/functions/NavSDBindingFactoryNarNoNavi";
        int matches = 0;
        for (Enumeration<JarEntry> entries = firmware.entries(); entries.hasMoreElements();) {
            String path = entries.nextElement().getName();
            if (!path.startsWith(base + "navsd/controller/") || !path.endsWith(".class")) continue;
            for (MethodNode method : read(firmware, path.substring(0, path.length()-6)).methods) {
                for (AbstractInsnNode n : method.instructions.toArray()) {
                    if (n.getOpcode() != NEW || !((TypeInsnNode)n).desc.equals(noNav)) continue;
                    require(n.getPrevious() != null && n.getPrevious().getOpcode() == ALOAD, path);
                    AbstractInsnNode jump = n.getPrevious().getPrevious();
                    require(jump != null && jump.getOpcode() == IFNE && jump.getPrevious() != null
                            && jump.getPrevious().getOpcode() == INVOKEINTERFACE, path);
                    MethodInsnNode call = (MethodInsnNode)jump.getPrevious();
                    AbstractInsnNode key = call.getPrevious();
                    require(call.owner.equals("de/vw/mib/configuration/ConfigurationManager")
                            && call.name.equals("isFeatureFlagSet") && call.desc.equals("(I)Z")
                            && key != null && key.getOpcode() == SIPUSH && ((IntInsnNode)key).operand == 281,
                            path + " navigation feature flag");
                    matches++;
                }
            }
        }
        require(matches == 1, base + " navigation selection");
    }

    // Reject a new or missing list layout even if its Java interfaces still compile.
    private static void inputs(JarFile firmware, String base, String function, boolean array,
                               int fid, String... required) throws Exception {
        ClassNode stage = read(firmware, base + "navsd/api/stages/" + function + "Stage");
        require(stage.interfaces.contains("de/vw/mib/bap/functions/" + (array ? "Array" : "Property")), stage.name);
        List<String> missing = new ArrayList<>(java.util.Arrays.asList(required));
        boolean id = false;
        for (MethodNode method : stage.methods) {
            InsnList code = method.instructions;
            if (method.name.equals("getFunctionId") && method.desc.equals("()I") && code.size() > 0
                    && code.getFirst().getOpcode() == BIPUSH && ((IntInsnNode)code.getFirst()).operand == fid)
                id = true;
            if (code.size() < 5 || code.get(1).getOpcode() != GETFIELD
                    || code.get(4).getOpcode() != INVOKEINTERFACE) continue;
            MethodInsnNode call = (MethodInsnNode)code.get(4);
            if (!call.owner.equals(base + "common/api/stages/BAPStageContext")) continue;
            int column = code.get(3).getOpcode() == BIPUSH ? ((IntInsnNode)code.get(3)).operand
                    : code.get(3).getOpcode() - ICONST_0;
            for (String input : required) {
                String[] parts = input.split("/");
                if (call.name.equals(parts[0]) && keyMatches(code.get(2), Integer.parseInt(parts[1]))
                        && column == Integer.parseInt(parts[2]))
                    missing.remove(input);
            }
        }
        require(id && missing.isEmpty(), stage.name + " function " + fid + " or inputs " + missing);
    }

    private static void navigation(JarFile firmware, String stack, Path out) throws Exception {
        boolean pq = stack.equals("mqbpq");
        String base = "de/vw/mib/bap/" + stack + "/";
        navigationFlag(firmware, base);
        inputs(firmware, base, pq ? "RouteGuidanceStatus" : "RGStatus", false, 17, "getInteger/732/0");
        inputs(firmware, base, "DistanceToNextManeuver", false, 18, "getInteger/732/0",
                "getIntegerListValue/741/0", "getIntegerListValue/741/2", "getIntegerListValue/741/3",
                "getIntegerListIterator/751/0");
        inputs(firmware, base, "TurnToInfo", false, 20, "getStringListValue/744/0", "getStringListValue/744/1");
        inputs(firmware, base, "ManeuverDescriptor", pq, pq ? 22 : 23, "getInteger/732/0",
                "getIntegerListIterator/751/0", "getIntegerListIterator/751/1",
                "getIntegerListIterator/751/2", "getStringListIterator/751/3");
        String destination = pq ? "DistanceTimeToDestination" : "DistanceToDestination";
        inputs(firmware, base, destination, false, 21, "getInteger/732/0",
                "getIntegerListValue/749/0", "getIntegerListValue/749/1");
        inputs(firmware, base, pq ? destination : "TimeToDestination", false, pq ? 21 : 22,
                "getInteger/732/0", "getInteger/1110059/0",
                "getIntegerListValue/1110060/1", "getIntegerListValue/1110060/2");
        if (!pq) {
            inputs(firmware, base, "LaneGuidance", true, 24, "getInteger/732/0", "getBoolean/731/1",
                    "getIntegerListIterator/742/0", "getStringListIterator/742/1", "getIntegerListIterator/742/2",
                    "getIntegerListIterator/742/3", "getIntegerListIterator/742/4",
                    "getIntegerListIterator/742/5", "getIntegerListIterator/742/6");
            inputs(firmware, base, "ActiveRgType", false, 39);
            inputs(firmware, base, "InfoStates", false, 38, "getBoolean/3110002/0");
        }

        generate(firmware, stack, out, true);
        String type = "de.vw.mib.bap.mqbab2.generated.navsd.serializer.ActiveRgType_Status";
        String template = new String(Files.readAllBytes(Paths.get("compat/native02/AANavStage.java.in")),
                StandardCharsets.UTF_8);
        String text = template.replace("@STACK@", stack)
                .replace("@STATUS@", pq ? "RouteGuidance_Status_Status" : "RG_Status_Status")
                .replace("@SYMBOLS@", pq ? "" : "if (value instanceof " + type + ") ((" + type + ")value).rgtype = 0;");
        Files.write(out.resolve(base + "navsd/functions/AANavStage.java"), text.getBytes(StandardCharsets.UTF_8));
    }

    public static void main(String[] args) throws Exception {
        try (JarFile firmware = new JarFile(args[0])) {
            for (String stack : new String[]{"mqbab2", "mqbpq"}) {
                if (args[2].equals("native02")) {
                    try {
                        navigation(firmware, stack, Paths.get(args[1]));
                    } catch (IllegalArgumentException unsupported) {
                        System.err.println(unsupported.getMessage());
                        System.exit(2);
                    }
                } else {
                    generate(firmware, stack, Paths.get(args[1]), false);
                    station(firmware, stack, Paths.get(args[1]), args[2].equals("media"));
                }
            }
        }
    }
}
