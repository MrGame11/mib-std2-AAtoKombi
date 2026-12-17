import de.aatokombi.Config;
import de.vw.mib.asl.internal.androidauto.target.NavigationHandler;
import de.vw.mib.bap.datatypes.BAPEntity;
import de.vw.mib.bap.functions.*;
import de.vw.mib.bap.mqbab2.audiosd.functions.StationDisplay;
import de.vw.mib.bap.mqbab2.navsd.functions.AANavReader;
import de.vw.mib.bap.mqbab2.navsd.functions.NavOutput;
import de.vw.mib.bap.mqbab2.navsd.functions.NavState;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/**
 * Drive the actual reader, generated factories, delegates and iterators. Substitute
 * recording doubles for final stock stages. No converted JXE method runs on the host.
 */
public final class Native02Test {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static Object proxy(InvocationHandler handler, Class<?>... types) {
        return Proxy.newProxyInstance(Native02Test.class.getClassLoader(), types, handler);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object call(Object o, String name, Object... args) throws Exception {
        for (Method m : o.getClass().getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                return m.invoke(o, args);
            }
        }
        throw new NoSuchMethodException(name);
    }

    private final String base;
    private final boolean pq;
    private final Object reader;
    private final Method process;
    private final Class<?> stage, context;
    private final Object factory;
    private final Map<Integer, Object> stages = new HashMap<>();
    private final List<Integer> queue = new ArrayList<>();
    private final List<String> sends = new ArrayList<>();
    private boolean coded, fail, placeholder;
    private int element, direction, level, distance, percent, bar, route, type, requests;
    private String road, sign, sides;
    private int destination, unit, minute, hour, format;
    private boolean laneSetup = true, lanesOn;
    private int[] directions, recommendations, types;

    private Native02Test(boolean pq) throws Exception {
        this.pq = pq;
        base = "de.vw.mib.bap." + (pq ? "mqbpq" : "mqbab2");
        stage = Class.forName(base + ".common.api.stages.BAPStage");
        context = Class.forName(base + ".common.api.stages.BAPStageContext");
        factory = Class.forName(base + ".navsd.functions.NavSDBindingFactoryAll").newInstance();
        Constructor<?> ctor = AANavReader.class.getDeclaredConstructor(NavigationHandler.class);
        ctor.setAccessible(true);
        reader = ctor.newInstance(new NavigationHandler());
        process = AANavReader.class.getDeclaredMethod("processFrame", String[].class);
        process.setAccessible(true);
        Class<?> audio = Class.forName(base + ".audiosd.functions.StationDisplay");
        field(audio, "INSTANCE").set(null, Class.forName(base + ".audiosd.functions.CurrentStationInfo").newInstance());
    }

    private void configure() throws Exception {
        Class<?> manager = Class.forName(base + ".ServiceManager");
        Constructor<?> ctor = manager.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object service = ctor.newInstance();
        Field cfg = manager.getField("configurationManager");
        cfg.set(service, proxy((o, m, args) -> {
            check(m.getName().equals("isFeatureFlagSet") && (int)args[0] == 281, "navigation feature");
            return coded;
        }, cfg.getType()));
        Field dispatcher = manager.getField("bapDispatcher");
        dispatcher.set(service, proxy((o, m, args) -> {
            check(m.getName().equals("processDatapoolChangeWithThreadChange") && (int)args[0] == 50
                    && (int)args[2] == -1, "wrong BAP dispatch");
            queue.add((Integer)args[1]);
            return null;
        }, dispatcher.getType()));
        manager.getField("serviceManager").set(null, service);
    }

    private final PropertyListener sink = new PropertyListener() {
        public boolean statusProperty(BAPEntity value, Property source) {
            try {
                if (value.getClass().getName().endsWith("ActiveRgType_Status"))
                    type = value.getClass().getField("rgtype").getInt(value);
                else route = value.getClass().getField("rg_Status").getInt(value);
                return true;
            } catch (Exception e) { throw new AssertionError(e); }
        }
        public boolean statusAckProperty(BAPEntity value, Property source) { throw new AssertionError(); }
        public void requestError(int code, BAPFunction source) { throw new AssertionError(); }
    };

    private Object pool() {
        return proxy((o, m, a) -> {
            switch (m.getName()) {
                case "getBoolean": return (int)a[0] != 731 || laneSetup;
                case "getLogicalControlUnitID": return 50;
                case "getInteger": return (int)a[0] == 1584 ? 8 : 0;
                case "getIntegerListValue": return 57;
                case "getStringListValue": return "Stock road";
                case "getIntegerListIterator":
                case "getStringListIterator": return null;
                case "getPropertyListener": return sink;
                default: throw new AssertionError(m);
            }
        }, context);
    }

