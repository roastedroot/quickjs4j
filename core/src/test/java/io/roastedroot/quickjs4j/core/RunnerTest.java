package io.roastedroot.quickjs4j.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

public class RunnerTest {

    @Test
    public void basicUsage() {
        // Arrange
        var invoked = new AtomicBoolean(false);
        var builtins =
                Builtins.builder("from_java")
                        .addIntToVoid(
                                "java_check",
                                (num) -> {
                                    assertEquals(42, num);
                                    invoked.set(true);
                                })
                        .build();
        var jsEngine = Engine.builder().addBuiltins(builtins).build();
        var runner = Runner.builder().withEngine(jsEngine).build();

        // Act
        runner.compileAndExec("from_java.java_check(42);");

        // Assert
        assertTrue(invoked.get());

        runner.close();
    }

    @Test
    public void expandArgsWithNulls() {
        // Arrange
        var invoked = new AtomicBoolean(false);
        var builtins =
                Builtins.builder("from_java")
                        .add(
                                new HostFunction(
                                        "java_check",
                                        List.of(Integer.class, Integer.class),
                                        Integer.class,
                                        (args) -> {
                                            invoked.set(true);
                                            assertEquals(1, args.get(0));
                                            assertEquals(null, args.get(1));
                                            assertEquals(2, args.size());
                                            return 1;
                                        }))
                        .build();
        var jsEngine = Engine.builder().addBuiltins(builtins).build();
        var runner = Runner.builder().withEngine(jsEngine).build();

        // Act
        runner.compileAndExec("from_java.java_check(1);");

        // Assert
        assertTrue(invoked.get());

        runner.close();
    }

    @Test
    public void adaptArgsWithNulls() {
        // Arrange
        var invoked = new AtomicBoolean(false);
        var builtins =
                Builtins.builder("from_java")
                        .add(
                                new HostFunction(
                                        "java_check",
                                        List.of(Integer.class, Integer.class),
                                        Integer.class,
                                        (args) -> {
                                            invoked.set(true);
                                            assertEquals(1, args.get(0));
                                            assertEquals(2, args.get(1));
                                            assertEquals(2, args.size());
                                            return 1;
                                        }))
                        .build();
        var jsEngine = Engine.builder().addBuiltins(builtins).build();
        var runner = Runner.builder().withEngine(jsEngine).build();

        // Act
        runner.compileAndExec("from_java.java_check(1, 2, 3);");

        // Assert
        assertTrue(invoked.get());

        runner.close();
    }

    @Test
    public void fullUsage() {
        // Arrange
        var invoked = new AtomicBoolean(false);
        var builtins =
                Builtins.builder("from_java")
                        .addIntToVoid(
                                "java_check",
                                (num) -> {
                                    assertEquals(42, num);
                                    invoked.set(true);
                                })
                        .build();

        var invokables =
                Invokables.builder("from_js")
                        .add(
                                new GuestFunction(
                                        "js_func",
                                        List.of(Integer.class, Integer.class),
                                        Integer.class))
                        .build();

        var libraryCode = "function js_func(x, y) { from_java.java_check(x); return x * y; };";

        var jsEngine = Engine.builder().addBuiltins(builtins).addInvokables(invokables).build();

        var runner = Runner.builder().withEngine(jsEngine).build();

        // Act
        var result =
                (Integer)
                        runner.invokeGuestFunction(
                                "from_js", "js_func", List.of(42, 2), libraryCode);

        // Assert
        assertTrue(invoked.get());
        assertEquals(84, result);

        runner.close();
    }

    @Test
    public void complexTypes() {
        // Arrange
        var builtins =
                Builtins.builder("from_java")
                        .add(
                                new HostFunction(
                                        "double",
                                        List.of(Point.class),
                                        Point.class,
                                        (args) -> {
                                            var point = (Point) args.get(0);

                                            return new Point(point.x() * 2, point.y() * 2);
                                        }))
                        .build();

        var invokables =
                Invokables.builder("from_js")
                        .add(new GuestFunction("triple", List.of(Point.class), Point.class))
                        .add(new GuestFunction("double", List.of(Point.class), Point.class))
                        .build();

        var doubleFunc = "function double(point) { return from_java.double(point); };\n";
        var tripleFunc =
                "function triple(point) { return { \"x\": (point.x * 3),\"y\": (point.y * 3) }"
                        + " };\n";

        var libraryCode = doubleFunc + tripleFunc;

        var jsEngine = Engine.builder().addBuiltins(builtins).addInvokables(invokables).build();
        var runner = Runner.builder().withEngine(jsEngine).build();

        // Act
        var doubleResult =
                (Point)
                        runner.invokeGuestFunction(
                                "from_js", "double", List.of(new Point(1, 3)), libraryCode);
        var tripleResult =
                (Point)
                        runner.invokeGuestFunction(
                                "from_js", "triple", List.of(new Point(3, 2)), libraryCode);

        // Assert
        assertEquals(new Point(2, 6), doubleResult);
        assertEquals(new Point(9, 6), tripleResult);

        runner.close();
    }

