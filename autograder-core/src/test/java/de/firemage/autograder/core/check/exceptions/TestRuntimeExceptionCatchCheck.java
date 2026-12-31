package de.firemage.autograder.core.check.exceptions;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestRuntimeExceptionCatchCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.RUNTIME_EXCEPTION_CAUGHT);

    private void assertEqualsRuntimeException(Problem problem, String exception) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "runtime-exception-caught", Map.of("exception", exception)
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    private void assertEqualsSupertype(Problem problem, String exception) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "exception-supertype-caught", Map.of("exception", exception)
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testExceptionAndThrowableAreReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(Runnable task) {
                    try {
                        task.run();
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                    try {
                        task.run();
                    } catch (Throwable throwable) {
                        System.out.println(throwable);
                    }
                }
            }
            """), PROBLEM_TYPES);

        assertEqualsSupertype(problems.next(), "Exception");
        assertEqualsSupertype(problems.next(), "Throwable");
        problems.assertExhausted();
    }

    @Test
    void testBroadCatchRequiredByCallIsNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            import java.util.concurrent.Callable;

            public class Test {
                void test(Callable<String> task) {
                    try {
                        System.out.println(task.call());
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testBroadCatchRequiredByResourceIsNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(AutoCloseable resource) {
                    try (resource) {
                        System.out.println("Hi");
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testBroadCatchRequiredByInheritedCloseIsNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void subclass() {
                    try (Sub resource = new Sub()) {
                        System.out.println("Hi");
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }

                void subinterface(Resource resource) {
                    try (resource) {
                        System.out.println("Hi");
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }

                <T extends AutoCloseable> void typeParameter(T resource) {
                    try (resource) {
                        System.out.println("Hi");
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }
            }

            class Base implements AutoCloseable {
                @Override
                public void close() throws Exception {}
            }

            class Sub extends Base {}

            interface Resource extends AutoCloseable {}
            """), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testBroadCatchOfOtherTypeThanDeclaredIsReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            import java.util.Optional;

            public class Test {
                void test(Optional<String> value) {
                    try {
                        System.out.println(value.orElseThrow(() -> new IllegalStateException("empty")));
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), PROBLEM_TYPES);

        assertEqualsSupertype(problems.next(), "Exception");
        problems.assertExhausted();
    }

    @Test
    void testBroadCatchAroundHarmlessResourceIsReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test() {
                    try (Resource resource = new Resource()) {
                        System.out.println(resource);
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }
            }

            class Resource implements AutoCloseable {
                @Override
                public void close() {}
            }
            """), PROBLEM_TYPES);

        assertEqualsSupertype(problems.next(), "Exception");
        problems.assertExhausted();
    }

    @Test
    void testThrownAndCaughtExceptionIsOnlyReportedOnce() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(String text) {
                    try {
                        if (text.isEmpty()) {
                            throw new IllegalStateException("empty");
                        }
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), List.of(ProblemType.RUNTIME_EXCEPTION_CAUGHT, ProblemType.EXCEPTION_CAUGHT_IN_SURROUNDING_BLOCK));

        assertEquals(ProblemType.EXCEPTION_CAUGHT_IN_SURROUNDING_BLOCK, problems.next().getProblemType());
        problems.assertExhausted();
    }

    @Test
    void testThrownAndCaughtRuntimeExceptionIsOnlyReportedOnce() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(String text) {
                    try {
                        if (text.isEmpty()) {
                            throw new IllegalStateException("empty");
                        }
                    } catch (IllegalStateException exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), List.of(ProblemType.RUNTIME_EXCEPTION_CAUGHT, ProblemType.EXCEPTION_CAUGHT_IN_SURROUNDING_BLOCK));

        assertEquals(ProblemType.EXCEPTION_CAUGHT_IN_SURROUNDING_BLOCK, problems.next().getProblemType());
        problems.assertExhausted();
    }

    @Test
    void testMultiCatchWithOnlyOneThrownTypeStillReportsOtherType() throws IOException, LinterException {
        var problems = this.check(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(String text) {
                    try {
                        if (text.isEmpty()) {
                            throw new IllegalStateException("empty");
                        }
                    } catch (IllegalStateException | IllegalArgumentException exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), List.of(ProblemType.RUNTIME_EXCEPTION_CAUGHT, ProblemType.EXCEPTION_CAUGHT_IN_SURROUNDING_BLOCK));

        // both are reported for the same line, so their order does not matter
        assertEquals(2, problems.size());
        assertTrue(problems.stream().anyMatch(problem -> problem.getProblemType() == ProblemType.EXCEPTION_CAUGHT_IN_SURROUNDING_BLOCK));
        assertEqualsRuntimeException(
            problems.stream()
                .filter(problem -> problem.getProblemType() == ProblemType.RUNTIME_EXCEPTION_CAUGHT)
                .findFirst()
                .orElseThrow(),
            "IllegalArgumentException"
        );
    }

    @Test
    void testDisjointCatchDiagnostics() throws IOException, LinterException {
        var source = StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(Runnable task) {
                    try {
                        task.run();
                    } catch (NullPointerException exception) {
                        System.out.println(exception);
                    }
                    try {
                        task.run();
                    } catch (IllegalStateException exception) {
                        System.out.println(exception);
                    }
                }
            }
            """);

        var both = this.check(source, List.of(
            ProblemType.RUNTIME_EXCEPTION_CAUGHT, ProblemType.EXCEPTION_SHOULD_NEVER_BE_CAUGHT
        ));
        assertEquals(Map.of(5, ProblemType.EXCEPTION_SHOULD_NEVER_BE_CAUGHT, 10, ProblemType.RUNTIME_EXCEPTION_CAUGHT),
            both.stream().collect(Collectors.toMap(problem -> problem.getPosition().startLine(), Problem::getProblemType)));

        var runtimeOnly = this.checkIterator(source, List.of(ProblemType.RUNTIME_EXCEPTION_CAUGHT));
        assertEquals(10, runtimeOnly.next().getPosition().startLine());
        runtimeOnly.assertExhausted();

        var specificOnly = this.checkIterator(source, List.of(ProblemType.EXCEPTION_SHOULD_NEVER_BE_CAUGHT));
        assertEquals(5, specificOnly.next().getPosition().startLine());
        specificOnly.assertExhausted();
    }

    @Test
    void testDateTimeParseExceptionIsNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            import java.time.DateTimeException;
            import java.time.LocalDate;
            import java.time.format.DateTimeParseException;

            public class Test {
                LocalDate parseAllowed(String text) {
                    try {
                        return LocalDate.parse(text);
                    } catch (DateTimeParseException exception) {
                        return null;
                    }
                }

                LocalDate parseReported(String text) {
                    try {
                        return LocalDate.parse(text);
                    } catch (DateTimeException exception) {
                        return null;
                    }
                }
            }
            """), PROBLEM_TYPES);

        assertEqualsRuntimeException(problems.next(), "DateTimeException");
        problems.assertExhausted();
    }

    @Test
    void testMultiCatchReportsEachExceptionTypeSeparately() throws IOException, LinterException {
        var source = StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(Runnable task) {
                    try {
                        task.run();
                    } catch (NullPointerException | IllegalStateException | NumberFormatException exception) {
                        System.out.println(exception);
                    }
                }
            }
            """);

        var problems = this.check(source, List.of(
            ProblemType.RUNTIME_EXCEPTION_CAUGHT, ProblemType.EXCEPTION_SHOULD_NEVER_BE_CAUGHT
        )).stream().collect(Collectors.toMap(Problem::getProblemType, problem -> problem));
        assertEquals(2, problems.size());

        var specific = problems.get(ProblemType.EXCEPTION_SHOULD_NEVER_BE_CAUGHT);
        var generic = problems.get(ProblemType.RUNTIME_EXCEPTION_CAUGHT);
        assertEquals(this.linter.translateMessage(new LocalizedMessage(
            "exception-controlflow-should-not-be-caught", Map.of("exception", "NullPointerException")
        )), this.linter.translateMessage(specific.getExplanation()));
        assertEqualsRuntimeException(generic, "IllegalStateException");
        assertEquals(specific.getPosition().startLine(), generic.getPosition().startLine());
        assertTrue(specific.getPosition().endColumn() < generic.getPosition().startColumn());
    }

    @Test
    void testRuntimeExceptionIsReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test() {
                    try {
                        System.out.println("Hi");
                    } catch (RuntimeException exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), PROBLEM_TYPES);

        assertEqualsRuntimeException(problems.next(), "RuntimeException");
        problems.assertExhausted();
    }

    @Test
    void testOwnRuntimeExceptionIsReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test() {
                    try {
                        System.out.println("Hi");
                    } catch (TextException exception) {
                        System.out.println(exception);
                    }
                }
            }

            class TextException extends RuntimeException {}
            """), PROBLEM_TYPES);

        assertEqualsRuntimeException(problems.next(), "TextException");
        problems.assertExhausted();
    }

    @Test
    void testNumberFormatExceptionIsNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test(String text) {
                    try {
                        Integer.parseInt(text);
                    } catch (NumberFormatException exception) {
                        System.out.println(exception);
                    } catch (IllegalArgumentException exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), PROBLEM_TYPES);

        assertEqualsRuntimeException(problems.next(), "IllegalArgumentException");
        problems.assertExhausted();
    }

    @Test
    void testOwnCheckedExceptionIsNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                void test() {
                    try {
                        foo();
                    } catch (TextException exception) {
                        System.out.println(exception);
                    }
                }

                void foo() throws TextException {}
            }

            class TextException extends Exception {}
            """), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    // See: https://github.com/Feuermagier/autograder/issues/192
    void testCatchThatOnlyThrowsIsNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                enum Fruit {
                    APPLE, PINEAPPLE
                }

                static class ParserException extends Exception {
                    ParserException(Throwable cause) {
                        super("failed to parse input", cause);
                    }
                }

                static Fruit fromString(String string) throws ParserException {
                    try {
                        return Fruit.valueOf(string.toUpperCase());
                    } catch (IllegalArgumentException exception) {
                        throw new ParserException(exception);
                    }
                }
            }
            """), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testBroadCatchAfterNestedCatchOfCallIsReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            import java.util.concurrent.Callable;

            public class Test {
                void test(Callable<String> task) {
                    try {
                        try {
                            System.out.println(task.call());
                        } catch (Exception inner) {
                            System.out.println(inner);
                        }
                    } catch (Exception exception) {
                        System.out.println(exception);
                    }
                }
            }
            """), PROBLEM_TYPES);

        assertEqualsSupertype(problems.next(), "Exception");
        problems.assertExhausted();
    }
}