    private int number(Object delegate, int col) throws Exception {
        Object row = call(delegate, "getIntegerListIterator", 751, col);
        if (row == null) return -1;
        check((int)call(row, "size") == 1 && (boolean)call(row, "hasNext"), "one maneuver");
        int value = (int)call(row, "nextInteger");
        check(!(boolean)call(row, "hasNext"), "iterator consumed");
        return value;
    }

    private int[] lanes(Object delegate, int column) throws Exception {
        Object values = call(delegate, "getIntegerListIterator", 742, column);
        if (values == null) return null;
        int[] data = new int[(int)call(values, "size")];
        for (int i = 0; i < data.length; i++) {
            check((boolean)call(values, "hasNext"), "lane iterator");
            data[i] = (int)call(values, "nextInteger");
        }
        check(!(boolean)call(values, "hasNext"), "end of lane column");
        return data;
    }

    private final class Stock implements InvocationHandler {
        final String name;
        Object delegate;
        boolean initialized;

        Stock(String name) { this.name = name; }

        private void report(Object o, PropertyListener listener) throws Exception {
            boolean symbols = name.equals("ActiveRgType");
            String status = symbols ? "ActiveRgType_Status" : pq ? "RouteGuidance_Status_Status" : "RG_Status_Status";
            BAPEntity e = (BAPEntity)Class.forName(base + ".generated.navsd.serializer." + status).newInstance();
            if (symbols) e.getClass().getField("rgtype").setInt(e, 3);
            // Stock may report inactive even when the data pool says active (cached override).
            check(listener.statusProperty(e, (Property)o), "listener result");
        }

        public Object invoke(Object o, Method m, Object[] args) throws Exception {
            switch (m.getName()) {
                case "getFunctionId": return functionId(name);
                case "setDelegate": delegate = args[0]; return null;
                case "init": initialized = true; return null;
                case "uninitialize": initialized = false; return null;
                case "getArray": requests++; return null;
                case "setGetProperty": report(o, (PropertyListener)args[1]); return null;
                case "process": break;
                default: throw new AssertionError(m);
            }
            check(initialized, "detached stage received an update");
            sends.add(name);
            switch (name) {
                case "ManeuverDescriptor":
                    if (fail) { fail = false; throw new IllegalStateException("test failure"); }
                    element = number(delegate, 0);
                    direction = number(delegate, 1);
                    level = number(delegate, 2);
                    Object row = call(delegate, "getStringListIterator", 751, 3);
                    sides = row == null ? null : (String)call(row, "nextString");
                    break;
                case "DistanceToNextManeuver":
                    distance = (int)call(delegate, "getIntegerListValue", 741, 0);
                    bar = (int)call(delegate, "getIntegerListValue", 741, 2);
                    percent = (int)call(delegate, "getIntegerListValue", 741, 3);
                    check((int)call(delegate, "getInteger", 732, 0) == (NavState.ACTIVE && distance != 57 ? 1 : 0),
                            "guidance active for formatter");
                    check((int)call(delegate, "getInteger", 1584, 0) == 8, "stock unit setting");
                    break;
                case "LaneGuidance":
                    lanesOn = (boolean)call(delegate, "getBoolean", 731, true);
                    directions = lanes(delegate, 0);
                    Object labels = call(delegate, "getStringListIterator", 742, 1);
                    types = lanes(delegate, 2);
                    recommendations = lanes(delegate, 6);
                    if (directions != null) {
                        check((int)call(labels, "size") == directions.length, "side street column");
                        for (int i = 3; i <= 5; i++)
                            check(lanes(delegate, i).length == directions.length, "lane marking column");
                    }
                    break;
                case "DistanceTimeToDestination":
                case "DistanceToDestination":
                    destination = (int)call(delegate, "getIntegerListValue", 749, 0);
                    unit = (int)call(delegate, "getIntegerListValue", 749, 1);
                    if (!pq) {
                        check((int)call(delegate, "getInteger", 732, 0) == (unit == 255 ? 1 : 0), "destination validity");
                        break;
                    }
                    // PQ combines distance and time in one stage.
                case "TimeToDestination":
                    format = (int)call(delegate, "getInteger", 1110059, 0);
                    minute = (int)call(delegate, "getIntegerListValue", 1110060, 1);
                    hour = (int)call(delegate, "getIntegerListValue", 1110060, 2);
                    break;
                case "InfoStates":
                    placeholder = (boolean)call(delegate, "getBoolean", 3110002, false);
                    check((boolean)call(delegate, "getBoolean", 3010002, false), "CarPlay unchanged");
                    break;
                case "TurnToInfo":
                    road = (String)call(delegate, "getStringListValue", 744, 0);
                    sign = (String)call(delegate, "getStringListValue", 744, 1);
                    break;
                default:
                    report(o, ((BAPFunctionControllerDelegate)delegate).getPropertyListener((BAPFunctionController)o));
            }
            return null;
        }
    }