    @Test
    public void hostRefs() {
        // Arrange
        var builtins =
                Builtins.builder("from_java")
                        .add(
                                new HostFunction(
                                        "create",
                                        List.of(Integer.class, Integer.class),
                                        HostRef.class,
                                        (args) -> {
                                            var x = (Integer) args.get(0);
                                            var y = (Integer) args.get(1);
                                            return new Point(x, y);
                                        }))
                        .add(
                                new HostFunction(
                                        "get_x",
                                        List.of(HostRef.class),
                                        Integer.class,
                                        (args) -> {
                                            var point = (Point) args.get(0);
                                            return point.x();
                                        }))
                        .add(
                                new HostFunction(
                                        "get_y",
                                        List.of(HostRef.class),
                                        Integer.class,
                                        (args) -> {
                                            var point = (Point) args.get(0);
                                            return point.y();
                                        }))
                        .build();

        var invokables =
                Invokables.builder("from_js")
                        .add(new GuestFunction("x_even", List.of(HostRef.class), Boolean.class))
                        .add(
                                new GuestFunction(
                                        "choose",
                                        List.of(HostRef.class, HostRef.class),
                                        HostRef.class))
                        .build();

        var xEvenFunc =
                "function x_even(point_ptr) { return from_java.get_x(point_ptr) % 2 === 0; };\n";

        var chooseFunc =
                "function choose(point_ptr1, point_ptr2) { "
                        + "if (from_java.get_x(point_ptr1) < from_java.get_x(point_ptr2)) { "
                        + "return point_ptr1; } else { return point_ptr2; } };\n";

        var libraryCode = xEvenFunc + chooseFunc;

        var jsEngine = Engine.builder().addBuiltins(builtins).addInvokables(invokables).build();
        var runner = Runner.builder().withEngine(jsEngine).build();

        // Act
        var xEven1 =
                (Boolean)
                        runner.invokeGuestFunction(
                                "from_js", "x_even", List.of(new Point(1, 3)), libraryCode);
        var xEven2 =
                (Boolean)
                        runner.invokeGuestFunction(
                                "from_js", "x_even", List.of(new Point(2, 3)), libraryCode);
        var choose1 =
                (Point)
                        runner.invokeGuestFunction(
                                "from_js",
                                "choose",
                                List.of(new Point(1, 4), new Point(2, 5)),
                                libraryCode);
        var choose2 =
                (Point)
                        runner.invokeGuestFunction(
                                "from_js",
                                "choose",
                                List.of(new Point(10, 20), new Point(2, 5)),
                                libraryCode);

        // Assert
        assertFalse(xEven1);
        assertTrue(xEven2);
        assertEquals(new Point(1, 4), choose1);
        assertEquals(new Point(2, 5), choose2);

        runner.close();
    }

    @Test
    public void clearHostRefs() {
        var invokables =
                Invokables.builder("from_js")
                        .add(new GuestFunction("keep", List.of(HostRef.class), Integer.class))
                        .add(new GuestFunction("kept", List.of(), HostRef.class))
                        .build();
        var libraryCode =
                "function keep(ref) { globalThis.kept = ref; return ref; };\n"
                        + "function kept() { return globalThis.kept; };\n";
        var jsEngine = Engine.builder().addInvokables(invokables).build();

        try (var runner = Runner.builder().withEngine(jsEngine).withTimeoutMs(60_000).build()) {
            var first = new Point(1, 2);
            var firstPtr =
                    runner.invokeGuestFunction("from_js", "keep", List.of(first), libraryCode);
            assertEquals(
                    first, runner.invokeGuestFunction("from_js", "kept", List.of(), libraryCode));

            runner.clearHostRefs();

            assertNull(runner.invokeGuestFunction("from_js", "kept", List.of(), libraryCode));
            var second = new Point(3, 4);
            var secondPtr =
                    runner.invokeGuestFunction("from_js", "keep", List.of(second), libraryCode);
            assertNotEquals(firstPtr, secondPtr);
            assertEquals(
                    second, runner.invokeGuestFunction("from_js", "kept", List.of(), libraryCode));
        }
    }

    @Test
    public void minimalDocsExample() {
        try (var runner = Runner.builder().build()) {
            runner.compileAndExec("console.log(\"Hello QuickJs4J!\");");
            System.out.println(runner.stdout());
        }
    }

