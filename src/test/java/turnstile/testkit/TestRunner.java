package turnstile.testkit;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public final class TestRunner {
    private record Failure(String name, Throwable error) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: TestRunner <test-classes-dir> [filter]");
            System.exit(2);
        }
        Path root = Path.of(args[0]);
        String filter = args.length > 1 ? args[1] : "";

        List<String> classNames;
        try (Stream<Path> walk = Files.walk(root)) {
            classNames = walk
                    .filter(p -> p.toString().endsWith("Test.class"))
                    .map(p -> root.relativize(p).toString())
                    .map(s -> s.substring(0, s.length() - ".class".length()).replace('/', '.').replace('\\', '.'))
                    .filter(s -> !s.contains("$"))
                    .filter(s -> s.contains(filter))
                    .sorted()
                    .toList();
        }

        int passed = 0, skipped = 0;
        List<Failure> failures = new ArrayList<>();
        long started = System.nanoTime();

        for (String className : classNames) {
            Class<?> type = Class.forName(className);
            if (Modifier.isAbstract(type.getModifiers())) continue;
            List<Method> tests = Arrays.stream(type.getDeclaredMethods())
                    .filter(m -> m.isAnnotationPresent(Test.class))
                    .sorted(Comparator.comparing(Method::getName))
                    .toList();
            for (Method method : tests) {
                String name = type.getSimpleName() + "." + method.getName();
                String skip = method.getAnnotation(Test.class).skip();
                if (!skip.isEmpty()) {
                    skipped++;
                    System.out.printf("  SKIP %s (%s)%n", name, skip);
                    continue;
                }
                long t0 = System.nanoTime();
                try {
                    Object instance = type.getDeclaredConstructor().newInstance();
                    method.setAccessible(true);
                    method.invoke(instance);
                    passed++;
                    System.out.printf("  ok   %s (%d ms)%n", name, (System.nanoTime() - t0) / 1_000_000);
                } catch (InvocationTargetException e) {
                    failures.add(new Failure(name, e.getCause()));
                    System.out.printf("  FAIL %s: %s%n", name, e.getCause());
                } catch (ReflectiveOperationException e) {
                    failures.add(new Failure(name, e));
                    System.out.printf("  FAIL %s: cannot run: %s%n", name, e);
                }
            }
        }

        long ms = (System.nanoTime() - started) / 1_000_000;
        System.out.println();
        for (Failure f : failures) {
            System.out.println("=== " + f.name());
            f.error().printStackTrace(System.out);
        }
        System.out.printf("%d passed, %d failed, %d skipped in %d ms%n", passed, failures.size(), skipped, ms);
        if (classNames.isEmpty()) {
            System.out.println("no test classes matched '" + filter + "'");
            System.exit(1);
        }
        System.exit(failures.isEmpty() ? 0 : 1);
    }
}