    private int functionId(String name) {
        switch (name) {
            case "ActiveRgType": return 39;
            case "InfoStates": return 38;
            case "RGStatus":
            case "RouteGuidanceStatus": return 17;
            case "DistanceToNextManeuver": return 18;
            case "TurnToInfo": return 20;
            case "DistanceToDestination":
            case "DistanceTimeToDestination": return 21;
            case "TimeToDestination": return 22;
            case "ManeuverDescriptor": return pq ? 22 : 23;
            case "LaneGuidance": return 24;
            default: throw new AssertionError(name);
        }
    }

    private Object attach(String name) throws Exception {
        Object binding = call(factory, "createNew" + name + "Stage");
        Class<?> wrapper = binding.getClass();
        Class<?> parent = wrapper.getSuperclass();
        boolean array = name.equals("LaneGuidance") || (pq && name.equals("ManeuverDescriptor"));
        Class<?> kind = array ? Array.class : Property.class;
        Object original = field(parent, "stock").get(binding);
        check(original.getClass().getName().equals(base + ".navsd.functions." + name)
                && kind.isInstance(original) && kind.isInstance(binding), name + " factory binding");
        Constructor<?> ctor = wrapper.getDeclaredConstructor(NavOutput.class, int.class, stage);
        ctor.setAccessible(true);
        Object testStage = ctor.newInstance(field(parent, "output").get(binding), field(parent, "slot").get(binding),
                proxy(new Stock(name), stage, kind));
        stages.put(functionId(name), testStage);
        call(testStage, "setDelegate", pool());
        call(testStage, "init", (Object)null);
        return testStage;
    }

    private void dispatch() throws Exception {
        while (!queue.isEmpty()) call(stages.get(queue.remove(0)), "process", -1);
    }

    private void frame(String line) throws Exception {
        process.invoke(reader, (Object)new String[]{line, null, null, null});
        dispatch();
    }

    private void extras(int seq) throws Exception {
        process.invoke(reader, (Object)new String[]{seq + " 1 4 2 0 0 80 10 0 1 42 East",
                "2 8 8 8 11 2 2 2 2 2", "3 80 m", "4 4567 3720"});
        dispatch();
        check(destination == 4567 && unit == 255 && minute == 2 && hour == 1 && format == 0,
                "destination meters and remaining time");
        if (!pq) {
            check(lanesOn == laneSetup && directions.length == 6 && directions[0] == 192
                    && recommendations[0] == 2 && recommendations[1] == 0, "MQB lane display");
            check(types[0] == 23 && types[1] == 1, "MQB lane overflow");
        }
    }

    private void stock() {
        check(destination == 57 && minute == 57 && (pq || directions == null), "stock destination and lanes");
        check(route == 0 && (pq || (type == 3 && placeholder)) && element == -1 && distance == 57 && "Stock road".equals(road),
                "stock route, format, maneuvers and street restored");
    }

