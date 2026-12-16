import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarFile;
import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.tree.*;

/**
 * JDK 8 build tool only. Read the unit's own simple AudioSD factory bindings.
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

    private static void generate(JarFile firmware, String stack, Path out) throws Exception {
        String base = "de/vw/mib/bap/" + stack + "/";
        String pkg = base + "audiosd/functions/";
        String name = pkg + "AudioSDBindingFactoryAll";
        String api = base + "generated/audiosd/AudioSDBindingFactory";
        String stage = base + "common/api/stages/BAPStage";
        ClassNode factory = new ClassNode();
        require(firmware.getEntry(name + ".class") != null, name);
        try (InputStream input = firmware.getInputStream(firmware.getEntry(name + ".class"))) {
            new ClassReader(input).accept(factory, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        require(factory.name.equals(name) && factory.superName.equals("java/lang/Object")
                && factory.interfaces.size() == 1 && factory.interfaces.contains(api)
                && factory.fields.isEmpty(), name);

        List<String> lines = new ArrayList<>();
        lines.add("package " + pkg.substring(0, pkg.length()-1).replace('/', '.') + ";");
        lines.add("public class AudioSDBindingFactoryAll implements " + api.replace('/', '.') + " {");
        boolean init = false, bound = false;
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
                if (m.name.equals("createNewCurrentStationInfoStage")) {
                    require(type.equals(pkg + "CurrentStationInfo"), where);
                    type = pkg + "AAStationInfo";
                    bound = true;
                }
                result = "new " + type.substring(pkg.length()) + "()";
            }
            lines.add("    public " + stage.replace('/', '.') + " " + m.name + "() { return " + result + "; }");
        }
        require(init && bound, name + " missing CurrentStationInfo binding or constructor");
        lines.add("}");
        Path file = out.resolve(name + ".java");
        Files.createDirectories(file.getParent());
        Files.write(file, lines, StandardCharsets.UTF_8);
        System.out.println("  " + name + ": " + (factory.methods.size()-1) + " bindings, CurrentStationInfo -> AAStationInfo");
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
                AbstractInsnNode id = code.get(2);
                if (id.getOpcode() == SIPUSH) {
                    if (((IntInsnNode)id).operand != key) continue;
                } else if (id.getOpcode() == LDC) {
                    Object constant = ((LdcInsnNode)id).cst;
                    if (!Integer.valueOf(key).equals(constant) &&
                            !Integer.valueOf(Integer.reverseBytes(key)).equals(constant)) continue;
                } else continue;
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
            String name = base + "audiosd/api/stages/CurrentStationInfoStage.class";
            ClassNode stage = new ClassNode();
            require(firmware.getEntry(name) != null, name);
            try (InputStream input = firmware.getInputStream(firmware.getEntry(name))) {
                new ClassReader(input).accept(stage, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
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

    public static void main(String[] args) throws Exception {
        try (JarFile firmware = new JarFile(args[0])) {
            for (String stack : new String[]{"mqbab2", "mqbpq"}) {
                generate(firmware, stack, Paths.get(args[1]));
                station(firmware, stack, Paths.get(args[1]), args[2].equals("media"));
            }
        }
    }
}
