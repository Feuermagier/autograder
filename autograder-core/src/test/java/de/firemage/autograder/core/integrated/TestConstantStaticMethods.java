package de.firemage.autograder.core.integrated;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestConstantStaticMethods {
    private static final List<String> PACKAGES = List.of(
        "java.lang", "java.util", "java.util.function", "java.util.regex", "java.util.stream"
    );

    // Types which are deliberately not considered. The static methods of some depend on global state, change
    // their arguments or return mutable objects. The others are not needed so far.
    private static final Set<String> EXCLUDED_TYPES = Set.of(
        "java.lang.CharSequence", "java.lang.Character.UnicodeBlock", "java.lang.Class", "java.lang.ClassLoader",
        "java.lang.Enum", "java.lang.Enum.EnumDesc", "java.lang.IO", "java.lang.ModuleLayer", "java.lang.Package",
        "java.lang.ProcessBuilder", "java.lang.ProcessBuilder.Redirect", "java.lang.ProcessHandle",
        "java.lang.Runtime", "java.lang.Runtime.Version", "java.lang.ScopedValue", "java.lang.StableValue",
        "java.lang.StackWalker", "java.lang.StrictMath", "java.lang.System", "java.lang.System.LoggerFinder",
        "java.lang.Thread", "java.lang.ThreadLocal",

        "java.util.Arrays", "java.util.Base64", "java.util.BitSet", "java.util.Calendar", "java.util.Collections",
        "java.util.Comparator", "java.util.Currency", "java.util.Date", "java.util.EnumSet",
        "java.util.GregorianCalendar", "java.util.HashMap", "java.util.HashSet", "java.util.HexFormat",
        "java.util.LinkedHashMap", "java.util.LinkedHashSet", "java.util.Locale", "java.util.Locale.LanguageRange",
        "java.util.Objects", "java.util.Random", "java.util.ResourceBundle", "java.util.ResourceBundle.Control",
        "java.util.ServiceLoader", "java.util.Spliterators", "java.util.TimeZone", "java.util.UUID",
        "java.util.WeakHashMap",

        "java.util.function.BinaryOperator", "java.util.function.DoubleUnaryOperator",
        "java.util.function.Function", "java.util.function.IntUnaryOperator",
        "java.util.function.LongUnaryOperator", "java.util.function.Predicate",
        "java.util.function.UnaryOperator",

        "java.util.regex.Matcher", "java.util.regex.Pattern",

        "java.util.stream.Collector", "java.util.stream.Collectors", "java.util.stream.DoubleStream",
        "java.util.stream.Gatherer", "java.util.stream.Gatherer.Integrator", "java.util.stream.Gatherers",
        "java.util.stream.IntStream", "java.util.stream.LongStream", "java.util.stream.Stream",
        "java.util.stream.StreamSupport"
    );

    @Test
    void testNoTypeIsForgotten() throws IOException {
        Set<String> listedTypes = ExpressionUtil.TYPES_WITH_CONSTANT_STATIC_METHODS.keySet()
            .stream()
            .map(Class::getCanonicalName)
            .collect(Collectors.toSet());

        List<String> forgottenTypes = new ArrayList<>();
        for (String packageName : PACKAGES) {
            publicTypes(packageName).stream()
                // enums are ignored, their static methods only look up constants
                .filter(type -> !type.isEnum())
                .filter(type -> staticMethods(type).anyMatch(method -> method.getReturnType() != void.class))
                .map(Class::getCanonicalName)
                .filter(name -> !listedTypes.contains(name) && !EXCLUDED_TYPES.contains(name))
                .forEach(forgottenTypes::add);
        }

        assertEquals(
            List.of(),
            forgottenTypes,
            "Add each type to TYPES_WITH_CONSTANT_STATIC_METHODS in ExpressionUtil or to EXCLUDED_TYPES"
        );
    }

    @Test
    void testExcludedMethodsExist() {
        ExpressionUtil.TYPES_WITH_CONSTANT_STATIC_METHODS.forEach((type, excludedMethods) -> {
            for (String name : excludedMethods) {
                assertTrue(
                    staticMethods(type).anyMatch(method -> method.getName().equals(name)),
                    "%s has no static method %s".formatted(type.getName(), name)
                );
            }
        });
    }

    private static List<Class<?>> publicTypes(String packageName) throws IOException {
        FileSystem jrt = FileSystems.getFileSystem(URI.create("jrt:/"));

        try (Stream<Path> files = Files.list(jrt.getPath("modules", "java.base", packageName.replace('.', '/')))) {
            return files.map(path -> path.getFileName().toString())
                .filter(fileName -> fileName.endsWith(".class"))
                .sorted()
                .<Class<?>>map(fileName -> loadClass(packageName + "." + fileName.substring(0, fileName.length() - ".class".length())))
                .filter(TestConstantStaticMethods::isPublic)
                .toList();
        }
    }

    private static Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, null);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean isPublic(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
            if (!Modifier.isPublic(current.getModifiers())) {
                return false;
            }
        }

        return true;
    }

    private static Stream<Method> staticMethods(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()) && Modifier.isStatic(method.getModifiers()));
    }
}