    @Test
    public void withTimeout() throws Exception {
        var es = Executors.newSingleThreadExecutor();
        var runner = Runner.builder().withTimeoutMs(500).withExecutorService(es).build();

        var ex =
                assertThrows(
                        RuntimeException.class, () -> runner.compileAndExec("while (true) { };"));

        assertTrue(ex.getCause() instanceof TimeoutException);
        assertTrue(
                ex.getMessage().contains("Timeout while executing"),
                "Expected execution timeout, got: " + ex.getMessage());

        // cancel(true) interrupts the WASM execution on timeout, so the thread
        // should be free to accept new work rather than stuck in the infinite loop
        var probe = es.submit(() -> "ok");
        assertEquals("ok", probe.get(5, java.util.concurrent.TimeUnit.SECONDS));

        runner.close();
    }

    @Test
    public void compileTimeout() throws Exception {
        var es = Executors.newSingleThreadExecutor();
        var runner = Runner.builder().withCompilationTimeoutMs(500).withExecutorService(es).build();

        var sb = new StringBuilder();
        for (int i = 0; i < 200_000; i++) {
            sb.append("var v").append(i).append("=").append(i).append(";");
        }
        var script = sb.toString();

        var ex = assertThrows(RuntimeException.class, () -> runner.compile(script));

        assertTrue(ex.getCause() instanceof TimeoutException);
        assertTrue(
                ex.getMessage().contains("Timeout while compiling"),
                "Expected compilation timeout, got: " + ex.getMessage());

        // cancel(true) interrupts the compilation on timeout, so the thread
        // should be free to accept new work rather than stuck compiling
        var probe = es.submit(() -> "ok");
        assertEquals("ok", probe.get(5, java.util.concurrent.TimeUnit.SECONDS));

        runner.close();
    }

    @Test
    public void invokeGuestFunctionTimeout() throws Exception {
        var invokables =
                Invokables.builder("from_js")
                        .add(new GuestFunction("hang", List.of(), Integer.class))
                        .build();

        var libraryCode = "function hang() { while(true) {} return 1; };";

        var es = Executors.newSingleThreadExecutor();
        var jsEngine = Engine.builder().addInvokables(invokables).build();
        var runner =
                Runner.builder()
                        .withEngine(jsEngine)
                        .withTimeoutMs(500)
                        .withExecutorService(es)
                        .build();

        var ex =
                assertThrows(
                        RuntimeException.class,
                        () ->
                                runner.invokeGuestFunction(
                                        "from_js", "hang", List.of(), libraryCode));

        assertTrue(ex.getCause() instanceof TimeoutException);
        assertTrue(
                ex.getMessage().contains("Timeout while invoking guest function"),
                "Expected execution timeout, got: " + ex.getMessage());

        // Verify the executor thread is free after timeout
        var probe = es.submit(() -> "ok");
        assertEquals("ok", probe.get(5, java.util.concurrent.TimeUnit.SECONDS));

        runner.close();
    }

    @Test
    public void handleExceptionsThrownInJava() {
        var builtins =
                Builtins.builder("from_java")
                        .addStringToString(
                                "imported_function",
                                (str) -> {
                                    throw new IndexOutOfBoundsException("whatever");
                                })
                        .build();
        var engine = Engine.builder().addBuiltins(builtins).build();
        var runner = Runner.builder().withEngine(engine).build();

        var exception =
                assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> runner.compileAndExec("from_java.imported_function(\"ciao\");"));

        assertEquals("whatever", exception.getMessage());

        runner.close();
    }

    @Test
    public void failToCompileJs() {
        var engine = Engine.builder().build();
        var runner = Runner.builder().withEngine(engine).build();

        var exception =
                assertThrows(IllegalArgumentException.class, () -> runner.compile("1' \" 2 ..."));

        assertTrue(exception.getMessage().contains("Failed to compile JS code"));

        engine.close();
    }

    @Test
    public void withExecutorService() {
        try (var runner =
                Runner.builder().withExecutorService(Executors.newCachedThreadPool()).build()) {
            runner.compileAndExec("console.log('something something');");
        }
    }

    @Test
    public void boundedStdoutStopsExecution() throws Exception {
        var boundedStdout = new BoundedByteArrayOutputStream(1024);
        var es = Executors.newSingleThreadExecutor();
        var engine = Engine.builder().withStdout(boundedStdout).build();
        var runner = Runner.builder().withEngine(engine).withExecutorService(es).build();

        // No timeout — the bounded stream should cause the error
        var ex =
                assertThrows(
                        RuntimeException.class,
                        () ->
                                runner.compileAndExec(
                                        "while(true) { console.log('x'.repeat(100)); }"));

        assertTrue(
                ex.getMessage().contains("exceeded limit"),
                "Expected stream limit error, got: " + ex.getMessage());

        // The executor thread should be free after the stream error
        var probe = es.submit(() -> "ok");
        assertEquals("ok", probe.get(5, java.util.concurrent.TimeUnit.SECONDS));

        runner.close();
    }
}
