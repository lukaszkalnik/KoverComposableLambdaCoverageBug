import com.sun.jdi.*;
import com.sun.jdi.connect.*;
import com.sun.jdi.event.*;
import com.sun.jdi.request.*;

import java.util.*;

/**
 * Attaches to a Gradle build started with -Dorg.gradle.debug=true and logs, for one class, how the IntelliJ coverage
 * reporter builds the filtered class structure and merges the binary report into it.
 *
 * Usage: java tools/jdi/KoverMergeTracer.java [port] [class] [method prefix]
 */
public class KoverMergeTracer {
    static String target = "repro.MultilineLambdasKt";
    static String methodPrefix = "MlGraphicsLayer";

    static final String FILTER = "com.intellij.rt.coverage.instrumentation.filters.methods.KotlinLocalFunctionInsideIgnoredMethodFilter";
    static final String PROJECT_CONTEXT = "com.intellij.rt.coverage.instrumentation.data.ProjectContext";
    static final String CLASS_DATA = "com.intellij.rt.coverage.data.ClassData";
    static final String AGGREGATOR = "com.intellij.rt.coverage.aggregate.Aggregator";

    static VirtualMachine vm;
    static EventRequestManager erm;
    static final Set<ReferenceType> instrumented = new HashSet<>();
    static int step = 0;

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 5005;
        if (args.length > 1) target = args[1];
        if (args.length > 2) methodPrefix = args[2];
        vm = attach(port);
        erm = vm.eventRequestManager();
        for (String name : List.of(FILTER, PROJECT_CONTEXT, CLASS_DATA, AGGREGATOR)) {
            ClassPrepareRequest r = erm.createClassPrepareRequest();
            r.addClassFilter(name);
            r.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
            r.enable();
            for (ReferenceType rt : vm.classesByName(name)) setBreakpoints(rt);
        }
        log("attached to port " + port + ", tracing " + target + " / " + methodPrefix + "*");
        vm.resume();
        loop();
    }

    static VirtualMachine attach(int port) throws Exception {
        AttachingConnector c = Bootstrap.virtualMachineManager().attachingConnectors().stream()
                .filter(a -> a.name().equals("com.sun.jdi.SocketAttach")).findFirst().orElseThrow();
        Map<String, Connector.Argument> a = c.defaultArguments();
        a.get("hostname").setValue("localhost");
        a.get("port").setValue(Integer.toString(port));
        long deadline = System.currentTimeMillis() + 300_000;
        while (true) {
            try {
                return c.attach(a);
            } catch (java.io.IOException e) {
                if (System.currentTimeMillis() > deadline) throw e;
                Thread.sleep(1000);
            }
        }
    }

    static void setBreakpoints(ReferenceType rt) {
        if (!instrumented.add(rt)) return;
        for (Method m : rt.methods()) {
            String kind = null;
            switch (rt.name()) {
                case FILTER -> { if (m.name().equals("shouldIgnore")) kind = "shouldIgnore"; }
                case PROJECT_CONTEXT -> {
                    if (m.name().equals("addIgnoredLines")) kind = "addIgnoredLines";
                    if (m.name().equals("dropIgnoredLines") && m.argumentTypeNames().size() == 2
                            && m.argumentTypeNames().get(0).equals(CLASS_DATA)) kind = "dropIgnoredLines";
                }
                case CLASS_DATA -> { if (m.name().equals("mergeLines")) kind = "mergeLines"; }
                case AGGREGATOR -> {
                    if (m.name().equals("getProjectData")) kind = "getProjectData";
                    if (m.name().equals("mergeHits")) kind = "mergeHits";
                }
                default -> { }
            }
            if (kind == null || m.location() == null) continue;
            BreakpointRequest bp = erm.createBreakpointRequest(m.location());
            bp.putProperty("kind", kind);
            bp.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
            bp.enable();
        }
    }

    static void loop() throws Exception {
        EventQueue q = vm.eventQueue();
        while (true) {
            EventSet set = q.remove();
            for (Event e : set) {
                try {
                    if (e instanceof ClassPrepareEvent cpe) setBreakpoints(cpe.referenceType());
                    else if (e instanceof BreakpointEvent be) onBreakpoint(be);
                    else if (e instanceof MethodExitEvent me) onExit(me);
                    else if (e instanceof VMDeathEvent || e instanceof VMDisconnectEvent) {
                        log("VM disconnected");
                        return;
                    }
                } catch (Exception ex) {
                    log("tracer error: " + ex);
                }
            }
            set.resume();
        }
    }

    static void onBreakpoint(BreakpointEvent e) throws Exception {
        String kind = (String) e.request().getProperty("kind");
        ThreadReference t = e.thread();
        StackFrame f = t.frame(0);
        List<Value> args = f.getArgumentValues();
        switch (kind) {
            case "getProjectData" -> log("Aggregator.getProjectData: start");
            case "mergeHits" -> log("Aggregator.mergeHits: merging a binary report into the filtered structure");
            case "shouldIgnore" -> {
                ObjectReference ctx = (ObjectReference) args.get(0);
                String method = str(invoke(t, ctx, "getMethodName"));
                if (!method.startsWith(methodPrefix)) return;
                String cls = str(invoke(t, ctx, "get", keyClassName(ctx)));
                if (!target.equals(cls)) return;
                String desc = str(invoke(t, ctx, "getMethodDesc"));
                MethodExitRequest r = erm.createMethodExitRequest();
                r.addThreadFilter(t);
                r.addClassFilter(e.location().declaringType());
                r.putProperty("info", "KotlinLocalFunctionInsideIgnoredMethodFilter.shouldIgnore(" + method + desc + ")");
                r.putProperty("frames", t.frameCount());
                r.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
                r.enable();
            }
            case "addIgnoredLines" -> {
                if (!target.equals(str(args.get(0)))) return;
                log("ProjectContext.addIgnoredLines(" + target + ", " + intSet(t, args.get(1)) + ")");
            }
            case "dropIgnoredLines" -> {
                ObjectReference cd = (ObjectReference) args.get(0);
                if (cd == null || !target.equals(str(field(cd, "myClassName")))) return;
                log("ProjectContext.dropIgnoredLines(ClassData#" + cd.uniqueID() + ", " + intSet(t, args.get(1)) + ")"
                        + "\n      lines before: " + lines(t, field(cd, "myLinesArray")));
            }
            case "mergeLines" -> {
                ObjectReference cd = f.thisObject();
                if (!target.equals(str(field(cd, "myClassName")))) return;
                log("ClassData#" + cd.uniqueID() + ".mergeLines(agent data)"
                        + "\n      structure before: " + lines(t, field(cd, "myLinesArray"))
                        + "\n      agent data:       " + lines(t, args.get(0)));
                MethodExitRequest r = erm.createMethodExitRequest();
                r.addThreadFilter(t);
                r.addInstanceFilter(cd);
                r.putProperty("info", "mergeLines");
                r.putProperty("frames", t.frameCount());
                r.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
                r.enable();
            }
            default -> { }
        }
    }

    static void onExit(MethodExitEvent e) throws Exception {
        EventRequest r = e.request();
        // only the exit of the very frame the request was created for
        if (e.thread().frameCount() != (int) r.getProperty("frames")) return;
        String info = (String) r.getProperty("info");
        if (info.equals("mergeLines")) {
            if (!e.method().name().equals("mergeLines")) return;
            ObjectReference cd = e.thread().frame(0).thisObject();
            log("ClassData#" + cd.uniqueID() + ".mergeLines returned"
                    + "\n      structure after:  " + lines(e.thread(), field(cd, "myLinesArray")));
        } else {
            if (!e.method().name().equals("shouldIgnore")) return;
            log(info + " returned " + e.returnValue());
        }
        erm.deleteEventRequest(r);
    }

    // --- helpers -----------------------------------------------------------------------------------------------

    static void log(String s) {
        System.out.println(String.format("%02d ", ++step) + s);
        System.out.flush();
    }

    static Value field(ObjectReference o, String name) {
        return o.getValue(o.referenceType().fieldByName(name));
    }

    static String str(Value v) {
        return v == null ? "null" : v instanceof StringReference s ? s.value() : v.toString();
    }

    static Value invoke(ThreadReference t, ObjectReference o, String name, Value... args) throws Exception {
        for (Method m : ((ClassType) o.referenceType()).allMethods()) {
            if (m.name().equals(name) && m.argumentTypeNames().size() == args.length && !m.isAbstract()) {
                return o.invokeMethod(t, m, Arrays.asList(args), ObjectReference.INVOKE_SINGLE_THREADED);
            }
        }
        throw new IllegalStateException("no method " + name + " on " + o.referenceType().name());
    }

    static Value keyClassName(ObjectReference ctx) {
        ClassLoaderReference cl = ctx.referenceType().classLoader();
        for (ReferenceType rt : cl.visibleClasses()) {
            if (rt.name().equals("com.intellij.rt.coverage.instrumentation.data.Key")) {
                return rt.getValue(rt.fieldByName("CLASS_NAME"));
            }
        }
        throw new IllegalStateException("Key not visible");
    }

    static String intSet(ThreadReference t, Value set) throws Exception {
        if (set == null) return "null";
        ArrayReference arr = (ArrayReference) invoke(t, (ObjectReference) set, "toArray");
        List<Integer> ints = new ArrayList<>();
        for (Value v : arr.getValues()) ints.add(((IntegerValue) v).value());
        Collections.sort(ints);
        return ints.toString();
    }

    static String lines(ThreadReference t, Value array) throws Exception {
        if (array == null) return "(no lines)";
        StringBuilder sb = new StringBuilder();
        for (Value v : ((ArrayReference) array).getValues()) {
            if (v == null) continue;
            ObjectReference ld = (ObjectReference) v;
            int nr = ((IntegerValue) field(ld, "myLineNumber")).value();
            if (nr < 55 || nr > 70) continue; // MlGraphicsLayer and its neighbourhood
            String sig = str(field(ld, "myMethodSignature"));
            int hits = ((IntegerValue) invoke(t, ld, "getHits")).value();
            sb.append("\n        ").append(nr).append(" hits=").append(hits).append(' ').append(sig);
        }
        return sb.length() == 0 ? "(none in lines 55-70)" : sb.toString();
    }
}