    private void test() throws Exception {
        String left = "1 1 4 1 0 0 150 20 0 1 42 Mill Road";
        check(call(factory, "createNewCompassInfoStage").getClass().getName().endsWith(".CompassInfo"), "stock compass");
        Object symbols = pq ? null : attach("ActiveRgType");
        Object info = pq ? null : attach("InfoStates");
        Object lanes = pq ? null : attach("LaneGuidance");
        Object trip = attach(pq ? "DistanceTimeToDestination" : "DistanceToDestination");
        Object time = pq ? null : attach("TimeToDestination");
        Object status = attach(pq ? "RouteGuidanceStatus" : "RGStatus");
        Object maneuver = attach("ManeuverDescriptor");
        Object meters = attach("DistanceToNextManeuver");
        frame(left);
        check(!NavState.ACTIVE && NavigationHandler.aaRouteGuidanceActive, "audio starts first");
        Object street = attach("TurnToInfo");
        frame(left);
        check(!NavOutput.useNativeNavigation(), "no configuration yet");
        configure();
        frame(left);
        check(sends.isEmpty() && StationDisplay.navPrimary != null, "uncoded unit stays on media");
        coded = true;
        process.invoke(reader, (Object)new String[]{left, null, null, null});
        if (!pq) {
            ((Property)symbols).setGetProperty(null, sink);
            check(type == 0, "direct type response before queued AA update");
        }
        dispatch();
        check(NavState.ACTIVE && StationDisplay.navPrimary == null && !NavigationHandler.aaRouteGuidanceActive,
                "same sequence moves to native, media released");
        check(route == 1 && element == 13 && direction == 64 && level == 0 && sides.isEmpty(), "native left");
        check(distance == 150 && bar == 1 && percent == 50 && road.equals("Mill Road") && sign.isEmpty(), "next turn");
        int count = sends.size();
        frame(left);
        check(sends.size() == count && count == (pq ? 5 : 9), "no repeated traffic");
        if (pq) {
            ((Array)maneuver).getArray(null, null);
            check(requests == 1, "PQ GetArray forwarded");
        } else {
            check(placeholder != Config.SUPPRESS_NAV_ACTIVE_PLACEHOLDER, "only mask the AA placeholder");
            check(type == 0 && sends.get(0).equals("ActiveRgType"), "MQB symbol guidance first");
            ((Property)symbols).setGetProperty(null, sink);
            check(type == 0, "MQB direct type response");
        }
        extras(2);
        laneSetup = false;
        extras(3);
        laneSetup = true;
        check(direction == 192, "right");
        frame("4 1 12 2 90 2 50 5 0 1 42 Circle");
        check(destination == -1 && unit == 0 && minute == -1 && hour == -1, "missing destination");
        check(pq || (!lanesOn && directions.length == 0), "clear lanes");
        check(element == 21 && direction == 192 && !sides.isEmpty(), "roundabout and exit geometry");
        frame("5 3 12 2 90 2 50 5 0 1 42 Circle");
        check(route == 1 && "Rerouting...".equals(road), "rerouting");
        frame("6 1 4 1 0 0 5000 200 0 1 42 Next");
        check(element == 11 && direction == 0 && bar == 0 && sides.isEmpty(), "deferred maneuver");
        process.invoke(reader, (Object)new String[]{"7 2 0 0 0 0 0 0 0 1 42 ", null, null, null});
        if (!pq) {
            ((Property)symbols).setGetProperty(null, sink);
            check(type == 3, "restore direct type response before queued stock refresh");
        }
        dispatch();
        stock();
        // Disconnect before queued callbacks start. A late event must see stock data.
        process.invoke(reader, (Object)new String[]{left, null, null, null});
        check(!queue.isEmpty() && route == 0, "queued for BAP thread");
        frame("1 1 4 1 0 0 150 20 0 0 42 Mill Road");
        stock();
        frame("1 1 4 1 0 0 150 20 0 1 43 Mill Road");
        check(route == 1, "next session");
        field(AANavReader.class, "lastSeqChangeMs").setLong(reader, 0);
        frame("1 1 4 1 0 0 150 20 0 1 43 Mill Road");
        stock();
        frame(left);
        coded = false;
        frame(left);
        stock();
        check(NavigationHandler.aaRouteGuidanceActive, "lost feature returns to media");
        coded = true;
        frame(left);
        call(street, "uninitialize");
        frame(left);
        check(!NavState.ACTIVE && StationDisplay.navPrimary != null, "teardown returns to media");
        if (!pq) {
            ((Property)symbols).setGetProperty(null, sink);
            check(type == 3, "cached AA inputs cleared during teardown");
        }
        call(street, "init", (Object)null);
        frame(left);
        check(route == 1 && NavState.ACTIVE, "reinitialized stages");
        fail = true;
        String fault = "2 1 4 2 0 0 50 10 0 1 42 South";
        frame(fault);
        stock();
        frame(fault);
        check(!NavState.ACTIVE && StationDisplay.navPrimary != null, "failed stage returns to media");
        frame("3 2 0 0 0 0 0 0 0 1 42 ");
        check(StationDisplay.navPrimary == null && !NavigationHandler.aaRouteGuidanceActive, "media cleared");
        for (Object s : new Object[]{street, meters, maneuver, status, info, symbols, lanes, trip, time}) if (s != null) call(s, "uninitialize");
        field(Class.forName(base + ".audiosd.functions.StationDisplay"), "INSTANCE").set(null, null);
        check(!NavOutput.useNativeNavigation(), "detached");
    }

    public static void main(String[] args) throws Exception {
        new Native02Test(false).test();
        new Native02Test(true).test();
        System.out.println("Native02Test PASS: MQB + PQ");
    }
}
